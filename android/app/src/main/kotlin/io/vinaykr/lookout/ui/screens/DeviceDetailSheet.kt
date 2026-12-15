package io.vinaykr.lookout.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.vinaykr.lookout.data.DEVICE_TYPE_OPTIONS
import io.vinaykr.lookout.data.DeviceInfo
import io.vinaykr.lookout.data.EventEntry
import io.vinaykr.lookout.data.Formatters
import io.vinaykr.lookout.data.VpnConfigConn
import io.vinaykr.lookout.ui.CaptureState
import io.vinaykr.lookout.ui.components.AppIconBadge
import io.vinaykr.lookout.ui.components.BarSeriesChart
import io.vinaykr.lookout.ui.components.DeviceIconBadge
import io.vinaykr.lookout.ui.components.HorizontalFractionBar
import io.vinaykr.lookout.ui.components.KeyValueRow
import io.vinaykr.lookout.ui.components.LookoutCard
import io.vinaykr.lookout.ui.components.LookoutIcons
import io.vinaykr.lookout.ui.components.MiniSparkline
import io.vinaykr.lookout.ui.components.SectionHeader
import io.vinaykr.lookout.ui.components.SegmentedPills
import io.vinaykr.lookout.ui.components.deviceIconFor
import io.vinaykr.lookout.ui.theme.LocalLookoutColors
import kotlinx.coroutines.launch
import kotlin.math.max

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DeviceDetailSheet(
  device: DeviceInfo,
  isYou: Boolean,
  redactIps: Boolean,
  events: List<EventEntry>,
  capture: CaptureState,
  vpnConns: List<VpnConfigConn>,
  onDismiss: () -> Unit,
  onRename: (String, String, String?) -> Unit,
  onToggleBlock: (String, Boolean) -> Unit,
  onTogglePrivacy: (String, Boolean) -> Unit,
  onEraseHistory: (String) -> Unit,
  onKickDevice: (String) -> Unit,
  onAssignVpn: (String, String?) -> Unit,
  onStartCapture: (DeviceInfo) -> Unit,
  onDownloadPcap: suspend (String) -> ByteArray,
) {
  val semantic = LocalLookoutColors.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  var detailTab by remember { mutableIntStateOf(0) } // 0 Apps, 1 Domains, 2 Flows, 3 Logs
  var showRenameDialog by remember { mutableStateOf(false) }
  var showEraseDialog by remember { mutableStateOf(false) }
  var savingPcap by remember { mutableStateOf(false) }

  val pcapSaveLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("application/vnd.tcpdump.pcap"),
  ) { uri: Uri? ->
    if (uri == null) return@rememberLauncherForActivityResult
    savingPcap = true
    scope.launch {
      runCatching {
        val bytes = onDownloadPcap(device.mac)
        context.contentResolver.openOutputStream(uri)?.use { out -> out.write(bytes) }
        bytes.size
      }.onSuccess { size ->
        savingPcap = false
        Toast.makeText(context, "Saved ${Formatters.bytes(size.toLong())} .pcap", Toast.LENGTH_SHORT).show()
      }.onFailure { err ->
        savingPcap = false
        Toast.makeText(context, "Save failed: ${err.message}", Toast.LENGTH_LONG).show()
      }
    }
  }

  if (showRenameDialog) {
    var draftName by remember(device.mac) { mutableStateOf(device.name ?: device.host.orEmpty()) }
    var draftType by remember(device.mac) { mutableStateOf(device.deviceType ?: "auto") }
    AlertDialog(
      onDismissRequest = { showRenameDialog = false },
      title = { Text("Edit device") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text = "Leave name blank to use router hostname (${device.host ?: device.mac}).",
            style = MaterialTheme.typography.bodyMedium,
            color = semantic.mutedText,
          )
          OutlinedTextField(
            value = draftName,
            onValueChange = { draftName = it },
            label = { Text("Device name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          Text("Device icon / type", style = MaterialTheme.typography.labelLarge, color = semantic.mutedText)
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            DEVICE_TYPE_OPTIONS.forEach { (id, label) ->
              FilterChip(
                selected = draftType == id,
                onClick = { draftType = id },
                label = { Text(label) },
              )
            }
          }
        }
      },
      confirmButton = {
        Button(onClick = {
          val typeArg = if (draftType == "auto") "" else draftType
          onRename(device.mac, draftName, typeArg)
          showRenameDialog = false
        }) { Text("Save") }
      },
      dismissButton = {
        TextButton(onClick = { showRenameDialog = false }) { Text("Cancel") }
      },
    )
  }

  if (showEraseDialog) {
    AlertDialog(
      onDismissRequest = { showEraseDialog = false },
      title = { Text("Erase device history?") },
      text = {
        Text(
          "Removes stored daily traffic, apps, and domain history for ${device.displayName} on the router.",
          style = MaterialTheme.typography.bodyMedium,
        )
      },
      confirmButton = {
        Button(
          onClick = {
            onEraseHistory(device.mac)
            showEraseDialog = false
          },
          colors = ButtonDefaults.buttonColors(containerColor = semantic.bad),
        ) { Text("Erase") }
      },
      dismissButton = {
        TextButton(onClick = { showEraseDialog = false }) { Text("Cancel") }
      },
    )
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.background,
  ) {
    LazyColumn(
      modifier = Modifier.fillMaxWidth(),
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Header
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          DeviceIconBadge(
            icon = deviceIconFor(device),
            tint = if (device.blocked) semantic.bad else semantic.accent,
          )
          Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              Text(
                text = device.displayName,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              if (isYou) BadgeTag("You", semantic.accent)
              if (device.blocked) BadgeTag("Blocked", semantic.bad)
            }
            Text(
              text = "${Formatters.redactIp(device.ip, redactIps)} • ${Formatters.redactMac(device.mac, redactIps)}",
              style = MaterialTheme.typography.bodyMedium,
              color = semantic.mutedText,
            )
          }
          IconButton(onClick = { showRenameDialog = true }) {
            Icon(
              imageVector = LookoutIcons.Edit,
              contentDescription = "Rename",
              tint = semantic.accent,
              modifier = Modifier.size(20.dp),
            )
          }
        }
      }

      // Action Buttons: Block/Unblock + Packet Capture
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Button(
            onClick = { onToggleBlock(device.mac, !device.blocked) },
            colors = ButtonDefaults.buttonColors(
              containerColor = if (device.blocked) semantic.good else semantic.bad,
            ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1f),
          ) {
            Text(
              text = if (device.blocked) "Unblock Internet" else "Pause Internet",
              fontWeight = FontWeight.SemiBold,
            )
          }

          val captureThis = capture.mac == device.mac && capture.active
          val readyThis = capture.readyMac == device.mac && !capture.active
          OutlinedButton(
            onClick = {
              if (readyThis) {
                val safeName = device.displayName.replace(Regex("[^A-Za-z0-9_-]"), "_").take(24)
                pcapSaveLauncher.launch("lookout-$safeName.pcap")
              } else if (!captureThis) {
                onStartCapture(device)
              }
            },
            enabled = !savingPcap,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1f),
          ) {
            Text(
              text = when {
                savingPcap -> "Saving…"
                captureThis -> "Capturing ${capture.secondsRemaining}s"
                readyThis -> "Download .pcap"
                else -> "Capture 30s"
              },
              maxLines = 1,
            )
          }
        }
        if (capture.mac == device.mac && capture.active) {
          Spacer(modifier = Modifier.height(6.dp))
          LinearProgressIndicator(
            progress = { ((30 - capture.secondsRemaining).coerceIn(0, 30)) / 30f },
            modifier = Modifier.fillMaxWidth(),
          )
        }
      }

      // Live throughput & 24h Activity
      item {
        LookoutCard {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column {
              Text("Live Speed", style = MaterialTheme.typography.labelLarge, color = semantic.mutedText)
              Text(
                text = "↓ ${Formatters.mbpsValue(device.downBps)} / ↑ ${Formatters.mbpsValue(device.upBps)} Mbps",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = semantic.accent,
              )
            }
            MiniSparkline(
              values = device.spark.takeLast(30),
              color = semantic.accent,
              modifier = Modifier
                .width(96.dp)
                .height(34.dp),
            )
          }
          if (device.act.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            Text("24h Activity", style = MaterialTheme.typography.labelLarge, color = semantic.mutedText)
            Spacer(modifier = Modifier.height(6.dp))
            BarSeriesChart(
              values = device.act,
              barColor = { semantic.accent.copy(alpha = 0.85f) },
              modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            )
          }
        }
      }

      // Using Now card
      if (device.using.apps.isNotEmpty() || device.using.sites.isNotEmpty() || device.using.p2p > 0 || device.using.cast != null) {
        item {
          LookoutCard {
            SectionHeader(
              title = "Using Now",
              trailing = "${device.using.ips} remote IPs",
            )
            Spacer(modifier = Modifier.height(8.dp))
            device.using.cast?.let { c ->
              KeyValueRow("Casting", c, semantic.accent)
            }
            if (device.using.p2p > 0) {
              KeyValueRow("Peer-to-peer flows", "${device.using.p2p}", semantic.warn)
            }
            if (device.using.apps.isNotEmpty()) {
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                device.using.apps.take(8).forEach { ua ->
                  SuggestionChip(
                    onClick = {},
                    icon = { AppIconBadge(appName = ua.name, size = 18.dp) },
                    label = { Text(ua.name, style = MaterialTheme.typography.labelLarge) },
                  )
                }
              }
            }
            if (device.using.sites.isNotEmpty()) {
              Spacer(modifier = Modifier.height(10.dp))
              Text(
                text = "Recent sites",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
                color = semantic.mutedText,
              )
              Spacer(modifier = Modifier.height(6.dp))
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                device.using.sites.take(8).forEach { site ->
                  Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = semantic.pillSurface,
                    border = BorderStroke(1.dp, semantic.cardBorder),
                  ) {
                    Row(
                      modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                      Text(
                        text = site.name,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                      if (site.count > 0) {
                        Surface(
                          shape = RoundedCornerShape(5.dp),
                          color = semantic.accent.copy(alpha = 0.14f),
                        ) {
                          Text(
                            text = "${site.count}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = semantic.accent,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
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

      // Path & Link Details
      item {
        LookoutCard {
          SectionHeader(title = "Connection & Path")
          Spacer(modifier = Modifier.height(8.dp))
          val pathText = buildString {
            append("Router → ")
            append(if (device.wired) "Ethernet (${device.port ?: "LAN"})" else "${device.band ?: "?"} GHz (${device.ssid ?: "Wi-Fi"})")
            device.md?.routerBehind?.let { append(" → via $it") }
            append(" → Device")
          }
          Text(text = pathText, style = MaterialTheme.typography.bodyMedium, color = semantic.accent)
          Spacer(modifier = Modifier.height(8.dp))
          HorizontalDivider(color = semantic.cardBorder)
          Spacer(modifier = Modifier.height(6.dp))
          if (!device.wired) {
            KeyValueRow("Signal", "${device.sig ?: "—"} dBm (${Formatters.signalLabel(device.sig)})")
            KeyValueRow("Channel", "${device.channel ?: "—"} (${device.band ?: "?"} GHz)")
            KeyValueRow("Link Tx / Rx", "${device.linkTx?.toInt() ?: 0} / ${device.linkRx?.toInt() ?: 0} Mbps")
            KeyValueRow("Retries", "${device.retry}%")
          } else {
            KeyValueRow("Port", device.port ?: "LAN")
          }
          device.host?.let { KeyValueRow("Hostname", it) }
          device.md?.manufacturer?.let { KeyValueRow("Manufacturer", it) }
          device.md?.model?.let { KeyValueRow("mDNS Model", it) }
          KeyValueRow("Open connections", "${device.conn}")
          KeyValueRow("Blocked queries", "${device.blkCount}")
          KeyValueRow("First seen", Formatters.ago(device.firstSeen))
        }
      }

      // Privacy, VPN Routing & Device Controls
      item {
        LookoutCard {
          SectionHeader(title = "Privacy & Controls")
          Spacer(modifier = Modifier.height(8.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("Private mode", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
              Text(
                "Suppresses per-device domain and app logging on router",
                style = MaterialTheme.typography.labelMedium,
                color = semantic.mutedText,
              )
            }
            Switch(
              checked = device.isPrivate,
              onCheckedChange = { onTogglePrivacy(device.mac, it) },
            )
          }

          if (vpnConns.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = semantic.cardBorder)
            Spacer(modifier = Modifier.height(8.dp))
            Text("Route via VPN", style = MaterialTheme.typography.labelLarge, color = semantic.mutedText)
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              FilterChip(
                selected = device.vpnId.isNullOrBlank(),
                onClick = { if (!device.vpnId.isNullOrBlank()) onAssignVpn(device.mac, null) },
                label = { Text("Direct") },
              )
              vpnConns.forEach { profile ->
                FilterChip(
                  selected = device.vpnId == profile.id,
                  onClick = { if (device.vpnId != profile.id) onAssignVpn(device.mac, profile.id) },
                  label = { Text(profile.name) },
                )
              }
            }
          }

          Spacer(modifier = Modifier.height(10.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            if (!device.wired) {
              OutlinedButton(
                onClick = { onKickDevice(device.mac) },
                modifier = Modifier.weight(1f),
              ) {
                Text("Kick Wi-Fi")
              }
            }
            OutlinedButton(
              onClick = { showEraseDialog = true },
              modifier = Modifier.weight(1f),
            ) {
              Text("Erase History", color = semantic.bad)
            }
          }
        }
      }

      // Details Tabs: Apps / Domains / Flows / Logs
      item {
        SegmentedPills(
          options = listOf("Apps", "Domains", "Flows", "Logs"),
          selectedIndex = detailTab,
          onSelect = { detailTab = it },
        )
      }

      item {
        val devEvents = remember(events, device.mac) {
          events.filter { it.mac.equals(device.mac, ignoreCase = true) }.take(30)
        }
        LookoutCard {
          when (detailTab) {
            0 -> {
              if (device.apps.isNotEmpty()) {
                val mx = max(device.apps.maxOfOrNull { it.count } ?: 1, 1).toFloat()
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                  device.apps.take(15).forEach { a ->
                    HorizontalFractionBar(
                      label = a.name,
                      valueText = "${a.count} DNS",
                      fraction = a.count / mx,
                      color = semantic.accent,
                      leading = { AppIconBadge(appName = a.name, size = 20.dp) },
                    )
                  }
                }
              } else if (device.using.apps.isNotEmpty()) {
                val liveApps = device.using.apps.sortedByDescending { maxOf(it.flag, 1) }
                val mx = max(liveApps.maxOfOrNull { maxOf(it.flag, 1) } ?: 1, 1).toFloat()
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                  Text(
                    text = "Live active apps (open flows)",
                    style = MaterialTheme.typography.labelMedium,
                    color = semantic.mutedText,
                  )
                  liveApps.take(15).forEach { ua ->
                    val cnt = maxOf(ua.flag, 1)
                    HorizontalFractionBar(
                      label = ua.name,
                      valueText = if (ua.flag > 0) "${ua.flag} open" else "live",
                      fraction = cnt / mx,
                      color = semantic.good,
                      leading = { AppIconBadge(appName = ua.name, size = 20.dp) },
                    )
                  }
                }
              } else {
                Text("No app activity recorded yet.", color = semantic.mutedText)
              }
            }

            1 -> {
              val shownDoms = if (device.doms.isNotEmpty()) device.doms else device.using.sites
              if (shownDoms.isEmpty()) {
                Text("No DNS domains recorded for this device.", color = semantic.mutedText)
              } else {
                val mx = max(shownDoms.maxOfOrNull { maxOf(it.count, 1) } ?: 1, 1).toFloat()
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                  shownDoms.take(15).forEach { d ->
                    val c = maxOf(d.count, 1)
                    HorizontalFractionBar(
                      label = d.name,
                      valueText = if (d.count > 0) "${d.count}" else "recent",
                      fraction = c / mx,
                      color = semantic.wifiAccent,
                    )
                  }
                }
              }
            }

            2 -> {
              if (device.flows.isEmpty()) {
                Text("No active flows reported.", color = semantic.mutedText)
              } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                  device.flows.take(25).forEach { f ->
                    KeyValueRow(
                      label = "${Formatters.redactIp(f.dstIp, redactIps)}:${f.dport} (${f.proto})",
                      value = if (f.bytes > 0) Formatters.bytes(f.bytes) else "active",
                    )
                  }
                }
              }
            }

            else -> {
              if (devEvents.isEmpty()) {
                Text("No recent events for this device.", color = semantic.mutedText)
              } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                  devEvents.forEach { ev ->
                    Column {
                      Text(
                        text = "${Formatters.clock(ev.ts)} • ${ev.kind.uppercase()}",
                        style = MaterialTheme.typography.labelMedium,
                        color = semantic.accent,
                      )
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
