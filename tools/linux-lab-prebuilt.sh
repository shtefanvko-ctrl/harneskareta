#!/usr/bin/env bash
# Test node, foreground only. Requires no compiler or sudo.
set -euo pipefail
umask 077
cd -- "$(dirname -- "$0")"
if [[ ${1:-} == --help ]]; then
    echo "Использование: bash start.sh [--orders|--order-receipt] [ЧАСТНЫЙ_IP:ПОРТ]"
    exit 0
fi
mode=lab-pair-window
case ${1:-} in
    --orders) mode=lab-order-master; shift ;;
    --order-receipt) mode=lab-order-receipt; shift ;;
esac
if [[ $# -gt 1 ]]; then echo "Использование: bash start.sh [--orders|--order-receipt] [ЧАСТНЫЙ_IP:ПОРТ]" >&2; exit 2; fi
if [[ $(uname -m) != x86_64 ]]; then echo "Этот пакет предназначен для Linux x86_64." >&2; exit 2; fi
if [[ $mode == lab-pair-window ]] && ! command -v qrencode >/dev/null; then
    echo "Для показа QR нужен qrencode. Можно запустить --orders, если телефон уже сопряжён." >&2
    exit 2
fi
sha256sum --check --status SHA256SUMS || { echo "Контрольная сумма бинарника не совпала." >&2; exit 2; }
route=${1:-}
if [[ -z $route ]]; then
    command -v ip >/dev/null || { echo "Укажи частный IPv4 с портом вручную (пример: 192.168.1.10:9933)." >&2; exit 2; }
    mapfile -t LAN < <(ip -o -4 addr show up scope global | awk '
        $2 ~ /^(en|eth|wl|wlan)/ {
            split($4,a,"/"); split(a[1],b,".")
            if(b[1]==10 || b[1]==192 && b[2]==168 || b[1]==172 && b[2]>=16 && b[2]<=31) print a[1]
        }' | sort -u)
    if [[ ${#LAN[@]} -ne 1 ]]; then
       echo "Укажи адрес общей Wi-Fi/Ethernet сети вручную: bash start.sh ЧАСТНЫЙ_IP:9933" >&2
       ip -br -4 addr >&2
       exit 2
    fi
    route="${LAN[0]}:9933"
fi
# Existing state preserves pairing; the underlying binary validates the private IPv4.
exec ./microcore-node "$mode" "$HOME/microcore-linux-lab/state" "$route"
