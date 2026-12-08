package io.vinaykr.lookout.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import io.vinaykr.lookout.data.Formatters
import io.vinaykr.lookout.data.InsightsData
import io.vinaykr.lookout.data.LookoutState
import io.vinaykr.lookout.data.WifiSurvey
import io.vinaykr.lookout.ui.RoomMeasureState
import io.vinaykr.lookout.ui.components.CountryTrafficEntry
import io.vinaykr.lookout.ui.components.HorizontalFractionBar
import io.vinaykr.lookout.ui.components.InteractiveGlobeCard
import io.vinaykr.lookout.ui.components.IspBadge
import io.vinaykr.lookout.ui.components.KeyValueRow
import io.vinaykr.lookout.ui.components.LookoutCard
import io.vinaykr.lookout.ui.components.LookoutIcons
import io.vinaykr.lookout.ui.components.SectionHeader
import io.vinaykr.lookout.ui.components.SegmentedPills
import io.vinaykr.lookout.ui.components.SignalBars
import io.vinaykr.lookout.ui.theme.LocalLookoutColors
import kotlin.math.max
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NetworkScreen(
  state: LookoutState,
  insights: InsightsData?,
  wifiSurvey: WifiSurvey?,
  roomMeasure: RoomMeasureState,
  redactIps: Boolean,
  onSelectDevice: (String) -> Unit,
  onMeasureRoom: (String) -> Unit,
  onDeleteRoom: (String) -> Unit,
  onRefreshInsights: () -> Unit,
) {
  val semantic = LocalLookoutColors.current
  var subTab by remember { mutableIntStateOf(0) } // 0 Topology, 1 Wi-Fi & Rooms, 2 Live Feed, 3 Data Map
  var feedFilter by remember { mutableStateOf("") }
  var roomDraft by remember { mutableStateOf("") }

  Column(modifier = Modifier.fillMaxSize()) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
      SegmentedPills(
        options = listOf("Topology", "Wi-Fi", "Feed", "Data Map"),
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
          // ISP -> Router Root Card
          item {
            LookoutCard {
              SectionHeader(title = "Network Topology", trailing = "${state.devices.size} active links")
              Spacer(modifier = Modifier.height(10.dp))
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                IspBadge(isp = state.wan.isp, org = state.wan.ispOrg)
                Text(
                  text = "↓ ${Formatters.mbpsWithUnit(state.wan.downBps)} • ↑ ${Formatters.mbpsWithUnit(state.wan.upBps)}",
                  style = MaterialTheme.typography.labelLarge,
                  color = semantic.accent,
                )
              }
              Spacer(modifier = Modifier.height(8.dp))
              HorizontalDivider(color = semantic.cardBorder)
              Spacer(modifier = Modifier.height(8.dp))
              KeyValueRow("Gateway Router", state.router.model)
              KeyValueRow("LAN / Port", "${Formatters.redactIp(state.router.lanIp, redactIps)} (${state.router.lanIf})")
              KeyValueRow("WAN / Peer", "${Formatters.redactIp(state.wan.ip, redactIps)} / ${Formatters.redactIp(state.wan.peer, redactIps)}")
            }
          }

          val band5 = state.devices.filter { !it.wired && it.band == "5" }
          val band24 = state.devices.filter { !it.wired && it.band == "2.4" }
          val wired = state.devices.filter { it.wired }

          listOf(
            Triple("5 GHz Wi-Fi", band5, semantic.accent),
            Triple("2.4 GHz Wi-Fi", band24, semantic.wifiAccent),
            Triple("Wired Ethernet", wired, semantic.good),
          ).forEach { (title, list, accent) ->
            item {
              LookoutCard {
                SectionHeader(
                  title = title,
                  trailing = "${list.size} device${if (list.size == 1) "" else "s"}",
                  trailingColor = accent,
                )
                Spacer(modifier = Modifier.height(8.dp))
                if (list.isEmpty()) {
                  Text("No devices connected", color = semantic.mutedText)
                } else {
                  FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    list.forEach { d ->
                      Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = semantic.pillSurface,
                        modifier = Modifier.clickable { onSelectDevice(d.mac) },
                      ) {
                        Row(
                          modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                          verticalAlignment = Alignment.CenterVertically,
                          horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                          SignalBars(dbm = if (d.wired) null else d.sig)
                          Column {
                            Text(
                              text = d.displayName,
                              style = MaterialTheme.typography.labelLarge,
                              fontWeight = FontWeight.SemiBold,
                              maxLines = 1,
                              overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                              text = buildString {
                                if (d.wired) append(d.port ?: "LAN") else append("${d.sig ?: 0} dBm")
                                if (d.downBps > 50_000) append(" • ↓ ${Formatters.mbpsValue(d.downBps)}M")
                              },
                              style = MaterialTheme.typography.labelMedium,
                              color = semantic.mutedText,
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

        1 -> {
          // Wi-Fi Radios + Retries
          item {
            LookoutCard {
              SectionHeader(title = "Wi-Fi Radios", trailing = "${state.radios.size} active")
              Spacer(modifier = Modifier.height(8.dp))
              if (state.radios.isEmpty()) {
                Text("No active radios reported", color = semantic.mutedText)
              } else {
                state.radios.forEach { r ->
                  Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    KeyValueRow("${r.band} GHz • ${r.ssid.ifBlank { r.ifname }}", "Ch ${r.channel} • ${r.width} MHz • ${r.txPower} dBm")
                  }
                }
              }
              Spacer(modifier = Modifier.height(6.dp))
              HorizontalDivider(color = semantic.cardBorder)
              Spacer(modifier = Modifier.height(6.dp))
              val avg5 = state.retry5.takeLast(5).average().takeIf { !it.isNaN() } ?: 0.0
              val avg24 = state.retry24.takeLast(5).average().takeIf { !it.isNaN() } ?: 0.0
              KeyValueRow("5 GHz recent retries", "${avg5.toInt()}%")
              KeyValueRow("2.4 GHz recent retries", "${avg24.toInt()}%")
            }
          }

          // Live Room Coverage Tester
          item {
            LookoutCard {
              SectionHeader(
                title = "Room Coverage Tester",
                trailing = wifiSurvey?.sta?.let { "${it.sig} dBm (${it.band} GHz)" } ?: "Wi-Fi client needed",
              )
              Spacer(modifier = Modifier.height(8.dp))
              wifiSurvey?.sta?.let { sta ->
                KeyValueRow("This phone SSID", sta.ssid.ifBlank { "—" })
                KeyValueRow("Live Signal / Link", "${sta.sig} dBm • ${sta.linkTx.toInt()} Mbps Tx")
              } ?: Text(
                text = "Connect this phone directly to your router Wi-Fi to measure rooms.",
                style = MaterialTheme.typography.bodyMedium,
                color = semantic.mutedText,
              )

              Spacer(modifier = Modifier.height(10.dp))
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                OutlinedTextField(
                  value = roomDraft,
                  onValueChange = { roomDraft = it },
                  label = { Text("Room name") },
                  placeholder = { Text("Living Room, Bedroom…") },
                  singleLine = true,
                  enabled = !roomMeasure.running,
                  shape = RoundedCornerShape(12.dp),
                  modifier = Modifier.weight(1f),
                )
                Button(
                  onClick = { onMeasureRoom(roomDraft) },
                  enabled = !roomMeasure.running && roomDraft.isNotBlank(),
                  shape = RoundedCornerShape(12.dp),
                  modifier = Modifier.height(52.dp),
                ) {
                  Text(if (roomMeasure.running) "${roomMeasure.samplesTaken}/10" else "Measure")
                }
              }
              if (roomMeasure.running) {
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                  progress = { roomMeasure.samplesTaken / roomMeasure.totalSamples.toFloat() },
                  modifier = Modifier.fillMaxWidth(),
                )
              }
            }
          }

          // Saved Rooms Comparison
          item {
            val rooms = wifiSurvey?.rooms.orEmpty()
            LookoutCard {
              SectionHeader(title = "Saved Rooms", trailing = "${rooms.size}")
              Spacer(modifier = Modifier.height(8.dp))
              if (rooms.isEmpty()) {
                Text("No room readings saved yet.", color = semantic.mutedText)
              } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                  rooms.forEach { room ->
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                      Column(modifier = Modifier.weight(1f)) {
                        Text(room.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
                        val b5Text = room.b5?.let { "5G: ${it.sig} dBm (${it.link.toInt()}M)" } ?: "5G: —"
                        val b24Text = room.b24?.let { "2.4G: ${it.sig} dBm (${it.link.toInt()}M)" } ?: "2.4G: —"
                        Text("$b5Text • $b24Text", style = MaterialTheme.typography.bodyMedium, color = semantic.mutedText)
                      }
                      IconButton(onClick = { onDeleteRoom(room.name) }) {
                        Icon(
                          imageVector = LookoutIcons.Delete,
                          contentDescription = "Delete room",
                          tint = semantic.mutedText,
                          modifier = Modifier.size(18.dp),
                        )
                      }
                    }
                    HorizontalDivider(color = semantic.cardBorder)
                  }
                }
              }
            }
          }
        }

        2 -> {
          // Live Connections Feed
          item {
            OutlinedTextField(
              value = feedFilter,
              onValueChange = { feedFilter = it },
              label = { Text("Filter connections (IP, port, tcp/udp)") },
              singleLine = true,
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier.fillMaxWidth(),
            )
          }

          item {
            val q = feedFilter.trim().lowercase()
            val devByIp = remember(state.devices) { state.devices.associateBy { it.ip } }
            val rows = remember(state.feed, q) {
              state.feed.filter { f ->
                if (q.isBlank()) true else {
                  f.srcIp.contains(q) || f.dstIp.contains(q) || f.proto.lowercase().contains(q) || f.dport.toString().contains(q)
                }
              }.take(80)
            }
            LookoutCard {
              SectionHeader(title = "Live Connections", trailing = "${rows.size} shown")
              Spacer(modifier = Modifier.height(8.dp))
              if (rows.isEmpty()) {
                Text("No matching live flows.", color = semantic.mutedText)
              } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                  rows.forEach { f ->
                    val srcLabel = devByIp[f.srcIp]?.displayName ?: Formatters.redactIp(f.srcIp, redactIps)
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.SpaceBetween,
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      Column(modifier = Modifier.weight(1f)) {
                        Text(
                          text = "$srcLabel → ${Formatters.redactIp(f.dstIp, redactIps)}:${f.dport}",
                          style = MaterialTheme.typography.bodyMedium,
                          fontWeight = FontWeight.Medium,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                          text = "${f.proto.uppercase()} • ${Formatters.clock(f.ts)}",
                          style = MaterialTheme.typography.labelMedium,
                          color = semantic.mutedText,
                        )
                      }
                      Spacer(modifier = Modifier.width(8.dp))
                      Text(
                        text = if (f.bytes > 0) Formatters.bytes(f.bytes) else "open",
                        style = MaterialTheme.typography.labelLarge,
                        color = semantic.accent,
                      )
                    }
                  }
                }
              }
            }
          }
        }

        else -> {
          // Where Data Goes (Interactive Globe, Geo & Server Owners)
          item {
            if (insights == null) {
              LookoutCard {
                Text("Loading server geography…", color = semantic.mutedText)
                Spacer(modifier = Modifier.height(8.dp))
                Button(onClick = onRefreshInsights) { Text("Load Geo Data") }
              }
            } else {
              var mapPeriodIdx by remember { mutableIntStateOf(1) } // 0 Now, 1 Today, 2 7d, 3 30d
              var selectedCountry by remember { mutableStateOf<String?>("IN") }

              val daySlice = when (mapPeriodIdx) {
                0 -> emptyList()
                1 -> insights.days.takeLast(1)
                2 -> insights.days.takeLast(7)
                else -> insights.days.takeLast(30)
              }

              val countryMap = remember(insights, mapPeriodIdx) {
                if (mapPeriodIdx == 0) {
                  insights.nowGeo?.countries ?: emptyMap()
                } else {
                  buildMap {
                    daySlice.forEach { d ->
                      d.geoCountries.forEach { (k, v) -> put(k, (get(k) ?: 0L) + v) }
                    }
                  }
                }
              }

              val ownerMap = remember(insights, mapPeriodIdx) {
                if (mapPeriodIdx == 0) {
                  val direct = insights.nowGeo?.owners.orEmpty()
                  if (direct.isNotEmpty()) direct else {
                    buildMap {
                      insights.nowGeo?.top.orEmpty().forEach { p ->
                        val o = p.owner ?: return@forEach
                        put(o, (get(o) ?: 0L) + p.bytes)
                      }
                    }
                  }
                } else {
                  buildMap {
                    daySlice.forEach { d ->
                      d.geoOwners.forEach { (k, v) -> put(k, (get(k) ?: 0L) + v) }
                    }
                  }
                }
              }

              val totalGeo = max(countryMap.values.sum(), 1L)
              val realCountryRegex = remember { Regex("^[A-Z]{2}$") }
              val countries = remember(countryMap) {
                countryMap.entries
                  .filter { it.value > 0L && realCountryRegex.matches(it.key) }
                  .sortedByDescending { it.value }
              }
              val globeEntries = remember(countries, totalGeo) {
                countries.map { (cc, b) ->
                  CountryTrafficEntry(
                    code = cc,
                    bytes = b,
                    pct = b.toDouble() / totalGeo * 100.0,
                    isHome = cc == "IN",
                  )
                }
              }

              val homeBytes = countryMap["IN"] ?: 0L
              val homePct = (homeBytes.toDouble() / totalGeo * 100.0).roundToInt()
              val owners = remember(ownerMap) {
                ownerMap.entries.filter { it.key != "~" && it.value > 0L }.sortedByDescending { it.value }
              }

              Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SegmentedPills(
                  options = listOf("Now", "Today", "7 days", "30 days"),
                  selectedIndex = mapPeriodIdx,
                  onSelect = { mapPeriodIdx = it },
                )

                LookoutCard {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Column {
                      Text(
                        text = "$homePct% stays in India",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = semantic.good,
                      )
                      Text(
                        text = "${countries.size} countries reached • ${Formatters.bytes(totalGeo)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = semantic.mutedText,
                      )
                    }
                    insights.probeQueue?.let { pq ->
                      Text(
                        text = "${pq.done}/${pq.done + pq.todo} probed",
                        style = MaterialTheme.typography.labelLarge,
                        color = semantic.accent,
                      )
                    }
                  }
                }

                InteractiveGlobeCard(
                  countries = globeEntries,
                  selectedCountry = selectedCountry,
                  onSelectCountry = { selectedCountry = it },
                )

                selectedCountry?.let { selCode ->
                  val selBytes = countryMap[selCode]
                  if (selBytes != null && selBytes > 0L) {
                    val selPct = selBytes.toDouble() / totalGeo * 100.0
                    val topApps = daySlice
                      .flatMap { it.geoAppsByCountry[selCode]?.entries ?: emptySet() }
                      .groupBy({ it.key }, { it.value })
                      .mapValues { (_, vals) -> vals.sum() }
                      .entries
                      .filter { !it.key.startsWith("~") }
                      .sortedByDescending { it.value }
                      .take(4)
                    LookoutCard {
                      SectionHeader(
                        title = "${Formatters.countryName(selCode)} ($selCode)",
                        trailing = "${Formatters.bytes(selBytes)} (${String.format(java.util.Locale.US, "%.1f", selPct)}%)",
                        trailingColor = semantic.accent,
                      )
                      if (topApps.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                          text = "Top services: ${topApps.joinToString(", ") { it.key }}",
                          style = MaterialTheme.typography.bodyMedium,
                          color = semantic.mutedText,
                        )
                      }
                    }
                  }
                }

                LookoutCard {
                  SectionHeader(
                    title = "Countries Reached",
                    trailing = "${countries.size}",
                  )
                  Spacer(modifier = Modifier.height(10.dp))
                  if (countries.isEmpty()) {
                    Text("No country telemetry yet.", color = semantic.mutedText)
                  } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                      countries.take(12).forEach { (code, b) ->
                        HorizontalFractionBar(
                          label = "${Formatters.countryName(code)} ($code)",
                          valueText = Formatters.bytes(b),
                          fraction = b / totalGeo.toFloat(),
                          color = if (code == "IN") semantic.good else semantic.accent,
                          modifier = Modifier.clickable { selectedCountry = code },
                        )
                      }
                    }
                  }
                }

                LookoutCard {
                  SectionHeader(title = "Top Server Owners & CDNs")
                  Spacer(modifier = Modifier.height(10.dp))
                  val mxOwner = max(owners.maxOfOrNull { it.value } ?: 1L, 1L).toFloat()
                  if (owners.isEmpty()) {
                    Text("No carrier/owner totals yet.", color = semantic.mutedText)
                  } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                      owners.take(10).forEach { (name, b) ->
                        HorizontalFractionBar(
                          label = name,
                          valueText = Formatters.bytes(b),
                          fraction = b / mxOwner,
                          color = semantic.wifiAccent,
                        )
                      }
                    }
                  }
                }

                val probes = insights.nowGeo?.top.orEmpty()
                if (probes.isNotEmpty()) {
                  LookoutCard {
                    SectionHeader(title = "Live Endpoint Probes", trailing = "${probes.size}")
                    Spacer(modifier = Modifier.height(8.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                      probes.take(15).forEach { p ->
                        KeyValueRow(
                          label = "${Formatters.redactIp(p.ip, redactIps)} (${p.owner ?: p.country})",
                          value = buildString {
                            append(Formatters.bytes(p.bytes))
                            p.ms?.let { append(" • ${it}ms") }
                          },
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
  }
}
