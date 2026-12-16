#!/usr/bin/env python3
"""Build an architecture-independent OpenWrt .ipk package (opkg tar.gz format) for Lookout JIDU."""

from __future__ import annotations

import argparse
import gzip
import io
import os
import re
import tarfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ROUTER_DIR = ROOT / "router"
DEFAULT_DIST = ROOT / "dist"

EXCLUDE_ROUTER_FILES = {
    "schema.sql",
    "turso.env.example",
    "install.sh",
    "uninstall.sh",
    "lookout.init",
    "lookout.config",
}

TEXT_EXTENSIONS = {".lua", ".sh", ".js", ".html", ".css", ".txt", ".json", ".svg", ".md"}

POSTINST_SH = """#!/bin/sh
[ -n "${IPKG_INSTROOT}" ] && exit 0
B=/usr/share/lookout
D=/etc/lookout/data
R=/tmp/lookout

mkdir -p "$D" "$R"
chmod 755 "$R"

[ -f "$R/adblock.hosts" ] || { : > "$R/adblock.hosts"; chmod 644 "$R/adblock.hosts"; }
[ -s "$R/adblock.hosts" ] || LOOKOUT_BASE="$B" LOOKOUT_DATA="$D" LOOKOUT_RUN="$R" "$B/adblock.sh" apply </dev/null >/dev/null 2>&1 || true
[ -f "$R/dns.log" ] || : > "$R/dns.log"
if id dnsmasq >/dev/null 2>&1; then
  chown dnsmasq "$R/dns.log" 2>/dev/null || chmod 666 "$R/dns.log"
else
  chmod 666 "$R/dns.log"
fi

if [ -f "$D/turso.env" ]; then chmod 600 "$D/turso.env"; fi
[ -s "$D/key" ] || lua -e 'local f=io.open("/dev/urandom","rb"); local s=f:read(12); f:close(); io.write((s:gsub(".",function(c) return string.format("%02x",c:byte()) end)))' > "$D/key"
chmod 600 "$D/key"

if command -v uci >/dev/null 2>&1 && [ -f /etc/config/lookout ]; then
  if [ "$(uci -q get lookout.main.isp_name)" = "JioFiber" ] && [ "$(uci -q get lookout.main.isp_org)" = "Jio" ]; then
    uci set lookout.main.isp_name=''
    uci set lookout.main.isp_org=''
    uci commit lookout
  fi
fi

if [ -f /etc/sysupgrade.conf ] && ! grep -q '^/etc/lookout/$' /etc/sysupgrade.conf; then
  echo '/etc/lookout/' >> /etc/sysupgrade.conf
fi

if command -v uci >/dev/null 2>&1 && uci -q get dhcp.@dnsmasq[0] >/dev/null 2>&1; then
  DNSPORT=$(uci -q get dhcp.@dnsmasq[0].port 2>/dev/null || echo "")
  if [ "$DNSPORT" != "0" ]; then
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

/etc/init.d/lookout enable 2>/dev/null || true
/etc/init.d/lookout restart 2>/dev/null || /etc/init.d/lookout start 2>/dev/null || true

LAN_IP=$(uci -q get lookout.main.bind_ip 2>/dev/null || true)
if [ -z "$LAN_IP" ] && command -v ubus >/dev/null 2>&1 && command -v jsonfilter >/dev/null 2>&1; then
  LAN_IP=$(ubus call network.interface.lan status 2>/dev/null | jsonfilter -e '@["ipv4-address"][0].address' 2>/dev/null || true)
fi
[ -n "$LAN_IP" ] || LAN_IP=$(uci -q get network.lan.ipaddr 2>/dev/null || echo "192.168.1.1")
PORT=$(uci -q get lookout.main.port 2>/dev/null || echo "8080")
[ -n "$PORT" ] || PORT=8080
echo "lookout running: http://${LAN_IP}:${PORT}/  key: $(cat "$D/key" 2>/dev/null)"
exit 0
"""

PRERM_SH = """#!/bin/sh
[ -n "${IPKG_INSTROOT}" ] && exit 0
if [ -x /etc/init.d/lookout ]; then
  /etc/init.d/lookout stop 2>/dev/null || true
  [ "$PKG_UPGRADE" = "1" ] || /etc/init.d/lookout disable 2>/dev/null || true
fi
exit 0
"""

