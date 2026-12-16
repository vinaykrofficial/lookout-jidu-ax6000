# Changelog

Release notes for archived versions older than the 2 latest releases. Archived APK installers are available on the [apk-archive](https://github.com/vinaykrofficial/lookout-jidu-ax6000/releases/tag/apk-archive) release.

## v1.1.3 (2026-12-16)

### What's New in v1.1.3
- **adblock-lean-plus Integration (Router + Web GUI + Android):** Auto-detects [d1-m4ss/adblock-lean-plus](https://github.com/d1-m4ss/adblock-lean-plus) (`abl-engine` & `dnsmasq` modes) and tracks all live parameters without disturbing `dnsmasq` or collector limits.
- **Full Parameter Telemetry:** Reports service state (`active`, `paused`, `stopped`, `busy`), version, active blockset domain counts, allowlist entries, subscription list status/failures, flash persistence, deduplication, whitelist mode, auto-update cron schedule, local filter latency (`µs`), upstream latencies, blocked/cached/forwarded counts, top blocked domains, and RAM/index usage (`abl-engine`, `dnsmasq`, `https-dns-proxy`).
- **Interactive Controls in Web GUI & Android App:** Added quick pause/resume/start/stop/restart/update actions, **Block DoH / DoT bypass** (`abl-doh-block.sh`), **Encrypted upstream DNS (DoH)** (`abl-pkg.sh`), **Filter statistics & query log mode** (`off` / `counts` / `log` via `abl-stats.sh`), and local allowlist domain management.

### Assets
- `lookout-jidu-v1.1.3.apk` — Signed Android companion app (`versionCode 14`, `versionName 1.1.3`)
- `lookout-jidu_1.1.3_all.ipk` — Updated OpenWrt `.ipk` package (`opkg` / `apk`)
- `lookout-jidu-ax6000.tgz` — Updated OpenWrt router installation tarball

---

## v1.1.0 (2026-12-15)

### What's New in v1.1.0
- **Android Schema v2 & New Router Views:** Added Wi-Fi Channel Analyzer (`Channels`), `VPN & Policy Routing` (profiles, detected tunnels, Tailscale exit nodes, per-device routing), Access Points & Roaming tracking, Live `Performance` metrics (CPU, SoC temperature, RAM breakdown, service groups), Dashboard Health Warnings, and Remote Access / Cloud Sync / DNS Provider cards.
- **Direct SSH Router Updater:** Added a **Router Update via SSH** card in the Android app Settings screen with saved/session credentials, `main` / `developement` branch update presets, `Check Status`, and live streaming terminal logs.
- **Device Controls:** Added device type selector, Private mode toggle, Kick Wi-Fi, Erase History, and per-device VPN routing inside Device Details.

### Router & Web Dashboard Fixes
- **Physical ISP WAN Priority:** Fixed `detect_wan`, `isp_wan`, `lookoutd.lua`, and `normalize.lua` to prefer the underlying physical ISP WAN over WireGuard/OpenVPN overlays so WAN IP, live upload/download speeds, and traffic charts reflect real ISP traffic instead of VPN tunnel IPs.
- **ISP Name & Provider Logos:** Fixed the `L.find_isp` (`smp.wan`) bug and `wan.ip4` lookup in `isp.lua`, and restored JIDU dynamic Indian ISP logo matching and recent foreground app fallback on the Web Dashboard.
- **Branch Installer:** Updated `install.sh` so `LOOKOUT_BRANCH=developement` pulls directly from `developement` instead of falling back to the `main` release tarball.

### Assets
- `lookout-jidu-v1.1.0.apk` — Signed Android companion app (`versionCode 11`, `versionName 1.1.0`)
- `lookout-jidu_1.1.0_all.ipk` — OpenWrt package (`opkg` / `apk`)
- `lookout-jidu-ax6000.tgz` — Router installation tarball

---

## v1.0.9 (2026-12-15)

## Lookout JIDU v1.0.9 (Upstream v1.0.6 + JIDU Router IPK/TGZ + Android APK)

### What's New
- **Upstream Lookout `v1.0.6` Core Integration**: Upgraded the router daemon (`lookoutd.lua`), modular probes (`router/lib/lookout/**`), schema v2 pipeline, and Web UI (`router/www/`) with new views for Access Points, Device VPN, Performance, Channels/Wi-Fi survey, Remote Access, Cloud Sync, Device Privacy, and `jiorouter_ax6000_jidu6101` hardware support.
- **Preserved JIDU Customizations**:
  - **Local AdGuard Home Integration**: Direct `querylog.json` parsing with RFC 1035 base64 `Answer` decoding, restart seed recovery (`_today`), top blocked domains, DoH presets, start/stop/restart service controls, and all 6 interactive protection/filtering switches.
  - **Indian ISP Icons & CGNAT Auto-Detect**: Preserved all 8 Indian ISP marks (`Excitel`, `JioFiber`, `ACT Fibernet`, `Tata`, `Tata Play Fiber`, `Alliance Broadband`, `Vi`, `YOU Broadband`) and cached external ISP detection fallback.
  - **Live Traffic Bucket Graph & Compatibility**: Restored active bucket live-point rendering in `history.lua`, standalone `--serve` in `httpd.lua`, and enriched `v1` compatibility (`nd_key`) for existing Android clients alongside schema v2.
- **Live Interactive Demo Fix (`GitHub Pages /demo/`)**: Fixed subpath URL matching and `demo-data.json` resolution in `demo/demo.js` so every tab and chart loads interactively under `vinaykrofficial.github.io/lookout-jidu-ax6000/demo/`.
- **Android Companion (`v1.0.9`)**: Added `X-Lookout: 1` POST header support in `LookoutApiClient` and bumped release metadata (`versionCode 10`, `versionName 1.0.9`).

### Verification & Checksums
- **Verified**: `test-ui.mjs` (`1116` passed), `check-schema.py` (`313` state v2 + `8` channels v1 + `5` perf v1 docs), `contract_test.py` (`189` passed), `gradlew testDebugUnitTest assembleRelease` (`BUILD SUCCESSFUL`), `demo/snapshot.py` + headless browser check of `/lookout-jidu-ax6000/demo/` (`0` console errors, `38/38` requests OK).
- **Android APK (`lookout-jidu-v1.0.9.apk`):** `1,692,911` bytes (`1.61 MB`, `versionCode 10`, `minSdk 26`, `targetSdk 36`)
  - SHA-256: `749C113671D6522AB25BA7EE4BA43D17A4CC8C94575EDEA5C806DD3B86305E1F`
- **OpenWrt IPK (`lookout-jidu_1.0.9_all.ipk`):** `3,177,688` bytes (`3.03 MB`, `Architecture: all`, `Depends: lua, luci-lib-jsonc, luci-lib-nixio, iw, tcpdump`)
  - SHA-256: `2F4DBFA58C28BA90AA6DD628C1FDFEBB693FA1F40421F603007C487762128870`
- **Router Bundle (`lookout-jidu-ax6000.tgz`):** `3,388,581` bytes (`3.23 MB`)
  - SHA-256: `482DD5F42B0E29611042896D702B19F45A99ABF313C51CC6B6CDB7AC05CBF44D`

---

## v1.0.8 (2026-12-10)

﻿## Lookout JIDU v1.0.8 (Router IPK + Android APK)

### What's New
- **App & Service Brand Logos**: Added icons across **Top Apps** (**By App** and **By Device**), Device Detail **Using Now** chips, and the Device Detail **Apps** tab (`127` bundled app icons including `Google`, `YouTube`, `GitHub`, `Microsoft`, `WhatsApp`, `Blinkit`, `Instagram`, and monogram fallbacks).
- **Formatted Recent Sites Pills**: Replaced raw `["site", count]` arrays under **Using Now â†’ Recent sites** with clean domain pills showing connection counts.
- **Per-Device Apps & Domains History Fix**: Seeded per-device DNS/app counters (`dns.seed_query`) in `collector.lua` across collector restarts without double-counting daily totals, and added live open-flow fallbacks in Device Detail **Apps** / **Domains** tabs when historical records are empty.
- **Official Stable OpenWrt `.ipk` Package**: Added side-by-side architecture-independent `.ipk` package (`lookout-jidu_1.0.8_all.ipk`) for official stable OpenWrt releases (`opkg` on `21.02` / `22.03` / `23.05` / `24.10`).

### Verification & Checksums
- **Android APK (`lookout-jidu-v1.0.8.apk`):** `1,692,911` bytes (`1.61 MB`, `versionCode 9`, `minSdk 26`, `targetSdk 36`, APK Signature Scheme v2)
  - SHA-256: `79FBD098C5F2DAA3BF1BAF229C5E6FB35B7219D07B6271A2F5564A60F0816A9C`
- **OpenWrt IPK (`lookout-jidu_1.0.8_all.ipk`):** `2,288,721` bytes (`2.18 MB`, `Architecture: all`, `Depends: lua, luci-lib-jsonc, luci-lib-nixio, iw, tcpdump`)
  - SHA-256: `8E117BB91B526AC966DD138594F726C84C6646F89968E328A37E0B04F70C31C1`

---

## v1.0.7 (2026-12-10)

## Lookout JIDU v1.0.7 (Android App)

### What's New
- **Top Apps Per-Device Attribution**: Added an interactive **Top Apps** section on the Dashboard showing which device used each app the most, live open-connection badges (`Live` / `N live`), and runner-up devices.
- **By App & By Device Switch**: Toggle between **By App** (ranked apps with leading device breakdown) and **By Device** (each device's `#1` most-used app and runner-ups), with one-tap navigation to device details.

### Verification
- Verified on Android 16 (`API 36` emulator) against live router `192.168.2.1:8080`, unit tests (`5/5` passing), and APK Signature Scheme v2.
- Package ID: `io.vinaykr.lookout` (`versionCode 8`, `versionName 1.0.7`, `minSdk 26`, `targetSdk 36`)
- APK Size: `1,564,316` bytes (`1.49 MB`, R8 minified & resource-shrunk, APK Signature Scheme v2)
- SHA-256 (`lookout-jidu-v1.0.7.apk`): `295AFA467F978D7FD85867D1FDAB411522D7B9E3DDDD318F9BE06712A1FF2609`

---

## v1.0.6 (2026-12-08)

## Lookout JIDU v1.0.6 (Router + Web UI + Android App)

### What's New
- **AdGuard Home Top Blocked Domains (Router & Web UI)**: Fixed `state.adguard.top` serializing as `null` in OpenWrt `luci-lib-jsonc` due to a shared table reference with `adblock.top`, and added a Web Dashboard fallback so the top blocked domains list always renders cleanly.
- **Dashboard Top Blocked Card (Android)**: Added a **Top blocked today** breakdown right inside the Dashboard's AdGuard Home / Ad Blocker card showing the top 3 blocked domains and hit counts.

### Verification
- Verified on Android 16 (`API 36` emulator) against live router `192.168.2.1:8080`, unit tests (`4/4` passing), Lua balance check, and `node --check`.
- Package ID: `io.vinaykr.lookout` (`versionCode 7`, `versionName 1.0.6`, `minSdk 26`, `targetSdk 36`)
- APK Size: `1,564,316` bytes (`1.49 MB`, R8 minified & resource-shrunk, APK Signature Scheme v2)
- SHA-256 (`lookout-jidu-v1.0.6.apk`): `28788D115E0274ABE0FAF01E970EAAC676ED0F95D1464B2661FCAAEB13CF942A`

---

## v1.0.5 (2026-12-08)

## Lookout JIDU v1.0.5 (Router + Android App)

### What's New
- **AdGuard Home Toggle Persistence Fix (Router)**: Fixed all six AdGuard Home toggles (**Master protection**, **DNS filtering**, **Safe browsing**, **Parental control**, **Safe search**, and **Query logging**) plus **Upstream DNS** by cleanly stopping AdGuard Home before editing `adguardhome.yaml`, preventing shutdown config flushes from overwriting changes.
- **AdGuard Home v0.107+ Schema Parity**: Updated router scripts to read and write modern `filtering:` / `querylog:` YAML sections alongside legacy `dns:` keys, and wait for collector reload before returning success.
- **Verified Toggle Confirmation (Android)**: The app now polls and verifies the router's actual AdGuard Home state before confirming success, shows an inline progress bar during restarts, and preserves conditional `[/...]` local DNS rules when switching upstream presets.

### Verification
- Verified end-to-end on live router hardware (`192.168.2.1:8080`) and Android 16 (`API 36` emulator), plus unit tests (`4/4` passing) and YAML schema simulation checks.
- Package ID: `io.vinaykr.lookout` (`versionCode 6`, `versionName 1.0.5`, `minSdk 26`, `targetSdk 36`)
- APK Size: `1,564,312` bytes (`1.49 MB`, R8 minified & resource-shrunk, APK Signature Scheme v2)
- SHA-256 (`lookout-jidu-v1.0.5.apk`): `61550571D423F0346312638D27896FA4D43419D893A0C254D5AEA37FE4577297`

---

## v1.0.4 (2026-12-08)

## Lookout JIDU v1.0.4 (Android App)

### What's New
- **Focused Build Changelog**: The in-app Release Notes viewer now filters to only the latest build's changelog items (hiding verification/checksum clutter) with structured section headings, bullet dots, and bold highlights.
- **In-App APK Downloader & Progress Bar**: Tapping **Download APK** now downloads the update directly inside the app with a live progress bar, percentage, and MB transferred counter.
- **Direct In-App Upgrade & Auto-Relaunch**: Once downloaded, tapping **Upgrade Now** installs the update via Android `PackageInstaller` without leaving the app (handling Unknown App Sources permission seamlessly) and relaunches automatically via `MY_PACKAGE_REPLACED` (with a high-priority tap-to-open heads-up fallback on Android 14–16).

### Verification
- Verified visually on Android 16 (`API 36` `medium_phone` emulator) across Release Notes formatting, in-app download, `PackageInstaller` dialog, and post-update `MY_PACKAGE_REPLACED` handling.
- Package ID: `io.vinaykr.lookout` (`versionCode 5`, `versionName 1.0.4`, `minSdk 26`, `targetSdk 36`)
- APK Size: `1,564,312` bytes (`1.49 MB`, R8 minified & resource-shrunk, APK Signature Scheme v2)
- SHA-256 (`lookout-jidu-v1.0.4.apk`): `5AAE451ED280FE4EE6E087A139F04AE9E6CE8ED30257B1B2E40E6AF97877FC6C`

---

## v1.0.3 (2026-12-08)

﻿## Lookout JIDU v1.0.3 (Android App)

### What's New
- **Interactive 3D World Globe (`Network -> Data Map`)**: Added the interactive 3D orthographic dot globe from Lookout's Where Your Data Goes view using the Natural Earth 110m landmass dataset (`WorldMapData`).
- **360° Touch Spin & Country Pin Inspection**: Drag the globe directly with your finger to spin freely, view great-circle SLERP traffic arcs radiating from Home (`IN`), tap any country badge or "Behind the globe" chip to smoothly rotate to it, and inspect country bytes, percentage share, top services, server owners/CDNs, and live endpoint probes across `Now`, `Today`, `7 days`, and `30 days`.

### Verification
- Verified visually on an Android emulator (`API 36` `medium_phone`) in both **Dark** and **Light** themes, including touch-drag globe rotation across continents.
- Package ID: `io.vinaykr.lookout` (`versionCode 4`, `versionName 1.0.3`, `minSdk 26`, `targetSdk 36`)
- APK Size: `1,531,360` bytes (`1.46 MB`, R8 minified & resource-shrunk, APK Signature Scheme v2)
- SHA-256 (`lookout-jidu-v1.0.3.apk`): `72047ECD2966C6B40660529EB069FE40AE38DFD6E2EE44DC5102287374870081`

---

## v1.0.2 (2026-12-08)

## Lookout JIDU v1.0.2 (Android App)

### What's New
- **In-App Update Checker & Release Notes**: Added an **App Updates** card in **Settings** that checks `github.com/vinaykrofficial/lookout-jidu-ax6000/releases/latest`, displays update status (`Up to date` vs `vX.Y.Z ready`), APK size, publish date, full formatted **Release Notes**, and one-tap **Download APK** / **GitHub** links.
- **About & Developer Section**: Added a separate **About & Developer** card featuring `VinayKR (@vinaykrofficial)`, app version details, clickable GitHub repository link, and a `Made with ❤️ by VinayKR` note.

### Verification
- Verified visually on an Android emulator (`API 36` `medium_phone`) in both Light and Dark themes fetching live GitHub Release notes.
- Package ID: `io.vinaykr.lookout` (`versionCode 3`, `versionName 1.0.2`, `minSdk 26`, `targetSdk 36`)
- APK Size: `1,514,976` bytes (`1.44 MB`, R8 minified & resource-shrunk, APK Signature Scheme v2)
- SHA-256 (`lookout-jidu-v1.0.2.apk`): `4417151D608037BA9F03024CF915ECBA110F18AAA36DC11E45AD615AEF8E800A`

---

## v1.0.1 (2026-12-08)

## Lookout JIDU v1.0.1 (Android App)

### What's Fixed
- **Dynamic ISP Logos on Dashboard & Topology**: Replaced generic 2-letter text initials in `IspBadge` with the actual crisp provider logos extracted directly from Lookout (`Excitel`, `Airtel`, `Jio`, `ACT Fibernet`, `Tata Play Fiber`, `YOU Broadband`, plus clean globe icon fallback for other ISPs) strictly matched to `wan.isp` / `wan.isp_org`.
- **Dashboard Throughput Layout Polish**: Added clean flex weighting and spacing between the live throughput / today data line and the mini sparkline so larger numbers never collide with the sparkline.

### Verification
- Verified visually on an Android emulator (`API 36` `medium_phone`) connected to the live `192.168.2.1:8080` router in both **Light** and **Dark** themes across Dashboard and Network Topology.
- Package ID: `io.vinaykr.lookout` (`versionCode 2`, `versionName 1.0.1`, `minSdk 26`, `targetSdk 36`)
- APK Size: `1,498,592` bytes (`1.43 MB`, R8 minified & resource-shrunk, APK Signature Scheme v2)
- SHA-256 (`lookout-jidu-v1.0.1.apk`): `B1793680A40DE42E5600C0BBE86605DA3BB697BD91334A27D52F367B8A448F24`

---

## v1.0.0 (2026-12-08)

## Lookout JIDU v1.0.0 (Android Companion App)

A lightweight (**1.42 MB**) native Kotlin + Jetpack Compose Material 3 Android app to manage every feature of **Lookout** on your Jidu AX6000 (`192.168.2.1:8080`) directly from your phone.

### Modern Tabs & Features
- **Dashboard**: Router status hero (`JioRouter AX6000`), uptime, live throughput + sparkline, dynamic ISP badge, Cloudflare/Google/ISP latency pills, interactive traffic charts (`1h` / `24h` / `7d` / `30d` across Internet, Wi-Fi, and open connections), Router Health (`CPU`, `Memory`, `Conntrack`), radios summary, Wi-Fi health checks, Top Devices/Apps, and quick AdGuard Home / Ad Blocker toggle.
- **Devices**: Search + filter (`Online` / `Offline 24h`, `5 GHz` / `2.4 GHz` / `Wired LAN`), tap any client for `Using now` apps/sites, path trace (including behind-router hops), 24h activity bar chart, Apps / Domains / Flows / Logs tabs, **Rename**, **Pause / Unblock Internet**, and **30s Packet Capture + Download `.pcap`**.
- **Network**: Segmented tabs for **Topology**, **Wi-Fi Radios & Live Room Coverage Tester** (10-sample median survey & saved room comparison), **Live Connections Feed**, and **Where Data Goes** (countries, CDN/server owners, live probes).
- **Insights & Logs**: 30-day reliability & daily ping bar charts, outage log, per-day device usage & DNS breakdown, and searchable Router/Device Event log.
- **Settings & AdGuard Home**: Start/Stop/Restart AdGuard Home, toggle Master Protection, DNS Filtering, Safe Browsing, Parental Control, Safe Search, and Query Logging, switch DoH/Plain DNS presets or set custom upstreams, manage legacy Ad Blocker allowlist domains, unblock devices, view router hardware/footprint stats, toggle System/Dark/Light theme, and enable Privacy IP/MAC redaction.

### Install
1. Download **`lookout-jidu-v1.0.0.apk`** below and allow installing from unknown sources on Android (Android 8.0+ / API 26+).
2. Open **Lookout JIDU**, enter your router URL (`http://192.168.2.1:8080` default) and access key (`cat /etc/lookout/key` or `/etc/lookout/data/key` on the router).

### Verification
- Package ID: `io.vinaykr.lookout` (`versionCode 1`, `versionName 1.0.0`, `minSdk 26`, `targetSdk 36`)
- APK Size: `1,491,060` bytes (`1.42 MB`, R8 minified & resource-shrunk, APK Signature Scheme v2)
- SHA-256 (`lookout-jidu-v1.0.0.apk`): `71F6B5D51C89EB97791544030E29B3F82DB163057FA76EA300A8C6B2FC24BE83`

---
