package io.vinaykr.lookout.data

data class DeviceAppHit(
  val mac: String,
  val deviceName: String,
  val queries: Int,
  val openConns: Int,
  val wired: Boolean,
  val sig: Int?,
)

data class AppLeaderSummary(
  val appName: String,
  val totalQueries: Int,
  val liveDeviceCount: Int,
  val openConns: Int,
  val topDevice: DeviceAppHit?,
  val otherDevices: List<DeviceAppHit>,
)

data class DeviceTopAppsSummary(
  val mac: String,
  val deviceName: String,
  val wired: Boolean,
  val sig: Int?,
  val band: String?,
  val totalQueries: Int,
  val topApp: NamedCount,
  val openNowApps: Set<String>,
  val runnerUps: List<NamedCount>,
)

/**
 * Aggregates router app telemetry across connected devices to identify which device
 * uses each app the most and which app dominates each device's traffic.
 */
object AppUsageAnalyzer {

  fun summarizeByApp(
    devices: List<DeviceInfo>,
    globalApps: List<NamedCount>,
  ): List<AppLeaderSummary> {
    val hitsByApp = LinkedHashMap<String, MutableList<DeviceAppHit>>()
    val globalCounts = globalApps.associate { it.name to it.count }

    for (d in devices) {
      val openByApp = LinkedHashMap<String, Int>()
      for (ua in d.using.apps) {
        if (ua.flag > 0 && ua.name.isNotBlank()) {
          openByApp[ua.name] = (openByApp[ua.name] ?: 0) + ua.flag
        }
      }

      val qByApp = LinkedHashMap<String, Int>()
      for (a in d.apps) {
        if (a.name.isNotBlank() && a.count > 0) {
          qByApp[a.name] = (qByApp[a.name] ?: 0) + a.count
        }
      }

      val allNames = (qByApp.keys + openByApp.keys)
      for (appName in allNames) {
        val hit = DeviceAppHit(
          mac = d.mac,
          deviceName = d.displayName,
          queries = qByApp[appName] ?: 0,
          openConns = openByApp[appName] ?: 0,
          wired = d.wired,
          sig = d.sig,
        )
        hitsByApp.getOrPut(appName) { mutableListOf() }.add(hit)
      }
    }

    val allApps = (globalCounts.keys + hitsByApp.keys)
    return allApps.mapNotNull { appName ->
      val hits = hitsByApp[appName].orEmpty().sortedWith(
        compareByDescending<DeviceAppHit> { it.queries }
          .thenByDescending { it.openConns }
          .thenBy { it.deviceName.lowercase() },
      )
      val summedDevQueries = hits.sumOf { it.queries }
      val totalQ = maxOf(globalCounts[appName] ?: 0, summedDevQueries)
      val openConns = hits.sumOf { it.openConns }
      val liveDevs = hits.count { it.openConns > 0 }
      if (totalQ <= 0 && openConns <= 0) return@mapNotNull null

      AppLeaderSummary(
        appName = appName,
        totalQueries = totalQ,
        liveDeviceCount = liveDevs,
        openConns = openConns,
        topDevice = hits.firstOrNull(),
        otherDevices = if (hits.size > 1) hits.drop(1) else emptyList(),
      )
    }.sortedWith(
      compareByDescending<AppLeaderSummary> { it.totalQueries }
        .thenByDescending { it.openConns }
        .thenBy { it.appName.lowercase() },
    )
  }

  fun summarizeByDevice(devices: List<DeviceInfo>): List<DeviceTopAppsSummary> {
    return devices.mapNotNull { d ->
      val openNow = d.using.apps
        .filter { it.flag > 0 && it.name.isNotBlank() }
        .map { it.name }
        .toSet()

      val ranked = if (d.apps.isNotEmpty()) {
        d.apps.filter { it.name.isNotBlank() && it.count > 0 }
          .sortedByDescending { it.count }
      } else {
        d.using.apps.filter { it.flag > 0 && it.name.isNotBlank() }
          .sortedByDescending { it.flag }
          .map { NamedCount(it.name, it.flag) }
      }

      val top = ranked.firstOrNull() ?: return@mapNotNull null
      val total = ranked.sumOf { it.count }
      DeviceTopAppsSummary(
        mac = d.mac,
        deviceName = d.displayName,
        wired = d.wired,
        sig = d.sig,
        band = d.band,
        totalQueries = total,
        topApp = top,
        openNowApps = openNow,
        runnerUps = ranked.drop(1).take(3),
      )
    }.sortedWith(
      compareByDescending<DeviceTopAppsSummary> { it.totalQueries }
        .thenByDescending { it.openNowApps.size }
        .thenBy { it.deviceName.lowercase() },
    )
  }
}
