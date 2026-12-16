package io.vinaykr.lookout.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LookoutParserAndFormatterTest {

  @Test
  fun parseState_handlesWifiAndWiredAndAdguard() {
    val json = """
      {
        "you": "c8:7f:54:52:4f:99",
        "v": "0.9.10",
        "ts": 1796704291,
        "router": {
          "model": "JioRouter AX6000",
          "fw": "OpenWrt SNAPSHOT",
          "soc": "ARMv8",
          "uptime": 54961,
          "cpu": 5.6,
          "mem_total": 442228,
          "mem_avail": 63672,
          "load": "0.48",
          "conntrack": 987,
          "conntrack_max": 27648,
          "lan_ip": "192.168.2.1",
          "lan_if": "br-lan",
          "port": 8080,
          "cpu_hist": [4.0, 5.6],
          "mem_hist": [85.5, 87.0],
          "flash": {"used": 137248, "total": 24593744, "free": 23181872},
          "ramdisk": {"used": 92548, "total": 221112, "free": 128564},
          "ssh": {"ok": true, "port": 22, "listening": true, "iface": "LAN"},
          "nd": {"data_kb": 5739, "httpd_kb": 1220, "tmp_kb": 315, "collector_kb": 13196}
        },
        "wan": {
          "ifname": "pppoe-wan",
          "ip": "10.17.183.186",
          "peer": "38.254.162.9",
          "isp": "Excitel",
          "isp_org": "Excitel",
          "down": 178916,
          "up": 17898,
          "today_rx": 3168019467,
          "today_tx": 715755885,
          "spark": [1.0, 4.8],
          "lat": {"cf": 4.17, "g": 2.78, "isp": 2.69}
        },
        "radios": [
          {"band": 5, "ifname": "phy1-ap0", "ssid": "Mesh", "channel": 36, "txpower": 30, "width": 160}
        ],
        "hist": {
          "h1": {"d": [5.5, 4.4], "u": [0.1, 0.2], "w": [5.7, 4.6], "c": [129, 185]},
          "d1": {"d": [], "u": [], "w": [], "c": []},
          "w1": {"d": [], "u": [], "w": [], "c": []},
          "m1": {"d": [], "u": [], "w": [], "c": []},
          "tot": {"h1": {"rx": 1000, "tx": 200, "w": 500, "span": 3600}}
        },
        "devices": [
          {
            "mac": "96:bf:af:d9:cd:be",
            "ip": "192.168.2.124",
            "host": "Vinay-s-S23",
            "name": "Samsung Galaxy S23",
            "band": 5,
            "sig": -56,
            "channel": 36,
            "ssid": "Mesh",
            "link_tx": 2401.9,
            "link_rx": 1729.6,
            "inactive": 1000,
            "conn": 40,
            "down": 1500000,
            "up": 250000,
            "retry": 0,
            "spark": [0.5],
            "act": [0.36],
            "sigh": [-58, -56],
            "first": 1796641088,
            "blocked": false,
            "blk": 12,
            "doms": [["www.google.com", 14]],
            "apps": [["Google", 17]],
            "flows": [["57.144.151.33", "tcp", 5222, 1024]],
            "using": {"apps": [["Google", 0, 1796704014, 0]], "ips": 19, "sites": [["dhan.co", 11], ["fluxer.com", 3], "google.com"]}
          },
          {
            "mac": "c8:7f:54:52:4f:99",
            "ip": "192.168.2.217",
            "host": "RYZEN-PC",
            "wired": true,
            "port": "lan2",
            "conn": 15,
            "down": 0,
            "up": 0,
            "retry": 0,
            "blocked": true,
            "blk": 0,
            "md": {"via": "Archer_C1200"}
          }
        ],
        "offline": [
          {"mac": "78:ed:bc:15:87:17", "last": 1796651681, "blocked": false, "ip": "192.168.2.196"}
        ],
        "retry": {"5": [0, 3], "2.4": [0]},
        "dns": {"today": 6570, "cached": 4590, "fwd": 1980, "fail": 0, "apps": [["GitHub", 112]], "logging": true, "adguard": true},
        "feed": [[1796704224, "192.168.2.171", "44.215.133.88", "tcp", 443, 7880]],
        "sync": {"on": false},
        "adblock": {"on": false, "busy": false, "count": 0, "today": 1221, "top": [], "allow": ["example.com"]},
        "adguard": {
          "installed": true,
          "running": true,
          "enabled": true,
          "web_port": 3000,
          "dns_port": 53,
          "mode": "Direct (:53)",
          "protection": true,
          "filtering": true,
          "safebrowsing": false,
          "parental": false,
          "safesearch": false,
          "querylog": true,
          "cache_mb": 8,
          "filters_count": 3,
          "upstreams": ["https://cloudflare-dns.com/dns-query"],
          "doh": true,
          "today": 1221,
          "total": 6570,
          "cached": 4590,
          "fwd": 1980,
          "top": null
        },
        "days": ["2026-12-07", "2026-12-08"],
        "events": [[1796641727, "96:bf:af:d9:cd:be", "join", "Connected on channel 36."]]
      }
    """.trimIndent()

    val state = LookoutJsonParser.parseState(json)
    assertEquals("JioRouter AX6000", state.router.model)
    assertEquals("Excitel", state.wan.isp)
    assertEquals(2, state.devices.size)

    val wifiDev = state.devices[0]
    assertEquals("Samsung Galaxy S23", wifiDev.displayName)
    assertEquals("5", wifiDev.band)
    assertEquals(-56, wifiDev.sig)
    assertFalse(wifiDev.wired)
    assertEquals(1, wifiDev.flows.size)
    assertEquals("Google", wifiDev.using.apps[0].name)
    assertEquals(3, wifiDev.using.sites.size)
    assertEquals(NamedCount("dhan.co", 11), wifiDev.using.sites[0])
    assertEquals(NamedCount("fluxer.com", 3), wifiDev.using.sites[1])
    assertEquals(NamedCount("google.com", 0), wifiDev.using.sites[2])

    val wiredDev = state.devices[1]
    assertEquals("RYZEN-PC", wiredDev.displayName)
    assertTrue(wiredDev.wired)
    assertNull(wiredDev.sig)
    assertTrue(wiredDev.blocked)
    assertEquals("Archer_C1200", wiredDev.md?.routerBehind)

    assertTrue(state.adguard.activeOn)
    assertEquals(listOf("example.com"), state.adblock.allow)
    assertEquals(1, state.feed.size)
    assertEquals(1, state.events.size)
  }

  @Test
  fun parseDayInsightsWifi_parsesCorrectly() {
    val dayJson = """
      {
        "day": "2026-12-08",
        "rx": 2048000000,
        "tx": 512000000,
        "dns": 4200,
        "blocked": 300,
        "dev": {
          "c8:7f:54:52:4f:99": {
            "b": 1500000000,
            "q": 800,
            "dom": {"www.google.com": 214},
            "app": {"Google": 250}
          }
        }
      }
    """.trimIndent()
    val day = LookoutJsonParser.parseDay(dayJson)
    assertEquals("2026-12-08", day.day)
    assertEquals(1, day.devices.size)
    assertEquals("www.google.com", day.devices[0].topDoms[0].name)

    val insJson = """
      {
        "v": "0.9.10",
        "days": {
          "2026-12-08": {
            "p": [0, 12.5, 14.0],
            "pn": [0, 60, 60],
            "pl": [0, 0, 1],
            "rx": 1200000000,
            "geo": {"c": {"IN": 900, "US": 100}, "dg": {"m1": {"o": {"Google": 500}}}}
          }
        },
        "out": [[1796600000, 1796600120, "out", "ping"]],
        "pq": {"todo": 2, "done": 18, "t": 100, "t0": 90}
      }
    """.trimIndent()
    val ins = LookoutJsonParser.parseInsights(insJson)
    assertEquals(1, ins.days.size)
    assertEquals(500L, ins.days[0].geoOwners["Google"])
    assertEquals(1, ins.outages.size)
    assertEquals(18, ins.probeQueue?.done)

    val wifiJson = """
      {
        "mac": "96:bf:af:d9:cd:be",
        "ip": "192.168.2.124",
        "sta": {"sig": -52, "avg": -54, "band": 5, "ssid": "Mesh", "link": 1200, "rx": 960, "txp": 30, "txr": 1, "idle": 50},
        "rooms": [
          {"n": "Bedroom", "r": {"5": {"sig": -62, "link": 866, "rt": 2, "t": 1796700000}}}
        ]
      }
    """.trimIndent()
    val wifi = LookoutJsonParser.parseWifiSurvey(wifiJson)
    assertEquals(-52, wifi.sta?.sig)
    assertEquals("Bedroom", wifi.rooms[0].name)
    assertEquals(-62, wifi.rooms[0].b5?.sig)
    assertNull(wifi.rooms[0].b24)
  }

  @Test
  fun formatters_behaveAccurately() {
    assertEquals("1.5", Formatters.mbpsValue(1_500_000.0))
    assertEquals("142", Formatters.mbpsValue(142_300_000.0))
    assertEquals("3.2 GB", Formatters.bytes(3_200_000_000L))
    assertEquals("1d 2h 3m", Formatters.duration(86400L + 7200L + 180L))
    assertTrue(Formatters.isRandomMac("96:bf:af:d9:cd:be"))
    assertFalse(Formatters.isRandomMac("c8:7f:54:52:4f:99"))
    assertEquals("192.168.•.•", Formatters.redactIp("192.168.2.124", true))
    assertEquals("192.168.2.124", Formatters.redactIp("192.168.2.124", false))
  }

  @Test
  fun parseGithubRelease_andVersionCompare_workAccurately() {
    val relJson = """
      {
        "tag_name": "v1.0.2",
        "name": "Lookout JIDU v1.0.2",
        "body": "\uFEFF## Lookout JIDU v1.0.2 (Android App)\n\n### What's New\n- **In-App Update Checker**: Checks latest release cleanly.\n- **About Section**: Added VinayKR GitHub card.\n\n### Verification\n- Package ID: io.vinaykr.lookout\n- SHA-256: abcdef1234",
        "html_url": "https://github.com/vinaykrofficial/lookout-jidu-ax6000/releases/tag/v1.0.2",
        "published_at": "2026-12-08T05:00:00Z",
        "assets": [
          {
            "name": "lookout-jidu-v1.0.2.apk",
            "size": 1510000,
            "browser_download_url": "https://github.com/vinaykrofficial/lookout-jidu-ax6000/releases/download/v1.0.2/lookout-jidu-v1.0.2.apk"
          }
        ]
      }
    """.trimIndent()
    val info = LookoutJsonParser.parseGithubRelease(relJson)
    assertEquals("1.0.2", info.version)
    assertEquals("lookout-jidu-v1.0.2.apk", info.apkName)
    assertEquals(1510000L, info.apkSizeBytes)
    assertEquals(3, info.changes.size)
    assertEquals("What's New", info.changes[0].heading)
    assertEquals("In-App Update Checker", info.changes[1].title)
    assertEquals("Checks latest release cleanly.", info.changes[1].text)
    assertTrue(LookoutJsonParser.isNewerVersion("v1.0.2", "1.0.1"))
    assertFalse(LookoutJsonParser.isNewerVersion("v1.0.2", "1.0.2"))
    assertFalse(LookoutJsonParser.isNewerVersion("v1.0.1", "1.0.2"))
  }

  @Test
  fun appUsageAnalyzer_tracksTopDevicePerApp_andTopAppPerDevice() {
    fun makeDevice(
      mac: String,
      host: String,
      apps: List<NamedCount>,
      usingApps: List<UsingApp> = emptyList(),
    ) = DeviceInfo(
      mac = mac,
      ip = "192.168.2.10",
      host = host,
      name = null,
      band = "5",
      wired = false,
      port = null,
      channel = 36,
      ssid = "Mesh",
      sig = -52,
      linkTx = null,
      linkRx = null,
      inactiveMs = 0L,
      conn = 1,
      downBps = 0.0,
      upBps = 0.0,
      retry = 0,
      spark = emptyList(),
      act = emptyList(),
      sigh = emptyList(),
      firstSeen = 0L,
      blocked = false,
      blkCount = 0,
      doms = emptyList(),
      apps = apps,
      flows = emptyList(),
      using = UsingNow(usingApps, 0, emptyList(), 0, null, null),
      md = null,
    )

    val phone = makeDevice(
      mac = "aa:bb:cc:dd:ee:01",
      host = "Galaxy-S23",
      apps = listOf(NamedCount("YouTube", 120), NamedCount("Instagram", 80)),
      usingApps = listOf(UsingApp("YouTube", flag = 3, ts = 1700000000L, bytes = 0L)),
    )
    val laptop = makeDevice(
      mac = "aa:bb:cc:dd:ee:02",
      host = "MacBook-Pro",
      apps = listOf(NamedCount("GitHub", 210), NamedCount("YouTube", 45)),
      usingApps = listOf(UsingApp("GitHub", flag = 5, ts = 1700000000L, bytes = 0L)),
    )

    val byApp = AppUsageAnalyzer.summarizeByApp(
      devices = listOf(phone, laptop),
      globalApps = listOf(NamedCount("GitHub", 210), NamedCount("YouTube", 165), NamedCount("Instagram", 80)),
    )
    assertEquals(listOf("GitHub", "YouTube", "Instagram"), byApp.map { it.appName })
    assertEquals("MacBook-Pro", byApp[0].topDevice?.deviceName)
    assertEquals(1, byApp[0].liveDeviceCount)
    assertEquals("Galaxy-S23", byApp[1].topDevice?.deviceName)
    assertEquals("MacBook-Pro", byApp[1].otherDevices.single().deviceName)
    assertEquals(0, byApp[2].liveDeviceCount)

    val byDev = AppUsageAnalyzer.summarizeByDevice(listOf(phone, laptop))
    assertEquals("MacBook-Pro", byDev[0].deviceName)
    assertEquals("GitHub", byDev[0].topApp.name)
    assertTrue("GitHub" in byDev[0].openNowApps)
    assertEquals("Galaxy-S23", byDev[1].deviceName)
    assertEquals("YouTube", byDev[1].topApp.name)
    assertEquals("Instagram", byDev[1].runnerUps.single().name)
  }

  @Test
  fun parseState_parsesSchemaV2_healthNodesRoamingVpnAndDeviceExtras() {
    val json = """
      {
        "schema": 2,
        "version": "1.0.9",
        "ts": 1796800000,
        "you": {"ip": "192.168.2.50"},
        "router": {
          "model": "JioRouter AX6000",
          "firmware": "OpenWrt 24.10",
          "soc": "MT7986",
          "uptime_s": 3600,
          "cpu_pct": 14.5,
          "temp_c": 52.3,
          "kernel": "6.6.73",
          "hostname": "LookoutRouter",
          "mem_total_bytes": 524288000,
          "mem_avail_bytes": 262144000,
          "load1": 0.18,
          "conntrack": {"count": 420, "max": 16384}
        },
        "lan": {"segments": [{"role": "lan", "ip4": "192.168.2.1", "ifname": "br-lan"}]},
        "wan": {"ifname": "eth1", "ip4": "10.17.1.5", "peer": "10.17.1.1", "isp": "Excitel", "down_bps": 12000000, "up_bps": 3000000},
        "radios": [],
        "history": {"h1": {"d": [1.0, 2.0], "u": [0.5], "w": [0.1], "c": [10]}},
        "health": [
          {"id": "wan_drop", "level": "warn", "since": 1796799900, "text": "High packet loss on WAN", "action": "diagnostics"}
        ],
        "nodes": [
          {"id": "ap-study", "name": "Study AP", "ip": "192.168.2.2", "state": "online", "latency_ms": 2.4, "stations": 4, "model": "AX3000"}
        ],
        "roaming": [
          {"ts": 1796799950, "mac": "aa:bb:cc:dd:ee:01", "from": "Main", "to": "Study AP", "signal_dbm": -58}
        ],
        "vpn": {
          "supported": true,
          "conns": [
            {"id": "wg0", "name": "Home WireGuard", "kind": "wg", "server": "1.2.3.4:51820", "up": true, "enabled": true, "devices": 1}
          ]
        },
        "caps": {"dns_provider": true, "dns_provider_editable": true, "per_device_domains": true},
        "sync": {"on": true, "queued": 2, "last_ok": 1796799900},
        "devices": [
          {
            "mac": "aa:bb:cc:dd:ee:01",
            "ip4": "192.168.2.50",
            "host": "Pixel",
            "device_type": "phone",
            "private": true,
            "vpn": {"id": "wg0"},
            "link": {"type": "wifi", "band": "5", "signal_dbm": -55, "node": "ap-study"},
            "down_bps": 500000,
            "up_bps": 100000
          }
        ]
      }
    """.trimIndent()

    val state = LookoutJsonParser.parseState(json)
    assertEquals(52.3, state.router.tempC ?: 0.0, 0.01)
    assertEquals("LookoutRouter", state.router.hostname)
    assertEquals(1, state.health.size)
    assertEquals("High packet loss on WAN", state.health[0].text)
    assertEquals(1, state.nodes.size)
    assertEquals("Study AP", state.nodes[0].name)
    assertEquals(1, state.roaming.size)
    assertEquals("Study AP", state.roaming[0].toNode)
    assertEquals(-58, state.roaming[0].signalDbm)
    assertTrue(state.vpnSupported)
    assertEquals(1, state.vpn.size)
    assertEquals("Home WireGuard", state.vpn[0].name)
    assertTrue(state.syncOn)
    assertEquals(2, state.syncQueued)
    assertEquals("phone", state.devices[0].deviceType)
    assertTrue(state.devices[0].isPrivate)
    assertEquals("ap-study", state.devices[0].nodeId)
    assertEquals("wg0", state.devices[0].vpnId)
  }

  @Test
  fun parsePerf_channels_vpnPage_remote_sync_ota_work() {
    val perfJson = """
      {
        "ts": 1796800100,
        "cores": 4,
        "cpu_pct": 28.4,
        "load": [0.42, 0.31, 0.25],
        "temp_c": 54.0,
        "mem": {"total": 536870912, "avail": 268435456, "free": 100000000, "cache": 80000000, "files": 20000000, "services": 150000000, "core": 50000000},
        "groups": [
          {"id": "ads", "svc": "AdGuardHome", "cpu_pct": 12.1, "mem_b": 64000000, "n": 1, "top": [{"pid": 1420, "name": "AdGuardHome", "cpu_pct": 12.1, "mem_b": 64000000}]}
        ],
        "cpu_hist": [10.0, 15.0, 28.4]
      }
    """.trimIndent()
    val perf = LookoutJsonParser.parsePerf(perfJson)
    assertEquals(4, perf.cores)
    assertEquals(28.4, perf.cpuPct, 0.01)
    assertEquals("AdGuardHome", perf.groups[0].displayTitle)
    assertEquals(1420, perf.groups[0].top[0].pid)

    val chanJson = """
      {
        "can_change": true,
        "t": 1796800100,
        "radar_week": [{"t": 1796800050, "ch": 52}],
        "radios": [
          {
            "id": "phy1-ap0",
            "band": "5",
            "ssid": "JioRouter_5G",
            "channel": 36,
            "width_mhz": 80,
            "widths_mhz": [20, 40, 80],
            "busy": {"36": 12, "44": 48},
            "nets": [{"bssid": "11:22:33:44:55:66", "ssid": "Neighbor5G", "ch": 44, "width_mhz": 80, "signal_dbm": -62}]
          }
        ]
      }
    """.trimIndent()
    val channels = LookoutJsonParser.parseChannels(chanJson)
    assertTrue(channels.canChange)
    assertEquals(1, channels.radarEvents)
    assertEquals(36, channels.radios[0].channel)
    assertEquals(12, channels.radios[0].busy[36])
    assertEquals("Neighbor5G", channels.radios[0].nets[0].ssid)

    val vpnJson = """
      {
        "check": {"ok": true, "slots_free": 2},
        "tunnels": [{"dev": "wg0", "iface": "wg_home", "kind": "wireguard", "up": true, "ok": true}],
        "ts": {"state": "Running", "nodes": [{"id": "n1", "name": "us-exit", "ip": "100.64.0.9", "online": true, "active": false}]}
      }
    """.trimIndent()
    val vpn = LookoutJsonParser.parseVpnPage(vpnJson)
    assertTrue(vpn.ok)
    assertEquals("Running", vpn.tsState)
    assertEquals("wg0", vpn.tunnels[0].dev)
    assertEquals("us-exit", vpn.tsExitNodes[0].name)

    val remote = LookoutJsonParser.parseRemoteStatus("""{"tailscale": {"installed": true, "state": "Running", "url": "https://router.tailnet.ts.net"}}""")
    assertTrue(remote.tsInstalled && remote.tsConnected)

    val ota = LookoutJsonParser.parseRouterUpdate("""{"current": "1.0.8", "latest": "1.0.9", "newer": true, "status": "update_available", "install": {"can": true}}""")
    assertTrue(ota.newer && ota.canInstall)
  }

  @Test
  fun parseLatestApkRelease_skipsArchiveAndReleasesWithoutApk() {
    val releasesJson = """
      [
        {"tag_name": "apk-archive", "prerelease": true, "draft": false, "assets": [{"name": "old.apk", "browser_download_url": "https://example.com/old.apk", "size": 10}]},
        {"tag_name": "v1.1.3", "prerelease": false, "draft": false, "assets": [{"name": "lookout-jidu-ax6000.tgz", "browser_download_url": "https://example.com/router.tgz", "size": 20}]},
        {"tag_name": "v1.1.2", "prerelease": false, "draft": false, "body": "### What's New in v1.1.2\n- **Tailscale Fix**: Multi-socket serve.", "assets": [{"name": "lookout-jidu-v1.1.2.apk", "browser_download_url": "https://example.com/v1.1.2.apk", "size": 300}]}
      ]
    """.trimIndent()
    val picked = LookoutJsonParser.parseLatestApkRelease(releasesJson)
    assertEquals("1.1.2", picked?.version)
    assertEquals("https://example.com/v1.1.2.apk", picked?.apkUrl)
    assertEquals(300L, picked?.apkSizeBytes)
  }

  @Test
  fun parseState_parsesAdblockLeanPlusParameters() {
    val json = """
      {
        "schema": 2,
        "ts": 1796800100,
        "router": {"model": "JioRouter AX6000"},
        "wan": {"ifname": "pppoe-wan", "ip4": "10.0.0.2"},
        "devices": [],
        "adblock": {"on": true, "managed": true, "count": 1200000, "blocked_today": 420},
        "adblock_lean": {
          "installed": true,
          "version": "2026.12.08",
          "state": "active",
          "active": true,
          "paused": false,
          "busy": false,
          "engine": "abl-engine",
          "engine_running": true,
          "entries": 1200000,
          "allow_entries": 2,
          "allow": ["example.com", "cdn.test"],
          "lists_count": 5,
          "lists_failed": 0,
          "doh_block": true,
          "doh_block_available": true,
          "encrypted_dns": true,
          "encrypted_dns_available": true,
          "stats_mode": "counts",
          "stats_available": true,
          "persist": true,
          "upd_schedule": "0 5 * * *",
          "today": 420,
          "total": 3500,
          "allowed": 3080,
          "cached": 1200,
          "local_us": 180,
          "upstream_ms": 42,
          "in_use": true,
          "engine_rss_kb": 16384
        }
      }
    """.trimIndent()
    val state = LookoutJsonParser.parseState(json)
    val abl = state.adblockLean
    assertTrue(abl.installed)
    assertTrue(abl.active)
    assertTrue(abl.inUse)
    assertEquals("2026.12.08", abl.version)
    assertEquals("abl-engine", abl.engine)
    assertEquals(1200000, abl.entries)
    assertEquals(listOf("example.com", "cdn.test"), abl.allow)
    assertTrue(abl.dohBlock)
    assertTrue(abl.encryptedDns)
    assertEquals("counts", abl.statsMode)
    assertEquals(420, abl.today)
    assertEquals(3080, abl.allowed)
    assertEquals(180, abl.localUs)
    assertEquals(42, abl.upstreamMs)
    assertEquals(16384, abl.engineRssKb)
    assertEquals("adblock-lean-plus", state.activeAdEngine())
  }

  @Test
  fun activeAdEnginePrefersInUseOrRunningAdGuardOverInstalledAbl() {
    val agActiveJson = """
      {
        "schema": 2,
        "ts": 1796800200,
        "router": {"model": "JioRouter AX6000"},
        "wan": {"ifname": "pppoe-wan", "ip4": "10.0.0.2"},
        "devices": [],
        "adguard": {"installed": true, "running": true, "in_use": true},
        "adblock_lean": {"installed": true, "active": false, "in_use": false, "state": "stopped"}
      }
    """.trimIndent()
    val agState = LookoutJsonParser.parseState(agActiveJson)
    assertTrue(agState.adguard.inUse)
    assertEquals("adguard", agState.activeAdEngine())

    val ablActiveWithoutFlagJson = """
      {
        "schema": 2,
        "ts": 1796800300,
        "router": {"model": "JioRouter AX6000"},
        "wan": {"ifname": "pppoe-wan", "ip4": "10.0.0.2"},
        "devices": [],
        "adguard": {"installed": true, "running": false},
        "adblock_lean": {"installed": true, "active": true, "state": "active", "engine_running": true}
      }
    """.trimIndent()
    assertEquals("adblock-lean-plus", LookoutJsonParser.parseState(ablActiveWithoutFlagJson).activeAdEngine())
  }

  @Test
  fun parseStateReadsLanPorts() {
    val json = """
      {
        "schema": 2,
        "ts": 1796800400,
        "router": {"model": "JioRouter AX6000"},
        "wan": {"ifname": "pppoe-wan", "ip4": "10.0.0.2"},
        "lan": {"segments": [{"id": "lan", "role": "lan", "ifname": "br-lan", "ip4": "192.168.2.1"}], "ports": ["lan1", "lan2", "lan3", "lan4"]},
        "devices": [
          {"mac": "aa:bb:cc:dd:ee:01", "link": {"type": "wired", "port": "lan1"}},
          {"mac": "aa:bb:cc:dd:ee:02", "link": {"type": "wired", "port": "lan3"}}
        ]
      }
    """.trimIndent()
    val state = LookoutJsonParser.parseState(json)
    assertEquals(listOf("lan1", "lan2", "lan3", "lan4"), state.lanPorts)
    assertEquals("lan1", state.devices[0].port)
    assertEquals("lan3", state.devices[1].port)
  }
}
