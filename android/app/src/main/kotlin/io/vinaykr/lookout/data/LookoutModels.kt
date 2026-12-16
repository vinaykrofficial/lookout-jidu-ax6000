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
  val adblockLean: AdblockLeanState = AdblockLeanState(),
  val days: List<String>,
  val events: List<EventEntry>,
  val health: List<HealthWarning> = emptyList(),
  val nodes: List<AccessPointNode> = emptyList(),
  val roaming: List<RoamingEvent> = emptyList(),
  val vpn: List<VpnConfigConn> = emptyList(),
  val vpnSupported: Boolean = false,
  val syncQueued: Int = 0,
  val syncLastOk: Long = 0L,
  val syncErr: String? = null,
  val dnsUpstream: String? = null,
  val dnsUpstreamEditable: Boolean = false,
  val perDeviceDomains: Boolean = true,
  val isApMode: Boolean = false,
  val lanPorts: List<String> = emptyList(),
) {
  fun activeAdEngine(): String {
    if (adguard.installed && adguard.inUse) return "adguard"
    if (adblockLean.installed && adblockLean.inUse) return "adblock-lean-plus"
    val ablActive = adblockLean.installed && (adblockLean.active || adblockLean.engineRunning || adblockLean.paused || adblockLean.busy)
    if (adguard.installed && adguard.running && (adguard.dnsPort == 53 || !ablActive)) return "adguard"
    if (ablActive) return "adblock-lean-plus"
    if (adblockLean.installed && !(adguard.installed && adguard.running)) return "adblock-lean-plus"
    if (adguard.installed) return "adguard"
    return "hosts"
  }
}

data class HealthWarning(
  val id: String,
  val level: String,
  val since: Long,
  val text: String,
  val action: String?,
)

data class AccessPointNode(
  val id: String,
  val name: String,
  val ip: String?,
  val mac: String?,
  val state: String,
  val latencyMs: Double?,
  val lastOk: Long,
  val stations: Int?,
  val model: String?,
)

data class RoamingEvent(
  val ts: Long,
  val mac: String,
  val fromNode: String?,
  val toNode: String?,
  val signalDbm: Int?,
)

