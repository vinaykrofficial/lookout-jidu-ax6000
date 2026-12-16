package io.vinaykr.lookout.data

import org.json.JSONArray
import org.json.JSONObject

object LookoutJsonParser {

  fun parseState(jsonStr: String): LookoutState {
    val root = JSONObject(jsonStr)
    if (root.optInt("schema", 0) == 2 || (root.has("history") && root.has("caps"))) {
      return parseStateV2(root)
    }
    val routerObj = root.optJSONObject("router") ?: JSONObject()
    val wanObj = root.optJSONObject("wan") ?: JSONObject()
    val histObj = root.optJSONObject("hist") ?: JSONObject()
    val dnsObj = root.optJSONObject("dns") ?: JSONObject()
    val syncObj = root.optJSONObject("sync") ?: JSONObject()
    val adblockObj = root.optJSONObject("adblock") ?: JSONObject()
    val adguardObj = root.optJSONObject("adguard") ?: JSONObject()
    val ablObj = root.optJSONObject("adblock_lean") ?: JSONObject()
    val retryObj = root.optJSONObject("retry") ?: JSONObject()

    return LookoutState(
      you = root.optStringOrNull("you"),
      version = root.optString("v", ""),
      ts = root.optLong("ts", System.currentTimeMillis() / 1000L),
      router = parseRouter(routerObj),
      wan = parseWan(wanObj),
      radios = parseRadios(root.optJSONArray("radios")),
      hist = parseHist(histObj),
      devices = parseDevices(root.optJSONArray("devices")),
      offline = parseOffline(root.optJSONArray("offline")),
      retry5 = retryObj.optIntList("5"),
      retry24 = retryObj.optIntList("2.4"),
      dns = DnsStats(
        today = dnsObj.optInt("today", 0),
        cached = dnsObj.optInt("cached", 0),
        fwd = dnsObj.optInt("fwd", 0),
        fail = dnsObj.optInt("fail", 0),
        apps = parseNamedCountArray(dnsObj.optJSONArray("apps")),
        logging = dnsObj.optBoolean("logging", false),
        adguard = dnsObj.optBoolean("adguard", false),
      ),
      feed = parseFeed(root.optJSONArray("feed")),
      syncOn = syncObj.optBoolean("on", false),
      adblock = parseAdblock(adblockObj),
      adguard = parseAdguard(adguardObj),
      adblockLean = parseAdblockLean(ablObj),
      days = root.optStringList("days"),
      events = parseEvents(root.optJSONArray("events")),
    )
  }

