#!/bin/bash
# On disposable Ubuntu CI with an already installed database, prove apt does not replace it.
set -euo pipefail
[[ ${GITHUB_ACTIONS:-} == true && ${RUNNER_ENVIRONMENT:-} == github-hosted && -n ${RUNNER_TEMP:-} ]] || exit 1
p=$(cd "$(dirname "$0")/.." && pwd);w=$(mktemp -d "$RUNNER_TEMP/kareta-package-plan.XXXXXX");trap 'rm -rf -- "$w"' EXIT
mkdir -p "$w/root/DEBIAN";cp "$p/packaging/control" "$w/root/DEBIAN/control"
# Metadata-identical empty test package: no scripts, payload or actual install.
dpkg-deb --build --root-owner-group "$w/root" "$w/kareta-plan.deb" >/dev/null
LC_ALL=C apt-get -s --no-remove install "$w/kareta-plan.deb" | tee "$w/plan"
if grep -Eq '^Remv |^Purg |^Conf (mysql-server|mysql-server-8.0|mariadb-server) ' "$w/plan"; then echo 'Unsafe APT plan' >&2; exit 1; fi
grep -q '^Inst kareta-microcore ' "$w/plan"
printf '%s\n' 'PASS apt simulation: no removal, no database server reconfiguration'
