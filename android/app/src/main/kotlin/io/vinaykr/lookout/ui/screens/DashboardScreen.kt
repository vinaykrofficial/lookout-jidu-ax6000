package io.vinaykr.lookout.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.vinaykr.lookout.data.AppUsageAnalyzer
import io.vinaykr.lookout.data.Formatters
import io.vinaykr.lookout.data.LookoutState
import io.vinaykr.lookout.ui.components.AppIconBadge
import io.vinaykr.lookout.ui.components.DualLineChart
import io.vinaykr.lookout.ui.components.HorizontalFractionBar
import io.vinaykr.lookout.ui.components.IspBadge
import io.vinaykr.lookout.ui.components.KeyValueRow
import io.vinaykr.lookout.ui.components.LookoutCard
import io.vinaykr.lookout.ui.components.MiniSparkline
import io.vinaykr.lookout.ui.components.SectionHeader
import io.vinaykr.lookout.ui.components.SegmentedPills
import io.vinaykr.lookout.ui.components.SignalBars
import io.vinaykr.lookout.ui.components.StatusPill
import io.vinaykr.lookout.ui.theme.LocalLookoutColors
import kotlin.math.max
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
  state: LookoutState,
  redactIps: Boolean,
  adBusy: Boolean,
  onToggleAdProtection: (Boolean) -> Unit,
  onOpenAdSettings: () -> Unit,
  onOpenDevice: (String) -> Unit,
  onOpenNetwork: () -> Unit,
) {
  val semantic = LocalLookoutColors.current
  var rangeIdx by remember { mutableIntStateOf(0) } // 1h, 24h, 7d, 30d
  var seriesIdx by remember { mutableIntStateOf(0) } // Internet, Wi-Fi, Conns
  val appLeaders = remember(state.devices, state.dns.apps) {
    AppUsageAnalyzer.summarizeByApp(state.devices, state.dns.apps)
  }
  val deviceTopApps = remember(state.devices) {
    AppUsageAnalyzer.summarizeByDevice(state.devices)
  }

  val histSeries = when (rangeIdx) {
    0 -> state.hist.h1
    1 -> state.hist.d1
    2 -> state.hist.w1
    else -> state.hist.m1
  }
  val rangeKey = when (rangeIdx) {
    0 -> "h1"
    1 -> "d1"
    2 -> "w1"
    else -> "m1"
  }
  val bucketTot = state.hist.totals[rangeKey]

  val memUsedPct = if (state.router.memTotalKb > 0) {
    ((state.router.memTotalKb - state.router.memAvailKb).toDouble() / state.router.memTotalKb * 100.0)
      .roundToInt()
  } else {
    0
  }

  val latCf = state.wan.latCf
  val pingText = when {
    latCf == null -> "Offline / Probing"
    latCf < 30.0 -> "Internet OK"
    latCf < 80.0 -> "Elevated ping"
    else -> "Slow response"
  }
  val pingColor = when {
    latCf == null -> semantic.warn
    latCf < 35.0 -> semantic.good
    latCf < 80.0 -> semantic.warn
    else -> semantic.bad
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    if (state.health.isNotEmpty()) {
      item {
        LookoutCard(onClick = onOpenNetwork) {
          SectionHeader(
            title = "Health Warnings",
            trailing = "${state.health.size} active",
            trailingColor = semantic.bad,
          )
          Spacer(modifier = Modifier.height(8.dp))
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            state.health.forEach { w ->
              val lvlColor = if (w.level.equals("bad", ignoreCase = true) || w.level.equals("crit", ignoreCase = true)) {
                semantic.bad
              } else {
                semantic.warn
              }
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                StatusPill(text = w.level.uppercase(), dotColor = lvlColor)
                Text(
                  text = w.text,
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurface,
                  modifier = Modifier.weight(1f),
                )
              }
            }
          }
        }
      }
    }

    // Hero status card
    item {
      LookoutCard {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.Top,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = state.router.model,
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
              text = buildString {
                append("Up ${Formatters.duration(state.router.uptime)} • ${state.devices.size} online")
                state.router.tempC?.let { append(" • ${it.roundToInt()}°C") }
                if (state.nodes.isNotEmpty()) append(" • ${state.nodes.size} APs")
              },
              style = MaterialTheme.typography.bodyMedium,
              color = semantic.mutedText,
            )
          }
          Spacer(modifier = Modifier.width(8.dp))
          StatusPill(text = pingText, dotColor = pingColor)
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Live throughput + sparkline
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              Text(
                text = "↓ ${Formatters.mbpsValue(state.wan.downBps)}",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = semantic.accent,
              )
              Text(
                text = "Mbps",
                style = MaterialTheme.typography.labelLarge,
                color = semantic.mutedText,
                modifier = Modifier.padding(bottom = 4.dp),
              )
            }
            Text(
              text = "↑ ${Formatters.mbpsWithUnit(state.wan.upBps)} • Today ↓ ${Formatters.bytes(state.wan.todayRx)} / ↑ ${Formatters.bytes(state.wan.todayTx)}",
              style = MaterialTheme.typography.bodyMedium,
              color = semantic.mutedText,
            )
          }
          Spacer(modifier = Modifier.width(12.dp))
          MiniSparkline(
            values = state.wan.spark.takeLast(36),
            color = semantic.accent,
            modifier = Modifier
              .width(84.dp)
              .height(38.dp),
          )
        }

        Spacer(modifier = Modifier.height(12.dp))
        HorizontalDivider(color = semantic.cardBorder)
        Spacer(modifier = Modifier.height(10.dp))

        // ISP & Latency row
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          IspBadge(isp = state.wan.isp, org = state.wan.ispOrg)
          Text(
            text = Formatters.redactIp(state.wan.ip, redactIps).ifBlank { "No WAN IP" },
            style = MaterialTheme.typography.labelLarge,
            color = semantic.mutedText,
          )
        }

        Spacer(modifier = Modifier.height(10.dp))
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          val ispChipLabel = Formatters.ispDisplayName(state.wan.isp, state.wan.ispOrg)
          LatencyChip("Cloudflare", state.wan.latCf)
          LatencyChip("Google", state.wan.latG)
          LatencyChip(ispChipLabel, state.wan.latIsp)
        }
      }
    }

    // Traffic History Card
    item {
      LookoutCard {
        val totalBytes = when (seriesIdx) {
          1 -> bucketTot?.wifi ?: 0L
          2 -> state.router.conntrack.toLong()
          else -> (bucketTot?.rx ?: state.wan.todayRx) + (bucketTot?.tx ?: state.wan.todayTx)
        }
        val headline = when (seriesIdx) {
          2 -> "${state.router.conntrack} open"
          else -> Formatters.bytes(totalBytes)
        }
        SectionHeader(
          title = "Traffic",
          trailing = headline,
          trailingColor = semantic.accent,
        )
        Spacer(modifier = Modifier.height(10.dp))

        SegmentedPills(
          options = listOf("1h", "24h", "7d", "30d"),
          selectedIndex = rangeIdx,
          onSelect = { rangeIdx = it },
        )
        Spacer(modifier = Modifier.height(8.dp))
        SegmentedPills(
          options = listOf("Internet", "Wi-Fi", "Connections"),
          selectedIndex = seriesIdx,
          onSelect = { seriesIdx = it },
        )
        Spacer(modifier = Modifier.height(12.dp))

        val primary = when (seriesIdx) {
          1 -> histSeries.wifi
          2 -> histSeries.conn.map { it.toDouble() }
          else -> histSeries.down
        }
        val secondary = if (seriesIdx == 0) histSeries.up else emptyList()
        val pColor = when (seriesIdx) {
          1 -> semantic.wifiAccent
          2 -> semantic.warn
          else -> semantic.accent
        }

        DualLineChart(
          primary = primary,
          secondary = secondary,
          primaryColor = pColor,
          secondaryColor = semantic.upAccent,
          barsMode = (seriesIdx == 2),
          modifier = Modifier
            .fillMaxWidth()
            .height(145.dp),
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          val peak = primary.maxOrNull() ?: 0.0
          Text(
            text = when (seriesIdx) {
              2 -> "Peak ${peak.roundToInt()} connections"
              else -> "Peak ${Formatters.mbpsFromRawMbps(peak)} Mbps"
            },
            style = MaterialTheme.typography.labelLarge,
            color = semantic.mutedText,
          )
          if (seriesIdx == 0) {
            Text(
              text = "Blue ↓  Purple ↑",
              style = MaterialTheme.typography.labelLarge,
              color = semantic.mutedText,
            )
          }
        }
      }
    }

    // AdGuard Home / adblock-lean-plus / Ad Blocker Quick Control Card
    item {
      val ag = state.adguard
      val abl = state.adblockLean
      val ab = state.adblock
      val engine = state.activeAdEngine()
      val isAg = engine == "adguard"
      val isAbl = engine == "adblock-lean-plus"
      val active = when {
        isAg -> ag.activeOn
        isAbl -> abl.active
        else -> ab.on
      }
      val ablHasStats = isAbl && abl.statsMode != "off" && abl.total != null
      val blockedToday = when {
        isAg -> ag.today
        ablHasStats -> abl.today ?: 0
        isAbl -> 0
        else -> ab.today
      }
      val dnsTotal = when {
        ablHasStats -> abl.total
        isAg -> ag.total.coerceAtLeast(state.dns.today)
        else -> state.dns.today
      }
      val dnsAllowed = if (ablHasStats) (abl.allowed ?: (dnsTotal - blockedToday).coerceAtLeast(0)) else (dnsTotal - blockedToday).coerceAtLeast(0)
      val dnsCached = if (ablHasStats) (abl.cached ?: 0) else state.dns.cached
      val pct = if (dnsTotal > 0) (blockedToday.toDouble() / dnsTotal * 100.0) else 0.0

      LookoutCard(onClick = onOpenAdSettings) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = when {
                isAg -> "AdGuard Home"
                isAbl -> "adblock-lean-plus"
                else -> "Ad Blocker"
              },
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold,
            )
            Text(
              text = when {
                isAg && !ag.running -> "Service stopped • Tap for controls"
                isAg && !ag.protection -> "Protection paused • Tap for settings"
                isAg -> "${ag.filtersCount} lists • ${if (ag.doh) "DoH active" else ag.mode}"
                isAbl && abl.busy -> "Busy (${abl.busyAction ?: "updating"}) • Tap for status"
                isAbl && abl.paused -> "Paused • ${abl.entries} domains ready"
                isAbl && !abl.active -> "Service stopped • Tap for controls"
                isAbl -> buildString {
                  append("${abl.engine} • ${abl.listsCount} lists")
                  if (abl.dohBlock) append(" • DoH blocked")
                  if (abl.encryptedDns) append(" • DoH")
                }
                ab.on -> "${ab.count} blocked domains active"
                else -> "Network-wide DNS protection off"
              },
              style = MaterialTheme.typography.bodyMedium,
              color = semantic.mutedText,
            )
          }
          Switch(
            checked = active,
            enabled = !adBusy && (!isAg || ag.running) && (!isAbl || !abl.busy),
            onCheckedChange = onToggleAdProtection,
          )
        }
        Spacer(modifier = Modifier.height(10.dp))
        if (ablHasStats) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            MetricTile(
              label = "Total ads blocked",
              value = blockedToday.toString(),
              sub = "${String.format(java.util.Locale.US, "%.1f", pct)}% of queries",
              modifier = Modifier.weight(1f),
            )
            MetricTile(
              label = "Total queries",
              value = dnsTotal.toString(),
              sub = "$dnsAllowed allowed",
              modifier = Modifier.weight(1f),
            )
          }
          Spacer(modifier = Modifier.height(8.dp))
          val cacheBase = if (dnsAllowed > 0) dnsAllowed else (dnsCached + (abl.fwd ?: 0))
          val cachePct = if (cacheBase > 0) (dnsCached.toDouble() / cacheBase * 100.0) else 0.0
          val speedVal = buildString {
            if (abl.localUs != null) append("${abl.localUs} µs")
            if (abl.upstreamMs != null) {
              if (isNotEmpty()) append(" • ")
              append("${abl.upstreamMs} ms")
            }
          }.ifBlank { "Active" }
          val domCompact = if (abl.entries >= 1_000_000) String.format(java.util.Locale.US, "%.2fM", abl.entries / 1_000_000.0)
          else if (abl.entries >= 1_000) "${abl.entries / 1_000}k" else "${abl.entries}"
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            MetricTile(
              label = "From cache",
              value = "${String.format(java.util.Locale.US, "%.1f", cachePct)}%",
              sub = "$dnsCached cached",
              modifier = Modifier.weight(1f),
            )
            MetricTile(
              label = "Filter / Lists",
              value = speedVal,
              sub = "$domCompact domains • ${abl.listsCount} lists",
              modifier = Modifier.weight(1f),
            )
          }
        } else if (isAbl) {
          val memMb = if (abl.engineRssKb >= 1024) "${String.format(java.util.Locale.US, "%.1f", abl.engineRssKb / 1024.0)} MB" else "${abl.engineRssKb} KB"
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            MetricTile(
              label = "Domains blocked",
              value = "${abl.entries}",
              sub = "${abl.allowEntries} allowed • ${abl.listsCount} lists",
              modifier = Modifier.weight(1f),
            )
            MetricTile(
              label = if (abl.engineRssKb > 0) "Filter memory" else "Stats mode",
              value = if (abl.engineRssKb > 0) memMb else "Off",
              sub = if (abl.persist) "Flash persist" else "RAM mode",
              modifier = Modifier.weight(1f),
            )
          }
        } else {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            MetricTile(
              label = "Blocked today",
              value = blockedToday.toString(),
              sub = "${String.format(java.util.Locale.US, "%.1f", pct)}% of DNS",
              modifier = Modifier.weight(1f),
            )
            MetricTile(
              label = "DNS today",
              value = dnsTotal.toString(),
              sub = "$dnsCached cached",
              modifier = Modifier.weight(1f),
            )
          }
        }
        val topBlocked = when {
          isAg -> ag.top.ifEmpty { ab.top }
          isAbl -> abl.top
          else -> ab.top
        }.take(5)
        if (active && topBlocked.isNotEmpty()) {
          Spacer(modifier = Modifier.height(10.dp))
          Text(
            text = "Top blocked today",
            style = MaterialTheme.typography.labelMedium,
            color = semantic.mutedText,
          )
          Spacer(modifier = Modifier.height(4.dp))
          Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            topBlocked.forEach { item ->
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = item.name,
                  style = MaterialTheme.typography.bodyMedium,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                  text = "${item.count}",
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = FontWeight.SemiBold,
                  color = semantic.mutedText,
                )
              }
            }
          }
        }
      }
    }

    // Router Health + Radios summary
    item {
      LookoutCard {
        SectionHeader(
          title = "Router Health",
          trailing = "Load ${state.router.load}",
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          MetricTile(
            label = "CPU",
            value = "${state.router.cpu.roundToInt()}%",
            sub = state.router.soc.take(18),
            modifier = Modifier.weight(1f),
          )
          MetricTile(
            label = "Memory",
            value = "$memUsedPct%",
            sub = "${Formatters.kb(state.router.memAvailKb)} free",
            modifier = Modifier.weight(1f),
          )
          MetricTile(
            label = "Conns",
            value = "${state.router.conntrack}",
            sub = "max ${state.router.conntrackMax}",
            modifier = Modifier.weight(1f),
          )
        }
        if (state.radios.isNotEmpty()) {
          Spacer(modifier = Modifier.height(12.dp))
          HorizontalDivider(color = semantic.cardBorder)
          Spacer(modifier = Modifier.height(8.dp))
          state.radios.forEach { r ->
            KeyValueRow(
              label = "${r.band} GHz • ${r.ssid.ifBlank { r.ifname }}",
              value = "Ch ${r.channel} (${r.width} MHz) • ${r.txPower} dBm",
            )
          }
        }
      }
    }

    // Wi-Fi Health Checks
    item {
      val wifiDevs = state.devices.filter { !it.wired }
      val n = wifiDevs.size
      val goodSig = wifiDevs.count { (it.sig ?: -99) > -70 }
      val fastLink = wifiDevs.count { max(it.linkTx ?: 0.0, it.linkRx ?: 0.0) >= 100.0 }
      LookoutCard(onClick = onOpenNetwork) {
        SectionHeader(
          title = "Wi-Fi Health",
          trailing = "$n wireless",
        )
        Spacer(modifier = Modifier.height(8.dp))
        KeyValueRow("Strong signal (> -70 dBm)", "$goodSig / $n", if (n == 0 || goodSig == n) semantic.good else semantic.warn)
        KeyValueRow("Fast link (≥ 100 Mbps)", "$fastLink / $n", if (n == 0 || fastLink == n) semantic.good else semantic.warn)
        KeyValueRow("DNS failed lookups", "${state.dns.fail}", if (state.dns.fail == 0) semantic.good else semantic.warn)
      }
    }

    // Top Active Devices
    item {
      val topDevs = state.devices.sortedByDescending { it.downBps + it.upBps }.take(6)
      LookoutCard {
        SectionHeader(title = "Top Devices", trailing = "${state.devices.size} online")
        Spacer(modifier = Modifier.height(10.dp))
        if (topDevs.isEmpty()) {
          Text(
            text = "No active devices reported",
            style = MaterialTheme.typography.bodyMedium,
            color = semantic.mutedText,
          )
        } else {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            topDevs.forEach { d ->
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(10.dp))
                  .clickable { onOpenDevice(d.mac) }
                  .padding(vertical = 6.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  modifier = Modifier.weight(1f),
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  SignalBars(dbm = if (d.wired) null else d.sig)
                  Column {
                    Text(
                      text = d.displayName,
                      style = MaterialTheme.typography.bodyLarge,
                      fontWeight = FontWeight.Medium,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text = if (d.wired) "Wired ${d.port ?: "LAN"}" else "${d.band ?: "Wi-Fi"} GHz • ${d.sig ?: 0} dBm",
                      style = MaterialTheme.typography.labelMedium,
                      color = semantic.mutedText,
                    )
                  }
                }
                Text(
                  text = "↓ ${Formatters.mbpsValue(d.downBps)} Mbps",
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = FontWeight.SemiBold,
                  color = semantic.accent,
                )
              }
            }
          }
        }
      }
    }

    // Top Apps & Per-Device Usage Attribution
    if (appLeaders.isNotEmpty() || deviceTopApps.isNotEmpty()) {
      item {
        var appViewMode by rememberSaveable { mutableIntStateOf(0) } // 0 = By App, 1 = By Device
        LookoutCard {
          SectionHeader(
            title = "Top Apps",
            trailing = if (appViewMode == 0) "${appLeaders.size} tracked" else "${deviceTopApps.size} active",
          )
          Spacer(modifier = Modifier.height(8.dp))
          SegmentedPills(
            options = listOf("By App", "By Device"),
            selectedIndex = appViewMode,
            onSelect = { appViewMode = it },
            modifier = Modifier.fillMaxWidth(),
          )
          Spacer(modifier = Modifier.height(10.dp))

          if (appViewMode == 0) {
            val shownApps = appLeaders.take(8)
            val maxApp = max(shownApps.maxOfOrNull { it.totalQueries } ?: 1, 1).toFloat()
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
              shownApps.forEach { app ->
                val leader = app.topDevice
                val rowMod = if (leader != null) {
                  Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onOpenDevice(leader.mac) }
                    .padding(vertical = 2.dp)
                } else {
                  Modifier.fillMaxWidth()
                }
                Column(
                  modifier = rowMod,
                  verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                      modifier = Modifier.weight(1f),
                    ) {
                      AppIconBadge(appName = app.appName, size = 22.dp)
                      Text(
                        text = app.appName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                      )
                      if (app.liveDeviceCount > 0) {
                        Surface(
                          shape = RoundedCornerShape(6.dp),
                          color = semantic.pillSurface,
                        ) {
                          Text(
                            text = if (app.liveDeviceCount == 1) "Live" else "${app.liveDeviceCount} live",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = semantic.good,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                          )
                        }
                      }
                    }
                    Text(
                      text = if (app.totalQueries > 0) "${app.totalQueries} DNS" else "${app.openConns} open",
                      style = MaterialTheme.typography.labelLarge,
                      color = semantic.mutedText,
                    )
                  }
                  LinearProgressIndicator(
                    progress = { (app.totalQueries / maxApp).coerceIn(0.03f, 1f) },
                    modifier = Modifier
                      .fillMaxWidth()
                      .height(6.dp)
                      .clip(RoundedCornerShape(3.dp)),
                    color = if (app.liveDeviceCount > 0) semantic.good else semantic.accent,
                    trackColor = semantic.pillSurface,
                  )
                  if (leader != null) {
                    val topTxt = buildString {
                      append("Most used by ${leader.deviceName}")
                      if (leader.queries > 0) append(" (${leader.queries})")
                      else if (leader.openConns > 0) append(" (${leader.openConns} open)")
                      if (app.otherDevices.isNotEmpty()) {
                        val extra = app.otherDevices.take(2).joinToString(", ") {
                          if (it.queries > 0) "${it.deviceName} (${it.queries})" else it.deviceName
                        }
                        append(" • also $extra")
                      }
                    }
                    Text(
                      text = topTxt,
                      style = MaterialTheme.typography.labelMedium,
                      color = semantic.mutedText,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
              }
            }
          } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
              deviceTopApps.take(8).forEach { dev ->
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onOpenDevice(dev.mac) }
                    .padding(vertical = 6.dp, horizontal = 4.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    SignalBars(dbm = if (dev.wired) null else dev.sig)
                    Column {
                      Text(
                        text = dev.deviceName,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                      val alsoTxt = if (dev.runnerUps.isNotEmpty()) {
                        " • also " + dev.runnerUps.joinToString(", ") { "${it.name} (${it.count})" }
                      } else {
                        ""
                      }
                      Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                      ) {
                        AppIconBadge(appName = dev.topApp.name, size = 16.dp)
                        Text(
                          text = "Top: ${dev.topApp.name} (${dev.topApp.count})$alsoTxt",
                          style = MaterialTheme.typography.labelMedium,
                          color = semantic.mutedText,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                        )
                      }
                    }
                  }
                  if (dev.topApp.name in dev.openNowApps) {
                    Text(
                      text = "Live",
                      style = MaterialTheme.typography.labelLarge,
                      fontWeight = FontWeight.SemiBold,
                      color = semantic.good,
                    )
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun LatencyChip(label: String, ms: Double?) {
  val semantic = LocalLookoutColors.current
  val col = when {
    ms == null -> semantic.mutedText
    ms < 35.0 -> semantic.good
    ms < 80.0 -> semantic.warn
    else -> semantic.bad
  }
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = semantic.pillSurface,
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      Box(
        modifier = Modifier
          .size(6.dp)
          .clip(RoundedCornerShape(3.dp))
          .background(col),
      )
      Text(
        text = "$label: ${if (ms != null) "${String.format(java.util.Locale.US, "%.1f", ms)} ms" else "—"}",
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurface,
      )
    }
  }
}

@Composable
fun MetricTile(
  label: String,
  value: String,
  sub: String,
  modifier: Modifier = Modifier,
) {
  val semantic = LocalLookoutColors.current
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(12.dp),
    color = semantic.pillSurface,
  ) {
    Column(modifier = Modifier.padding(12.dp)) {
      Text(text = label, style = MaterialTheme.typography.labelMedium, color = semantic.mutedText)
      Spacer(modifier = Modifier.height(4.dp))
      Text(text = value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
      Spacer(modifier = Modifier.height(2.dp))
      Text(
        text = sub,
        style = MaterialTheme.typography.labelMedium,
        color = semantic.mutedText,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}