  private fun parseStateV2(root: JSONObject): LookoutState {
    val youObj = root.optJSONObject("you")
    val youIp = youObj?.optStringOrNull("ip") ?: root.optStringOrNull("you")
    val routerObj = root.optJSONObject("router") ?: JSONObject()
    val lanObj = root.optJSONObject("lan") ?: JSONObject()
    val segments = lanObj.optJSONArray("segments")
    var lanIp = "192.168.2.1"
    var lanIf = "br-lan"
    if (segments != null && segments.length() > 0) {
      var chosen = segments.optJSONObject(0)
      for (i in 0 until segments.length()) {
        val seg = segments.optJSONObject(i) ?: continue
        if (seg.optString("role") == "lan" && !seg.optStringOrNull("ip4").isNullOrBlank()) {
          chosen = seg; break
        }
      }
      lanIp = chosen?.optStringOrNull("ip4") ?: lanIp
      lanIf = chosen?.optStringOrNull("ifname") ?: lanIf
    }

    val ctObj = routerObj.optJSONObject("conntrack") ?: JSONObject()
    val storageArr = routerObj.optJSONArray("storage")
    var flash = StorageSpace(0L, 0L, 0L)
    var ram = StorageSpace(0L, 0L, 0L)
    if (storageArr != null) {
      for (i in 0 until storageArr.length()) {
        val st = storageArr.optJSONObject(i) ?: continue
        val tot = st.optLong("total_bytes", 0L) / 1024L
        val free = st.optLong("free_bytes", 0L) / 1024L
        val used = (st.optLong("used_bytes", (st.optLong("total_bytes", 0L) - st.optLong("free_bytes", 0L)).coerceAtLeast(0L))) / 1024L
        val sp = StorageSpace(usedKb = used, totalKb = tot, freeKb = free)
        when (st.optString("role")) {
          "data" -> flash = sp
          "run" -> ram = sp
        }
      }
    }
    val vendorObj = root.optJSONObject("vendor") ?: JSONObject()
    val sshObj = vendorObj.optJSONObject("ssh_guard") ?: JSONObject()
    val selfObj = routerObj.optJSONObject("self") ?: JSONObject()
    val loadVal = routerObj.optNullableDouble("load1")
    val routerInfo = RouterInfo(
      model = routerObj.optString("model", "OpenWrt Router"),
      fw = routerObj.optString("firmware", ""),
      soc = routerObj.optString("soc", ""),
      uptime = routerObj.optLong("uptime_s", 0L),
      cpu = routerObj.optDouble("cpu_pct", 0.0).orZero(),
      memTotalKb = routerObj.optLong("mem_total_bytes", 0L) / 1024L,
      memAvailKb = routerObj.optLong("mem_avail_bytes", 0L) / 1024L,
      load = loadVal?.let { String.format(java.util.Locale.US, "%.2f", it) } ?: "0.00",
      conntrack = ctObj.optInt("count", 0),
      conntrackMax = ctObj.optInt("max", 0),
      lanIp = lanIp,
      lanIf = lanIf,
      port = 8080,
      cpuHist = routerObj.optDoubleList("cpu_hist"),
      memHist = routerObj.optDoubleList("mem_hist"),
      flash = flash,
      ramdisk = ram,
      ssh = SshInfo(
        ok = sshObj.optBoolean("ok", false),
        port = sshObj.optInt("port", 22),
        listening = sshObj.optBoolean("listening", false),
        iface = sshObj.optString("iface", "LAN"),
      ),
      nd = LookoutFootprint(
        dataKb = selfObj.optLong("data_bytes", 0L) / 1024L,
        httpdKb = selfObj.optLong("httpd_rss_bytes", 0L) / 1024L,
        tmpKb = selfObj.optLong("run_bytes", 0L) / 1024L,
        collectorKb = selfObj.optLong("collector_rss_bytes", 0L) / 1024L,
      ),
      tempC = routerObj.optNullableDouble("temp_c"),
      kernel = routerObj.optString("kernel", ""),
      hostname = routerObj.optString("hostname", ""),
    )

    val wanObj = root.optJSONObject("wan") ?: JSONObject()
    val latObj = wanObj.optJSONObject("latency_ms") ?: JSONObject()
    val wanInfo = WanInfo(
      ifname = wanObj.optString("ifname", "wan"),
      ip = wanObj.optString("ip4", ""),
      peer = wanObj.optString("peer", ""),
      isp = wanObj.optString("isp", "").ifBlank { wanObj.optString("isp_org", "") },
      ispOrg = wanObj.optString("isp_org", ""),
      downBps = wanObj.optDouble("down_bps", 0.0).orZero(),
      upBps = wanObj.optDouble("up_bps", 0.0).orZero(),
      todayRx = wanObj.optLong("today_rx_bytes", 0L),
      todayTx = wanObj.optLong("today_tx_bytes", 0L),
      spark = wanObj.optDoubleList("spark_down_mbps"),
      latCf = latObj.optNullableDouble("cloudflare"),
      latG = latObj.optNullableDouble("google"),
      latIsp = latObj.optNullableDouble("isp"),
    )

    val radiosArr = root.optJSONArray("radios")
    val radios = if (radiosArr != null) {
      List(radiosArr.length()) { idx ->
        val r = radiosArr.optJSONObject(idx) ?: JSONObject()
        val bss = r.optJSONArray("bss")
        var primarySsid = ""
        var primaryIf = r.optString("id", "")
        if (bss != null && bss.length() > 0) {
          val b0 = bss.optJSONObject(0)
          primaryIf = b0?.optString("ifname", primaryIf) ?: primaryIf
          for (j in 0 until bss.length()) {
            val bj = bss.optJSONObject(j) ?: continue
            val s = bj.optString("ssid", "")
            if (s.isNotBlank() && !bj.optBoolean("hidden", false)) { primarySsid = s; break }
          }
          if (primarySsid.isBlank()) primarySsid = b0?.optString("ssid", "") ?: ""
        }
        RadioInfo(
          ifname = primaryIf,
          ssid = primarySsid,
          channel = r.optInt("channel", 0),
          band = r.optString("band", "5"),
          width = r.optInt("width_mhz", 0),
          txPower = r.optInt("txpower_dbm", 0),
        )
      }
    } else emptyList()

    val histObj = root.optJSONObject("history") ?: JSONObject()
    fun v2Series(key: String): HistorySeries {
      val b = histObj.optJSONObject(key) ?: JSONObject()
      return HistorySeries(
        down = b.optDoubleList("d"),
        up = b.optDoubleList("u"),
        wifi = b.optDoubleList("w"),
        conn = b.optIntList("c"),
      )
    }
    val totObj = histObj.optJSONObject("totals") ?: JSONObject()
    val totals = buildMap {
      totObj.keys().forEach { k ->
        val t = totObj.optJSONObject(k) ?: return@forEach
        put(k, BucketTotal(rx = t.optLong("rx_bytes", 0L), tx = t.optLong("tx_bytes", 0L), wifi = t.optLong("wifi_bytes", 0L), spanSec = t.optLong("span_s", 0L)))
      }
    }
    val histData = HistoryData(v2Series("h1"), v2Series("d1"), v2Series("w1"), v2Series("m1"), totals)

    val devsArr = root.optJSONArray("devices")
    val devices = if (devsArr != null) {
      List(devsArr.length()) { i ->
        val o = devsArr.optJSONObject(i) ?: JSONObject()
        val l = o.optJSONObject("link") ?: JSONObject()
        val lType = l.optString("type", "wifi")
        val dn = o.optJSONObject("dns") ?: JSONObject()
        val uObj = o.optJSONObject("using") ?: JSONObject()
        val flowsArr = o.optJSONArray("flows")
        val flows = if (flowsArr != null) {
          List(flowsArr.length()) { j ->
            val f = flowsArr.optJSONArray(j)
            DeviceFlow(f?.optString(0, "") ?: "", f?.optString(1, "") ?: "", f?.optInt(2, 0) ?: 0, f?.optLong(3, 0L) ?: 0L)
          }
        } else emptyList()
        val uAppsArr = uObj.optJSONArray("apps")
        val uApps = if (uAppsArr != null) {
          List(uAppsArr.length()) { j ->
            val a = uAppsArr.optJSONArray(j)
            UsingApp(a?.optString(0, "") ?: "", a?.optInt(1, 0) ?: 0, a?.optLong(2, 0L) ?: 0L, a?.optLong(3, 0L) ?: 0L)
          }
        } else emptyList()
        val md = o.optJSONObject("mdns")?.let { m ->
          DeviceMdns(model = m.optStringOrNull("model"), manufacturer = m.optStringOrNull("maker"), services = m.optStringList("services"), routerBehind = null)
        }
        val txBps = l.optNullableDouble("tx_rate_bps")
        val rxBps = l.optNullableDouble("rx_rate_bps")
        DeviceInfo(
          mac = o.optString("mac", ""),
          ip = o.optString("ip4", ""),
          host = o.optStringOrNull("host"),
          name = o.optStringOrNull("name"),
          band = l.optStringOrNull("band"),
          wired = lType == "wired",
          port = l.optStringOrNull("port"),
          channel = if (l.has("channel") && !l.isNull("channel")) l.optInt("channel") else null,
          ssid = l.optStringOrNull("ssid"),
          sig = if (l.has("signal_dbm") && !l.isNull("signal_dbm")) l.optInt("signal_dbm") else null,
          linkTx = txBps?.let { it / 1e6 },
          linkRx = rxBps?.let { it / 1e6 },
          inactiveMs = l.optLong("inactive_ms", 0L),
          conn = l.optInt("connected_s", 0),
          downBps = o.optDouble("down_bps", 0.0).orZero(),
          upBps = o.optDouble("up_bps", 0.0).orZero(),
          retry = l.optInt("retry_pct", 0),
          spark = o.optDoubleList("spark_down_mbps"),
          act = o.optDoubleList("act"),
          sigh = o.optIntList("sig_hist"),
          firstSeen = o.optLong("first_seen", 0L),
          blocked = o.optBoolean("blocked", false),
          blkCount = dn.optInt("blocked_today", 0),
          doms = parseNamedCountArray(dn.optJSONArray("domains")),
          apps = parseNamedCountArray(dn.optJSONArray("apps")),
          flows = flows,
          using = UsingNow(
            apps = uApps,
            ips = uObj.optInt("ips", 0),
            sites = parseSitesList(uObj.optJSONArray("sites")),
            p2p = uObj.optInt("p2p", 0),
            cast = uObj.optJSONObject("cast")?.optStringOrNull("from"),
            castTo = uObj.optJSONObject("castto")?.optStringOrNull("to"),
          ),
          md = md,
          deviceType = o.optStringOrNull("device_type"),
          isPrivate = o.optBoolean("private", false),
          nodeId = l.optStringOrNull("node"),
          vpnId = o.optJSONObject("vpn")?.optStringOrNull("id"),
        )
      }
    } else emptyList()

    val offArr = root.optJSONArray("offline")
    val offline = if (offArr != null) {
      List(offArr.length()) { i ->
        val o = offArr.optJSONObject(i) ?: JSONObject()
        val md = o.optJSONObject("mdns")?.let { m ->
          DeviceMdns(model = m.optStringOrNull("model"), manufacturer = m.optStringOrNull("maker"), services = m.optStringList("services"), routerBehind = null)
        }
        OfflineDevice(
          mac = o.optString("mac", ""),
          lastSeen = o.optLong("last_seen", 0L),
          name = o.optStringOrNull("name"),
          host = o.optStringOrNull("host"),
          ip = o.optStringOrNull("ip4"),
          blocked = o.optBoolean("blocked", false),
          md = md,
        )
      }
    } else emptyList()

    val whObj = root.optJSONObject("wifi_health") ?: JSONObject()
    val rhObj = whObj.optJSONObject("retry_hist") ?: JSONObject()
    val dnsObj = root.optJSONObject("dns") ?: JSONObject()
    val dnsToday = dnsObj.optJSONObject("today") ?: JSONObject()
    val dnsUp = dnsObj.optJSONObject("upstream")
    val abObj = root.optJSONObject("adblock") ?: JSONObject()
    val agObj = root.optJSONObject("adguard") ?: JSONObject()
    val ablObj = root.optJSONObject("adblock_lean") ?: JSONObject()
    val syncObj = root.optJSONObject("sync") ?: JSONObject()
    val featObj = root.optJSONObject("features") ?: JSONObject()
    val setupObj = root.optJSONObject("setup") ?: JSONObject()
    val capsObj = root.optJSONObject("caps") ?: JSONObject()

    val healthArr = root.optJSONArray("health")
    val healthList = if (healthArr != null) {
      List(healthArr.length()) { i ->
        val h = healthArr.optJSONObject(i) ?: JSONObject()
        HealthWarning(
          id = h.optString("id", ""),
          level = h.optString("level", "warn"),
          since = h.optLong("since", 0L),
          text = h.optString("text", ""),
          action = h.optStringOrNull("action"),
        )
      }.filter { it.text.isNotBlank() }
    } else emptyList()

    val nodesArr = root.optJSONArray("nodes")
    val nodes = if (nodesArr != null) {
      List(nodesArr.length()) { i ->
        val n = nodesArr.optJSONObject(i) ?: JSONObject()
        AccessPointNode(
          id = n.optString("id", ""),
          name = n.optString("name", n.optString("id", "AP")),
          ip = n.optStringOrNull("ip"),
          mac = n.optStringOrNull("mac"),
          state = n.optString("state", "ok"),
          latencyMs = n.optNullableDouble("latency_ms"),
          lastOk = n.optLong("last_ok", 0L),
          stations = if (n.has("stations") && !n.isNull("stations")) n.optInt("stations") else null,
          model = n.optStringOrNull("model"),
        )
      }.filter { it.id.isNotBlank() }
    } else emptyList()

    val roamArr = root.optJSONArray("roaming")
    val roaming = if (roamArr != null) {
      List(roamArr.length()) { i ->
        val r = roamArr.optJSONObject(i) ?: JSONObject()
        RoamingEvent(
          ts = r.optLong("ts", 0L),
          mac = r.optString("mac", ""),
          fromNode = r.optStringOrNull("from"),
          toNode = r.optStringOrNull("to"),
          signalDbm = if (r.has("signal_dbm") && !r.isNull("signal_dbm")) r.optInt("signal_dbm") else null,
        )
      }
    } else emptyList()

    val vpnObj = root.optJSONObject("vpn")
    val vpnConnsArr = vpnObj?.optJSONArray("conns")
    val vpnConns = if (vpnConnsArr != null) {
      List(vpnConnsArr.length()) { i ->
        val c = vpnConnsArr.optJSONObject(i) ?: JSONObject()
        VpnConfigConn(
          id = c.optString("id", ""),
          name = c.optString("name", c.optString("id", "VPN")),
          kind = c.optString("kind", "wg"),
          server = c.optStringOrNull("server"),
          up = c.optBoolean("up", false),
          enabled = c.optBoolean("enabled", true),
          devicesCount = c.optInt("devices", c.optJSONArray("macs")?.length() ?: 0),
        )
      }
    } else emptyList()

    return LookoutState(
      you = youIp,
      version = root.optString("version", ""),
      ts = root.optLong("ts", System.currentTimeMillis() / 1000L),
      router = routerInfo,
      wan = wanInfo,
      radios = radios,
      hist = histData,
      devices = devices,
      offline = offline,
      retry5 = rhObj.optIntList("5"),
      retry24 = rhObj.optIntList("2.4"),
      dns = DnsStats(
        today = dnsToday.optInt("queries", 0),
        cached = dnsToday.optInt("cached", 0),
        fwd = dnsToday.optInt("forwarded", 0),
        fail = dnsToday.optInt("failed", 0),
        apps = parseNamedCountArray(dnsObj.optJSONArray("apps")),
        logging = dnsObj.optBoolean("logging", false),
        adguard = abObj.optString("engine") == "adguard" || agObj.optBoolean("installed", false),
      ),
      feed = parseFeed(root.optJSONArray("feed")),
      syncOn = syncObj.optBoolean("on", false),
      adblock = AdblockState(
        on = abObj.optBoolean("on", false),
        busy = abObj.optBoolean("busy", false),
        count = abObj.optInt("count", 0),
        updated = abObj.optLong("updated", 0L),
        today = abObj.optInt("blocked_today", 0),
        top = parseNamedCountArray(abObj.optJSONArray("top")),
        allow = abObj.optStringList("allow"),
        msg = abObj.optStringOrNull("msg"),
      ),
      adguard = parseAdguard(agObj),
      adblockLean = parseAdblockLean(ablObj),
      days = root.optStringList("days"),
      events = parseEvents(root.optJSONArray("events")),
      health = healthList,
      nodes = nodes,
      roaming = roaming,
      vpn = vpnConns,
      vpnSupported = capsObj.optJSONObject("vpn")?.optBoolean("ok", false) ?: (vpnObj != null),
      syncQueued = syncObj.optInt("queued", 0),
      syncLastOk = syncObj.optLong("last_ok", 0L),
      syncErr = syncObj.optStringOrNull("err"),
      dnsUpstream = dnsUp?.optStringOrNull("provider"),
      dnsUpstreamEditable = dnsUp?.optBoolean("editable", false) ?: false,
      perDeviceDomains = featObj.optBoolean("per_device_domains", true),
      isApMode = setupObj.optString("topology") == "ap",
      lanPorts = lanObj.optStringList("ports"),
    )
  }

