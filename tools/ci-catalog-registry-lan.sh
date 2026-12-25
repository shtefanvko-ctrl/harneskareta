#!/usr/bin/env bash
# Isolated CI runner only; compilation outside root/netns.
set -euo pipefail
[[ $# == 1 && -x "$1" && $EUID == 0 ]] || { echo 'Usage: root ci-catalog-registry-lan.sh /absolute/test-binary'; exit 2; }
bin="$(realpath "$1")"
ns="mc-cat-native-$$"
made=false
cleanup(){ if $made;then ip netns del "$ns";fi; }
trap cleanup EXIT
ip netns add "$ns";made=true
ip -n "$ns" link set lo up
ip -n "$ns" addr add 10.231.88.2/32 dev lo
ip -n "$ns" addr add 10.231.88.3/32 dev lo
# No physical interface, no default route, no external network access.
log="$(mktemp)"
trap 'rm -f -- "$log"; cleanup' EXIT
timeout 100s ip netns exec "$ns" "$bin" --ignored --exact native_registry_resumes_exact_signed_catalog --nocapture | tee "$log"
grep -Fx 'running 1 test' "$log"
grep -F 'PASS actual native registry: signed route' "$log"
grep -F '1 passed; 0 failed; 0 ignored' "$log"
