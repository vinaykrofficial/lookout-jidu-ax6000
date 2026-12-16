package io.vinaykr.lookout.data

import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

class UnauthorizedException(message: String = "Access key required or invalid") : IOException(message)

class RouterApiException(val code: Int, message: String) : IOException(message)

class LookoutApiClient {
  private fun normalizedBase(baseUrl: String): String {
    val trimmed = baseUrl.trim().trimEnd('/')
    return if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) trimmed else "http://$trimmed"
  }

  private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")

  private suspend fun request(
    baseUrl: String,
    accessKey: String,
    op: String,
    method: String = "GET",
    body: JSONObject? = null,
    timeoutMs: Int = 8_000,
    pathOverride: String? = null,
  ): String = withContext(Dispatchers.IO) {
    val path = pathOverride ?: "/api/x?op=$op"
    val url = URL("${normalizedBase(baseUrl)}$path")
    val conn = (url.openConnection() as HttpURLConnection).apply {
      requestMethod = method
      connectTimeout = timeoutMs
      readTimeout = timeoutMs
      if (accessKey.isNotBlank()) {
        setRequestProperty("Cookie", "nd_key=${accessKey.trim()}")
      }
      setRequestProperty("Accept", "application/json")
      if (method == "POST") {
        setRequestProperty("X-Lookout", "1")
      }
      if (body != null) {
        doOutput = true
        setRequestProperty("Content-Type", "application/json")
      }
    }
    try {
      if (body != null) {
        conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
      }
      val code = conn.responseCode
      val stream = if (code in 200..299) conn.inputStream else (conn.errorStream ?: conn.inputStream)
      val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
      if (code == 401 || code == 403) {
        throw UnauthorizedException(parseErrorMessage(text, "Invalid or missing access key"))
      }
      if (code !in 200..299) {
        throw RouterApiException(code, parseErrorMessage(text, "HTTP $code"))
      }
      text
    } finally {
      conn.disconnect()
    }
  }

  private fun parseErrorMessage(text: String, fallback: String): String {
    if (text.isBlank()) return fallback
    return runCatching {
      JSONObject(text).optString("error", fallback).ifBlank { fallback }
    }.getOrDefault(text.take(120))
  }

  suspend fun fetchState(baseUrl: String, accessKey: String): LookoutState {
    val raw = request(baseUrl, accessKey, "state&v=2")
    return LookoutJsonParser.parseState(raw)
  }

  suspend fun fetchPerf(baseUrl: String, accessKey: String): PerfData {
    val raw = request(baseUrl, accessKey, "perf", timeoutMs = 8_000)
    return LookoutJsonParser.parsePerf(raw)
  }

  suspend fun fetchChannels(baseUrl: String, accessKey: String): ChannelsData {
    val raw = request(baseUrl, accessKey, "channels", timeoutMs = 10_000)
    return LookoutJsonParser.parseChannels(raw)
  }

  suspend fun setRadioChannel(baseUrl: String, accessKey: String, band: String, ch: Int, width: Int?) {
    val payload = JSONObject().put("band", band).put("ch", ch)
    if (width != null) payload.put("width", width)
    request(baseUrl, accessKey, "chan_set", method = "POST", body = payload, timeoutMs = 15_000)
  }

  suspend fun fetchVpn(baseUrl: String, accessKey: String): VpnPageData {
    val raw = request(baseUrl, accessKey, "vpn", timeoutMs = 10_000)
    return LookoutJsonParser.parseVpnPage(raw)
  }

  suspend fun setVpnDevice(baseUrl: String, accessKey: String, mac: String, via: String?) {
    val payload = JSONObject().put("mac", mac)
    if (!via.isNullOrBlank()) payload.put("via", via)
    request(baseUrl, accessKey, "vpn_device", method = "POST", body = payload)
  }

  suspend fun setVpnConnEnabled(baseUrl: String, accessKey: String, id: String, name: String) {
    val payload = JSONObject().put("id", id).put("name", name)
    request(baseUrl, accessKey, "vpn_conn", method = "POST", body = payload)
  }

  suspend fun adoptVpnTunnel(baseUrl: String, accessKey: String, dev: String?, exit: String?) {
    val payload = JSONObject()
    if (!dev.isNullOrBlank()) payload.put("dev", dev)
    if (!exit.isNullOrBlank()) payload.put("exit", exit)
    request(baseUrl, accessKey, "vpn_adopt", method = "POST", body = payload)
  }

  suspend fun fetchRemoteStatus(baseUrl: String, accessKey: String): RemoteAccessStatus {
    val raw = request(baseUrl, accessKey, "", pathOverride = "/api/remote/status")
    return LookoutJsonParser.parseRemoteStatus(raw)
  }

  suspend fun fetchCloudSync(baseUrl: String, accessKey: String): CloudSyncData {
    val raw = request(baseUrl, accessKey, "sync")
    return LookoutJsonParser.parseCloudSync(raw)
  }

  suspend fun fetchRouterUpdate(baseUrl: String, accessKey: String, checkNow: Boolean = false): RouterOtaUpdate {
    val raw = if (checkNow) {
      request(baseUrl, accessKey, "update_check", method = "POST", body = JSONObject(), timeoutMs = 15_000)
    } else {
      request(baseUrl, accessKey, "update")
    }
    return LookoutJsonParser.parseRouterUpdate(raw)
  }

  suspend fun setDnsProvider(baseUrl: String, accessKey: String, provider: String) {
    request(baseUrl, accessKey, "dns_provider", method = "POST", body = JSONObject().put("provider", provider), timeoutMs = 12_000)
  }

  suspend fun setPerDeviceDomains(baseUrl: String, accessKey: String, enabled: Boolean) {
    val payload = JSONObject().put("set", JSONObject().put("per_device_domains", enabled))
    request(baseUrl, accessKey, "features", method = "POST", body = payload)
  }

  suspend fun fetchDay(baseUrl: String, accessKey: String, date: String): DayUsage {
    val raw = request(baseUrl, accessKey, "day&date=${enc(date)}")
    return LookoutJsonParser.parseDay(raw)
  }

  suspend fun fetchInsights(baseUrl: String, accessKey: String, withMap: Boolean = true): InsightsData {
    val op = if (withMap) "ins&map=1" else "ins"
    val raw = request(baseUrl, accessKey, op, timeoutMs = 12_000)
    return LookoutJsonParser.parseInsights(raw)
  }

  suspend fun fetchWifi(baseUrl: String, accessKey: String): WifiSurvey {
    val raw = request(baseUrl, accessKey, "wifi", timeoutMs = 6_000)
    return LookoutJsonParser.parseWifiSurvey(raw)
  }

  suspend fun saveWifiRoom(
    baseUrl: String,
    accessKey: String,
    room: String,
    band: String,
    sig: Int,
    link: Double?,
    rt: Int?,
    dev: String?,
  ): WifiSurvey {
    val payload = JSONObject().apply {
      put("room", room)
      put("band", band)
      put("sig", sig)
      if (link != null && link > 0) put("link", link)
      if (rt != null) put("rt", rt)
      if (!dev.isNullOrBlank()) put("dev", dev)
    }
    val raw = request(baseUrl, accessKey, "wifi_save", method = "POST", body = payload)
    return LookoutJsonParser.parseWifiSurvey(raw)
  }

  suspend fun deleteWifiRoom(baseUrl: String, accessKey: String, room: String): WifiSurvey {
    val payload = JSONObject().put("room", room)
    val raw = request(baseUrl, accessKey, "wifi_del", method = "POST", body = payload)
    return LookoutJsonParser.parseWifiSurvey(raw)
  }

  suspend fun renameDevice(baseUrl: String, accessKey: String, mac: String, name: String, deviceType: String? = null) {
    val payload = JSONObject().put("mac", mac).put("name", name)
    if (!deviceType.isNullOrBlank()) payload.put("device_type", deviceType)
    request(baseUrl, accessKey, "rename", method = "POST", body = payload)
  }

  suspend fun setDevicePrivacy(baseUrl: String, accessKey: String, mac: String, enabled: Boolean) {
    val payload = JSONObject().put("mac", mac).put("enabled", enabled)
    request(baseUrl, accessKey, "device_privacy", method = "POST", body = payload)
  }

  suspend fun eraseDeviceHistory(baseUrl: String, accessKey: String, mac: String) {
    request(baseUrl, accessKey, "erase_history", method = "POST", body = JSONObject().put("mac", mac))
  }

  suspend fun kickDevice(baseUrl: String, accessKey: String, mac: String) {
    request(baseUrl, accessKey, "kick", method = "POST", body = JSONObject().put("mac", mac))
  }

  suspend fun setDeviceBlocked(baseUrl: String, accessKey: String, mac: String, block: Boolean) {
    val op = if (block) "block" else "unblock"
    val payload = JSONObject().put("mac", mac)
    request(baseUrl, accessKey, op, method = "POST", body = payload)
  }

  suspend fun startCapture(baseUrl: String, accessKey: String, mac: String, ip: String): CaptureResponse {
    val payload = JSONObject().put("mac", mac).put("ip", ip)
    val raw = request(baseUrl, accessKey, "capture", method = "POST", body = payload)
    return LookoutJsonParser.parseCapture(raw)
  }

  suspend fun downloadPcap(baseUrl: String, accessKey: String, mac: String): ByteArray = withContext(Dispatchers.IO) {
    val url = URL("${normalizedBase(baseUrl)}/api/x?op=pcap&mac=${enc(mac)}")
    val conn = (url.openConnection() as HttpURLConnection).apply {
      requestMethod = "GET"
      connectTimeout = 10_000
      readTimeout = 20_000
      if (accessKey.isNotBlank()) {
        setRequestProperty("Cookie", "nd_key=${accessKey.trim()}")
      }
    }
    try {
      val code = conn.responseCode
      if (code == 401 || code == 403) throw UnauthorizedException()
      if (code !in 200..299) throw RouterApiException(code, "Capture not ready (HTTP $code)")
      conn.inputStream.use { it.readBytes() }
    } finally {
      conn.disconnect()
    }
  }

  suspend fun adguardService(baseUrl: String, accessKey: String, action: String) {
    val payload = JSONObject().put("action", action)
    request(baseUrl, accessKey, "adguard_service", method = "POST", body = payload, timeoutMs = 25_000)
  }

  suspend fun adblockLeanService(baseUrl: String, accessKey: String, action: String) {
    val payload = JSONObject().put("action", action)
    request(baseUrl, accessKey, "adblock_lean_service", method = "POST", body = payload, timeoutMs = 25_000)
  }

  suspend fun updateAdblockLeanSettings(
    baseUrl: String,
    accessKey: String,
    dohBlock: Boolean? = null,
    encryptedDns: Boolean? = null,
    statsMode: String? = null,
  ) {
    val payload = JSONObject().apply {
      dohBlock?.let { put("doh_block", it) }
      encryptedDns?.let { put("encrypted_dns", it) }
      statsMode?.let { put("stats_mode", it) }
    }
    request(baseUrl, accessKey, "adblock_lean_settings", method = "POST", body = payload, timeoutMs = 25_000)
  }

  suspend fun updateAdguardSettings(
    baseUrl: String,
    accessKey: String,
    protection: Boolean? = null,
    filtering: Boolean? = null,
    safebrowsing: Boolean? = null,
    parental: Boolean? = null,
    safesearch: Boolean? = null,
    querylog: Boolean? = null,
    upstreams: List<String>? = null,
  ) {
    val payload = JSONObject().apply {
      protection?.let { put("protection", it) }
      filtering?.let { put("filtering", it) }
      safebrowsing?.let { put("safebrowsing", it) }
      parental?.let { put("parental", it) }
      safesearch?.let { put("safesearch", it) }
      querylog?.let { put("querylog", it) }
      upstreams?.let { put("upstreams", JSONArray(it)) }
    }
    request(baseUrl, accessKey, "adguard_settings", method = "POST", body = payload, timeoutMs = 25_000)
  }

  suspend fun setAdblock(baseUrl: String, accessKey: String, on: Boolean) {
    request(baseUrl, accessKey, "adblock", method = "POST", body = JSONObject().put("on", on), timeoutMs = 12_000)
  }

  suspend fun updateAdblock(baseUrl: String, accessKey: String) {
    request(baseUrl, accessKey, "adblock_update", method = "POST", body = JSONObject(), timeoutMs = 12_000)
  }

  suspend fun setAdblockAllow(baseUrl: String, accessKey: String, domain: String, allow: Boolean) {
    val payload = JSONObject().put("domain", domain).put("allow", allow)
    request(baseUrl, accessKey, "adblock_allow", method = "POST", body = payload)
  }

  suspend fun fetchLatestRelease(): AppReleaseInfo = withContext(Dispatchers.IO) {
    fun getJson(endpoint: String): String {
      val url = URL(endpoint)
      val conn = (url.openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = 10_000
        readTimeout = 10_000
        setRequestProperty("Accept", "application/vnd.github+json")
        setRequestProperty("User-Agent", "Lookout-JIDU-Android")
      }
      try {
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else (conn.errorStream ?: conn.inputStream)
        val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
        if (code !in 200..299) {
          throw RouterApiException(code, parseErrorMessage(text, "GitHub API HTTP $code"))
        }
        return text
      } finally {
        conn.disconnect()
      }
    }

    val listText = getJson("https://api.github.com/repos/vinaykrofficial/lookout-jidu-ax6000/releases?per_page=10")
    LookoutJsonParser.parseLatestApkRelease(listText)
      ?: LookoutJsonParser.parseGithubRelease(
        getJson("https://api.github.com/repos/vinaykrofficial/lookout-jidu-ax6000/releases/latest"),
      )
  }

  suspend fun downloadApk(
    apkUrl: String,
    destFile: File,
    fallbackTotalBytes: Long,
    onProgress: (downloaded: Long, total: Long) -> Unit,
  ) = withContext(Dispatchers.IO) {
    var currentUrl = apkUrl
    var conn: HttpURLConnection? = null
    try {
      for (hop in 0 until 6) {
        val c = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
          requestMethod = "GET"
          connectTimeout = 15_000
          readTimeout = 30_000
          instanceFollowRedirects = false
          setRequestProperty("User-Agent", "Lookout-JIDU-Android")
          setRequestProperty("Accept", "application/octet-stream")
        }
        val code = c.responseCode
        if (code in 300..399) {
          val loc = c.getHeaderField("Location")
          c.disconnect()
          if (loc.isNullOrBlank()) throw RouterApiException(code, "Empty redirect location")
          currentUrl = URL(URL(currentUrl), loc).toString()
          continue
        }
        conn = c
        break
      }

      val active = conn ?: throw IOException("Too many redirects while downloading APK")
      val code = active.responseCode
      if (code !in 200..299) {
        throw RouterApiException(code, "Download failed (HTTP $code)")
      }
      val total = active.contentLengthLong.takeIf { it > 0L } ?: fallbackTotalBytes
      val tmpFile = File(destFile.parentFile, "${destFile.name}.part")
      var downloaded = 0L
      var lastEmit = 0L

      active.inputStream.use { input ->
        tmpFile.outputStream().use { out ->
          val buf = ByteArray(16 * 1024)
          while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            out.write(buf, 0, read)
            downloaded += read
            if (downloaded - lastEmit >= 32 * 1024 || (total > 0 && downloaded >= total)) {
              lastEmit = downloaded
              onProgress(downloaded, total)
            }
          }
          out.flush()
        }
      }
      if (destFile.exists()) destFile.delete()
      if (!tmpFile.renameTo(destFile)) {
        tmpFile.copyTo(destFile, overwrite = true)
        tmpFile.delete()
      }
      onProgress(downloaded, maxOf(total, downloaded))
    } finally {
      conn?.disconnect()
    }
  }
}