POSTRM_SH = """#!/bin/sh
[ -n "${IPKG_INSTROOT}" ] && exit 0
[ "$PKG_UPGRADE" = "1" ] && exit 0
[ -x /etc/init.d/lookout ] && exit 0
R=/tmp/lookout

if command -v nft >/dev/null 2>&1; then
  nft delete table inet lookout_block 2>/dev/null || true
  nft -a list chain inet fw4 input 2>/dev/null | sed -n 's/.*lookout-ts.*# handle \\([0-9]*\\).*/\\1/p' | while read -r h; do
    [ -n "$h" ] && nft delete rule inet fw4 input handle "$h" 2>/dev/null || true
  done
fi
for t in iptables ip6tables; do
  command -v "$t" >/dev/null 2>&1 || continue
  $t -D FORWARD -j NETDASH_BLOCK 2>/dev/null || true
  $t -F NETDASH_BLOCK 2>/dev/null || true
  $t -X NETDASH_BLOCK 2>/dev/null || true
  while $t -S INPUT 2>/dev/null | grep -F -- "-i tailscale0" | grep -q -- "-j ACCEPT"; do
    _p=$($t -S INPUT 2>/dev/null | sed -n 's/.*-i tailscale0 .*--dport \\([0-9]*\\) -j ACCEPT.*/\\1/p' | head -n 1)
    [ -n "$_p" ] && $t -D INPUT -i tailscale0 -p tcp --dport "$_p" -j ACCEPT 2>/dev/null || break
  done
done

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

rm -rf "$R"
exit 0
"""


def detect_default_version() -> str:
    gradle = ROOT / "android" / "app" / "build.gradle.kts"
    if gradle.exists():
        m = re.search(r'versionName\s*=\s*"([^"]+)"', gradle.read_text(encoding="utf-8"))
        if m:
            return m.group(1)
    return "1.0.0"


def _add_dir(tar: tarfile.TarFile, arcname: str, mtime: int) -> None:
    ti = tarfile.TarInfo(name=arcname.rstrip("/") + "/")
    ti.type = tarfile.DIRTYPE
    ti.mode = 0o755
    ti.uid = 0
    ti.gid = 0
    ti.uname = "root"
    ti.gname = "root"
    ti.mtime = mtime
    tar.addfile(ti)


def _add_bytes(tar: tarfile.TarFile, arcname: str, payload: bytes, mode: int, mtime: int) -> None:
    ti = tarfile.TarInfo(name=arcname)
    ti.type = tarfile.REGTYPE
    ti.size = len(payload)
    ti.mode = mode
    ti.uid = 0
    ti.gid = 0
    ti.uname = "root"
    ti.gname = "root"
    ti.mtime = mtime
    tar.addfile(ti, io.BytesIO(payload))


def _tar_gz_bytes(entries: list[tuple[str, bytes | None, int]], mtime: int) -> bytes:
    buf = io.BytesIO()
    with gzip.GzipFile(fileobj=buf, mode="wb", compresslevel=9, mtime=mtime) as gz:
        with tarfile.open(fileobj=gz, mode="w", format=tarfile.GNU_FORMAT) as tar:
            for arcname, data, mode in entries:
                if data is None:
                    _add_dir(tar, arcname, mtime)
                else:
                    _add_bytes(tar, arcname, data, mode, mtime)
    return buf.getvalue()


def _read_payload(path: Path) -> bytes:
    raw = path.read_bytes()
    if path.suffix.lower() in TEXT_EXTENSIONS:
        return raw.replace(b"\r\n", b"\n")
    return raw


