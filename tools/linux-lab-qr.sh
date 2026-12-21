#!/usr/bin/env bash
# From a checkout: bash tools/linux-lab-qr.sh PRIVATE_IPV4:PORT PHONE_PUBLIC_ID
# No system services, no elevated privileges. Use only an isolated test LAN.
set -euo pipefail
umask 077
route=${1:?private IPv4:port required}
phone=${2:?public phone ID required}
[[ "$phone" =~ ^[[:xdigit:]]{64}$ ]] || { echo 'Expected 64 hexadecimal digits' >&2; exit 2; }
[[ "$route" =~ ^(0|[1-9][0-9]{0,2})\.(0|[1-9][0-9]{0,2})\.(0|[1-9][0-9]{0,2})\.(0|[1-9][0-9]{0,2}):([1-9][0-9]{0,4})$ ]] || { echo 'Invalid IPv4:port' >&2; exit 2; }
a=${BASH_REMATCH[1]} b=${BASH_REMATCH[2]} c=${BASH_REMATCH[3]} d=${BASH_REMATCH[4]} port=${BASH_REMATCH[5]}
(( (a == 10 || a == 172 && b >= 16 && b <= 31 || a == 192 && b == 168) && b <= 255 && c <= 255 && d < 255 && port <= 65535 )) || {
    echo 'Use a private LAN IPv4 and UDP port' >&2
    exit 2
}
command -v qrencode >/dev/null || { echo 'Install qrencode first' >&2; exit 2; }
cd "$(dirname "$0")/.."
cargo build --locked --bin microcore-node
bin="${CARGO_TARGET_DIR:-target}/debug/microcore-node"
dir="$HOME/microcore-linux-lab"
mkdir -p "$dir"
id=$("$bin" id "$dir/state")
url="microcore://lan/v1/$id?route=$route"
qrencode -t PNG -s 8 -o "$dir/connect.png" "$url"
qrencode -t ANSIUTF8 "$url"
printf '\nQR: %s\n' "$dir/connect.png"
exec "$bin" lab-offer-lan-window "$dir/state" "$route" "$phone"
