package io.vinaykr.lookout.data

data class LookoutState(
  val you: String?,
  val version: String,
  val ts: Long,
  val router: RouterInfo,
  val wan: WanInfo,
  val radios: List<RadioInfo>,
  val hist: HistoryData,
  val devices: List<DeviceInfo>,
  val offline: List<OfflineDevice>,
  val retry5: List<Int>,
  val retry24: List<Int>,
  val dns: DnsStats,
  val feed: List<FeedEntry>,
  val syncOn: Boolean,
  val adblock: AdblockState,
  val adguard: AdguardState,
  val days: List<String>,
  val events: List<EventEntry>,
)

data class RouterInfo(
  val model: String,
  val fw: String,
  val soc: String,
  val uptime: Long,
  val cpu: Double,
  val memTotalKb: Long,
  val memAvailKb: Long,
  val load: String,
  val conntrack: Int,
  val conntrackMax: Int,
  val lanIp: String,
  val lanIf: String,
  val port: Int,
  val cpuHist: List<Double>,
  val memHist: List<Double>,
  val flash: StorageSpace,
  val ramdisk: StorageSpace,
  val ssh: SshInfo,
  val nd: LookoutFootprint,
)

data class StorageSpace(val usedKb: Long, val totalKb: Long, val freeKb: Long)

data class SshInfo(
  val ok: Boolean,
  val port: Int,
  val listening: Boolean,
  val iface: String,
)

data class LookoutFootprint(
  val dataKb: Long,
  val httpdKb: Long,
  val tmpKb: Long,
  val collectorKb: Long,
)

data class WanInfo(
  val ifname: String,
  val ip: String,
  val peer: String,
  val isp: String,
  val ispOrg: String,
  val downBps: Double,
  val upBps: Double,
  val todayRx: Long,
  val todayTx: Long,
  val spark: List<Double>,
  val latCf: Double?,
  val latG: Double?,
  val latIsp: Double?,
)

data class RadioInfo(
  val ifname: String,
  val ssid: String,
  val channel: Int,
  val band: String,
  val width: Int,
  val txPower: Int,
)

data class HistoryData(
  val h1: HistorySeries,
  val d1: HistorySeries,
  val w1: HistorySeries,
  val m1: HistorySeries,
  val totals: Map<String, BucketTotal>,
)

data class HistorySeries(
  val down: List<Double>,
  val up: List<Double>,
  val wifi: List<Double>,
  val conn: List<Int>,
)

data class BucketTotal(
  val rx: Long,
  val tx: Long,
  val wifi: Long,
  val spanSec: Long,
)

data class DeviceInfo(
  val mac: String,
  val ip: String,
  val host: String?,
  val name: String?,
  val band: String?,
  val wired: Boolean,
  val port: String?,
  val channel: Int?,
  val ssid: String?,
  val sig: Int?,
  val linkTx: Double?,
  val linkRx: Double?,
  val inactiveMs: Long,
  val conn: Int,
  val downBps: Double,
  val upBps: Double,
  val retry: Int,
  val spark: List<Double>,
  val act: List<Double>,
  val sigh: List<Int>,
  val firstSeen: Long,
  val blocked: Boolean,
  val blkCount: Int,
  val doms: List<NamedCount>,
  val apps: List<NamedCount>,
  val flows: List<DeviceFlow>,
  val using: UsingNow,
  val md: DeviceMdns?,
) {
  val displayName: String
    get() = name?.takeIf { it.isNotBlank() }
      ?: host?.takeIf { it.isNotBlank() }
      ?: md?.model?.takeIf { it.isNotBlank() }
      ?: mac
}

data class NamedCount(val name: String, val count: Int)

data class DeviceFlow(val dstIp: String, val proto: String, val dport: Int, val bytes: Long)

data class UsingNow(
  val apps: List<UsingApp>,
  val ips: Int,
  val sites: List<NamedCount>,
  val p2p: Int,
  val cast: String?,
  val castTo: String?,
)

data class UsingApp(val name: String, val flag: Int, val ts: Long, val bytes: Long)

data class DeviceMdns(
  val model: String?,
  val manufacturer: String?,
  val services: List<String>,
  val routerBehind: String?,
)

data class OfflineDevice(
  val mac: String,
  val lastSeen: Long,
  val name: String?,
  val host: String?,
  val ip: String?,
  val blocked: Boolean,
  val md: DeviceMdns?,
) {
  val displayName: String
    get() = name?.takeIf { it.isNotBlank() }
      ?: host?.takeIf { it.isNotBlank() }
      ?: md?.model?.takeIf { it.isNotBlank() }
      ?: mac
}

data class FeedEntry(
  val ts: Long,
  val srcIp: String,
  val dstIp: String,
  val proto: String,
  val dport: Int,
  val bytes: Long,
)

data class DnsStats(
  val today: Int,
  val cached: Int,
  val fwd: Int,
  val fail: Int,
  val apps: List<NamedCount>,
  val logging: Boolean,
  val adguard: Boolean,
)