  private fun parseRouter(o: JSONObject): RouterInfo {
    val flashObj = o.optJSONObject("flash") ?: JSONObject()
    val ramObj = o.optJSONObject("ramdisk") ?: JSONObject()
    val sshObj = o.optJSONObject("ssh") ?: JSONObject()
    val ndObj = o.optJSONObject("nd") ?: JSONObject()
    return RouterInfo(
      model = o.optString("model", "OpenWrt Router"),
      fw = o.optString("fw", ""),
      soc = o.optString("soc", ""),
      uptime = o.optLong("uptime", 0L),
      cpu = o.optDouble("cpu", 0.0).takeIf { !it.isNaN() } ?: 0.0,
      memTotalKb = o.optLong("mem_total", 0L),
      memAvailKb = o.optLong("mem_avail", 0L),
      load = o.optString("load", "0.00"),
      conntrack = o.optInt("conntrack", 0),
      conntrackMax = o.optInt("conntrack_max", 0),
      lanIp = o.optString("lan_ip", "192.168.2.1"),
      lanIf = o.optString("lan_if", "br-lan"),
      port = o.optInt("port", 8080),
      cpuHist = o.optDoubleList("cpu_hist"),
      memHist = o.optDoubleList("mem_hist"),
      flash = StorageSpace(
        usedKb = flashObj.optLong("used", 0L),
        totalKb = flashObj.optLong("total", 0L),
        freeKb = flashObj.optLong("free", 0L),
      ),
      ramdisk = StorageSpace(
        usedKb = ramObj.optLong("used", 0L),
        totalKb = ramObj.optLong("total", 0L),
        freeKb = ramObj.optLong("free", 0L),
      ),
      ssh = SshInfo(
        ok = sshObj.optBoolean("ok", false),
        port = sshObj.optInt("port", 22),
        listening = sshObj.optBoolean("listening", false),
        iface = sshObj.optString("iface", "LAN"),
      ),
      nd = LookoutFootprint(
        dataKb = ndObj.optLong("data_kb", 0L),
        httpdKb = ndObj.optLong("httpd_kb", 0L),
        tmpKb = ndObj.optLong("tmp_kb", 0L),
        collectorKb = ndObj.optLong("collector_kb", 0L),
      ),
    )
  }

