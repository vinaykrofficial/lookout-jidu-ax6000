#!/bin/sh
# lookout installer for OpenWrt (Jidu AX6000 / standard OpenWrt 22.03+ & Snapshot).
# Undo everything with /usr/share/lookout/uninstall.sh
set -e

[ "$(id -u)" = 0 ] || { echo "ERROR: run as root on the router" >&2; exit 1; }

SRC=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
B=/usr/share/lookout
D=/etc/lookout/data
R=/tmp/lookout

bar() {
  _p=$1
  _msg=$2
  _w=24
  _f=$((_p * _w / 100))
  _e=$((_w - _f))
  _fill=""
  _empty=""
  _i=0
  while [ "$_i" -lt "$_f" ]; do _fill="${_fill}#"; _i=$((_i + 1)); done
  _i=0
  while [ "$_i" -lt "$_e" ]; do _empty="${_empty}-"; _i=$((_i + 1)); done
  printf '[%s%s] %3d%%  %s\n' "$_fill" "$_empty" "$_p" "$_msg"
}

bar 45 "Checking OpenWrt dependencies..."
# Ensure runtime packages on OpenWrt (apk on Snapshot, opkg on release builds)
NEED=""
command -v lua >/dev/null 2>&1 || NEED="$NEED lua"
lua -e 'require "luci.jsonc"' >/dev/null 2>&1 || NEED="$NEED luci-lib-jsonc"
lua -e 'require "nixio"' >/dev/null 2>&1 || NEED="$NEED luci-lib-nixio"
command -v iw >/dev/null 2>&1 || NEED="$NEED iw"
command -v tcpdump >/dev/null 2>&1 || NEED="$NEED tcpdump"
if ! command -v uclient-fetch >/dev/null 2>&1 && ! command -v curl >/dev/null 2>&1 && ! command -v wget >/dev/null 2>&1; then
  NEED="$NEED curl"
fi

if [ -n "$NEED" ]; then
  echo "Installing missing OpenWrt packages:$NEED"
  if command -v apk >/dev/null 2>&1; then
    apk update >/dev/null 2>&1 || true
    for pkg in $NEED; do
      apk add "$pkg" || echo "warning: could not install optional/missing package '$pkg' (check internet/feeds)" >&2
    done
  elif command -v opkg >/dev/null 2>&1; then
    opkg update >/dev/null 2>&1 || true
    for pkg in $NEED; do
      opkg install "$pkg" || echo "warning: could not install optional/missing package '$pkg' (check internet/feeds)" >&2
    done
  else
    echo "warning: neither apk nor opkg found; ensure these are installed:$NEED" >&2
  fi
fi

# Verify hard requirements
command -v lua >/dev/null 2>&1 || { echo "ERROR: lua is required" >&2; exit 1; }
lua -e 'require "luci.jsonc"' >/dev/null 2>&1 || { echo "ERROR: luci-lib-jsonc is required" >&2; exit 1; }
lua -e 'require "nixio"' >/dev/null 2>&1 || { echo "ERROR: luci-lib-nixio is required" >&2; exit 1; }

bar 60 "Installing lookout files & permissions..."
# Stage into /usr/share/lookout if invoked from another directory
mkdir -p "$B" "$D" "$R"
if [ "$SRC" != "$B" ]; then
  cp -a "$SRC"/. "$B"/
fi

chmod 755 "$B/lookoutd.lua" "$B/collector.lua" "$B/httpd.lua" "$B/api.lua" "$B/probe.lua" \
  "$B/cli.lua" "$B/ap-listen.lua" "$B/ap-poll.lua" "$B/command-job.lua" \
  "$B/hello-ask.lua" "$B/remote-job.lua" "$B/sink-send.lua" "$B/update-run.lua" \
  "$B/start.sh" "$B/stop.sh" "$B/install.sh" "$B/uninstall.sh" \
  "$B/turso-send.sh" "$B/adblock.sh"
chmod 755 "$R"

[ -f "$R/adblock.hosts" ] || { : > "$R/adblock.hosts"; chmod 644 "$R/adblock.hosts"; }
[ -f "$R/dns.log" ] || : > "$R/dns.log"
if id dnsmasq >/dev/null 2>&1; then
  chown dnsmasq "$R/dns.log" 2>/dev/null || chmod 666 "$R/dns.log"
