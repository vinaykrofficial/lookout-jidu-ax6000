#!/bin/sh
# Stop lookout cleanly so the collector saves history and flushes queued rows.
R=${LOOKOUT_RUN:-${ND_RUN:-/tmp/lookout}}
alive() { [ -f "$R/collector.pid" ] && kill -0 "$(cat "$R/collector.pid" 2>/dev/null)" 2>/dev/null; }
if alive; then
  touch "$R/stop"
  i=0
  while [ "$i" -lt 8 ] && alive; do sleep 1; i=$((i + 1)); done
fi
rm -f "$R/stop"
for p in "$R/collector.pid" "$R/httpd.pid"; do
  [ -f "$p" ] && kill "$(cat "$p")" 2>/dev/null
  rm -f "$p"
done
if command -v nft >/dev/null 2>&1; then
  nft -a list chain inet fw4 input 2>/dev/null | sed -n 's/.*lookout-ts.*# handle \([0-9]*\).*/\1/p' | while read -r h; do
    [ -n "$h" ] && nft delete rule inet fw4 input handle "$h" 2>/dev/null || true
  done
fi