  private fun parseWan(o: JSONObject): WanInfo {
    val lat = o.optJSONObject("lat") ?: JSONObject()
    return WanInfo(
      ifname = o.optString("ifname", "wan"),
      ip = o.optString("ip", ""),
      peer = o.optString("peer", ""),
      isp = o.optString("isp", ""),
      ispOrg = o.optString("isp_org", ""),
      downBps = o.optDouble("down", 0.0).orZero(),
      upBps = o.optDouble("up", 0.0).orZero(),
      todayRx = o.optLong("today_rx", 0L),
      todayTx = o.optLong("today_tx", 0L),
      spark = o.optDoubleList("spark"),
      latCf = lat.optNullableDouble("cf"),
      latG = lat.optNullableDouble("g"),
      latIsp = lat.optNullableDouble("isp"),
    )
  }

  private fun parseRadios(arr: JSONArray?): List<RadioInfo> {
    if (arr == null) return emptyList()
    return List(arr.length()) { idx ->
      val o = arr.optJSONObject(idx) ?: JSONObject()
      val bandRaw = o.opt("band")
      val band = when (bandRaw) {
        is Number -> if (bandRaw.toDouble() == 5.0) "5" else "2.4"
        is String -> bandRaw
        else -> "5"
      }
      RadioInfo(
        ifname = o.optString("ifname", ""),
        ssid = o.optString("ssid", ""),
        channel = o.optInt("channel", 0),
        band = band,
        width = o.optInt("width", 0),
        txPower = o.optInt("txpower", 0),
      )
    }
  }

  private fun parseHist(o: JSONObject): HistoryData {
    fun series(key: String): HistorySeries {
      val b = o.optJSONObject(key) ?: JSONObject()
      return HistorySeries(
        down = b.optDoubleList("d"),
        up = b.optDoubleList("u"),
        wifi = b.optDoubleList("w"),
        conn = b.optIntList("c"),
      )
    }

    val totObj = o.optJSONObject("tot") ?: JSONObject()
    val totals = buildMap {
      totObj.keys().forEach { k ->
        val t = totObj.optJSONObject(k) ?: return@forEach
        put(
          k,
          BucketTotal(
            rx = t.optLong("rx", 0L),
            tx = t.optLong("tx", 0L),
            wifi = t.optLong("w", 0L),
            spanSec = t.optLong("span", 0L),
          ),
        )
      }
    }
    return HistoryData(
      h1 = series("h1"),
      d1 = series("d1"),
      w1 = series("w1"),
      m1 = series("m1"),
      totals = totals,
    )
  }

  private fun parseDevices(arr: JSONArray?): List<DeviceInfo> {
    if (arr == null) return emptyList()
    return List(arr.length()) { i ->
      val o = arr.optJSONObject(i) ?: JSONObject()
      val bandVal = o.opt("band")
      val bandStr = when (bandVal) {
        is Number -> if (bandVal.toDouble() == 5.0) "5" else "2.4"
        is String -> bandVal.takeIf { it.isNotBlank() && it != "null" }
        else -> null
      }
      val flowsArr = o.optJSONArray("flows")
      val flows = if (flowsArr != null) {
        List(flowsArr.length()) { j ->
          val f = flowsArr.optJSONArray(j)
          DeviceFlow(
            dstIp = f?.optString(0, "") ?: "",
            proto = f?.optString(1, "") ?: "",
            dport = f?.optInt(2, 0) ?: 0,
            bytes = f?.optLong(3, 0L) ?: 0L,
          )
        }
      } else {
        emptyList()
      }
      val usingObj = o.optJSONObject("using") ?: JSONObject()
      val usingAppsArr = usingObj.optJSONArray("apps")
      val usingApps = if (usingAppsArr != null) {
        List(usingAppsArr.length()) { j ->
          val a = usingAppsArr.optJSONArray(j)
          UsingApp(
            name = a?.optString(0, "") ?: "",
            flag = a?.optInt(1, 0) ?: 0,
            ts = a?.optLong(2, 0L) ?: 0L,
            bytes = a?.optLong(3, 0L) ?: 0L,
          )
        }
      } else {
        emptyList()
      }
      DeviceInfo(
        mac = o.optString("mac", ""),
        ip = o.optString("ip", ""),
        host = o.optStringOrNull("host"),
        name = o.optStringOrNull("name"),
        band = bandStr,
        wired = o.optBoolean("wired", false),
        port = o.optStringOrNull("port"),
        channel = if (o.has("channel") && !o.isNull("channel")) o.optInt("channel") else null,
        ssid = o.optStringOrNull("ssid"),
        sig = if (o.has("sig") && !o.isNull("sig")) o.optInt("sig") else null,
        linkTx = o.optNullableDouble("link_tx"),
        linkRx = o.optNullableDouble("link_rx"),
        inactiveMs = o.optLong("inactive", 0L),
        conn = o.optInt("conn", 0),
        downBps = o.optDouble("down", 0.0).orZero(),
        upBps = o.optDouble("up", 0.0).orZero(),
        retry = o.optInt("retry", 0),
        spark = o.optDoubleList("spark"),
        act = o.optDoubleList("act"),
        sigh = o.optIntList("sigh"),
        firstSeen = o.optLong("first", 0L),
        blocked = o.optBoolean("blocked", false),
        blkCount = o.optInt("blk", 0),
        doms = parseNamedCountArray(o.optJSONArray("doms")),
        apps = parseNamedCountArray(o.optJSONArray("apps")),
        flows = flows,
        using = UsingNow(
          apps = usingApps,
          ips = usingObj.optInt("ips", 0),
          sites = parseSitesList(usingObj.optJSONArray("sites")),
          p2p = usingObj.optInt("p2p", 0),
          cast = usingObj.optStringOrNull("cast"),
          castTo = usingObj.optStringOrNull("castto"),
        ),
        md = parseMdns(o.optJSONObject("md")),
      )
    }
  }

  private fun parseOffline(arr: JSONArray?): List<OfflineDevice> {
    if (arr == null) return emptyList()
    return List(arr.length()) { i ->
      val o = arr.optJSONObject(i) ?: JSONObject()
      OfflineDevice(
        mac = o.optString("mac", ""),
        lastSeen = o.optLong("last", 0L),
        name = o.optStringOrNull("name"),
        host = o.optStringOrNull("host"),
        ip = o.optStringOrNull("ip"),
        blocked = o.optBoolean("blocked", false),
        md = parseMdns(o.optJSONObject("md")),
      )
    }
  }

  private fun parseMdns(o: JSONObject?): DeviceMdns? {
    if (o == null) return null
    return DeviceMdns(
      model = o.optStringOrNull("m"),
      manufacturer = o.optStringOrNull("mf"),
      services = o.optStringList("s"),
      routerBehind = o.optStringOrNull("via"),
    )
  }

  private fun parseFeed(arr: JSONArray?): List<FeedEntry> {
    if (arr == null) return emptyList()
    return List(arr.length()) { i ->
      val f = arr.optJSONArray(i)
      FeedEntry(
        ts = f?.optLong(0, 0L) ?: 0L,
        srcIp = f?.optString(1, "") ?: "",
        dstIp = f?.optString(2, "") ?: "",
        proto = f?.optString(3, "") ?: "",
        dport = f?.optInt(4, 0) ?: 0,
        bytes = f?.optLong(5, 0L) ?: 0L,
      )
    }
  }

  private fun parseAdblock(o: JSONObject): AdblockState {
    return AdblockState(
      on = o.optBoolean("on", false),
      busy = o.optBoolean("busy", false),
      count = o.optInt("count", 0),
      updated = o.optLong("updated", 0L),
      today = o.optInt("today", 0),
      top = parseNamedCountArray(o.optJSONArray("top")),
      allow = o.optStringList("allow"),
      msg = o.optStringOrNull("msg"),
    )
  }