else
  chmod 666 "$R/dns.log"
fi

for f in geo.bin geohints.txt probe.lua; do
  [ -s "$B/$f" ] || echo "note: $B/$f is missing, so the data map will stay empty"
done

if [ -f "$D/turso.env" ]; then chmod 600 "$D/turso.env"; fi
[ -s "$D/key" ] || lua -e 'local f=io.open("/dev/urandom","rb"); local s=f:read(12); f:close(); io.write((s:gsub(".",function(c) return string.format("%02x",c:byte()) end)))' > "$D/key"
chmod 600 "$D/key"

bar 75 "Configuring service & DNS query logging..."
# UCI config & procd init script
if [ ! -f /etc/config/lookout ] && [ -f "$B/lookout.config" ]; then
  cp "$B/lookout.config" /etc/config/lookout
  chmod 600 /etc/config/lookout
elif command -v uci >/dev/null 2>&1 && [ -f /etc/config/lookout ]; then
  # Migrate legacy hardcoded JioFiber/Jio defaults to dynamic WAN ISP auto-detection
  if [ "$(uci -q get lookout.main.isp_name)" = "JioFiber" ] && [ "$(uci -q get lookout.main.isp_org)" = "Jio" ]; then
    uci set lookout.main.isp_name=''
    uci set lookout.main.isp_org=''
    uci commit lookout
  fi
fi
if [ -f "$B/lookout.init" ]; then
  cp "$B/lookout.init" /etc/init.d/lookout
  chmod 755 /etc/init.d/lookout
  /etc/init.d/lookout enable
fi

# Preserve /etc/lookout across sysupgrade
if [ -f /etc/sysupgrade.conf ] && ! grep -q '^/etc/lookout/$' /etc/sysupgrade.conf; then
  echo '/etc/lookout/' >> /etc/sysupgrade.conf
fi

# Configure dnsmasq query logging via UCI without touching upstream DNS servers
if command -v uci >/dev/null 2>&1 && uci -q get dhcp.@dnsmasq[0] >/dev/null 2>&1; then
  DNSPORT=$(uci -q get dhcp.@dnsmasq[0].port 2>/dev/null || echo "")
  if [ "$DNSPORT" = "0" ]; then
    echo "note: dnsmasq DNS port is 0 (another DNS server like AdGuard Home may own :53); skipping dnsmasq query log config"
  else
    uci set dhcp.@dnsmasq[0].logqueries='1'
    uci set dhcp.@dnsmasq[0].logfacility="$R/dns.log"
    uci set dhcp.@dnsmasq[0].logasync='25'
    if ! uci -q get dhcp.@dnsmasq[0].addnhosts | grep -Fq "$R/adblock.hosts"; then
      uci add_list dhcp.@dnsmasq[0].addnhosts="$R/adblock.hosts"
    fi
    uci commit dhcp
    /etc/init.d/dnsmasq reload 2>/dev/null || /etc/init.d/dnsmasq restart 2>/dev/null || true
  fi
fi

bar 90 "Starting lookout service..."
# Start / restart service
if [ -x /etc/init.d/lookout ]; then
  /etc/init.d/lookout stop >/dev/null 2>&1 || true
  /etc/init.d/lookout start
else
  "$B/stop.sh" 2>/dev/null || true
  "$B/start.sh"
fi

LAN_IP=$(uci -q get lookout.main.bind_ip 2>/dev/null || true)
if [ -z "$LAN_IP" ] && command -v ubus >/dev/null 2>&1 && command -v jsonfilter >/dev/null 2>&1; then
  LAN_IP=$(ubus call network.interface.lan status 2>/dev/null | jsonfilter -e '@["ipv4-address"][0].address' 2>/dev/null || true)
fi
[ -n "$LAN_IP" ] || LAN_IP=$(uci -q get network.lan.ipaddr 2>/dev/null || echo "192.168.2.1")
PORT=$(uci -q get lookout.main.port 2>/dev/null || echo "8080")
[ -n "$PORT" ] || PORT=8080

bar 100 "Installation complete!"
echo "lookout running: http://${LAN_IP}:${PORT}/  key: $(cat "$D/key")"
[ -f "$D/turso.env" ] && echo "cloud log sync: on (uploads hourly)" || echo "cloud log sync: off"
