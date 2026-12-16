#!/bin/sh
# Remove lookout cleanly from OpenWrt and revert dnsmasq UCI additions.
B=/usr/share/lookout
D=/etc/lookout
R=/tmp/lookout

if [ -x /etc/init.d/lookout ]; then
  /etc/init.d/lookout stop 2>/dev/null || true
  /etc/init.d/lookout disable 2>/dev/null || true
  rm -f /etc/init.d/lookout
fi
"$B/stop.sh" 2>/dev/null || true

# Remove firewall rules (nftables + legacy iptables)
if command -v nft >/dev/null 2>&1; then
  nft delete table inet lookout_block 2>/dev/null || true
  nft -a list chain inet fw4 input 2>/dev/null | sed -n 's/.*lookout-ts.*# handle \([0-9]*\).*/\1/p' | while read -r h; do
    [ -n "$h" ] && nft delete rule inet fw4 input handle "$h" 2>/dev/null || true
  done
fi
for t in iptables ip6tables; do
  $t -D FORWARD -j NETDASH_BLOCK 2>/dev/null || true
  $t -F NETDASH_BLOCK 2>/dev/null || true
  $t -X NETDASH_BLOCK 2>/dev/null || true
  while $t -S INPUT 2>/dev/null | grep -F -- "-i tailscale0" | grep -q -- "-j ACCEPT"; do
    _p=$($t -S INPUT 2>/dev/null | sed -n 's/.*-i tailscale0 .*--dport \([0-9]*\) -j ACCEPT.*/\1/p' | head -n 1)
    [ -n "$_p" ] && $t -D INPUT -i tailscale0 -p tcp --dport "$_p" -j ACCEPT 2>/dev/null || break
  done
done

# Revert dnsmasq UCI logging additions made by lookout
if command -v uci >/dev/null 2>&1 && uci -q get dhcp.@dnsmasq[0] >/dev/null 2>&1; then
  if [ "$(uci -q get dhcp.@dnsmasq[0].logfacility 2>/dev/null)" = "$R/dns.log" ]; then
    uci -q delete dhcp.@dnsmasq[0].logqueries || true
    uci -q delete dhcp.@dnsmasq[0].logfacility || true
    uci -q delete dhcp.@dnsmasq[0].logasync || true
  fi
  uci -q del_list dhcp.@dnsmasq[0].addnhosts="$R/adblock.hosts" || true
  uci commit dhcp 2>/dev/null || true
  /etc/init.d/dnsmasq reload 2>/dev/null || true
fi

if [ -f /etc/sysupgrade.conf ]; then
  sed -i '\|^/etc/lookout/$|d' /etc/sysupgrade.conf
fi

rm -rf "$R" "$B" "$D" /etc/config/lookout
echo "lookout removed"