  private fun parseAdguard(o: JSONObject): AdguardState {
    return AdguardState(
      installed = o.optBoolean("installed", false),
      inUse = o.optBoolean("in_use", false),
      running = o.optBoolean("running", false),
      enabled = o.optBoolean("enabled", false),
      webPort = o.optInt("web_port", 3000),
      dnsPort = o.optInt("dns_port", 53),
      mode = o.optString("mode", ""),
      protection = o.optBoolean("protection", false),
      filtering = o.optBoolean("filtering", false),
      safebrowsing = o.optBoolean("safebrowsing", false),
      parental = o.optBoolean("parental", false),
      safesearch = o.optBoolean("safesearch", false),
      querylog = o.optBoolean("querylog", false),
      cacheMb = o.optInt("cache_mb", 4),
      filtersCount = o.optInt("filters_count", 0),
      upstreams = o.optStringList("upstreams"),
      doh = o.optBoolean("doh", false),
      today = o.optInt("today", 0),
      total = o.optInt("total", 0),
      cached = o.optInt("cached", 0),
      fwd = o.optInt("fwd", 0),
      top = parseNamedCountArray(o.optJSONArray("top")),
    )
  }

  private fun parseAdblockLean(o: JSONObject): AdblockLeanState {
    val listsArr = o.optJSONArray("lists")
    val lists = if (listsArr != null) {
      List(listsArr.length()) { i ->
        val it = listsArr.optJSONObject(i) ?: JSONObject()
        AdblockLeanListItem(
          name = it.optString("name", it.optString("source", "")),
          source = it.optString("source", ""),
          format = it.optString("format", "raw"),
          enabled = it.optBoolean("enabled", true),
          ok = if (it.has("ok") && !it.isNull("ok")) it.optBoolean("ok") else null,
          reason = it.optStringOrNull("reason"),
          lines = it.optInt("lines", 0),
        )
      }
    } else emptyList()
    val upArr = o.optJSONArray("upstreams")
    val ups = if (upArr != null) {
      List(upArr.length()) { i ->
        val u = upArr.optJSONObject(i) ?: JSONObject()
        AdblockLeanUpstream(
          addr = u.optString("addr", ""),
          ms = u.optInt("ms", 0),
          sent = u.optInt("sent", 0),
          failed = u.optInt("failed", 0),
        )
      }
    } else emptyList()
    return AdblockLeanState(
      installed = o.optBoolean("installed", false),
      inUse = o.optBoolean("in_use", false),
      version = o.optString("version", ""),
      blockset = o.optString("blockset", "01"),
      state = o.optString("state", "stopped"),
      active = o.optBoolean("active", false),
      paused = o.optBoolean("paused", false),
      busy = o.optBoolean("busy", false),
      busyAction = o.optStringOrNull("busy_action"),
      bootEnabled = o.optBoolean("boot_enabled", false),
      earlyBoot = o.optBoolean("early_boot", false),
      engine = o.optString("engine", "abl-engine"),
      engineRunning = o.optBoolean("engine_running", false),
      entries = o.optInt("entries", 0),
      allowEntries = o.optInt("allow_entries", 0),
      localBlockEntries = o.optInt("local_block_entries", 0),
      allow = o.optStringList("allow"),
      listsCount = o.optInt("lists_count", 0),
      listsFailed = o.optInt("lists_failed", 0),
      lists = lists,
      whitelistMode = o.optBoolean("whitelist_mode", false),
      deduplication = o.optBoolean("deduplication", true),
      persist = o.optBoolean("persist", false),
      updSchedule = o.optString("upd_schedule", "disable"),
      updated = o.optLong("updated", 0L),
      lastDuration = o.optStringOrNull("last_duration"),
      runOk = if (o.has("run_ok") && !o.isNull("run_ok")) o.optBoolean("run_ok") else null,
      dohBlock = o.optBoolean("doh_block", false),
      dohBlockAvailable = o.optBoolean("doh_block_available", false),
      encryptedDns = o.optBoolean("encrypted_dns", false),
      encryptedDnsInstalled = o.optBoolean("encrypted_dns_installed", false),
      encryptedDnsAvailable = o.optBoolean("encrypted_dns_available", false),
      statsMode = o.optString("stats_mode", "off"),
      statsStopped = o.optStringOrNull("stats_stopped"),
      statsAvailable = o.optBoolean("stats_available", false),
      today = if (o.has("today") && !o.isNull("today")) o.optInt("today") else null,
      total = if (o.has("total") && !o.isNull("total")) o.optInt("total") else null,
      allowed = if (o.has("allowed") && !o.isNull("allowed")) o.optInt("allowed") else null,
      cached = if (o.has("cached") && !o.isNull("cached")) o.optInt("cached") else null,
      fwd = if (o.has("fwd") && !o.isNull("fwd")) o.optInt("fwd") else null,
      localUs = if (o.has("local_us") && !o.isNull("local_us")) o.optInt("local_us") else null,
      upstreamMs = if (o.has("upstream_ms") && !o.isNull("upstream_ms")) o.optInt("upstream_ms") else null,
      top = parseNamedCountArray(o.optJSONArray("top")),
      topClients = parseNamedCountArray(o.optJSONArray("top_clients")),
      upstreams = ups,
      engineRssKb = o.optInt("engine_rss_kb", 0),
      dnsmasqRssKb = o.optInt("dnsmasq_rss_kb", 0),
      dohRssKb = o.optInt("doh_rss_kb", 0),
      blocksetKb = o.optInt("blockset_kb", 0),
    )
  }

  private fun parseEvents(arr: JSONArray?): List<EventEntry> {
    if (arr == null) return emptyList()
    return List(arr.length()) { i ->
      val e = arr.optJSONArray(i)
      EventEntry(
        ts = e?.optLong(0, 0L) ?: 0L,
        mac = e?.optString(1)?.takeIf { it.isNotBlank() && it != "null" },
        kind = e?.optString(2, "info") ?: "info",
        text = e?.optString(3, "") ?: "",
      )
    }
  }

  fun parseDay(jsonStr: String): DayUsage {
    val o = JSONObject(jsonStr)
    val devObj = o.optJSONObject("dev") ?: JSONObject()
    val devices = buildList {
      devObj.keys().forEach { mac ->
        val d = devObj.optJSONObject(mac) ?: return@forEach
        add(
          DayDeviceEntry(
            mac = mac,
            bytes = d.optLong("b", 0L),
            queries = d.optInt("q", 0),
            topDoms = parseMapCounts(d.optJSONObject("dom")).sortedByDescending { it.count }.take(12),
            topApps = parseMapCounts(d.optJSONObject("app")).sortedByDescending { it.count }.take(10),
          ),
        )
      }
    }.sortedByDescending { it.bytes }
    return DayUsage(
      day = o.optString("day", ""),
      rx = o.optLong("rx", 0L),
      tx = o.optLong("tx", 0L),
      dns = o.optInt("dns", 0),
      blocked = o.optInt("blocked", 0),
      devices = devices,
    )
  }