data class VpnConfigConn(
  val id: String,
  val name: String,
  val kind: String,
  val server: String?,
  val up: Boolean,
  val enabled: Boolean,
  val devicesCount: Int = 0,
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
  val tempC: Double? = null,
  val kernel: String = "",
  val hostname: String = "",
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
  val deviceType: String? = null,
  val isPrivate: Boolean = false,
  val nodeId: String? = null,
  val vpnId: String? = null,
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
  val inUse: Boolean = false,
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

data class AdblockLeanListItem(
  val name: String,
  val source: String,
  val format: String,
  val enabled: Boolean,
  val ok: Boolean?,
  val reason: String?,
  val lines: Int,
)

data class AdblockLeanUpstream(
  val addr: String,
  val ms: Int,
  val sent: Int,
  val failed: Int,
)

data class AdblockLeanState(
  val installed: Boolean = false,
  val inUse: Boolean = false,
  val version: String = "",
  val blockset: String = "01",
  val state: String = "stopped",
  val active: Boolean = false,
  val paused: Boolean = false,
  val busy: Boolean = false,
  val busyAction: String? = null,
  val bootEnabled: Boolean = false,
  val earlyBoot: Boolean = false,
  val engine: String = "abl-engine",
  val engineRunning: Boolean = false,
  val entries: Int = 0,
  val allowEntries: Int = 0,
  val localBlockEntries: Int = 0,
  val allow: List<String> = emptyList(),
  val listsCount: Int = 0,
  val listsFailed: Int = 0,
  val lists: List<AdblockLeanListItem> = emptyList(),
  val whitelistMode: Boolean = false,
  val deduplication: Boolean = true,
  val persist: Boolean = false,
  val updSchedule: String = "disable",
  val updated: Long = 0L,
  val lastDuration: String? = null,
  val runOk: Boolean? = null,
  val dohBlock: Boolean = false,
  val dohBlockAvailable: Boolean = false,
  val encryptedDns: Boolean = false,
  val encryptedDnsInstalled: Boolean = false,
  val encryptedDnsAvailable: Boolean = false,
  val statsMode: String = "off",
  val statsStopped: String? = null,
  val statsAvailable: Boolean = false,
  val today: Int? = null,
  val total: Int? = null,
  val allowed: Int? = null,
  val cached: Int? = null,
  val fwd: Int? = null,
  val localUs: Int? = null,
  val upstreamMs: Int? = null,
  val top: List<NamedCount> = emptyList(),
  val topClients: List<NamedCount> = emptyList(),
  val upstreams: List<AdblockLeanUpstream> = emptyList(),
  val engineRssKb: Int = 0,
  val dnsmasqRssKb: Int = 0,
  val dohRssKb: Int = 0,
  val blocksetKb: Int = 0,
)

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

data class PerfData(
  val pending: Boolean = false,
  val ts: Long = 0L,
  val cores: Int = 0,
  val cpuPct: Double = 0.0,
  val load: List<Double> = emptyList(),
  val tempC: Double? = null,
  val mem: PerfMemory? = null,
  val groups: List<PerfGroup> = emptyList(),
  val cpuHist: List<Double> = emptyList(),
)

data class PerfMemory(
  val total: Long,
  val avail: Long,
  val free: Long,
  val cache: Long,
  val files: Long,
  val services: Long,
  val core: Long,
)

data class PerfGroup(
  val id: String,
  val svc: String?,
  val cpuPct: Double,
  val memBytes: Long,
  val procCount: Int,
  val top: List<PerfProcess>,
) {
  val displayTitle: String
    get() = when {
      !svc.isNullOrBlank() -> svc
      id == "net" -> "Network & NAT"
      id == "wifi" -> "Wi-Fi Drivers"
      id == "ads" -> "Ad Blocking"
      id == "lookout" -> "Lookout Monitor"
      id == "dns" -> "DNS Resolver"
      id == "sys" -> "System"
      else -> id.removePrefix("svc:")
    }
}

data class PerfProcess(val pid: Int, val name: String, val cpuPct: Double, val memBytes: Long)

data class ChannelsData(
  val pending: Boolean = false,
  val unsupported: Boolean = false,
  val canChange: Boolean = false,
  val scannedAt: Long = 0L,
  val radios: List<ChannelRadio> = emptyList(),
  val radarEvents: Int = 0,
)

data class ChannelRadio(
  val id: String,
  val band: String,
  val ssid: String,
  val channel: Int,
  val widthMhz: Int,
  val widthsMhz: List<Int>,
  val busy: Map<Int, Int>,
  val nets: List<ChannelNeighbor>,
)

data class ChannelNeighbor(
  val bssid: String,
  val ssid: String,
  val ch: Int,
  val widthMhz: Int,
  val signalDbm: Int?,
  val gen: Int?,
)

data class VpnPageData(
  val ok: Boolean = false,
  val why: String? = null,
  val whyText: String? = null,
  val installed: Boolean = false,
  val proto: String? = null,
  val slotsFree: Int = 0,
  val tunnels: List<VpnTunnelItem> = emptyList(),
  val tsState: String? = null,
  val tsExitNodes: List<TsExitNode> = emptyList(),
)

data class VpnTunnelItem(
  val dev: String,
  val iface: String?,
  val kind: String,
  val up: Boolean,
  val ok: Boolean,
  val why: String?,
)

data class TsExitNode(
  val id: String,
  val name: String,
  val ip: String?,
  val online: Boolean,
  val active: Boolean,
)

data class RemoteAccessStatus(
  val firmware: String = "",
  val pkgManager: String = "",
  val tsInstalled: Boolean = false,
  val tsConnected: Boolean = false,
  val tsUrl: String? = null,
  val tsHost: String? = null,
  val cfInstalled: Boolean = false,
  val cfConnected: Boolean = false,
  val cfUrl: String? = null,
)

data class CloudSyncData(
  val where: String = "",
  val perDeviceDomains: Boolean = false,
  val sinks: List<SyncSinkInfo> = emptyList(),
)

data class SyncSinkInfo(
  val id: String,
  val label: String,
  val type: String,
  val enabled: Boolean,
  val level: String?,
  val hasToken: Boolean,
  val lastOk: Long = 0L,
  val err: String? = null,
)

data class RouterOtaUpdate(
  val current: String = "",
  val latest: String = "",
  val newer: Boolean = false,
  val status: String = "",
  val error: String? = null,
  val canInstall: Boolean = false,
  val whyCannot: String? = null,
)

val DEVICE_TYPE_OPTIONS: List<Pair<String, String>> = listOf(
  "auto" to "Auto-detect",
  "phone" to "Phone",
  "laptop" to "Laptop",
  "pc" to "Desktop",
  "tablet" to "Tablet",
  "tv" to "TV",
  "speaker" to "Speaker",
  "console" to "Game Console",
  "iot" to "Smart Home",
  "light" to "Light",
  "plug" to "Plug / Switch",
  "camera" to "Camera",
  "printer" to "Printer",
  "gw" to "Router / AP",
  "server" to "Server",
  "storage" to "NAS / Storage",
)
