#!/bin/sh
# Start lookout standalone (without procd).
B=${LOOKOUT_BASE:-${ND_BASE:-/usr/share/lookout}}
D=${LOOKOUT_DATA:-${ND_DATA:-/etc/lookout/data}}
R=${LOOKOUT_RUN:-${ND_RUN:-/tmp/lookout}}
PORT=${ND_PORT:-$(uci -q get lookout.main.port 2>/dev/null || echo 8080)}
[ -n "$PORT" ] || PORT=8080

LAN_IP=${ND_LAN_IP:-$(uci -q get lookout.main.bind_ip 2>/dev/null)}
if [ -z "$LAN_IP" ] && command -v ubus >/dev/null 2>&1 && command -v jsonfilter >/dev/null 2>&1; then
  LAN_IP=$(ubus call network.interface.lan status 2>/dev/null | jsonfilter -e '@["ipv4-address"][0].address' 2>/dev/null)
fi
[ -n "$LAN_IP" ] || LAN_IP=$(uci -q get network.lan.ipaddr 2>/dev/null)
[ -n "$LAN_IP" ] || LAN_IP="192.168.2.1"

export LOOKOUT_BASE="$B" LOOKOUT_DATA="$D" LOOKOUT_RUN="$R" ND_BASE="$B" ND_DATA="$D" ND_RUN="$R" ND_PORT="$PORT" ND_LAN_IP="$LAN_IP"
mkdir -p "$R" "$D"
[ -s "$R/adblock.hosts" ] || "$B/adblock.sh" apply </dev/null >/dev/null 2>&1

if ! { [ -f "$R/collector.pid" ] && kill -0 "$(cat "$R/collector.pid")" 2>/dev/null; }; then
  nice -n 10 lua "$B/lookoutd.lua" </dev/null >/dev/null 2>>"$R/err.log" &
fi
if ! { [ -f "$R/httpd.pid" ] && kill -0 "$(cat "$R/httpd.pid")" 2>/dev/null; }; then
  LISTEN_ADDRS=""
  RAW_ADDRS=$(LOOKOUT_BASE="$B" ND_BASE="$B" lua "$B/cli.lua" _listen 2>/dev/null | tr '\n' ' ')
  for _a in $RAW_ADDRS "${LAN_IP}:${PORT}" "127.0.0.1:${PORT}"; do
    [ -n "$_a" ] || continue
    case " $LISTEN_ADDRS " in
      *" $_a "*) ;;
      *) LISTEN_ADDRS="$LISTEN_ADDRS $_a" ;;
    esac
  done
  LISTEN_ADDRS="${LISTEN_ADDRS# }"
  # shellcheck disable=SC2086
  lua "$B/httpd.lua" --serve $LISTEN_ADDRS </dev/null >/dev/null 2>>"$R/err.log" &
  echo $! > "$R/httpd.pid"
fi