  fun parseInsights(jsonStr: String): InsightsData {
    val o = JSONObject(jsonStr)
    val daysObj = o.optJSONObject("days") ?: JSONObject()
    val days = daysObj.keys().asSequence().toList().sorted().map { date ->
      val d = daysObj.optJSONObject(date) ?: JSONObject()
      val geoObj = d.optJSONObject("geo") ?: JSONObject()
      val ownersMap = mutableMapOf<String, Long>()
      val dgObj = geoObj.optJSONObject("dg") ?: JSONObject()
      dgObj.keys().forEach { mac ->
        val devGeo = dgObj.optJSONObject(mac) ?: return@forEach
        val oMap = devGeo.optJSONObject("o") ?: return@forEach
        oMap.keys().forEach { owner ->
          ownersMap[owner] = (ownersMap[owner] ?: 0L) + oMap.optLong(owner, 0L)
        }
      }
      var devTotal = 0L
      val devObj = d.optJSONObject("dev") ?: JSONObject()
      devObj.keys().forEach { mac ->
        val dv = devObj.optJSONObject(mac) ?: return@forEach
        val hArr = dv.optJSONArray("h")
        if (hArr != null) {
          for (i in 0 until hArr.length()) devTotal += hArr.optLong(i, 0L)
        }
      }
      val caObj = geoObj.optJSONObject("ca")
      val caMap = buildMap<String, Map<String, Long>> {
        caObj?.keys()?.forEach { cc ->
          put(cc, parseLongMap(caObj.optJSONObject(cc)))
        }
      }
      val directOwners = parseLongMap(geoObj.optJSONObject("o"))
      val mergedOwners = if (directOwners.isNotEmpty()) directOwners else ownersMap
      InsightDay(
        date = date,
        pingAvg = d.optDoubleList("p"),
        pingSamples = d.optIntList("pn"),
        pingLoss = d.optIntList("pl"),
        rxBytes = d.optLong("rx", 0L),
        hourlyBytesTotal = devTotal,
        geoCountries = parseLongMap(geoObj.optJSONObject("c")),
        geoOwners = mergedOwners,
        geoSources = parseLongMap(geoObj.optJSONObject("sr")),
        geoAppsByCountry = caMap,
        insideIspBytes = geoObj.optLong("ai", 0L),
      )
    }

    val outArr = o.optJSONArray("out")
    val outages = if (outArr != null) {
      List(outArr.length()) { i ->
        val row = outArr.optJSONArray(i)
        OutageEntry(
          start = row?.optLong(0, 0L) ?: 0L,
          end = row?.optLong(1, 0L) ?: 0L,
          kind = row?.optString(2, "out") ?: "out",
          how = row?.optString(3, "") ?: "",
        )
      }
    } else {
      emptyList()
    }

    val nowObj = o.optJSONObject("now")
    val nowGeo = nowObj?.let { nw ->
      val topArr = nw.optJSONArray("top")
      val topList = if (topArr != null) {
        List(topArr.length()) { i ->
          val t = topArr.optJSONObject(i) ?: JSONObject()
          GeoTopProbe(
            ip = t.optString("d", ""),
            bytes = t.optLong("s", 0L),
            country = t.optString("cc", "?"),
            owner = t.optStringOrNull("o"),
            ms = if (t.has("ms") && !t.isNull("ms")) t.optInt("ms") else null,
            how = t.optString("h", ""),
          )
        }
      } else {
        emptyList()
      }
      GeoNow(
        countries = parseLongMap(nw.optJSONObject("c")),
        owners = parseLongMap(nw.optJSONObject("o")),
        insideIspBytes = nw.optLong("ai", 0L),
        top = topList,
      )
    }

    val pqObj = o.optJSONObject("pq")
    val pq = pqObj?.let {
      ProbeQueue(
        todo = it.optInt("todo", 0),
        done = it.optInt("done", 0),
        t = it.optLong("t", 0L),
        t0 = it.optLong("t0", 0L),
      )
    }

    return InsightsData(
      version = o.optString("v", ""),
      days = days,
      outages = outages,
      nowGeo = nowGeo,
      probeQueue = pq,
    )
  }

  fun parseWifiSurvey(jsonStr: String): WifiSurvey {
    val o = JSONObject(jsonStr)
    val staObj = o.optJSONObject("sta")
    val sta = staObj?.let { s ->
      val bandRaw = s.opt("band")
      val band = if (bandRaw is Number && bandRaw.toDouble() == 5.0 || bandRaw?.toString() == "5") "5" else "2.4"
      WifiStation(
        sig = s.optInt("sig", -70),
        avg = s.optInt("avg", s.optInt("sig", -70)),
        band = band,
        ssid = s.optString("ssid", ""),
        linkTx = s.optDouble("link", 0.0).orZero(),
        linkRx = s.optDouble("rx", 0.0).orZero(),
        txPower = s.optInt("txp", 0),
        retryPct = s.optInt("txr", 0),
        idleMs = s.optLong("idle", 0L),
      )
    }
    val roomsArr = o.optJSONArray("rooms")
    val rooms = if (roomsArr != null) {
      List(roomsArr.length()) { i ->
        val r = roomsArr.optJSONObject(i) ?: JSONObject()
        val bands = r.optJSONObject("r") ?: JSONObject()
        fun parseBand(k: String): WifiRoomBand? {
          val b = bands.optJSONObject(k) ?: return null
          return WifiRoomBand(
            sig = b.optInt("sig", 0),
            link = b.optDouble("link", 0.0).orZero(),
            rt = b.optInt("rt", 0),
            dev = b.optStringOrNull("dev"),
            ts = b.optLong("t", 0L),
          )
        }
        WifiRoom(
          name = r.optString("n", "Room"),
          b5 = parseBand("5"),
          b24 = parseBand("2.4"),
        )
      }
    } else {
      emptyList()
    }
    return WifiSurvey(
      mac = o.optStringOrNull("mac"),
      ip = o.optStringOrNull("ip"),
      sta = sta,
      rooms = rooms,
    )
  }

  fun parseCapture(jsonStr: String): CaptureResponse {
    val o = JSONObject(jsonStr)
    return CaptureResponse(
      ok = o.optBoolean("ok", false),
      readyIn = o.optInt("ready_in", 30),
      file = o.optStringOrNull("file"),
    )
  }

  fun parsePerf(jsonStr: String): PerfData {
    val o = JSONObject(jsonStr)
    val memObj = o.optJSONObject("mem")
    val mem = memObj?.let {
      PerfMemory(
        total = it.optLong("total", 0L),
        avail = it.optLong("avail", 0L),
        free = it.optLong("free", 0L),
        cache = it.optLong("cache", 0L),
        files = it.optLong("files", 0L),
        services = it.optLong("services", 0L),
        core = it.optLong("core", 0L),
      )
    }
    val groupsArr = o.optJSONArray("groups")
    val groups = if (groupsArr != null) {
      List(groupsArr.length()) { i ->
        val g = groupsArr.optJSONObject(i) ?: JSONObject()
        val topArr = g.optJSONArray("top")
        val procs = if (topArr != null) {
          List(topArr.length()) { j ->
            val p = topArr.optJSONObject(j) ?: JSONObject()
            PerfProcess(
              pid = p.optInt("pid", 0),
              name = p.optString("name", ""),
              cpuPct = p.optDouble("cpu_pct", 0.0).orZero(),
              memBytes = p.optLong("mem_bytes", 0L),
            )
          }
        } else emptyList()
        PerfGroup(
          id = g.optString("id", ""),
          svc = g.optStringOrNull("svc"),
          cpuPct = g.optDouble("cpu_pct", 0.0).orZero(),
          memBytes = g.optLong("mem_bytes", 0L),
          procCount = g.optInt("n", procs.size),
          top = procs,
        )
      }
    } else emptyList()
    val histCpu = o.optJSONObject("hist")?.optJSONObject("h")?.optIntList("cpu")
      ?.map { it / 10.0 } ?: emptyList()
    return PerfData(
      pending = o.optBoolean("pending", false),
      ts = o.optLong("t", 0L),
      cores = o.optInt("cores", 0),
      cpuPct = o.optDouble("cpu_pct", 0.0).orZero(),
      load = o.optDoubleList("load"),
      tempC = o.optNullableDouble("temp_c"),
      mem = mem,
      groups = groups,
      cpuHist = histCpu,
    )
  }