def build_ipk(version: str, out_path: Path, mtime: int = 1765344000) -> Path:
    version = version.lstrip("vV")
    data_entries: list[tuple[str, bytes | None, int]] = []
    seen_dirs: set[str] = set()

    def ensure_parent_dirs(arc_file: str) -> None:
        parts = arc_file.split("/")
        for i in range(2, len(parts)):
            d = "/".join(parts[:i])
            if d not in seen_dirs:
                seen_dirs.add(d)
                data_entries.append((d, None, 0o755))

    # Install /etc/config/lookout and /etc/init.d/lookout
    init_file = ROUTER_DIR / "lookout.init"
    cfg_file = ROUTER_DIR / "lookout.config"
    if not init_file.exists() or not cfg_file.exists():
        raise FileNotFoundError("router/lookout.init and router/lookout.config are required")

    for arc, src, mode in [
        ("./etc/config/lookout", cfg_file, 0o600),
        ("./etc/init.d/lookout", init_file, 0o755),
    ]:
        ensure_parent_dirs(arc)
        data_entries.append((arc, src.read_bytes().replace(b"\r\n", b"\n"), mode))

    # Collect runtime payload under /usr/share/lookout
    installed_bytes = len(cfg_file.read_bytes()) + len(init_file.read_bytes())
    runtime_files = sorted(ROUTER_DIR.rglob("*"))
    for p in runtime_files:
        if not p.is_file():
            continue
        rel = p.relative_to(ROUTER_DIR)
        if rel.name.startswith("._") or rel.name in EXCLUDE_ROUTER_FILES:
            continue
        arc = f"./usr/share/lookout/{rel.as_posix()}"
        ensure_parent_dirs(arc)
        payload = _read_payload(p)
        mode = 0o755 if p.suffix in {".lua", ".sh"} else 0o644
        data_entries.append((arc, payload, mode))
        installed_bytes += len(payload)

    ver_file = ROOT / "packaging" / "VERSION"
    if ver_file.exists():
        vp = ver_file.read_bytes().replace(b"\r\n", b"\n")
        data_entries.append(("./usr/share/lookout/VERSION", vp, 0o644))
        installed_bytes += len(vp)

    control_txt = (
        f"Package: lookout-jidu\n"
        f"Version: {version}\n"
        f"Depends: lua, luci-lib-jsonc, luci-lib-nixio, iw, tcpdump\n"
        f"Section: net\n"
        f"Architecture: all\n"
        f"Maintainer: VinayKR <https://github.com/vinaykrofficial/lookout-jidu-ax6000>\n"
        f"License: MIT\n"
        f"URL: https://github.com/vinaykrofficial/lookout-jidu-ax6000\n"
        f"Installed-Size: {installed_bytes}\n"
        f"Description: UniFi-style network and Wi-Fi telemetry dashboard for OpenWrt routers.\n"
        f" Tracks live devices, active apps and sites, DNS and AdGuard Home stats,\n"
        f" Wi-Fi health, traffic history, and destination map on port 8080.\n"
    ).encode("utf-8")

    conffiles_txt = b"/etc/config/lookout\n"
    control_entries: list[tuple[str, bytes | None, int]] = [
        ("./control", control_txt, 0o644),
        ("./conffiles", conffiles_txt, 0o644),
        ("./postinst", POSTINST_SH.replace("\r\n", "\n").encode("utf-8"), 0o755),
        ("./prerm", PRERM_SH.replace("\r\n", "\n").encode("utf-8"), 0o755),
        ("./postrm", POSTRM_SH.replace("\r\n", "\n").encode("utf-8"), 0o755),
    ]

    data_tar_gz = _tar_gz_bytes(data_entries, mtime)
    control_tar_gz = _tar_gz_bytes(control_entries, mtime)
    outer_entries: list[tuple[str, bytes | None, int]] = [
        ("./debian-binary", b"2.0\n", 0o644),
        ("./data.tar.gz", data_tar_gz, 0o644),
        ("./control.tar.gz", control_tar_gz, 0o644),
    ]
    ipk_bytes = _tar_gz_bytes(outer_entries, mtime)

    out_path.parent.mkdir(parents=True, exist_ok=True)
    out_path.write_bytes(ipk_bytes)
    return out_path


def main() -> None:
    parser = argparse.ArgumentParser(description="Build OpenWrt .ipk package for Lookout JIDU")
    parser.add_argument("--version", default=detect_default_version(), help="Package version (default from Gradle)")
    parser.add_argument("--out", default="", help="Output .ipk file path")
    args = parser.parse_args()

    ver = args.version.lstrip("vV")
    out = Path(args.out) if args.out else DEFAULT_DIST / f"lookout-jidu_{ver}_all.ipk"
    built = build_ipk(ver, out)
    print(f"Built {built} ({built.stat().st_size} bytes)")


if __name__ == "__main__":
    main()
