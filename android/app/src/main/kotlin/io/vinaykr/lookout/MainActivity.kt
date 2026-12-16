package io.vinaykr.lookout

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.vinaykr.lookout.ui.LookoutViewModel
import io.vinaykr.lookout.ui.MainTab
import io.vinaykr.lookout.ui.components.LookoutIcons
import io.vinaykr.lookout.ui.components.StatusPill
import io.vinaykr.lookout.ui.screens.AuthScreen
import io.vinaykr.lookout.ui.screens.DashboardScreen
import io.vinaykr.lookout.ui.screens.DeviceDetailSheet
import io.vinaykr.lookout.ui.screens.DevicesScreen
import io.vinaykr.lookout.ui.screens.InsightsLogsScreen
import io.vinaykr.lookout.ui.screens.NetworkScreen
import io.vinaykr.lookout.ui.screens.SettingsScreen
import io.vinaykr.lookout.ui.theme.LocalLookoutColors
import io.vinaykr.lookout.ui.theme.LookoutJIDUTheme

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    io.vinaykr.lookout.data.AppUpdater.cancelUpdateNotification(this)
    enableEdgeToEdge()
    setContent {
      val vm: LookoutViewModel = viewModel()
      val ui by vm.ui.collectAsStateWithLifecycle()

      LookoutJIDUTheme(themeMode = ui.themeMode) {
        LookoutApp(vm = vm)
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LookoutApp(vm: LookoutViewModel) {
  val ui by vm.ui.collectAsStateWithLifecycle()
  val semantic = LocalLookoutColors.current
  val snackbarHostState = remember { SnackbarHostState() }

  LaunchedEffect(ui.bannerMessage) {
    val msg = ui.bannerMessage ?: return@LaunchedEffect
    snackbarHostState.showSnackbar(msg)
    vm.clearBanner()
  }

  Surface(
    modifier = Modifier.fillMaxSize(),
    color = MaterialTheme.colorScheme.background,
  ) {
    if (ui.needsAuth) {
      AuthScreen(
        initialUrl = ui.routerUrl,
        initialKey = ui.accessKey,
        isConnecting = ui.isConnecting,
        error = ui.authError,
        onConnect = vm::signIn,
      )
      return@Surface
    }

    val state = ui.state
    val selectedDevice = remember(state, ui.selectedDeviceMac) {
      ui.selectedDeviceMac?.let { mac ->
        state?.devices?.firstOrNull { it.mac.equals(mac, ignoreCase = true) }
      }
    }

    Scaffold(
      containerColor = MaterialTheme.colorScheme.background,
      snackbarHost = { SnackbarHost(snackbarHostState) },
      topBar = {
        TopAppBar(
          colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background,
          ),
          title = {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = LookoutIcons.Dashboard,
                contentDescription = null,
                tint = semantic.accent,
                modifier = Modifier.size(22.dp),
              )
              Text(
                text = "Lookout-JIDU",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
              )
            }
          },
          actions = {
            val dotColor = when {
              ui.connectionError != null -> semantic.bad
              state == null -> semantic.warn
              else -> semantic.good
            }
            val label = when {
              ui.connectionError != null -> "Offline"
              state == null -> "Connecting"
              else -> "Live ${ui.pollSeconds}s"
            }
            StatusPill(text = label, dotColor = dotColor)
            IconButton(onClick = vm::refreshNow) {
              Icon(
                imageVector = LookoutIcons.Refresh,
                contentDescription = "Refresh",
                modifier = Modifier.size(20.dp),
              )
            }
          },
        )
      },
      bottomBar = {
        NavigationBar(
          containerColor = MaterialTheme.colorScheme.surface,
        ) {
          MainTab.entries.forEach { tab ->
            val icon = when (tab) {
              MainTab.DASHBOARD -> LookoutIcons.Dashboard
              MainTab.DEVICES -> LookoutIcons.Devices
              MainTab.NETWORK -> LookoutIcons.Network
              MainTab.INSIGHTS -> LookoutIcons.Insights
              MainTab.SETTINGS -> LookoutIcons.Settings
            }
            NavigationBarItem(
              selected = ui.selectedTab == tab,
              onClick = { vm.selectTab(tab) },
              icon = {
                Icon(
                  imageVector = icon,
                  contentDescription = tab.title,
                  modifier = Modifier.size(20.dp),
                )
              },
              label = { Text(tab.title, maxLines = 1) },
            )
          }
        }
      },
    ) { innerPadding ->
      Box(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding),
      ) {
        if (state == null) {
          Column(
            modifier = Modifier
              .fillMaxSize()
              .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            if (ui.connectionError != null) {
              Text(
                text = ui.connectionError.orEmpty(),
                style = MaterialTheme.typography.bodyLarge,
                color = semantic.bad,
              )
              Spacer(modifier = Modifier.padding(8.dp))
              Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                androidx.compose.material3.Button(onClick = vm::refreshNow) { Text("Retry") }
                androidx.compose.material3.OutlinedButton(onClick = vm::signOut) { Text("Change Key / URL") }
              }
            } else {
              CircularProgressIndicator(color = semantic.accent)
              Text(
                text = "Connecting to ${ui.routerUrl}…",
                style = MaterialTheme.typography.bodyMedium,
                color = semantic.mutedText,
                modifier = Modifier.padding(top = 12.dp),
              )
            }
          }
        } else {
          Column(modifier = Modifier.fillMaxSize()) {
            if (ui.connectionError != null) {
              Surface(
                color = semantic.bad.copy(alpha = 0.14f),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Text(
                  text = ui.connectionError.orEmpty(),
                  color = semantic.bad,
                  style = MaterialTheme.typography.labelLarge,
                  modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
              }
            }
            Box(modifier = Modifier.weight(1f)) {
              when (ui.selectedTab) {
                MainTab.DASHBOARD -> DashboardScreen(
                  state = state,
                  redactIps = ui.redactIps,
                  adBusy = ui.adBusy,
                  onToggleAdProtection = vm::toggleAdProtection,
                  onOpenAdSettings = { vm.selectTab(MainTab.SETTINGS) },
                  onOpenDevice = { vm.openDevice(it) },
                  onOpenNetwork = { vm.selectTab(MainTab.NETWORK) },
                )

                MainTab.DEVICES -> DevicesScreen(
                  state = state,
                  redactIps = ui.redactIps,
                  onSelectDevice = { vm.openDevice(it) },
                  onUnblockOffline = { vm.toggleDeviceBlock(it, false) },
                )

                MainTab.NETWORK -> NetworkScreen(
                  state = state,
                  insights = ui.insights,
                  wifiSurvey = ui.wifiSurvey,
                  roomMeasure = ui.roomMeasure,
                  channels = ui.channels,
                  channelsLoading = ui.channelsLoading,
                  chanBusy = ui.chanBusy,
                  vpnData = ui.vpnData,
                  vpnLoading = ui.vpnLoading,
                  vpnBusy = ui.vpnBusy,
                  redactIps = ui.redactIps,
                  onSelectDevice = { vm.openDevice(it) },
                  onMeasureRoom = vm::measureRoom,
                  onDeleteRoom = vm::deleteWifiRoom,
                  onRefreshInsights = vm::loadInsights,
                  onRefreshChannels = vm::loadChannels,
                  onChangeChannel = vm::changeRadioChannel,
                  onRefreshVpn = vm::loadVpn,
                  onAdoptVpn = vm::adoptVpnTunnel,
                  onAssignDeviceVpn = vm::setDeviceVpn,
                )

                MainTab.INSIGHTS -> InsightsLogsScreen(
                  state = state,
                  insights = ui.insights,
                  insightsLoading = ui.insightsLoading,
                  perf = ui.perf,
                  perfLoading = ui.perfLoading,
                  dayUsage = ui.dayUsage,
                  selectedDay = ui.selectedDay,
                  dayLoading = ui.dayLoading,
                  onSelectDay = vm::loadDay,
                  onRefreshInsights = vm::loadInsights,
                  onRefreshPerf = vm::loadPerf,
                  onSelectDevice = { vm.openDevice(it) },
                )

                MainTab.SETTINGS -> SettingsScreen(
                  state = state,
                  routerUrl = ui.routerUrl,
                  themeMode = ui.themeMode,
                  redactIps = ui.redactIps,
                  pollSeconds = ui.pollSeconds,
                  adBusy = ui.adBusy,
                  updateState = ui.appUpdate,
                  sshState = ui.sshUpdate,
                  remoteStatus = ui.remoteStatus,
                  cloudSync = ui.cloudSync,
                  routerUpdate = ui.routerUpdate,
                  routerUpdateChecking = ui.routerUpdateChecking,
                  onAdguardService = vm::adguardService,
                  onAdguardToggle = vm::updateAdguardOption,
                  onAdblockLeanService = vm::adblockLeanService,
                  onAdblockLeanOption = vm::updateAdblockLeanOption,
                  onAdblockToggle = vm::toggleAdProtection,
                  onAdblockUpdate = vm::updateAdblockLists,
                  onAdblockAllow = vm::setAdblockAllow,
                  onUnblockDevice = { vm.toggleDeviceBlock(it, false) },
                  onThemeChange = vm::updateThemeMode,
                  onRedactChange = vm::updateRedactIps,
                  onPollSecondsChange = vm::updatePollSeconds,
                  onRouterUrlChange = vm::updateRouterUrl,
                  onSetDnsProvider = vm::setDnsProvider,
                  onSetPerDeviceDomains = vm::setPerDeviceDomains,
                  onCheckRouterUpdates = vm::checkRouterUpdates,
                  onUpdateSshConfig = vm::updateSshConfig,
                  onRunSshAction = vm::runSshAction,
                  onCheckUpdates = { vm.checkForUpdates(silent = false) },
                  onDownloadUpdate = vm::downloadUpdate,
                  onInstallUpdate = vm::installDownloadedUpdate,
                  onSignOut = vm::signOut,
                )
              }
            }
          }
        }
      }
    }

    if (selectedDevice != null && state != null) {
      DeviceDetailSheet(
        device = selectedDevice,
        isYou = selectedDevice.mac == state.you,
        redactIps = ui.redactIps,
        events = state.events,
        capture = ui.capture,
        vpnConns = state.vpn,
        onDismiss = { vm.openDevice(null) },
        onRename = vm::renameDevice,
        onToggleBlock = vm::toggleDeviceBlock,
        onTogglePrivacy = vm::setDevicePrivacy,
        onEraseHistory = vm::eraseDeviceHistory,
        onKickDevice = vm::kickDevice,
        onAssignVpn = vm::setDeviceVpn,
        onStartCapture = vm::startPacketCapture,
        onDownloadPcap = vm::fetchPcapBytes,
      )
    }
  }
}