  fun parseChannels(jsonStr: String): ChannelsData {
    val o = JSONObject(jsonStr)
    val radiosArr = o.optJSONArray("radios")
    var newestScan = o.optLong("t", 0L)
    val radios = if (radiosArr != null) {
      List(radiosArr.length()) { i ->
        val r = radiosArr.optJSONObject(i) ?: JSONObject()
        newestScan = maxOf(newestScan, r.optLong("scanned_at", 0L))
        val busyObj = r.optJSONObject("busy")
        val busyMap = buildMap {
          busyObj?.keys()?.forEach { k ->
            k.toIntOrNull()?.let { ch -> put(ch, busyObj.optInt(k, 0)) }
          }
        }
        val netsArr = r.optJSONArray("nets")
        val nets = if (netsArr != null) {
          List(netsArr.length()) { j ->
            val n = netsArr.optJSONObject(j) ?: JSONObject()
            ChannelNeighbor(
              bssid = n.optString("bssid", ""),
              ssid = n.optString("ssid", "<Hidden>"),
              ch = n.optInt("ch", 0),
              widthMhz = n.optInt("width_mhz", 20),
              signalDbm = if (n.has("signal_dbm") && !n.isNull("signal_dbm")) n.optInt("signal_dbm") else null,
              gen = if (n.has("gen") && !n.isNull("gen")) n.optInt("gen") else null,
            )
          }
        } else emptyList()
        ChannelRadio(
          id = r.optString("id", ""),
          band = r.optString("band", "5"),
          ssid = r.optString("ssid", ""),
          channel = r.optInt("channel", 0),
          widthMhz = r.optInt("width_mhz", 0),
          widthsMhz = r.optIntList("widths_mhz"),
          busy = busyMap,
          nets = nets,
        )
      }
    } else emptyList()
    return ChannelsData(
      pending = o.optBoolean("pending", false),
      unsupported = o.optBoolean("unsupported", false),
      canChange = o.optBoolean("can_change", false),
      scannedAt = newestScan,
      radios = radios,
      radarEvents = o.optJSONArray("radar_week")?.length() ?: 0,
    )
  }

  fun parseVpnPage(jsonStr: String): VpnPageData {
    val o = JSONObject(jsonStr)
    val chk = o.optJSONObject("check") ?: JSONObject()
    val tunArr = o.optJSONArray("tunnels")
    val tunnels = if (tunArr != null) {
      List(tunArr.length()) { i ->
        val t = tunArr.optJSONObject(i) ?: JSONObject()
        VpnTunnelItem(
          dev = t.optString("dev", ""),
          iface = t.optStringOrNull("iface"),
          kind = t.optString("kind", "wg"),
          up = t.optBoolean("up", false),
          ok = t.optBoolean("ok", true),
          why = t.optStringOrNull("why"),
        )
      }
    } else emptyList()
    val tsObj = o.optJSONObject("ts")
    val tsNodesArr = tsObj?.optJSONArray("nodes")
    val tsNodes = if (tsNodesArr != null) {
      List(tsNodesArr.length()) { i ->
        val n = tsNodesArr.optJSONObject(i) ?: JSONObject()
        TsExitNode(
          id = n.optString("id", n.optString("ip", "")),
          name = n.optString("name", n.optString("ip", "Exit node")),
          ip = n.optStringOrNull("ip"),
          online = n.optBoolean("online", true),
          active = n.optBoolean("active", false),
        )
      }
    } else emptyList()
    return VpnPageData(
      ok = chk.optBoolean("ok", false),
      why = chk.optStringOrNull("why"),
      whyText = chk.optStringOrNull("why_text"),
      installed = chk.optBoolean("installed", false),
      proto = chk.optStringOrNull("proto"),
      slotsFree = chk.optInt("slots_free", 0),
      tunnels = tunnels,
      tsState = tsObj?.optStringOrNull("state"),
      tsExitNodes = tsNodes,
    )
  }

  fun parseRemoteStatus(jsonStr: String): RemoteAccessStatus {
    val o = JSONObject(jsonStr)
    val ts = o.optJSONObject("tailscale") ?: JSONObject()
    val cf = o.optJSONObject("cloudflare") ?: JSONObject()
    return RemoteAccessStatus(
      firmware = o.optString("firmware", ""),
      pkgManager = o.optString("pkg_manager", ""),
      tsInstalled = ts.optBoolean("installed", false),
      tsConnected = ts.optBoolean("connected", false) || ts.optString("state") == "Running",
      tsUrl = ts.optStringOrNull("url"),
      tsHost = ts.optStringOrNull("hostname"),
      cfInstalled = cf.optBoolean("installed", false),
      cfConnected = cf.optBoolean("connected", false) || cf.optBoolean("running", false),
      cfUrl = cf.optStringOrNull("url"),
    )
  }

  fun parseCloudSync(jsonStr: String): CloudSyncData {
    val o = JSONObject(jsonStr)
    val arr = o.optJSONArray("sinks")
    val sinks = if (arr != null) {
      List(arr.length()) { i ->
        val s = arr.optJSONObject(i) ?: JSONObject()
        val st = s.optJSONObject("status")
        SyncSinkInfo(
          id = s.optString("id", ""),
          label = s.optString("label", s.optString("id", "Sink")),
          type = s.optString("type", ""),
          enabled = s.optBoolean("enabled", false),
          level = s.optStringOrNull("level"),
          hasToken = s.optBoolean("has_token", false),
          lastOk = st?.optLong("last_ok", 0L) ?: 0L,
          err = st?.optStringOrNull("err"),
        )
      }
    } else emptyList()
    return CloudSyncData(
      where = o.optString("where", ""),
      perDeviceDomains = o.optBoolean("per_device_domains", false),
      sinks = sinks,
    )
  }

  fun parseRouterUpdate(jsonStr: String): RouterOtaUpdate {
    val o = JSONObject(jsonStr)
    val inst = o.optJSONObject("install") ?: JSONObject()
    return RouterOtaUpdate(
      current = o.optString("current", ""),
      latest = o.optString("latest", ""),
      newer = o.optBoolean("newer", false),
      status = o.optString("status", ""),
      error = o.optStringOrNull("error"),
      canInstall = inst.optBoolean("can", false),
      whyCannot = inst.optStringOrNull("why"),
    )
  }

  fun parseLatestApkRelease(releasesArrayJson: String): AppReleaseInfo? {
    val arr = JSONArray(releasesArrayJson)
    var firstPublic: AppReleaseInfo? = null
    for (i in 0 until arr.length()) {
      val obj = arr.optJSONObject(i) ?: continue
      if (obj.optBoolean("draft", false) || obj.optBoolean("prerelease", false)) continue
      val tag = obj.optString("tag_name", "").trim()
      if (tag.equals("apk-archive", ignoreCase = true)) continue
      val info = parseGithubRelease(obj.toString())
      if (firstPublic == null) firstPublic = info
      if (!info.apkUrl.isNullOrBlank()) return info
    }
    return firstPublic
  }

