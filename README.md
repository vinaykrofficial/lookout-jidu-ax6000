<pre align="center">
    __            __               __
   / /___  ____  / /______  __  __/ /_
  / / __ \/ __ \/ //_/ __ \/ / / / __/
 / / /_/ / /_/ / ,&lt; / /_/ / /_/ / /_
/_/\____/\____/_/|_|\____/\__,_/\__/
</pre>

<p align="center"><b>A UniFi-style network dashboard that runs directly on your Jidu AX6000 (Model 6411) OpenWrt router.</b><br>
Every device, what it's doing right now, Wi-Fi health, AdGuard Home DNS, and 30 days of history,<br>
served from OpenWrt at <code>http://192.168.2.1:8080/</code>. No extra hardware, no cloud required.</p>

<p align="center">
  <a href="https://vinaykrofficial.github.io/lookout-jidu-ax6000/"><b>▶ Try Interactive Live Demo</b></a> ·
  <a href="https://github.com/vinaykrofficial/lookout-jidu-ax6000/releases/latest"><b>⬇ Download Android APK</b></a>
</p>

![lookout dashboard on JioRouter AX6000](docs/hero.png)

> Ported from [TheRohit/lookout](https://github.com/TheRohit/lookout) for the **Jidu AX6000 / JioRouter AX6000 (Model 6411)** running OpenWrt Snapshot (Qualcomm IPQ9554 / `ath11k` or MediaTek MT7986A / `mt76`, `apk-tools`, `fw4` `nftables`).

## What Changed in This Jidu AX6000 Port

- **LAN & Gateway Defaults (`192.168.2.1`)**: Auto-detects the router's LAN IP, subnet mask, LAN bridge (`br-lan`), active WAN device (`wan` / `pppoe-wan` / USB tethering), and upstream gateway via `ubus` and `/proc/net/route`, defaulting to `192.168.2.1:8080` so it never conflicts with an upstream ONT on `192.168.1.1`, LuCI (`80`/`443`), NetGrip (`8090`), or AdGuard Home (`3000`).
- **Dynamic Wi-Fi Radio Discovery (`ath11k` & `mt76`)**: Discovers all active AP interfaces dynamically from `iw dev` (`phy0-ap0`, `phy1-ap0`, `wlan0`, `wlan1`, etc.) instead of hardcoding `wlan0`/`wlan1`.
- **Persistent OpenWrt Storage + `procd` Service**: Installs binaries/UI to `/usr/share/lookout`, persistent config/history/keys to `/etc/lookout/data` (registered in `/etc/sysupgrade.conf`), and runtime state to `/tmp/lookout`, managed cleanly via `/etc/init.d/lookout` and `/etc/config/lookout`.
- **Standalone HTTP Server (No `tcpsvd` Required)**: `httpd.lua --serve` includes a pure-Lua `nixio` preforking TCP server when busybox `tcpsvd` is absent on OpenWrt Snapshot.
- **Native `fw4` (`nftables`) Device Blocking**: Uses an atomic `inet lookout_block` `nftables` set (`ether saddr @blocked_macs drop` at priority `-10`) with `iptables` fallback.
- **Safe OpenWrt DNS Integration**: Removes the vendor `cf-dns.sh` overwrite and configures `dnsmasq` query logging cleanly via UCI without overriding your upstream DNS or breaking AdGuard Home.
- **ISP & Hardware Metadata**: Reads board model, SoC, and OpenWrt firmware version dynamically via `ubus call system board`, and automatically detects your active WAN ISP / ASN provider from the router's egress IP (optionally overridable in `/etc/config/lookout`).
- **AdGuard Home Integration & Device Name Resolution**: Detects AdGuard Home (`adguardhome.yaml` + `querylog.json`), shows AdGuard stats and settings (Protection, DNS Filtering, Safe Browsing, Parental Control, Safe Search, Query Logging, Upstream DoH presets) right in the UI, and resolves device names from OpenWrt DHCP leases, static UCI reservations, `odhcpd`, `luci-rpc`, and AdGuard clients.

## Screenshots

### Dashboard
Router status, auto-detected Excitel ISP ping & throughput, traffic history, AdGuard Home stats, Wi-Fi radios, top devices, retries, and Wi-Fi health.

| Dark | Light |
| --- | --- |
| ![Dashboard (Dark)](docs/dashboard.png) | ![Dashboard (Light)](docs/dashboard-light.png) |

### Insights
30-day uptime summary, evening latency tracking, outage log, weekly device activity heatmap, and daily data usage.

| Dark | Light |
| --- | --- |
| ![Insights (Dark)](docs/insights.png) | ![Insights (Light)](docs/insights-light.png) |

### Topology
Live traffic flow from your ISP → JioRouter AX6000 → Wi-Fi radios & Wired (LAN) → connected devices.

| Dark | Light |
| --- | --- |
| ![Topology (Dark)](docs/topology.png) | ![Topology (Light)](docs/topology-light.png) |

### Wi-Fi Radios
Channel, width (160 MHz), transmit power, client signal scatter, retries, and per-device Wi-Fi links.

| Dark | Light |
| --- | --- |
| ![Wi-Fi radios (Dark)](docs/radios.png) | ![Wi-Fi radios (Light)](docs/radios-light.png) |

### Client Devices
Filterable device list with resolved hostnames, Ethernet & Wi-Fi path trace, live connections, connectivity history, packet capture, and internet block controls.

| Dark | Light |
| --- | --- |
| ![Client devices (Dark)](docs/devices.png) | ![Client devices (Light)](docs/devices-light.png) |

### Live Connections
Real-time view of new internet connections opened by LAN devices.

| Dark | Light |
| --- | --- |
| ![Live connections (Dark)](docs/live.png) | ![Live connections (Light)](docs/live-light.png) |

### Logs
Per-device daily bandwidth, app breakdown, and top queried sites alongside live connectivity & router events.

| Dark | Light |
| --- | --- |
| ![Logs (Dark)](docs/logs.png) | ![Logs (Light)](docs/logs-light.png) |

### Settings & AdGuard Home
Router hardware & resource usage, AdGuard Home service controls, protection toggles, upstream DoH presets, and theme/key settings.

| Dark | Light |
| --- | --- |
| ![Settings (Dark)](docs/settings.png) | ![Settings (Light)](docs/settings-light.png) |

### Where Your Data Goes (Map)
3D globe, domestic vs. international routing, network owners (`Excitel`, Google, Meta, Amazon, Cloudflare), and destination countries.

| Dark | Light |
| --- | --- |
| ![Where your data goes (Dark)](docs/map.png) | ![Where your data goes (Light)](docs/map-light.png) |

## Quick Install on OpenWrt / Jidu AX6000 (SSH)

### Option A: Official Stable OpenWrt `.ipk` (`opkg`)
Works on all official stable OpenWrt releases (`21.02` / `22.03` / `23.05` / `24.10`, architecture `all`):
```sh
ssh root@192.168.1.1   # or 192.168.2.1 on Jidu AX6000
opkg update
wget -O /tmp/lookout-jidu.ipk https://github.com/vinaykrofficial/lookout-jidu-ax6000/releases/latest/download/lookout-jidu_1.0.8_all.ipk
opkg install /tmp/lookout-jidu.ipk
rm -f /tmp/lookout-jidu.ipk
```

### Option B: One-Line Script Installer (`apk` / `opkg`)
1. Connect to your router:
   ```sh
   ssh root@192.168.2.1
   ```

2. Run the one-line installer:
   ```sh
   curl -fsSL https://raw.githubusercontent.com/vinaykrofficial/lookout-jidu-ax6000/main/install.sh | sh
   ```
   *(Or with `uclient-fetch` / `wget`: `wget -qO- https://raw.githubusercontent.com/vinaykrofficial/lookout-jidu-ax6000/main/install.sh | sh`)*

Both options automatically install missing OpenWrt dependencies (`lua`, `luci-lib-jsonc`, `luci-lib-nixio`, `iw`, `tcpdump`), set up `/etc/init.d/lookout`, enable `dnsmasq` query logging, start the service, and print your URL and access key:

- **URL:** `http://192.168.2.1:8080/` *(or your router LAN IP on `:8080`)*
- **Access key file:** `/etc/lookout/data/key`

## Manual / Local Build & Deploy

```sh
# Optional: build geo.bin for the "Where your data goes" map:
python3 dev/build-geodb.py dbip-country-lite-YYYY-MM.csv.gz ip2asn-v4.tsv.gz ip2asn-v6.tsv.gz router/geo.bin

./build.sh   # produces dist/lookout-jidu-ax6000.tgz and dist/lookout-jidu_<version>_all.ipk
cat dist/lookout-jidu-ax6000.tgz | ssh root@192.168.2.1 'mkdir -p /usr/share/lookout && tar xzf - -C /usr/share/lookout && /usr/share/lookout/install.sh'
```

## Configuration (`/etc/config/lookout`)

```text
config lookout 'main'
	option enabled '1'
	option port '8080'
	option bind_ip ''          # auto-detected LAN IP (e.g. 192.168.2.1)
	option wan_if ''           # auto-detected active WAN interface
	option lan_if ''           # auto-detected LAN bridge (e.g. br-lan)
	option isp_name ''         # auto-detected from WAN IP (or set e.g. 'Excitel')
	option isp_org ''          # auto-detected ASN org
	option home_cc 'IN'
	option ssh_guard '1'
```

After editing `/etc/config/lookout`, apply changes with:
```sh
/etc/init.d/lookout restart
```

## Notes on AdGuard Home Coexistence

- If **dnsmasq** listens on `:53` and forwards upstream to AdGuard Home (e.g., `127.0.0.1#5353`, the default NetGrip setup), `lookout` sees all client DNS lookups in `/tmp/lookout/dns.log` automatically.
- If **AdGuard Home** owns `:53` directly (`dhcp.@dnsmasq[0].port='0'`), `install.sh` skips modifying `dnsmasq` so it won't conflict with AdGuard Home.

## Optional: Cloud Log (Turso)

Copy `router/turso.env.example` to `/etc/lookout/data/turso.env` with your Turso URL and token (`chmod 600`), run `router/schema.sql` on your Turso database, and restart `/etc/init.d/lookout`.

## Uninstall

### Temporarily stop or disable (keeps your settings and history)

```sh
/etc/init.d/lookout stop
/etc/init.d/lookout disable
```

### Complete uninstall

SSH into your router and run the built-in uninstaller:

```sh
ssh root@192.168.2.1
/usr/share/lookout/uninstall.sh
```

Or run it directly from GitHub if `/usr/share/lookout` was already partially removed:

```sh
curl -fsSL https://raw.githubusercontent.com/vinaykrofficial/lookout-jidu-ax6000/main/router/uninstall.sh | sh
```

This cleanly:
- Stops and disables `/etc/init.d/lookout`
- Removes the `inet lookout_block` `nftables` table (and any legacy `NETDASH_BLOCK` `iptables` chains)
- Reverts `lookout`'s `dhcp.@dnsmasq[0]` UCI logging/adblock additions (`logqueries`, `logfacility`, `logasync`, and `/tmp/lookout/adblock.hosts`) and reloads `dnsmasq`
- Removes `/etc/lookout/` from `/etc/sysupgrade.conf`
- Deletes `/usr/share/lookout`, `/etc/lookout`, `/tmp/lookout`, and `/etc/config/lookout`

*(Optional runtime packages installed by `install.sh` such as `lua`, `luci-lib-jsonc`, `luci-lib-nixio`, or `tcpdump` are left untouched in case LuCI or other tools use them.)*

## Android Companion App (`Lookout JIDU`)

A lightweight (`~1.4 MB`), native Kotlin + Jetpack Compose Material 3 Android app in [`android/`](android/) to manage every feature of Lookout on your router from your phone:

- **Dashboard**: Live throughput + sparkline, dynamic ISP badge & latency pills, interactive traffic graphs (`1h` / `24h` / `7d` / `30d` across Internet, Wi-Fi, and open connections), Router Health (`CPU`, `Memory`, `Conntrack`), radios summary, Wi-Fi health checks, top devices/apps, and AdGuard Home / Ad Blocker quick toggle.
- **Devices**: Search + filter (`Online` / `Offline 24h`, `5 GHz` / `2.4 GHz` / `Wired LAN`), tap any client for live `Using now` apps/sites, path trace (including behind-router hops), 24h activity chart, Apps/Domains/Flows/Logs tabs, device renaming, one-tap internet pause/unblock, and 30s `.pcap` capture download.
- **Network**: Segmented tabs for **Topology**, **Wi-Fi Radios + Live Room Coverage Tester** (10-sample median survey & saved rooms), **Live Connections Feed**, and **Where Data Goes** (countries, CDNs/server owners, live probes).
- **Insights & Logs**: 30-day reliability & latency bar charts, outage log, per-day device usage & DNS breakdown, and searchable Router/Device Event log.
- **Settings & AdGuard Home**: Full AdGuard Home service controls (`Start`/`Stop`/`Restart`), Master Protection / DNS Filtering / Safe Browsing / Parental Control / Safe Search / Query Logging switches, DoH/Plain DNS presets + custom upstreams, legacy Ad Blocker allowlist manager, System/Dark/Light theme, privacy IP/MAC redaction mode, and configurable refresh rate.

Download the signed APK from [**GitHub Releases**](https://github.com/vinaykrofficial/lookout-jidu-ax6000/releases) or build from source in [`android/`](android/).

### Android App Screenshots

#### Dashboard
Live throughput sparkline, Excitel ISP badge & ping latency, interactive traffic charts, and AdGuard Home status.

| Dark | Light |
| :---: | :---: |
| <img src="docs/android-dashboard.png" width="270" alt="Android Dashboard (Dark)"> | <img src="docs/android-dashboard-light.png" width="270" alt="Android Dashboard (Light)"> |

#### Devices
Filterable client list with live throughput, Wi-Fi signal strength, private MAC indicator, and one-tap controls.

| Dark | Light |
| :---: | :---: |
| <img src="docs/android-devices.png" width="270" alt="Android Devices (Dark)"> | <img src="docs/android-devices-light.png" width="270" alt="Android Devices (Light)"> |

#### Network Topology
Live path from WAN ISP through JioRouter AX6000 to 5 GHz Wi-Fi, 2.4 GHz Wi-Fi, and Wired Ethernet ports.

| Dark | Light |
| :---: | :---: |
| <img src="docs/android-network.png" width="270" alt="Android Network Topology (Dark)"> | <img src="docs/android-network-light.png" width="270" alt="Android Network Topology (Light)"> |

#### Where Your Data Goes (World Map)
Interactive 3D globe showing domestic vs. international routing, country share badges, and behind-globe quick turns.

| Dark | Light |
| :---: | :---: |
| <img src="docs/android-map.png" width="270" alt="Android Where Your Data Goes Map (Dark)"> | <img src="docs/android-map-light.png" width="270" alt="Android Where Your Data Goes Map (Light)"> |

#### Insights
30-day reliability score, hourly ping latency chart, daily data usage history, and outage log.

| Dark | Light |
| :---: | :---: |
| <img src="docs/android-insights.png" width="270" alt="Android Insights (Dark)"> | <img src="docs/android-insights-light.png" width="270" alt="Android Insights (Light)"> |

#### AdGuard Home & Settings
Service controls (`Restart` / `Stop`), all six AdGuard protection toggles, and upstream DoH/DNS preset chips.

| Dark | Light |
| :---: | :---: |
| <img src="docs/android-settings.png" width="270" alt="Android Settings and AdGuard Home (Dark)"> | <img src="docs/android-settings-light.png" width="270" alt="Android Settings and AdGuard Home (Light)"> |

#### In-App Updates & About
Latest build release notes viewer, one-tap APK downloader & installer with auto-relaunch, and developer credits.

| Dark | Light |
| :---: | :---: |
| <img src="docs/android-updates.png" width="270" alt="Android App Updates and About (Dark)"> | <img src="docs/android-updates-light.png" width="270" alt="Android App Updates and About (Light)"> |

## Credits

- Upstream project: [TheRohit/lookout](https://github.com/TheRohit/lookout)
- Jidu AX6000 OpenWrt firmware target reference: [jio-ax6000-openwrt](https://github.com/dexapro-on-lexapro/jio-ax6000-openwrt)
