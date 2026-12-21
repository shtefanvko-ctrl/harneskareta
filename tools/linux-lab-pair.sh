#!/usr/bin/env bash
# From a checkout: bash tools/linux-lab-pair.sh [--orders|--order-receipt] [PRIVATE_IPV4:PORT]
set -euo pipefail
umask 077
export PATH="$HOME/.cargo/bin:$PATH"
mode=lab-pair-window
case ${1:-} in
    --orders) mode=lab-order-master; shift ;;
    --order-receipt) mode=lab-order-receipt; shift ;;
esac
commands=(cargo)
if [[ $mode == lab-pair-window ]]; then commands+=(qrencode); fi
for cmd in "${commands[@]}"; do
    command -v "$cmd" >/dev/null || { echo "Missing command: $cmd" >&2; exit 2; }
done
if [[ $# -gt 1 ]]; then echo 'Pass at most a private IPv4:port' >&2; exit 2; fi
route=${1:-}
if [[ -z "$route" ]]; then
    mapfile -t LAN < <(ip -o -4 addr show up scope global | awk '
        $2 ~ /^(en|eth|wl|wlan)/ {
            split($4,a,"/"); split(a[1],b,".")
            if(b[1]==10 || b[1]==192 && b[2]==168 || b[1]==172 && b[2]>=16 && b[2]<=31) print a[1]
        }' | sort -u)
    if [[ ${#LAN[@]} -ne 1 ]]; then
        echo 'Specify the private IPv4:port from the shared LAN explicitly.' >&2
        ip -br -4 addr
        exit 2
    fi
    route="${LAN[0]}:9933"
fi
cd "$(dirname "$0")/.."
dir="$HOME/microcore-linux-lab"
mkdir -p "$dir"
cargo build --locked --bin microcore-node --target-dir "$dir/build"
exec "$dir/build/debug/microcore-node" "$mode" "$dir/state" "$route"
