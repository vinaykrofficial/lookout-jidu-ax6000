package io.vinaykr.lookout.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.vinaykr.lookout.data.DayUsage
import io.vinaykr.lookout.data.Formatters
import io.vinaykr.lookout.data.InsightsData
import io.vinaykr.lookout.data.LookoutState
import io.vinaykr.lookout.ui.components.BarSeriesChart
import io.vinaykr.lookout.ui.components.HorizontalFractionBar
import io.vinaykr.lookout.ui.components.KeyValueRow
import io.vinaykr.lookout.ui.components.LookoutCard
import io.vinaykr.lookout.ui.components.SectionHeader
import io.vinaykr.lookout.ui.components.SegmentedPills
import io.vinaykr.lookout.ui.theme.LocalLookoutColors
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun InsightsLogsScreen(
  state: LookoutState,
  insights: InsightsData?,
  insightsLoading: Boolean,
  dayUsage: DayUsage?,
  selectedDay: String?,
  dayLoading: Boolean,
  onSelectDay: (String) -> Unit,
  onRefreshInsights: () -> Unit,
  onSelectDevice: (String) -> Unit,
) {
  val semantic = LocalLookoutColors.current
  var subTab by remember { mutableIntStateOf(0) } // 0 Insights, 1 Daily Usage, 2 Events
  var eventFilter by remember { mutableStateOf("all") }
  var eventQuery by remember { mutableStateOf("") }

  Column(modifier = Modifier.fillMaxSize()) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
      SegmentedPills(
        options = listOf("30d Insights", "Daily Usage", "Events"),
        selectedIndex = subTab,
        onSelect = { subTab = it },
      )
    }

    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 20.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      when (subTab) {
        0 -> {
          if (insights == null) {
            item {
              LookoutCard {
                if (insightsLoading) {
                  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircularProgressIndicator(strokeWidth = 2.dp)
                    Text("Loading 30-day insights…")
                  }
                } else {
                  Text("Insights not loaded yet.", color = semantic.mutedText)
                  Spacer(modifier = Modifier.height(8.dp))
                  Button(onClick = onRefreshInsights) { Text("Load Insights") }
                }
              }
            }
          } else {
            // Latency & Uptime summary
            item {
              val allSamples = insights.days.flatMap { it.pingSamples }.sum()
              val allLoss = insights.days.flatMap { it.pingLoss }.sum()
              val uptimePct = if (allSamples > 0) ((allSamples - allLoss).toDouble() / allSamples * 100.0) else 100.0
              val latestPing = insights.days.lastOrNull()?.pingAvg?.filter { it > 0 } ?: emptyList()

              LookoutCard {
                SectionHeader(
                  title = "30-Day Connection Reliability",
                  trailing = "${String.format(java.util.Locale.US, "%.2f", uptimePct)}% clean",
                  trailingColor = if (uptimePct >= 99.0) semantic.good else semantic.warn,
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                  MetricTile("Tracked days", "${insights.days.size}", "Last 30d window", Modifier.weight(1f))
                  MetricTile("Outages", "${insights.outages.size}", "${allLoss} lost pings", Modifier.weight(1f))
                }
                if (latestPing.isNotEmpty()) {
                  Spacer(modifier = Modifier.height(12.dp))
                  Text("Today Hourly Ping (ms)", style = MaterialTheme.typography.labelLarge, color = semantic.mutedText)
                  Spacer(modifier = Modifier.height(6.dp))
                  BarSeriesChart(
                    values = insights.days.last().pingAvg,
                    barColor = { ms ->
                      when {
                        ms <= 0 -> semantic.chartGrid
                        ms < 40 -> semantic.good
                        ms < 90 -> semantic.warn
                        else -> semantic.bad
                      }
                    },
                    modifier = Modifier
                      .fillMaxWidth()
                      .height(74.dp),
                  )
                }
              }
            }

            // Daily Data Consumed bars
            item {
              val rxSeries = insights.days.map { it.rxBytes / 1_000_000_000.0 }
              val totalMonthBytes = insights.days.sumOf { it.rxBytes }
              LookoutCard {
                SectionHeader(
                  title = "Daily Internet Data",
                  trailing = "${Formatters.bytes(totalMonthBytes)} total",
                )
                Spacer(modifier = Modifier.height(10.dp))
                BarSeriesChart(
                  values = rxSeries,
                  barColor = { semantic.accent },
                  modifier = Modifier
                    .fillMaxWidth()
                    .height(82.dp),
                )
                Spacer(modifier = Modifier.height(8.dp))
                insights.days.takeLast(7).reversed().forEach { d ->
                  val nonZeroPings = d.pingAvg.filter { it > 0 }
                  val avgPing = if (nonZeroPings.isNotEmpty()) nonZeroPings.average().roundToInt() else 0
                  KeyValueRow(d.date, "${Formatters.bytes(d.rxBytes)} • avg ${avgPing} ms")
                }
              }
            }

            // Outages list
            item {
              LookoutCard {
                SectionHeader(title = "Outage History", trailing = "${insights.outages.size}")
                Spacer(modifier = Modifier.height(8.dp))
                if (insights.outages.isEmpty()) {
                  Text("Zero outages recorded.", color = semantic.good)
                } else {
                  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    insights.outages.takeLast(20).reversed().forEach { out ->
                      val dur = if (out.end > out.start) Formatters.duration(out.end - out.start) else "ongoing"
                      KeyValueRow(
                        label = "${Formatters.clockDate(out.start)} (${out.kind})",
                        value = dur,
                        valueColor = semantic.bad,
                      )
                    }
                  }
                }
              }
            }
          }
        }

        1 -> {
          // Date switcher pills
          item {
            Row(
              modifier = Modifier.horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              state.days.forEach { d ->
                FilterChip(
                  selected = d == selectedDay,
                  onClick = { onSelectDay(d) },
                  label = { Text(d) },
                )
              }
            }
          }

          item {
            if (dayLoading) {
              LookoutCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                  CircularProgressIndicator(strokeWidth = 2.dp)
                  Text("Loading $selectedDay…")
                }
              }
            } else if (dayUsage == null) {
              LookoutCard {
                Text("Select a day above to view device breakdown.", color = semantic.mutedText)
              }
            } else {
              val devLookup = remember(state.devices, state.offline) {
                buildMap {
                  state.offline.forEach { put(it.mac.lowercase(), it.displayName) }
                  state.devices.forEach { put(it.mac.lowercase(), it.displayName) }
                }
              }
              Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                LookoutCard {
                  SectionHeader(title = "Totals for ${dayUsage.day}")
                  Spacer(modifier = Modifier.height(8.dp))
                  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricTile("Downloaded", Formatters.bytes(dayUsage.rx), "Uploaded ${Formatters.bytes(dayUsage.tx)}", Modifier.weight(1f))
                    MetricTile("DNS Queries", "${dayUsage.dns}", "${dayUsage.blocked} blocked", Modifier.weight(1f))
                  }
                }

                LookoutCard {
                  SectionHeader(title = "Usage by Device", trailing = "${dayUsage.devices.size}")
                  Spacer(modifier = Modifier.height(10.dp))
                  val mxBytes = max(dayUsage.devices.maxOfOrNull { it.bytes } ?: 1L, 1L).toFloat()
                  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    dayUsage.devices.take(20).forEach { entry ->
                      val name = devLookup[entry.mac.lowercase()] ?: entry.mac
                      val onlineMatch = state.devices.any { it.mac.equals(entry.mac, ignoreCase = true) }
                      Column(
                        modifier = Modifier
                          .fillMaxWidth()
                          .let { m -> if (onlineMatch) m.clickable { onSelectDevice(entry.mac) } else m },
                      ) {
                        HorizontalFractionBar(
                          label = name,
                          valueText = "${Formatters.bytes(entry.bytes)} • ${entry.queries} DNS",
                          fraction = entry.bytes / mxBytes,
                          color = semantic.accent,
                        )
                        if (entry.topApps.isNotEmpty()) {
                          Text(
                            text = "Apps: ${entry.topApps.take(4).joinToString(", ") { it.name }}",
                            style = MaterialTheme.typography.labelMedium,
                            color = semantic.mutedText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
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

        else -> {
          // Events stream
          item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedTextField(
                value = eventQuery,
                onValueChange = { eventQuery = it },
                label = { Text("Search events or MAC") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
              )
              Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                listOf("all" to "All", "join" to "Joins/Leaves", "warn" to "Warnings", "crash" to "Crashes", "router" to "Router").forEach { (k, label) ->
                  FilterChip(
                    selected = eventFilter == k,
                    onClick = { eventFilter = k },
                    label = { Text(label) },
                  )
                }
              }
            }
          }

          item {
            val devLookup = remember(state.devices, state.offline) {
              buildMap {
                state.offline.forEach { put(it.mac.lowercase(), it.displayName) }
                state.devices.forEach { put(it.mac.lowercase(), it.displayName) }
              }
            }
            val q = eventQuery.trim().lowercase()
            val list = remember(state.events, eventFilter, q) {
              state.events
                .asReversed()
                .filter { ev ->
                  when (eventFilter) {
                    "join" -> ev.kind == "join" || ev.kind == "leave"
                    "warn" -> ev.kind == "warn"
                    "crash" -> ev.kind == "crash" || ev.kind == "err"
                    "router" -> ev.kind == "router" || ev.mac == null
                    else -> true
                  }
                }
                .filter { ev ->
                  if (q.isBlank()) true else {
                    ev.text.lowercase().contains(q) || (ev.mac?.lowercase()?.contains(q) == true)
                  }
                }
                .take(80)
            }
            LookoutCard {
              SectionHeader(title = "Event Log", trailing = "${list.size} events")
              Spacer(modifier = Modifier.height(8.dp))
              if (list.isEmpty()) {
                Text("No matching events.", color = semantic.mutedText)
              } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                  list.forEach { ev ->
                    val kindColor = when (ev.kind) {
                      "crash", "err" -> semantic.bad
                      "warn", "leave" -> semantic.warn
                      "join" -> semantic.good
                      else -> semantic.accent
                    }
                    Surface(
                      shape = RoundedCornerShape(10.dp),
                      color = semantic.pillSurface,
                      modifier = Modifier.fillMaxWidth(),
                    ) {
                      Column(modifier = Modifier.padding(10.dp)) {
                        Row(
                          modifier = Modifier.fillMaxWidth(),
                          horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                          val who = ev.mac?.let { devLookup[it.lowercase()] ?: it } ?: "Router"
                          Text(
                            text = who,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = kindColor,
                          )
                          Text(
                            text = Formatters.clock(ev.ts),
                            style = MaterialTheme.typography.labelMedium,
                            color = semantic.mutedText,
                          )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(text = ev.text, style = MaterialTheme.typography.bodyMedium)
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
  }
}
