package io.vinaykr.lookout.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import io.vinaykr.lookout.BuildConfig
import io.vinaykr.lookout.data.AG_PRESETS
import io.vinaykr.lookout.data.AppThemeMode
import io.vinaykr.lookout.data.CloudSyncData
import io.vinaykr.lookout.data.Formatters
import io.vinaykr.lookout.data.LookoutState
import io.vinaykr.lookout.data.RemoteAccessStatus
import io.vinaykr.lookout.data.RouterOtaUpdate
import io.vinaykr.lookout.data.SshCommandPreset
import io.vinaykr.lookout.ui.AppUpdateUiState
import io.vinaykr.lookout.ui.SshUpdateUiState
import io.vinaykr.lookout.ui.components.KeyValueRow
import io.vinaykr.lookout.ui.components.LookoutCard
import io.vinaykr.lookout.ui.components.SectionHeader
import io.vinaykr.lookout.ui.components.SegmentedPills
import io.vinaykr.lookout.ui.components.StatusPill
import io.vinaykr.lookout.ui.theme.LocalLookoutColors
import kotlin.math.roundToInt

private const val REPO_URL = "https://github.com/vinaykrofficial/lookout-jidu-ax6000"

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
  state: LookoutState,
  routerUrl: String,
  themeMode: AppThemeMode,
  redactIps: Boolean,
  pollSeconds: Int,
  adBusy: Boolean,
  updateState: AppUpdateUiState,
  sshState: SshUpdateUiState,
  remoteStatus: RemoteAccessStatus?,
  cloudSync: CloudSyncData?,
  routerUpdate: RouterOtaUpdate?,
  routerUpdateChecking: Boolean,
  onAdguardService: (String) -> Unit,
  onAdguardToggle: (
    protection: Boolean?,
    filtering: Boolean?,
    safebrowsing: Boolean?,
    parental: Boolean?,
    safesearch: Boolean?,
    querylog: Boolean?,
    upstreams: List<String>?,
    message: String,
  ) -> Unit,
  onAdblockLeanService: (String) -> Unit,
  onAdblockLeanOption: (
    dohBlock: Boolean?,
    encryptedDns: Boolean?,
    statsMode: String?,
    message: String,
  ) -> Unit,
  onAdblockToggle: (Boolean) -> Unit,
  onAdblockUpdate: () -> Unit,
  onAdblockAllow: (String, Boolean) -> Unit,
  onUnblockDevice: (String) -> Unit,
  onThemeChange: (AppThemeMode) -> Unit,
  onRedactChange: (Boolean) -> Unit,
  onPollSecondsChange: (Int) -> Unit,
  onRouterUrlChange: (String) -> Unit,
  onSetDnsProvider: (String) -> Unit,
  onSetPerDeviceDomains: (Boolean) -> Unit,
  onCheckRouterUpdates: () -> Unit,
  onUpdateSshConfig: (String, Int, String, Boolean, String, String) -> Unit,
  onRunSshAction: (SshCommandPreset, String?) -> Unit,
  onCheckUpdates: () -> Unit,
  onDownloadUpdate: () -> Unit,
  onInstallUpdate: () -> Unit,
  onSignOut: () -> Unit,
) {
  val semantic = LocalLookoutColors.current
  val context = LocalContext.current
  val unknownSourcesLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.StartActivityForResult(),
  ) {
    if (context.packageManager.canRequestPackageInstalls()) {
      onInstallUpdate()
    }
  }
  val notifPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission(),
  ) {
    onDownloadUpdate()
  }
  val openUrl: (String) -> Unit = { url ->
    runCatching {
      context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }
  }
  var showCustomUpstreamDialog by remember { mutableStateOf(false) }
  var showAllowDomainDialog by remember { mutableStateOf(false) }
  var showUrlDialog by remember { mutableStateOf(false) }

  if (showCustomUpstreamDialog) {
    var draft by remember(state.adguard.upstreams) {
      mutableStateOf(state.adguard.upstreams.joinToString("\n"))
    }
    AlertDialog(
      onDismissRequest = { showCustomUpstreamDialog = false },
      title = { Text("Custom Upstream DNS") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("One upstream resolver per line (DoH, DoT, or IP).", style = MaterialTheme.typography.bodyMedium, color = semantic.mutedText)
          OutlinedTextField(
            value = draft,
            onValueChange = { draft = it },
            minLines = 3,
            maxLines = 6,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      },
      confirmButton = {
        Button(onClick = {
          val list = draft.lines().map { it.trim() }.filter { it.isNotBlank() }
          if (list.isNotEmpty()) {
            onAdguardToggle(null, null, null, null, null, null, list, "Updated upstream DNS")
          }
          showCustomUpstreamDialog = false
        }) { Text("Apply") }
      },
      dismissButton = { TextButton(onClick = { showCustomUpstreamDialog = false }) { Text("Cancel") } },
    )
  }

  if (showAllowDomainDialog) {
    var domDraft by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { showAllowDomainDialog = false },
      title = { Text("Allow domain") },
      text = {
        OutlinedTextField(
          value = domDraft,
          onValueChange = { domDraft = it },
          label = { Text("Domain (e.g. ads.example.com)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      },
      confirmButton = {
        Button(onClick = {
          onAdblockAllow(domDraft, true)
          showAllowDomainDialog = false
        }) { Text("Allow") }
      },
      dismissButton = { TextButton(onClick = { showAllowDomainDialog = false }) { Text("Cancel") } },
    )
  }

  if (showUrlDialog) {
    var urlDraft by remember(routerUrl) { mutableStateOf(routerUrl) }
    AlertDialog(
      onDismissRequest = { showUrlDialog = false },
      title = { Text("Router URL") },
      text = {
        OutlinedTextField(
          value = urlDraft,
          onValueChange = { urlDraft = it },
          label = { Text("Base URL") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      },
      confirmButton = {
        Button(onClick = {
          onRouterUrlChange(urlDraft)
          showUrlDialog = false
        }) { Text("Save") }
      },
      dismissButton = { TextButton(onClick = { showUrlDialog = false }) { Text("Cancel") } },
    )
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    // Update OpenWrt Lookout JIDU directly via SSH
    item {
      var hostDraft by remember(sshState.host) { mutableStateOf(sshState.host.ifBlank { state.router.lanIp }) }
      var portDraft by remember(sshState.port) { mutableStateOf(sshState.port.toString()) }
      var userDraft by remember(sshState.user) { mutableStateOf(sshState.user) }
      var passDraft by remember(sshState.password) { mutableStateOf(sshState.password) }
      var showPass by remember { mutableStateOf(false) }
      var savePassDraft by remember(sshState.savePassword) { mutableStateOf(sshState.savePassword) }
      var branchDraft by remember(sshState.branch) { mutableStateOf(sshState.branch) }

      LookoutCard {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Router Update via SSH",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold,
            )
            Text(
              text = "Update OpenWrt Lookout JIDU directly from phone",
              style = MaterialTheme.typography.bodyMedium,
              color = semantic.mutedText,
            )
          }
          val (sshPill, sshPillColor) = when {
            sshState.running -> "Running…" to semantic.warn
            sshState.lastSuccess == true -> "Updated" to semantic.good
            sshState.lastSuccess == false -> "Failed" to semantic.bad
            else -> "Core ${state.version.ifBlank { "1.0.6" }}" to semantic.accent
          }
          StatusPill(text = sshPill, dotColor = sshPillColor)
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = hostDraft,
            onValueChange = { hostDraft = it },
            label = { Text("Router Host / IP") },
            singleLine = true,
            enabled = !sshState.running,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1.7f),
          )
          OutlinedTextField(
            value = portDraft,
            onValueChange = { portDraft = it.filter(Char::isDigit).take(5) },
            label = { Text("Port") },
            singleLine = true,
            enabled = !sshState.running,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(0.8f),
          )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = userDraft,
            onValueChange = { userDraft = it },
            label = { Text("SSH User") },
            singleLine = true,
            enabled = !sshState.running,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(0.9f),
          )
          OutlinedTextField(
            value = passDraft,
            onValueChange = { passDraft = it },
            label = { Text("SSH Password") },
            singleLine = true,
            enabled = !sshState.running,
            visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
              TextButton(onClick = { showPass = !showPass }) {
                Text(if (showPass) "Hide" else "Show")
              }
            },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1.6f),
          )
        }

        Spacer(modifier = Modifier.height(6.dp))
        ToggleSettingRow("Remember SSH password on this phone", savePassDraft, !sshState.running) { checked ->
          savePassDraft = checked
          onUpdateSshConfig(
            hostDraft,
            portDraft.toIntOrNull() ?: 22,
            userDraft,
            checked,
            passDraft,
            branchDraft,
          )
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text("Branch to install", style = MaterialTheme.typography.labelLarge, color = semantic.mutedText)
        Spacer(modifier = Modifier.height(6.dp))
        SegmentedPills(
          options = listOf("main (Stable)", "developement"),
          selectedIndex = if (branchDraft == "developement") 1 else 0,
          onSelect = { idx ->
            branchDraft = if (idx == 1) "developement" else "main"
            onUpdateSshConfig(
              hostDraft,
              portDraft.toIntOrNull() ?: 22,
              userDraft,
              savePassDraft,
              passDraft,
              branchDraft,
            )
          },
        )

        Spacer(modifier = Modifier.height(10.dp))
        val targetPreset = if (branchDraft == "developement") SshCommandPreset.UPDATE_DEV else SshCommandPreset.UPDATE_MAIN
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Button(
            onClick = {
              val p = portDraft.toIntOrNull() ?: 22
              onUpdateSshConfig(hostDraft, p, userDraft, savePassDraft, passDraft, branchDraft)
              onRunSshAction(targetPreset, passDraft)
            },
            enabled = !sshState.running && hostDraft.isNotBlank(),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1.3f),
          ) {
            Text(
              text = if (sshState.running) "Updating…" else "Update via SSH",
              fontWeight = FontWeight.SemiBold,
              maxLines = 1,
            )
          }
          OutlinedButton(
            onClick = {
              val p = portDraft.toIntOrNull() ?: 22
              onUpdateSshConfig(hostDraft, p, userDraft, savePassDraft, passDraft, branchDraft)
              onRunSshAction(SshCommandPreset.CHECK_STATUS, passDraft)
            },
            enabled = !sshState.running && hostDraft.isNotBlank(),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1f),
          ) {
            Text("Check Status", maxLines = 1)
          }
        }

        if (sshState.running) {
          Spacer(modifier = Modifier.height(8.dp))
          LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        if (!sshState.error.isNullOrBlank()) {
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = "SSH error: ${sshState.error}",
            style = MaterialTheme.typography.bodyMedium,
            color = semantic.bad,
          )
        }

        if (sshState.logs.isNotEmpty()) {
          Spacer(modifier = Modifier.height(10.dp))
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = semantic.pillSurface,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = sshState.logs.takeLast(24).joinToString("\n"),
              style = MaterialTheme.typography.labelMedium,
              fontFamily = FontFamily.Monospace,
              color = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.padding(10.dp),
            )
          }
        }
      }
    }

    // AdGuard Home or adblock-lean-plus or Ad Blocker (auto-detected active engine)
    item {
      val ag = state.adguard
      val adEngine = state.activeAdEngine()
      if (adEngine == "adguard") {
        LookoutCard {
          SectionHeader(
            title = "AdGuard Home",
            trailing = when {
              !ag.running -> "Stopped"
              !ag.protection -> "Paused"
              ag.doh -> "DoH Active"
              else -> ag.mode.ifBlank { "Active" }
            },
            trailingColor = if (ag.activeOn) semantic.good else semantic.warn,
          )
          Spacer(modifier = Modifier.height(10.dp))

          // Service controls
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            if (ag.running) {
              OutlinedButton(
                onClick = { onAdguardService("restart") },
                enabled = !adBusy,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f),
              ) { Text("Restart") }
              OutlinedButton(
                onClick = { onAdguardService("stop") },
                enabled = !adBusy,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f),
              ) { Text("Stop") }
            } else {
              Button(
                onClick = { onAdguardService("start") },
                enabled = !adBusy,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth(),
              ) { Text("Start AdGuard Home") }
            }
          }

          Spacer(modifier = Modifier.height(10.dp))
          KeyValueRow("Blocked today", "${ag.today} (total ${ag.total})")
          KeyValueRow("Filter lists / Cache", "${ag.filtersCount} lists • ${ag.cacheMb} MB")
          KeyValueRow("Web Admin Port", "${state.router.lanIp}:${ag.webPort}")

          Spacer(modifier = Modifier.height(6.dp))
          HorizontalDivider(color = semantic.cardBorder)
          Spacer(modifier = Modifier.height(6.dp))
          if (adBusy) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(6.dp))
          }

          ToggleSettingRow("Master protection", ag.protection, !adBusy && ag.running) {
            onAdguardToggle(it, null, null, null, null, null, null, if (it) "Protection enabled" else "Protection paused")
          }
          ToggleSettingRow("DNS filtering", ag.filtering, !adBusy && ag.running) {
            onAdguardToggle(null, it, null, null, null, null, null, if (it) "DNS filtering enabled" else "DNS filtering disabled")
          }
          ToggleSettingRow("Safe browsing", ag.safebrowsing, !adBusy && ag.running) {
            onAdguardToggle(null, null, it, null, null, null, null, if (it) "Safe browsing enabled" else "Safe browsing disabled")
          }
          ToggleSettingRow("Parental control", ag.parental, !adBusy && ag.running) {
            onAdguardToggle(null, null, null, it, null, null, null, if (it) "Parental control enabled" else "Parental control disabled")
          }
          ToggleSettingRow("Safe search", ag.safesearch, !adBusy && ag.running) {
            onAdguardToggle(null, null, null, null, it, null, null, if (it) "Safe search enabled" else "Safe search disabled")
          }
          ToggleSettingRow("Query logging", ag.querylog, !adBusy && ag.running) {
            onAdguardToggle(null, null, null, null, null, it, null, if (it) "Query logging enabled" else "Query logging disabled")
          }

          Spacer(modifier = Modifier.height(8.dp))
          HorizontalDivider(color = semantic.cardBorder)
          Spacer(modifier = Modifier.height(8.dp))

          Text("Upstream DNS", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = ag.upstreams.joinToString(", ").ifBlank { "Default" },
            style = MaterialTheme.typography.bodyMedium,
            color = semantic.mutedText,
          )
          Spacer(modifier = Modifier.height(8.dp))
          val nonLocalUpstreams = ag.upstreams.filterNot { it.startsWith("[/") }
          val localRules = ag.upstreams.filter { it.startsWith("[/") }
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            AG_PRESETS.forEach { preset ->
              val selected = nonLocalUpstreams == preset.upstreams
              FilterChip(
                selected = selected,
                enabled = !adBusy && ag.running,
                onClick = {
                  onAdguardToggle(
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    preset.upstreams + localRules,
                    "Upstream set to ${preset.label}",
                  )
                },
                label = { Text(preset.label) },
              )
            }
            FilterChip(
              selected = false,
              enabled = !adBusy && ag.running,
              onClick = { showCustomUpstreamDialog = true },
              label = { Text("Custom…") },
            )
          }
        }
      } else if (adEngine == "adblock-lean-plus") {
        val abl = state.adblockLean
        LookoutCard {
          SectionHeader(
            title = "adblock-lean-plus",
            trailing = when {
              abl.busy -> "Busy (${abl.busyAction ?: "working"})"
              abl.paused -> "Paused"
              abl.active -> "Active"
              else -> "Stopped"
            },
            trailingColor = when {
              abl.active -> semantic.good
              abl.paused || abl.busy -> semantic.warn
              else -> semantic.mutedText
            },
          )
          Spacer(modifier = Modifier.height(10.dp))

          // Service controls
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            if (abl.active) {
              OutlinedButton(
                onClick = { onAdblockLeanService("pause") },
                enabled = !adBusy && !abl.busy,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f),
              ) { Text("Pause") }
              OutlinedButton(
                onClick = { onAdblockLeanService("restart") },
                enabled = !adBusy && !abl.busy,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f),
              ) { Text("Restart") }
              OutlinedButton(
                onClick = { onAdblockLeanService("stop") },
                enabled = !adBusy && !abl.busy,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f),
              ) { Text("Stop") }
            } else if (abl.paused) {
              Button(
                onClick = { onAdblockLeanService("resume") },
                enabled = !adBusy && !abl.busy,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f),
              ) { Text("Resume") }
              OutlinedButton(
                onClick = { onAdblockLeanService("stop") },
                enabled = !adBusy && !abl.busy,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f),
              ) { Text("Stop") }
            } else {
              Button(
                onClick = { onAdblockLeanService("start") },
                enabled = !adBusy && !abl.busy,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth(),
              ) { Text("Start adblock-lean-plus") }
            }
          }

          Spacer(modifier = Modifier.height(10.dp))
          if (adBusy || abl.busy) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(8.dp))
          }

          KeyValueRow("Version / Engine", "${abl.version.ifBlank { "installed" }} • ${abl.engine}")
          KeyValueRow("Blocked / Allowed", "${abl.entries} domains • ${abl.allowEntries} allowed")
          KeyValueRow(
            "Subscriptions",
            "${abl.listsCount} lists" + if (abl.listsFailed > 0) " (${abl.listsFailed} failed)" else "",
          )
          val memSummary = buildList {
            if (abl.engineRssKb > 0) add("Filter ${abl.engineRssKb / 1024} MB")
            if (abl.dnsmasqRssKb > 0) add("dnsmasq ${abl.dnsmasqRssKb / 1024} MB")
            if (abl.dohRssKb > 0) add("DoH ${abl.dohRssKb / 1024} MB")
            if (abl.blocksetKb > 0) add("Index ${abl.blocksetKb / 1024} MB")
          }.joinToString(" • ").ifBlank { "—" }
          KeyValueRow("Memory / Index", memSummary)
          val optSummary = buildList {
            add(if (abl.persist) "Flash persist" else "RAM only")
            if (abl.deduplication) add("Dedup")
            if (abl.whitelistMode) add("Whitelist")
            add(if (abl.bootEnabled) "Boot on" else "Boot off")
          }.joinToString(" • ")
          KeyValueRow("Options", optSummary)
          KeyValueRow(
            "Last updated",
            if (abl.updated > 0) Formatters.ago(abl.updated) + (abl.lastDuration?.let { " ($it)" } ?: "") else "—",
          )
          KeyValueRow("Auto-update schedule", abl.updSchedule.ifBlank { "disable" })
          if (abl.today != null || abl.total != null) {
            KeyValueRow("Blocked / DNS today", "${abl.today ?: 0} / ${abl.total ?: 0} (${abl.cached ?: 0} cached)")
          }
          if (abl.localUs != null) {
            KeyValueRow("Filter answer latency", "${abl.localUs} µs")
          }

          Spacer(modifier = Modifier.height(6.dp))
          HorizontalDivider(color = semantic.cardBorder)
          Spacer(modifier = Modifier.height(6.dp))

          if (abl.dohBlockAvailable) {
            ToggleSettingRow("Block DoH / DoT bypass", abl.dohBlock, !adBusy && !abl.busy) {
              onAdblockLeanOption(it, null, null, if (it) "DoH bypass blocking enabled" else "DoH bypass blocking disabled")
            }
          }
          if (abl.encryptedDnsAvailable) {
            ToggleSettingRow("Encrypted upstream DNS (DoH)", abl.encryptedDns, !adBusy && !abl.busy) {
              onAdblockLeanOption(null, it, null, if (it) "Encrypted DoH DNS enabled" else "Encrypted DoH DNS disabled")
            }
          }

          if (abl.statsAvailable) {
            Spacer(modifier = Modifier.height(6.dp))
            Text("Filter statistics & query log", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              listOf("off" to "Off", "counts" to "Counts", "log" to "Query Log").forEach { (mode, label) ->
                FilterChip(
                  selected = abl.statsMode == mode,
                  enabled = !adBusy && !abl.busy,
                  onClick = { onAdblockLeanOption(null, null, mode, "Statistics mode set to $label") },
                  label = { Text(label) },
                )
              }
            }
          }

          Spacer(modifier = Modifier.height(10.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
              onClick = { onAdblockLeanService("update") },
              enabled = !adBusy && !abl.busy,
              modifier = Modifier.weight(1f),
            ) { Text(if (abl.busy) "Updating…" else "Update Lists") }
            OutlinedButton(
              onClick = { showAllowDomainDialog = true },
              modifier = Modifier.weight(1f),
            ) { Text("Allow Domain") }
          }

          if (abl.allow.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            abl.allow.forEach { dom ->
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(dom, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                TextButton(onClick = { onAdblockAllow(dom, false) }) { Text("Block") }
              }
            }
          }
        }
      } else {
        val ab = state.adblock
        LookoutCard {
          SectionHeader(
            title = "DNS Ad Blocker",
            trailing = if (ab.on) "On" else "Off",
            trailingColor = if (ab.on) semantic.good else semantic.mutedText,
          )
          Spacer(modifier = Modifier.height(8.dp))
          ToggleSettingRow("Enable Ad Blocker", ab.on, !adBusy && !ab.busy) {
            onAdblockToggle(it)
          }
          KeyValueRow("Blocked today", "${ab.today}")
          KeyValueRow("Domains in list", "${ab.count}")
          KeyValueRow("Last updated", if (ab.updated > 0) Formatters.ago(ab.updated) else "—")
          Spacer(modifier = Modifier.height(8.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
              onClick = onAdblockUpdate,
              enabled = !adBusy && !ab.busy,
              modifier = Modifier.weight(1f),
            ) { Text(if (ab.busy) "Updating…" else "Update Lists") }
            OutlinedButton(
              onClick = { showAllowDomainDialog = true },
              modifier = Modifier.weight(1f),
            ) { Text("Allow Domain") }
          }
          if (ab.allow.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            ab.allow.forEach { dom ->
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(dom, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                TextButton(onClick = { onAdblockAllow(dom, false) }) { Text("Block") }
              }
            }
          }
        }
      }
    }

    // Blocked Devices section (if any)
    val blockedDevs = state.devices.filter { it.blocked }.map { it.mac to it.displayName } +
      state.offline.filter { it.blocked }.map { it.mac to it.displayName }
    if (blockedDevs.isNotEmpty()) {
      item {
        LookoutCard {
          SectionHeader(title = "Blocked Devices", trailing = "${blockedDevs.size}", trailingColor = semantic.bad)
          Spacer(modifier = Modifier.height(8.dp))
          blockedDevs.forEach { (mac, name) ->
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(name, fontWeight = FontWeight.Medium)
                Text(Formatters.redactMac(mac, redactIps), style = MaterialTheme.typography.labelMedium, color = semantic.mutedText)
              }
              TextButton(onClick = { onUnblockDevice(mac) }) { Text("Unblock") }
            }
          }
        }
      }
    }

    // Router & System Resources
    item {
      val r = state.router
      LookoutCard {
        SectionHeader(title = "Router & System", trailing = "v${state.version}")
        Spacer(modifier = Modifier.height(8.dp))
        KeyValueRow("Model", r.model)
        if (r.hostname.isNotBlank()) KeyValueRow("Hostname", r.hostname)
        KeyValueRow("Firmware", r.fw)
        KeyValueRow("SoC", r.soc)
        if (r.tempC != null) KeyValueRow("Temperature", "${r.tempC.roundToInt()} °C")
        KeyValueRow("Uptime", Formatters.duration(r.uptime))
        KeyValueRow("SSH Server", if (r.ssh.listening) "Listening (:${r.ssh.port})" else "Closed")
        KeyValueRow("CPU / Load", "${r.cpu}% (load ${r.load})")
        KeyValueRow("Flash Free", "${Formatters.kb(r.flash.freeKb)} / ${Formatters.kb(r.flash.totalKb)}")
        KeyValueRow("RAM Disk Used", "${Formatters.kb(r.ramdisk.usedKb)} / ${Formatters.kb(r.ramdisk.totalKb)}")
        KeyValueRow("Conntrack", "${r.conntrack} / ${r.conntrackMax}")
        KeyValueRow("DNS Query Logging", if (state.dns.logging) "Active" else "Off", if (state.dns.logging) semantic.good else semantic.warn)
        KeyValueRow("Cloud Log Sync", if (state.syncOn) "Enabled" else "Off")
        KeyValueRow("Lookout Footprint", "${Formatters.kb(r.nd.dataKb)} data • ${Formatters.kb(r.nd.collectorKb + r.nd.httpdKb)} RAM")
        Spacer(modifier = Modifier.height(6.dp))
        HorizontalDivider(color = semantic.cardBorder)
        Spacer(modifier = Modifier.height(4.dp))
        ToggleSettingRow("Record per-device visited domains", state.perDeviceDomains, state.dns.logging) {
          onSetPerDeviceDomains(it)
        }
        if (state.dnsUpstreamEditable && !state.adguard.installed) {
          Spacer(modifier = Modifier.height(6.dp))
          Text("Router DNS Provider", style = MaterialTheme.typography.labelLarge, color = semantic.mutedText)
          Spacer(modifier = Modifier.height(4.dp))
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("cloudflare" to "Cloudflare", "google" to "Google", "isp" to "ISP Auto").forEach { (id, label) ->
              FilterChip(
                selected = state.dnsUpstream == id,
                onClick = { onSetDnsProvider(id) },
                label = { Text(label) },
              )
            }
          }
        }
        if (routerUpdate != null) {
          Spacer(modifier = Modifier.height(8.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = if (routerUpdate.newer) "Router core v${routerUpdate.latest} available" else "Router core v${routerUpdate.current.ifBlank { state.version }}",
              style = MaterialTheme.typography.labelLarge,
              color = if (routerUpdate.newer) semantic.accent else semantic.mutedText,
            )
            TextButton(onClick = onCheckRouterUpdates, enabled = !routerUpdateChecking) {
              Text(if (routerUpdateChecking) "Checking…" else "Check Core")
            }
          }
        }
      }
    }

    // Remote Access & Cloud Sync (v1.0.6)
    if (remoteStatus != null || cloudSync != null || state.syncOn) {
      item {
        LookoutCard {
          SectionHeader(
            title = "Remote Access & Cloud Sync",
            trailing = if (state.syncOn) "${state.syncQueued} queued" else "Local only",
          )
          Spacer(modifier = Modifier.height(8.dp))
          if (remoteStatus != null) {
            KeyValueRow(
              label = "Tailscale",
              value = when {
                remoteStatus.tsConnected -> "Connected${remoteStatus.tsHost?.let { " ($it)" } ?: ""}"
                remoteStatus.tsInstalled -> "Installed (disconnected)"
                else -> "Not installed"
              },
              valueColor = if (remoteStatus.tsConnected) semantic.good else semantic.mutedText,
            )
            KeyValueRow(
              label = "Cloudflare Tunnel",
              value = when {
                remoteStatus.cfConnected -> "Connected"
                remoteStatus.cfInstalled -> "Installed (stopped)"
                else -> "Not installed"
              },
              valueColor = if (remoteStatus.cfConnected) semantic.good else semantic.mutedText,
            )
          }
          if (cloudSync != null) {
            if (cloudSync.sinks.isEmpty()) {
              KeyValueRow("Cloud Sinks", "None configured")
            } else {
              cloudSync.sinks.forEach { sink ->
                KeyValueRow(
                  label = sink.label,
                  value = if (!sink.enabled) "Paused" else sink.err ?: if (sink.lastOk > 0L) "Synced ${Formatters.ago(sink.lastOk)}" else "Active",
                  valueColor = if (sink.err != null) semantic.bad else if (sink.enabled) semantic.good else semantic.mutedText,
                )
              }
            }
          }
          if (!state.syncErr.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text("Sync error: ${state.syncErr}", style = MaterialTheme.typography.labelMedium, color = semantic.bad)
          }
        }
      }
    }

    // App Preferences & Connection
    item {
      LookoutCard {
        SectionHeader(title = "App Preferences", trailing = "v${BuildConfig.VERSION_NAME}")
        Spacer(modifier = Modifier.height(10.dp))

        Text("Theme", style = MaterialTheme.typography.labelLarge, color = semantic.mutedText)
        Spacer(modifier = Modifier.height(6.dp))
        SegmentedPills(
          options = AppThemeMode.entries.map { it.label },
          selectedIndex = AppThemeMode.entries.indexOf(themeMode),
          onSelect = { onThemeChange(AppThemeMode.entries[it]) },
        )

        Spacer(modifier = Modifier.height(12.dp))
        Text("Refresh Interval", style = MaterialTheme.typography.labelLarge, color = semantic.mutedText)
        Spacer(modifier = Modifier.height(6.dp))
        val pollOptions = listOf(2, 5, 10)
        SegmentedPills(
          options = pollOptions.map { "${it}s" },
          selectedIndex = pollOptions.indexOf(pollSeconds).coerceAtLeast(0),
          onSelect = { onPollSecondsChange(pollOptions[it]) },
        )

        Spacer(modifier = Modifier.height(10.dp))
        ToggleSettingRow("Privacy mode (redact IPs & MACs)", redactIps, true, onRedactChange)

        Spacer(modifier = Modifier.height(4.dp))
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .clickable { showUrlDialog = true }
            .padding(vertical = 8.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("Router URL", style = MaterialTheme.typography.bodyMedium, color = semantic.mutedText)
            Text(routerUrl, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
          Spacer(modifier = Modifier.width(8.dp))
          Text("Edit", color = semantic.accent, fontWeight = FontWeight.SemiBold)
        }

        Spacer(modifier = Modifier.height(12.dp))
        Button(
          onClick = onSignOut,
          colors = ButtonDefaults.buttonColors(containerColor = semantic.bad),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text("Sign Out & Clear Access Key", fontWeight = FontWeight.SemiBold)
        }
      }
    }

    // In-App Update & Release Notes
    item {
      val info = updateState.info
      LookoutCard {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "App Updates",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold,
            )
            Text(
              text = "Installed: v${BuildConfig.VERSION_NAME}",
              style = MaterialTheme.typography.bodyMedium,
              color = semantic.mutedText,
            )
          }
          val (pillText, pillColor) = when {
            updateState.checking -> "Checking…" to semantic.warn
            info == null -> "Not checked" to semantic.mutedText
            updateState.updateAvailable -> "v${info.version} ready" to semantic.accent
            else -> "Up to date" to semantic.good
          }
          StatusPill(text = pillText, dotColor = pillColor)
        }

        Spacer(modifier = Modifier.height(10.dp))
        OutlinedButton(
          onClick = onCheckUpdates,
          enabled = !updateState.checking,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          if (updateState.checking) {
            CircularProgressIndicator(
              modifier = Modifier.size(16.dp),
              strokeWidth = 2.dp,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Checking GitHub Releases…")
          } else {
            Text("Check for Updates")
          }
        }

        if (!updateState.error.isNullOrBlank()) {
          Spacer(modifier = Modifier.height(8.dp))
          Text(
            text = updateState.error,
            style = MaterialTheme.typography.bodyMedium,
            color = semantic.bad,
          )
        }

        if (info != null) {
          Spacer(modifier = Modifier.height(12.dp))
          HorizontalDivider(color = semantic.cardBorder)
          Spacer(modifier = Modifier.height(10.dp))

          KeyValueRow("Latest Release", info.title)
          if (info.publishedAt.length >= 10) {
            KeyValueRow("Published", info.publishedAt.take(10))
          }
          if (info.apkSizeBytes > 0L) {
            KeyValueRow("APK Size", Formatters.bytes(info.apkSizeBytes))
          }

          if (info.changes.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
              text = "Latest Build Changes (${info.tagName})",
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.SemiBold,
              color = semantic.accent,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = semantic.pillSurface,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                info.changes.forEach { item ->
                  if (!item.heading.isNullOrBlank()) {
                    Text(
                      text = item.heading,
                      style = MaterialTheme.typography.labelLarge,
                      fontWeight = FontWeight.Bold,
                      color = semantic.accent,
                    )
                  } else {
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      verticalAlignment = Alignment.Top,
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                      Box(
                        modifier = Modifier
                          .padding(top = 7.dp)
                          .size(6.dp)
                          .clip(CircleShape)
                          .background(semantic.accent),
                      )
                      Text(
                        text = buildAnnotatedString {
                          if (!item.title.isNullOrBlank()) {
                            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)) {
                              append("${item.title}: ")
                            }
                          }
                          withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f))) {
                            append(item.text)
                          }
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                      )
                    }
                  }
                }
              }
            }
          }

          Spacer(modifier = Modifier.height(12.dp))
          if (updateState.downloading) {
            val total = updateState.totalBytes.coerceAtLeast(1L)
            val progress = (updateState.downloadedBytes.toFloat() / total.toFloat()).coerceIn(0f, 1f)
            val pct = (progress * 100f).roundToInt()
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  text = "Downloading ${info.tagName}…",
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = FontWeight.SemiBold,
                  color = semantic.accent,
                )
                Text(
                  text = "$pct% • ${Formatters.bytes(updateState.downloadedBytes)} / ${Formatters.bytes(updateState.totalBytes)}",
                  style = MaterialTheme.typography.labelMedium,
                  color = semantic.mutedText,
                )
              }
              LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                  .fillMaxWidth()
                  .height(7.dp)
                  .clip(RoundedCornerShape(4.dp)),
              )
            }
          } else if (updateState.downloadedFilePath != null) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Button(
                onClick = {
                  if (context.packageManager.canRequestPackageInstalls()) {
                    onInstallUpdate()
                  } else {
                    val intent = Intent(
                      Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                      Uri.parse("package:${context.packageName}"),
                    )
                    unknownSourcesLauncher.launch(intent)
                  }
                },
                enabled = !updateState.installing,
                colors = ButtonDefaults.buttonColors(containerColor = semantic.good),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f),
              ) {
                Text(
                  text = if (updateState.installing) "Upgrading…" else "Upgrade Now",
                  fontWeight = FontWeight.SemiBold,
                  maxLines = 1,
                )
              }
              OutlinedButton(
                onClick = onDownloadUpdate,
                enabled = !updateState.installing,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f),
              ) {
                Text("Re-download", maxLines = 1)
              }
            }
          } else {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              if (!info.apkUrl.isNullOrBlank()) {
                Button(
                  onClick = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                    ) {
                      notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                      onDownloadUpdate()
                    }
                  },
                  shape = RoundedCornerShape(12.dp),
                  modifier = Modifier.weight(1f),
                ) {
                  Text(
                    text = if (updateState.updateAvailable) "Download ${info.tagName}" else "Download APK",
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                  )
                }
              }
              OutlinedButton(
                onClick = { openUrl(info.htmlUrl) },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f),
              ) {
                Text("GitHub ↗", maxLines = 1)
              }
            }
          }
        }
      }
    }

    // Separate Developer & GitHub About Section
    item {
      LookoutCard {
        SectionHeader(title = "About & Developer")
        Spacer(modifier = Modifier.height(8.dp))
        KeyValueRow("Developer", "VinayKR (@vinaykrofficial)")
        KeyValueRow("App Version", "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
        Spacer(modifier = Modifier.height(4.dp))
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .clickable { openUrl(REPO_URL) }
            .padding(vertical = 8.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("GitHub Repository", style = MaterialTheme.typography.bodyMedium, color = semantic.mutedText)
            Text(
              text = REPO_URL,
              style = MaterialTheme.typography.bodyMedium,
              color = semantic.accent,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          Spacer(modifier = Modifier.width(8.dp))
          Text("Open ↗", color = semantic.accent, fontWeight = FontWeight.SemiBold)
        }
        Spacer(modifier = Modifier.height(8.dp))
        HorizontalDivider(color = semantic.cardBorder)
        Spacer(modifier = Modifier.height(10.dp))
        Text(
          text = "Made with ❤️ by VinayKR",
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.Medium,
          color = semantic.mutedText,
          textAlign = TextAlign.Center,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    }
  }
}

@Composable
private fun ToggleSettingRow(
  label: String,
  checked: Boolean,
  enabled: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 2.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodyLarge,
      modifier = Modifier.weight(1f),
    )
    Switch(
      checked = checked,
      enabled = enabled,
      onCheckedChange = onCheckedChange,
    )
  }
}
