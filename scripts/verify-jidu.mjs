// Automated guard ensuring JIDU AX6000 customizations stay intact after upstream merges/updates.
// Run: node scripts/verify-jidu.mjs
import { existsSync, readFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";

const ROOT = dirname(dirname(fileURLToPath(import.meta.url)));
const read = (rel) => readFileSync(join(ROOT, rel), "utf8");

let checks = 0;
let failed = 0;

function check(label, ok, detail = "") {
  checks++;
  if (!ok) {
    failed++;
    console.error(`FAIL: ${label}${detail ? ` — ${detail}` : ""}`);
  }
}

// 1. Router WAN / VPN / Traffic / ISP fixes
{
  const netUbus = read("router/lib/lookout/probes/net_ubus.lua");
  check("net_ubus defines M.is_vpn_wan", netUbus.includes("function M.is_vpn_wan(w)"));
  check("net_ubus defines M.isp_wan", netUbus.includes("function M.isp_wan(topo)"));
  check("net_ubus supports RxByte/TxByte MIB counters", netUbus.includes('"RxByte"') && netUbus.includes('"RxGoodByte"'));

  const cfg = read("router/lib/lookout/config.lua");
  check("config.detect_wan filters out VPN overlays", cfg.includes("NU.is_vpn_wan"));

  const isp = read("router/lib/lookout/isp.lua");
  check("isp.fetch_auto reads wan.ip4 or wan.ip", isp.includes("wan.ip4 or wan.ip"));
  check("isp.norm includes Indian ISPs (Excitel, Jio, Airtel, ACT)", isp.includes('"Excitel"') && isp.includes('"Airtel"') && isp.includes('"JioFiber"'));

  const norm = read("router/lib/lookout/normalize.lua");
  check("normalize selects NU.isp_wan for doc.wan", norm.includes("NU.isp_wan(x.topo)"));
  check("normalize attaches doc.wan.isp_org", norm.includes("doc.wan.isp_org = L.isp_org"));

  const daemon = read("router/lookoutd.lua");
  check("lookoutd uses L.pick_wan for real WAN", daemon.includes("L.pick_wan =") && daemon.includes("L.is_vpn_wan ="));
  check("lookoutd uses independent max across hw/l3/phys WAN RX/TX", daemon.includes("math.max(hw_r or 0, l3_r or 0, ph_r or 0)"));
  check("lookoutd passes rw to L.find_isp (no stale smp.wan bug)", daemon.includes("L.find_isp(rw") && !daemon.includes("smp and smp.wan"));
  check("lookoutd keeps jidu_adguard live reader", daemon.includes('require "lookout.jidu_adguard"') && daemon.includes("L.jag.read_live"));
  check("lookoutd keeps adblock_lean live reader", daemon.includes('require "lookout.adblock_lean"') && daemon.includes("L.abl.read_live"));
  check("lookoutd passes conns count to H.view", daemon.includes("H.view(t, ct.count)"));

  const httpd = read("router/httpd.lua");
  check("httpd keeps --serve single-file flag", httpd.includes('arg[1] == "--serve"'));
  check("httpd supports multi-socket poll and tailscale0 sync", httpd.includes("nixio.poll(pfds") && httpd.includes("tailscale_sync"));

  const cli = read("router/cli.lua");
  check("cli listen() includes 127.0.0.1 and tailscale0 when present", cli.includes("has_remote_tunnel()") && cli.includes('addrs_of("tailscale0")'));

  const init = read("router/lookout.init");
  check("lookout.init resolves multi-address _listen endpoints and cleans ts fw", init.includes("resolve_listen_addrs") && init.includes("cleanup_ts_fw"));

  const startSh = read("router/start.sh");
  check("start.sh binds multi-address _listen + 127.0.0.1 via httpd --serve", startSh.includes("LISTEN_ADDRS") && startSh.includes("127.0.0.1:${PORT}"));

  check("jidu_adguard.lua exists", existsSync(join(ROOT, "router/lib/lookout/jidu_adguard.lua")));
  check("adblock_lean.lua exists", existsSync(join(ROOT, "router/lib/lookout/adblock_lean.lua")));
}

// 2. Web Dashboard & Demo customizations
{
  const html = read("router/www/index.html");
  check("index.html keeps lookout-JIDU title", html.includes("<title>lookout-JIDU</title>"));
  check("index.html keeps lookout-JIDU topbar & login wordmark", html.includes('aria-label="lookout-JIDU"'));

  const app = read("router/www/app.js");
  check("app.js keeps fuzzy ispKey matcher for Indian ISPs", app.includes("s.includes('excitel')") && app.includes("s.includes('airtel')") && app.includes("Vodafone Idea"));
  check("app.js keeps crisp ispTile sizing in hero", app.includes("ispTile(14)") && app.includes("ispTile(13)"));
  check("app.js keeps recent foreground apps fallback in drawWho", app.includes("recent foreground apps"));
  check("app.js keeps AdGuard Home card handler jiduAd", app.includes("jiduAd()"));
  check("app.js keeps adblock-lean-plus handler ablAd", app.includes("ablAd()"));

  const model = read("router/www/model.js");
  check("model.js falls back D.isp to wan.isp_org", model.includes("D.wan.isp || D.wan.isp_org"));

  const demo = read("demo/demo.js");
  check("demo/demo.js uses script-relative DEMO_BASE for subpath hosting", demo.includes("document.currentScript") && demo.includes("demo-data.json"));
  check("demo/demo.js strips optional GitHub Pages subpath prefix", demo.includes("(?:.*?)(\\/(?:api|lt)\\/.*)$"));

  const site = read("site/index.html");
  check("site/index.html links to vinaykrofficial/lookout-jidu-ax6000", site.includes("vinaykrofficial/lookout-jidu-ax6000"));
  check("site/index.html does not reference Ported from or upstream attribution", !/ported from|therohit/i.test(site));
}

// 3. Installer, Packaging & Android
{
  const install = read("install.sh");
  check("install.sh respects non-main BRANCH without overriding with main release tgz", install.includes('"$BRANCH" = "main"'));

  const ssh = read("android/app/src/main/kotlin/io/vinaykr/lookout/data/RouterSshUpdater.kt");
  check("Android SSH updater falls back to uclient-fetch/wget", ssh.includes("uclient-fetch") && ssh.includes("wget"));

  const parser = read("android/app/src/main/kotlin/io/vinaykr/lookout/data/LookoutJsonParser.kt");
  check("Android parser falls back wan.isp to wan.isp_org", parser.includes('optString("isp", "").ifBlank'));
  check("Android parser picks latest release containing an APK asset", parser.includes("fun parseLatestApkRelease("));

  const apiClient = read("android/app/src/main/kotlin/io/vinaykr/lookout/data/LookoutApiClient.kt");
  check("Android update client queries releases list for APK fallback", apiClient.includes("releases?per_page=10"));

  const gradle = read("android/app/build.gradle.kts");
  check("Android app keeps JSch SSH dependency", gradle.includes("com.github.mwiede:jsch"));
}

if (failed > 0) {
  console.error(`\njidu-guard: ${failed} of ${checks} checks failed.`);
  process.exit(1);
}
console.log(`jidu-guard: ${checks} passed`);
