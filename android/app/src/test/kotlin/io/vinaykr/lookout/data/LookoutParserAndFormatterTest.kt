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
}
