package io.vinaykr.lookout.data

import org.json.JSONArray
import org.json.JSONObject

object LookoutJsonParser {

  fun parseState(jsonStr: String): LookoutState {
    val root = JSONObject(jsonStr)
    val routerObj = root.optJSONObject("router") ?: JSONObject()
    val wanObj = root.optJSONObject("wan") ?: JSONObject()
    val histObj = root.optJSONObject("hist") ?: JSONObject()
    val dnsObj = root.optJSONObject("dns") ?: JSONObject()
    val syncObj = root.optJSONObject("sync") ?: JSONObject()
    val adblockObj = root.optJSONObject("adblock") ?: JSONObject()
    val adguardObj = root.optJSONObject("adguard") ?: JSONObject()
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
      days = root.optStringList("days"),
      events = parseEvents(root.optJSONArray("events")),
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
