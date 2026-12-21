#!/usr/bin/env bash
# For an isolated Linux CI runner: create only two private namespaces and a veth pair.
set -euo pipefail
[[ $# == 1 && -x "$1" && $EUID == 0 ]] || { echo 'Usage: root tools/ci-lan-recovery.sh /absolute/bin'; exit 2; }
bin="$1"
lab="$(mktemp -d)"
phone="mc-phone-$$"
server="mc-server-$$"
phone_ns=false
server_ns=false
daemon=
stop_server() {
    if [[ -n "$daemon" ]]; then
        kill "$daemon" 2>/dev/null || true
        wait "$daemon" 2>/dev/null || true
        daemon=
    fi
}
cleanup() {
    stop_server
    if $phone_ns; then ip netns del "$phone" || true; fi
    if $server_ns; then ip netns del "$server" || true; fi
    rm -rf -- "$lab"
}
trap cleanup EXIT
ip netns add "$phone"; phone_ns=true
ip netns add "$server"; server_ns=true
ip link add mclient netns "$phone" type veth peer name mserver netns "$server"
for entry in "$phone mclient 10.231.87.3" "$server mserver 10.231.87.2"; do
    read -r ns dev addr <<< "$entry"
    ip -n "$ns" link set lo up
    ip -n "$ns" link set "$dev" multicast on up
    ip -n "$ns" addr add "$addr/24" dev "$dev"
    ip -n "$ns" route add 224.0.0.0/4 dev "$dev"
done
phone_id="$(ip netns exec "$phone" "$bin" id "$lab/phone")"
server_id="$(ip netns exec "$server" "$bin" id "$lab/server")"
[[ "$phone_id" != "$server_id" ]]

start_server() {
    local address=$1 i
    : > "$lab/server.log"
    ip netns exec "$server" "$bin" lab-offer-lan-window "$lab/server" "$address:9933" "$phone_id" > "$lab/server.log" 2>&1 &
    daemon=$!
    for ((i=0;i<40;i++)); do
        if grep -q "^READY .* $address:9933$" "$lab/server.log"; then return 0; fi
        kill -0 "$daemon" 2>/dev/null || break
        sleep .1
    done
    cat "$lab/server.log"
    return 1
}
discover() {
    local old=$1 now=$2 receipt
    if ! receipt="$(timeout 20s ip netns exec "$phone" "$bin" lab-route-check "$lab/phone" "$server_id" "$old:9933")"; then
        cat "$lab/server.log"
        ip -n "$phone" maddress show dev mclient
        return 1
    fi
    printf '%s\n' "$receipt"
    [[ "$receipt" == "ROUTE $now:9933 STORED 1" ]]
}
expect_ack() {
    local count=$1 i
    for ((i=0;i<30;i++)); do
        if grep -q "^ACK $count$" "$lab/server.log"; then return 0; fi
        sleep .1
    done
    cat "$lab/server.log"
    return 1
}
start_server 10.231.87.2
discover 10.231.87.99 10.231.87.2
expect_ack 1
stop_server

# Explicitly restore the fixture's multicast route after removing its primary address.
ip -n "$server" addr del 10.231.87.2/24 dev mserver
ip -n "$server" addr add 10.231.87.4/24 dev mserver
ip -n "$server" route replace 224.0.0.0/4 dev mserver src 10.231.87.4
ip -n "$server" -4 route get 224.0.0.251
start_server 10.231.87.4
discover 10.231.87.2 10.231.87.4
expect_ack 0
printf 'PASS: isolated mDNS → same authenticated ID → new IP → no duplicate\n'

# Complete a synthetic order after the master moves again. Restore only
# the real pairing receipt format in private test state (not on a live node).
stop_server
(umask 077; printf '%s' "$phone_id" > "$lab/server/lab-paired-peer")
start_order() {
    local address=$1 marker=$2 answer=${3-yes} i
    : > "$lab/server.log"
    ip netns exec "$server" "$bin" lab-order-master "$lab/server" "$address:9933" \
        <<< "$answer" > "$lab/server.log" 2>&1 &
    daemon=$!
    for ((i=0;i<80;i++)); do
        if grep -q "^ORDER $marker " "$lab/server.log"; then return 0; fi
        kill -0 "$daemon" 2>/dev/null || break
        sleep .1
    done
    cat "$lab/server.log"
    return 1
}
start_order 10.231.87.4 RECEIVING
[[ "$(timeout 20s ip netns exec "$phone" "$bin" lab-order-client "$lab/phone" "$server_id" 10.231.87.4:9933 send)" == "ORDER STATUS delivered" ]]
for ((i=0;i<80;i++)); do
    if grep -q '^ORDER READY ' "$lab/server.log"; then break; fi
    sleep .1
done
grep '^ORDER READY ' "$lab/server.log"
stop_server

# A separate operator-selected window acknowledges the same saved request,
# without accepting it on behalf of the master or appending another request.
: > "$lab/server.log"
ip netns exec "$server" "$bin" lab-order-receipt "$lab/server" "10.231.87.4:9933" > "$lab/server.log" 2>&1 &
daemon=$!
for ((i=0;i<80;i++)); do
    if grep -q '^ORDER RECEIVING ' "$lab/server.log"; then break; fi
    sleep .1
done
grep '^ORDER RECEIVING ' "$lab/server.log"
[[ "$(timeout 20s ip netns exec "$phone" "$bin" lab-order-client "$lab/phone" "$server_id" 10.231.87.4:9933 send)" == "ORDER STATUS delivered" ]]
wait "$daemon"; daemon=
grep -Fx 'ORDER DELIVERY ALREADY SAVED' "$lab/server.log"

ip -n "$server" addr del 10.231.87.4/24 dev mserver
ip -n "$server" addr add 10.231.87.5/24 dev mserver
ip -n "$server" route replace 224.0.0.0/4 dev mserver src 10.231.87.5
start_order 10.231.87.5 READY
if timeout 20s ip netns exec "$phone" "$bin" lab-order-recover "$lab/phone" "$server_id" 10.231.87.4:9933 "$server_id"; then
    echo 'unexpected success using another local identity'
    exit 1
fi
[[ "$("$bin" lab-order-client "$lab/phone" "$server_id" 10.231.87.4:9933 status)" == "ORDER STATUS delivered" ]]
[[ "$(timeout 20s ip netns exec "$phone" "$bin" lab-order-recover "$lab/phone" "$server_id" 10.231.87.4:9933 "$phone_id")" == "ORDER ROUTE 10.231.87.5:9933 ACCEPTED" ]]
wait "$daemon"; daemon=
grep -Fx 'ORDER ACK 1' "$lab/server.log"
[[ "$("$bin" lab-order-client "$lab/phone" "$server_id" 10.231.87.4:9933 status)" == "ORDER STATUS accepted" ]]
start_order 10.231.87.5 READY
[[ "$(timeout 20s ip netns exec "$phone" "$bin" lab-order-client "$lab/phone" "$server_id" 10.231.87.5:9933 check)" == "ORDER STATUS accepted" ]]
wait "$daemon"; daemon=
grep -Fx 'ORDER ACK 0' "$lab/server.log"
printf 'PASS: synthetic order survives master IP change; durable acceptance, duplicate pull commits zero\n'

# A different synthetic client starts with no decision. Enter isn't a refusal.
decline_id="$("$bin" id "$lab/phone-decline")"
(umask 077; printf '%s' "$decline_id" > "$lab/server/lab-paired-peer")
start_order 10.231.87.5 RECEIVING ""
[[ "$(timeout 20s ip netns exec "$phone" "$bin" lab-order-client "$lab/phone-decline" "$server_id" 10.231.87.5:9933 send)" == "ORDER STATUS delivered" ]]
wait "$daemon"; daemon=
grep -Fx 'Решение не выбрано; заявка сохранена.' "$lab/server.log"
start_order 10.231.87.5 READY decline
grep -Fx 'ORDER DECISION declined' "$lab/server.log"
[[ "$(timeout 20s ip netns exec "$phone" "$bin" lab-order-client "$lab/phone-decline" "$server_id" 10.231.87.5:9933 check)" == "ORDER STATUS declined" ]]
wait "$daemon"; daemon=
grep -Fx 'ORDER ACK 1' "$lab/server.log"
[[ "$("$bin" lab-order-client "$lab/phone-decline" "$server_id" 10.231.87.5:9933 status)" == "ORDER STATUS declined" ]]
# Restart with a contradictory input: an existing decision is only re-served.
start_order 10.231.87.5 READY yes
grep -Fx 'ORDER DECISION declined' "$lab/server.log"
[[ "$(timeout 20s ip netns exec "$phone" "$bin" lab-order-client "$lab/phone-decline" "$server_id" 10.231.87.5:9933 check)" == "ORDER STATUS declined" ]]
wait "$daemon"; daemon=
grep -Fx 'ORDER ACK 0' "$lab/server.log"
echo 'PASS: explicit decline, read after restart, first decision preserved'
