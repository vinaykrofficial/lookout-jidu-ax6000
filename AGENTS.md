# Lookout JIDU AX6000 (`vinaykrofficial/lookout-jidu-ax6000`)

This fork tracks upstream `TheRohit/lookout` while preserving JIDU AX6000 / Qualcomm / Filogic hardware fixes, Indian ISP detection & branding, AdGuard Home integration, the GitHub Pages demo, and the Android companion app.

## Branch Workflow
- Always develop and test changes on **`developement`** first.
- Verify on the live router/device before merging `developement` into `main` or publishing a release.

## Protected Customizations (Never Drop During Upstream Merges)
1. **Physical WAN Priority over VPN Tunnels**
   - [net_ubus.lua](router/lib/lookout/probes/net_ubus.lua): keep `M.is_vpn_wan(w)` and `M.isp_wan(topo)` so WireGuard/OpenVPN/AmneziaWG/Tailscale (`10.2.0.2`, `wg*`, `tun*`, `lkvpn*`, `proton*`) never hijack WAN IP or WAN traffic from the physical ISP link. Keep `M.HW_NAMES` `RxByte`/`TxByte` and `RxGoodByte`/`TxGoodByte` entries.
   - [config.lua](router/lib/lookout/config.lua): keep `M.detect_wan` filtering out `NU.is_vpn_wan`.
   - [normalize.lua](router/lib/lookout/normalize.lua): keep `NU.isp_wan(x.topo)` for `doc.wan` and keep `doc.wan.isp_org = L.isp_org`.
2. **WAN Download/Upload Counter Resilience & ISP Detection**
   - [lookoutd.lua](router/lookoutd.lua):
     - Keep `L.pick_wan` / `L.is_vpn_wan` and `L.prev.cands` per-direction `math.max(hw, l3, phys)` delta selection (`drx`, `dtx`) so offloaded flows with tiny control packets (`<0.01` Mbps on `hw` or `l3`) still report true speed.
     - Keep `L.find_isp(rw or (tp_now and tp_now.wan))` — never revert to `smp and smp.wan` (`nil`).
     - Keep `jidu_adguard` live AdGuard Home polling (`L.jag`) and `H.view(t, ct.count)`.
   - [isp.lua](router/lib/lookout/isp.lua): keep `wan.ip4 or wan.ip` in `M.fetch_auto` and Indian ISP normalization (`Excitel`, `JioFiber`, `Airtel`, `ACT Fibernet`, `Tata Play Fiber`, `YOU Broadband`, `Alliance Broadband`).
3. **Web Dashboard, Demo, Launch Page & Installer**
   - [index.html](router/www/index.html): keep `lookout-JIDU` branding & topbar wordmark.
   - [app.js](router/www/app.js) & [model.js](router/www/model.js): keep fuzzy `ispKey()` matcher (`14px`/`13px` tiles), `D.wan.isp || D.wan.isp_org`, `rec` recent foreground apps fallback in `drawWho()`, and `jiduAd()` in `drawAd()`.
   - [httpd.lua](router/httpd.lua): keep multi-socket `--serve` (`nixio.poll`) + `tailscale_sync` (`127.0.0.1` + `tailscale0` IPs + `fw4`/`iptables` input rule on `tailscale0`).
   - [cli.lua](router/cli.lua), [lookout.init](router/lookout.init), [start.sh](router/start.sh), [uninstall.sh](router/uninstall.sh): preserve `_listen` resolving LAN + `127.0.0.1` + `tailscale0`, multi-address startup, and `lookout-ts` firewall cleanup.
   - [install.sh](install.sh): only fetch `releases/latest/.../lookout-jidu-ax6000.tgz` when `$BRANCH = "main"`.
   - [demo/demo.js](demo/demo.js) & [site/index.html](site/index.html): preserve subpath-safe `DEMO_BASE` routing and JIDU launch page branding.
4. **Android App (`android/`) & Release Automation**
   - [RouterSshUpdater.kt](android/app/src/main/kotlin/io/vinaykr/lookout/data/RouterSshUpdater.kt): keep `curl` / `uclient-fetch` / `wget` fallback commands.
   - [LookoutJsonParser.kt](android/app/src/main/kotlin/io/vinaykr/lookout/data/LookoutJsonParser.kt) & [LookoutApiClient.kt](android/app/src/main/kotlin/io/vinaykr/lookout/data/LookoutApiClient.kt): keep `wan.isp` -> `wan.isp_org` fallback, `parseLatestApkRelease` APK-asset release selection, and schema v2 + `perf` / `channels` / `vpn` / `remote_status` / `sync_config` / `router_update` parsers.

## Mandatory Verification After Any Upstream Merge
```sh
node scripts/verify-jidu.mjs
node dev/test-ui.mjs
python3 demo/snapshot.py
```
And for Android changes:
```sh
cd android && ./gradlew testDebugUnitTest assembleRelease --no-daemon
```