data class AdblockState(
  val on: Boolean,
  val busy: Boolean,
  val count: Int,
  val updated: Long,
  val today: Int,
  val top: List<NamedCount>,
  val allow: List<String>,
  val msg: String?,
)

data class AdguardState(
  val installed: Boolean,
  val running: Boolean,
  val enabled: Boolean,
  val webPort: Int,
  val dnsPort: Int,
  val mode: String,
  val protection: Boolean,
  val filtering: Boolean,
  val safebrowsing: Boolean,
  val parental: Boolean,
  val safesearch: Boolean,
  val querylog: Boolean,
  val cacheMb: Int,
  val filtersCount: Int,
  val upstreams: List<String>,
  val doh: Boolean,
  val today: Int,
  val total: Int,
  val cached: Int,
  val fwd: Int,
  val top: List<NamedCount>,
) {
  val activeOn: Boolean
    get() = installed && running && protection
}

data class EventEntry(
  val ts: Long,
  val mac: String?,
  val kind: String,
  val text: String,
)

data class DayUsage(
  val day: String,
  val rx: Long,
  val tx: Long,
  val dns: Int,
  val blocked: Int,
  val devices: List<DayDeviceEntry>,
)

data class DayDeviceEntry(
  val mac: String,
  val bytes: Long,
  val queries: Int,
  val topDoms: List<NamedCount>,
  val topApps: List<NamedCount>,
)

data class InsightsData(
  val version: String,
  val days: List<InsightDay>,
  val outages: List<OutageEntry>,
  val nowGeo: GeoNow?,
  val probeQueue: ProbeQueue?,
)

data class InsightDay(
  val date: String,
  val pingAvg: List<Double>,
  val pingSamples: List<Int>,
  val pingLoss: List<Int>,
  val rxBytes: Long,
  val hourlyBytesTotal: Long,
  val geoCountries: Map<String, Long>,
  val geoOwners: Map<String, Long>,
  val geoSources: Map<String, Long>,
  val geoAppsByCountry: Map<String, Map<String, Long>> = emptyMap(),
  val insideIspBytes: Long = 0L,
)

data class OutageEntry(val start: Long, val end: Long, val kind: String, val how: String)

data class GeoNow(
  val countries: Map<String, Long>,
  val owners: Map<String, Long> = emptyMap(),
  val insideIspBytes: Long = 0L,
  val top: List<GeoTopProbe>,
)

data class GeoTopProbe(
  val ip: String,
  val bytes: Long,
  val country: String,
  val owner: String?,
  val ms: Int?,
  val how: String,
)

data class ProbeQueue(val todo: Int, val done: Int, val t: Long, val t0: Long)

data class WifiSurvey(
  val mac: String?,
  val ip: String?,
  val sta: WifiStation?,
  val rooms: List<WifiRoom>,
)

data class WifiStation(
  val sig: Int,
  val avg: Int,
  val band: String,
  val ssid: String,
  val linkTx: Double,
  val linkRx: Double,
  val txPower: Int,
  val retryPct: Int,
  val idleMs: Long,
)

data class WifiRoom(
  val name: String,
  val b5: WifiRoomBand?,
  val b24: WifiRoomBand?,
)

data class WifiRoomBand(
  val sig: Int,
  val link: Double,
  val rt: Int,
  val dev: String?,
  val ts: Long,
)

data class CaptureResponse(val ok: Boolean, val readyIn: Int, val file: String?)

data class ReleaseNoteItem(
  val heading: String? = null,
  val title: String? = null,
  val text: String,
)

data class AppReleaseInfo(
  val tagName: String,
  val version: String,
  val title: String,
  val notes: String,
  val changes: List<ReleaseNoteItem> = emptyList(),
  val htmlUrl: String,
  val apkUrl: String?,
  val apkName: String?,
  val apkSizeBytes: Long,
  val publishedAt: String,
)

enum class AppThemeMode(val label: String) {
  SYSTEM("System"),
  DARK("Dark"),
  LIGHT("Light"),
}

data class AdguardPreset(val id: String, val label: String, val upstreams: List<String>)

val AG_PRESETS = listOf(
  AdguardPreset("cloudflare_doh", "Cloudflare DoH", listOf("https://cloudflare-dns.com/dns-query")),
  AdguardPreset("cloudflare_doh_legacy", "Cloudflare DNS DoH", listOf("https://dns.cloudflare.com/dns-query")),
  AdguardPreset("quad9_doh", "Quad9 DoH", listOf("https://dns.quad9.net/dns-query")),
  AdguardPreset("google_doh", "Google DoH", listOf("https://dns.google/dns-query")),
  AdguardPreset("adguard_doh", "AdGuard DoH", listOf("https://dns.adguard-dns.com/dns-query")),
  AdguardPreset("cloudflare_plain", "Cloudflare (1.1.1.1)", listOf("1.1.1.1", "1.0.0.1")),
  AdguardPreset("google_plain", "Google (8.8.8.8)", listOf("8.8.8.8", "8.8.4.4")),
)
