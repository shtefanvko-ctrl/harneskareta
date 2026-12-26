#!/bin/bash
set -euo pipefail
p=$(cd "$(dirname "$0")/.." && pwd)
# This test only exercises the exact shell function, in an isolated tempdir.
# Do not execute the privileged maintainer script or interact with real services.
tmp=$(mktemp -d)
trap 'rm -rf -- "$tmp"' EXIT
sed -n '/^restart_required() {$/,/^}$/p' "$p/packaging/postinst" > "$tmp/function.sh"
[[ -s "$tmp/function.sh" ]]
source "$tmp/function.sh"
mkdir "$tmp/bin" "$tmp/root" "$tmp/root/usr" "$tmp/root/usr/sbin"
printf '#!/bin/sh\nexit 101\n' > "$tmp/root/usr/sbin/policy-rc.d"
chmod 0755 "$tmp/root/usr/sbin/policy-rc.d"
cat > "$tmp/bin/systemctl" <<'MOCK'
#!/bin/sh
case "$1" in
 show) cat "$KARETA_TEST_STATE";;
 is-active) [ "$KARETA_TEST_ACTIVE" = 1 ];;
 *) exit 90;;
esac
MOCK
cat > "$tmp/bin/deb-systemd-invoke" <<'MOCK'
#!/bin/sh
case "$KARETA_TEST_MODE" in
 fresh) printf '22222222222222222222222222222222\n' > "$KARETA_TEST_STATE";;
 zero) printf '00000000000000000000000000000000\n' > "$KARETA_TEST_STATE";;
 malformed) printf 'invalid\n' > "$KARETA_TEST_STATE";;
 failed) exit 42;;
 policy) DPKG_ROOT="$KARETA_TEST_ROOT" /usr/bin/deb-systemd-invoke "$@";;
 *) exit 91;;
esac
MOCK
chmod 0700 "$tmp/bin/"*
export PATH="$tmp/bin:$PATH" KARETA_TEST_STATE="$tmp/state" KARETA_TEST_ROOT="$tmp/root" KARETA_TEST_ACTIVE=1
initial(){ printf '11111111111111111111111111111111\n' > "$KARETA_TEST_STATE"; }
initial
export KARETA_TEST_MODE=policy
# Actual Debian wrapper must return 0 for policy-rc.d refusal (regression).
deb-systemd-invoke restart kareta-microcore.service
[[ $(cat "$KARETA_TEST_STATE") == 11111111111111111111111111111111 ]]
if restart_required kareta-microcore.service;then echo 'unchanged active invocation accepted' >&2;exit 1;fi
for mode in zero malformed failed;do initial;export KARETA_TEST_MODE=$mode;if restart_required kareta-microcore.service;then exit 1;fi;done
initial;export KARETA_TEST_MODE=fresh KARETA_TEST_ACTIVE=0
if restart_required kareta-microcore.service;then exit 1;fi
initial;export KARETA_TEST_ACTIVE=1 KARETA_TEST_MODE=fresh
restart_required kareta-microcore.service
[[ $(cat "$KARETA_TEST_STATE") == 22222222222222222222222222222222 ]]
echo 'PASS actual policy refusal returns zero; unchanged/zero/malformed/inactive invocations denied, fresh active accepted'
