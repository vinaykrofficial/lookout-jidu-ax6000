package io.vinaykr.lookout.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import io.vinaykr.lookout.data.DeviceInfo
import io.vinaykr.lookout.data.Formatters
import io.vinaykr.lookout.data.LookoutState
import io.vinaykr.lookout.ui.components.DeviceIconBadge
import io.vinaykr.lookout.ui.components.LookoutCard
import io.vinaykr.lookout.ui.components.LookoutIcons
import io.vinaykr.lookout.ui.components.SegmentedPills
import io.vinaykr.lookout.ui.components.SignalBars
import io.vinaykr.lookout.ui.components.deviceIconFor
import io.vinaykr.lookout.ui.theme.LocalLookoutColors

@Composable
fun DevicesScreen(
  state: LookoutState,
  redactIps: Boolean,
  onSelectDevice: (String) -> Unit,
  onUnblockOffline: (String) -> Unit,
) {
  val semantic = LocalLookoutColors.current
  var query by remember { mutableStateOf("") }
  var onlineTab by remember { mutableIntStateOf(0) } // 0 = Online, 1 = Offline 24h
  var bandFilter by remember { mutableStateOf("all") } // all, 5, 2.4, wired

  val qLow = query.trim().lowercase()

  val filteredOnline = remember(state.devices, qLow, bandFilter) {
    state.devices
      .filter { d ->
        when (bandFilter) {
          "5" -> !d.wired && d.band == "5"
          "2.4" -> !d.wired && d.band == "2.4"
          "wired" -> d.wired
          else -> true
        }
      }
      .filter { d ->
        if (qLow.isBlank()) true else {
          d.displayName.lowercase().contains(qLow) ||
            d.ip.lowercase().contains(qLow) ||
            d.mac.lowercase().contains(qLow) ||
            d.apps.any { it.name.lowercase().contains(qLow) } ||
            d.doms.any { it.name.lowercase().contains(qLow) }
        }
      }
      .sortedWith(
        compareByDescending<DeviceInfo> { it.mac == state.you }
          .thenByDescending { it.downBps + it.upBps }
          .thenBy { it.displayName.lowercase() },
      )
  }

  val filteredOffline = remember(state.offline, qLow) {
    state.offline.filter { d ->
      if (qLow.isBlank()) true else {
        d.displayName.lowercase().contains(qLow) ||
          d.mac.lowercase().contains(qLow) ||
          (d.ip?.lowercase()?.contains(qLow) == true)
      }
    }.sortedByDescending { it.lastSeen }
  }

  Column(modifier = Modifier.fillMaxSize()) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        placeholder = { Text("Search name, IP, MAC, or app…") },
        leadingIcon = {
          Icon(
            imageVector = LookoutIcons.Search,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
        },
        trailingIcon = {
          if (query.isNotEmpty()) {
            IconButton(onClick = { query = "" }) {
              Icon(
                imageVector = LookoutIcons.Close,
                contentDescription = "Clear",
                modifier = Modifier.size(18.dp),
              )
            }
          }
        },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
      )

      SegmentedPills(
        options = listOf("Online (${state.devices.size})", "Offline 24h (${state.offline.size})"),
        selectedIndex = onlineTab,
        onSelect = { onlineTab = it },
      )

      if (onlineTab == 0) {
        Row(
          modifier = Modifier.horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          val chips = listOf(
            "all" to "All",
            "5" to "5 GHz",
            "2.4" to "2.4 GHz",
            "wired" to "Wired LAN",
          )
          chips.forEach { (id, label) ->
            FilterChip(
              selected = bandFilter == id,
              onClick = { bandFilter = id },
              label = { Text(label) },
            )
          }
        }
      }
    }

    if (onlineTab == 0) {
      if (filteredOnline.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          Text("No matching online devices", color = semantic.mutedText)
        }
      } else {
        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          items(filteredOnline, key = { it.mac }) { d ->
            val isYou = d.mac == state.you
            LookoutCard(
              onClick = { onSelectDevice(d.mac) },
              contentPadding = PaddingValues(14.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                DeviceIconBadge(
                  icon = deviceIconFor(d),
                  tint = when {
                    d.blocked -> semantic.bad
                    isYou -> semantic.accent
                    else -> MaterialTheme.colorScheme.onSurface
                  },
                )
                Column(modifier = Modifier.weight(1f)) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                  ) {
                    Text(
                      text = d.displayName,
                      style = MaterialTheme.typography.titleMedium,
                      fontWeight = FontWeight.SemiBold,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                      modifier = Modifier.weight(1f, fill = false),
                    )
                    if (isYou) BadgeTag("You", semantic.accent)
                    if (d.blocked) BadgeTag("Blocked", semantic.bad)
                    if (Formatters.isRandomMac(d.mac)) BadgeTag("Private", semantic.warn)
                  }
                  Spacer(modifier = Modifier.height(2.dp))
                  val linkDesc = if (d.wired) {
                    "Wired ${d.port ?: "LAN"}"
                  } else {
                    "${d.band ?: "Wi-Fi"} GHz • ${d.sig ?: 0} dBm"
                  }
                  Text(
                    text = "$linkDesc • ${Formatters.redactIp(d.ip, redactIps)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = semantic.mutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                Column(horizontalAlignment = Alignment.End) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                  ) {
                    SignalBars(dbm = if (d.wired) null else d.sig)
                    Text(
                      text = "↓ ${Formatters.mbpsValue(d.downBps)}",
                      style = MaterialTheme.typography.titleMedium,
                      fontWeight = FontWeight.Bold,
                      color = if (d.downBps > 50_000) semantic.accent else MaterialTheme.colorScheme.onSurface,
                    )
                  }
                  Text(
                    text = "↑ ${Formatters.mbpsValue(d.upBps)} Mbps",
                    style = MaterialTheme.typography.labelMedium,
                    color = semantic.mutedText,
                  )
                }
              }
            }
          }
        }
      }
    } else {
      if (filteredOffline.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          Text("No offline devices in last 24h", color = semantic.mutedText)
        }
      } else {
        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          items(filteredOffline, key = { it.mac }) { d ->
            LookoutCard(contentPadding = PaddingValues(14.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                      text = d.displayName,
                      style = MaterialTheme.typography.titleMedium,
                      fontWeight = FontWeight.SemiBold,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    if (d.blocked) BadgeTag("Blocked", semantic.bad)
                  }
                  Spacer(modifier = Modifier.height(2.dp))
                  Text(
                    text = "Last seen ${Formatters.ago(d.lastSeen, state.ts)} • ${Formatters.redactMac(d.mac, redactIps)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = semantic.mutedText,
                  )
                }
                if (d.blocked) {
                  Spacer(modifier = Modifier.width(8.dp))
                  Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = semantic.pillSurface,
                    modifier = Modifier.clickable { onUnblockOffline(d.mac) },
                  ) {
                    Text(
                      text = "Unblock",
                      style = MaterialTheme.typography.labelLarge,
                      color = semantic.accent,
                      modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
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
fun BadgeTag(text: String, color: androidx.compose.ui.graphics.Color) {
  Surface(
    shape = RoundedCornerShape(6.dp),
    color = color.copy(alpha = 0.16f),
  ) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelMedium,
      fontWeight = FontWeight.SemiBold,
      color = color,
      modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
    )
  }
}