  fun parseGithubRelease(jsonStr: String): AppReleaseInfo {
    val o = JSONObject(jsonStr)
    val tag = o.optString("tag_name", "").trim()
    val version = tag.removePrefix("v").removePrefix("V")
    val assets = o.optJSONArray("assets")
    var apkUrl: String? = null
    var apkName: String? = null
    var apkSize = 0L
    if (assets != null) {
      for (i in 0 until assets.length()) {
        val asset = assets.optJSONObject(i) ?: continue
        val name = asset.optString("name", "")
        if (name.endsWith(".apk", ignoreCase = true)) {
          apkUrl = asset.optStringOrNull("browser_download_url")
          apkName = name
          apkSize = asset.optLong("size", 0L)
          break
        }
      }
    }
    val body = o.optString("body", "").trim()
    return AppReleaseInfo(
      tagName = tag,
      version = version,
      title = o.optString("name", tag).ifBlank { tag },
      notes = body,
      changes = extractReleaseChanges(body),
      htmlUrl = o.optString("html_url", "https://github.com/vinaykrofficial/lookout-jidu-ax6000/releases"),
      apkUrl = apkUrl,
      apkName = apkName,
      apkSizeBytes = apkSize,
      publishedAt = o.optString("published_at", ""),
    )
  }

  fun extractReleaseChanges(rawBody: String): List<ReleaseNoteItem> {
    if (rawBody.isBlank()) return emptyList()
    val items = mutableListOf<ReleaseNoteItem>()
    var inChangeSection = false
    var sawAnySubHeading = false
    val startSectionRegex = Regex("^(what'?s\\s+(new|fixed|changed)|changes|changelog|highlights|improvements|bug\\s*fixes|features)\\b.*", RegexOption.IGNORE_CASE)
    val stopSectionRegex = Regex("^(verification|install|installation|checksums?|sha-?256|assets?|downloads?|requirements?)\\b.*", RegexOption.IGNORE_CASE)
    val metaLineRegex = Regex("^(package\\s*id|apk\\s*size|sha-?256|verified\\s+visually|minimum\\s+sdk)\\b.*", RegexOption.IGNORE_CASE)

    for (rawLine in rawBody.lines()) {
      val trimmed = rawLine.trim().trimStart('\uFEFF').trim()
      if (trimmed.isBlank()) continue

      if (trimmed.startsWith("###")) {
        sawAnySubHeading = true
        val heading = trimmed.removePrefix("###").trim().trim('#').trim()
        if (stopSectionRegex.matches(heading)) {
          if (inChangeSection) break
          inChangeSection = false
        } else if (startSectionRegex.matches(heading)) {
          inChangeSection = true
          items += ReleaseNoteItem(heading = heading, text = "")
        } else {
          inChangeSection = true
          items += ReleaseNoteItem(heading = heading, text = "")
        }
        continue
      }

      if (trimmed.startsWith("#")) {
        // Top-level release banner e.g. "# / ## Lookout JIDU v1.0.4 (Android App)"
        continue
      }

      if (sawAnySubHeading && !inChangeSection) continue

      val bulletText = trimmed
        .replace(Regex("^[-*]\\s+"), "")
        .replace("`", "")
        .trim()
      if (bulletText.isBlank() || metaLineRegex.matches(bulletText)) continue

      // Extract bold lead-in like "**Interactive 3D World Globe**: description"
      val boldColon = Regex("^\\*\\*(.+?)\\*\\*\\s*[:\\-–—]?\\s*(.*)$").matchEntire(bulletText)
      if (boldColon != null) {
        val lead = boldColon.groupValues[1].trim().trimEnd(':')
        val rest = boldColon.groupValues[2].replace("**", "").trim()
        items += ReleaseNoteItem(
          title = lead,
          text = rest.ifBlank { lead },
        )
      } else {
        val clean = bulletText.replace("**", "")
        val colonIdx = clean.indexOf(':')
        if (colonIdx in 3..42) {
          val lead = clean.substring(0, colonIdx).trim()
          val rest = clean.substring(colonIdx + 1).trim()
          items += ReleaseNoteItem(title = lead, text = rest)
        } else {
          items += ReleaseNoteItem(text = clean)
        }
      }
    }
    return items
  }

  fun isNewerVersion(latest: String, current: String): Boolean {
    val lParts = latest.removePrefix("v").removePrefix("V")
      .substringBefore("-")
      .split(".")
      .map { it.toIntOrNull() ?: 0 }
    val cParts = current.removePrefix("v").removePrefix("V")
      .substringBefore("-")
      .split(".")
      .map { it.toIntOrNull() ?: 0 }
    val len = maxOf(lParts.size, cParts.size)
    for (i in 0 until len) {
      val lv = lParts.getOrElse(i) { 0 }
      val cv = cParts.getOrElse(i) { 0 }
      if (lv != cv) return lv > cv
    }
    return false
  }

  private fun parseNamedCountArray(arr: JSONArray?): List<NamedCount> {
    if (arr == null) return emptyList()
    return List(arr.length()) { i ->
      val pair = arr.optJSONArray(i)
      NamedCount(
        name = pair?.optString(0, "") ?: "",
        count = pair?.optInt(1, 0) ?: 0,
      )
    }.filter { it.name.isNotBlank() }
  }

  private fun parseSitesList(arr: JSONArray?): List<NamedCount> {
    if (arr == null) return emptyList()
    return buildList {
      for (i in 0 until arr.length()) {
        val item = arr.opt(i)
        when (item) {
          is JSONArray -> {
            val host = item.optString(0, "").trim()
            if (host.isNotBlank()) add(NamedCount(host, item.optInt(1, 0)))
          }
          is String -> {
            val host = item.trim()
            if (host.isNotBlank()) add(NamedCount(host, 0))
          }
        }
      }
    }
  }

  private fun parseMapCounts(obj: JSONObject?): List<NamedCount> {
    if (obj == null) return emptyList()
    return obj.keys().asSequence().map { k ->
      NamedCount(name = k, count = obj.optInt(k, 0))
    }.toList()
  }

  private fun parseLongMap(obj: JSONObject?): Map<String, Long> {
    if (obj == null) return emptyMap()
    return buildMap {
      obj.keys().forEach { k -> put(k, obj.optLong(k, 0L)) }
    }
  }
}

private fun JSONObject.optStringOrNull(key: String): String? {
  if (!has(key) || isNull(key)) return null
  val v = optString(key, "")
  return if (v.isBlank() || v == "null") null else v
}

private fun JSONObject.optNullableDouble(key: String): Double? {
  if (!has(key) || isNull(key)) return null
  val v = optDouble(key, Double.NaN)
  return if (v.isNaN() || v.isInfinite()) null else v
}

private fun Double.orZero(): Double = if (isNaN() || isInfinite()) 0.0 else this

private fun JSONObject.optDoubleList(key: String): List<Double> {
  val arr = optJSONArray(key) ?: return emptyList()
  return List(arr.length()) { i -> arr.optDouble(i, 0.0).orZero() }
}

private fun JSONObject.optIntList(key: String): List<Int> {
  val arr = optJSONArray(key) ?: return emptyList()
  return List(arr.length()) { i -> arr.optInt(i, 0) }
}

private fun JSONObject.optStringList(key: String): List<String> {
  val arr = optJSONArray(key) ?: return emptyList()
  return List(arr.length()) { i -> arr.optString(i, "") }.filter { it.isNotBlank() }
}
