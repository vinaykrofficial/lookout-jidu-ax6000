package io.vinaykr.lookout.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.vinaykr.lookout.BuildConfig
import io.vinaykr.lookout.data.AdguardState
import io.vinaykr.lookout.data.AppReleaseInfo
import io.vinaykr.lookout.data.AppThemeMode
import io.vinaykr.lookout.data.AppUpdater
import io.vinaykr.lookout.data.ChannelsData
import io.vinaykr.lookout.data.CloudSyncData
import io.vinaykr.lookout.data.DayUsage
import io.vinaykr.lookout.data.DeviceInfo
import io.vinaykr.lookout.data.InsightsData
import io.vinaykr.lookout.data.LookoutApiClient
import io.vinaykr.lookout.data.LookoutJsonParser
import io.vinaykr.lookout.data.LookoutPrefs
import io.vinaykr.lookout.data.LookoutState
import io.vinaykr.lookout.data.PerfData
import io.vinaykr.lookout.data.RemoteAccessStatus
import io.vinaykr.lookout.data.RouterOtaUpdate
import io.vinaykr.lookout.data.RouterSshUpdater
import io.vinaykr.lookout.data.SshCommandPreset
import io.vinaykr.lookout.data.UnauthorizedException
import io.vinaykr.lookout.data.UpdateInstallEvent
import io.vinaykr.lookout.data.VpnPageData
import io.vinaykr.lookout.data.WifiSurvey
import java.net.URI
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

enum class MainTab(val title: String) {
  DASHBOARD("Dashboard"),
  DEVICES("Devices"),
  NETWORK("Network"),
  INSIGHTS("Insights"),
  SETTINGS("Settings"),
}

data class RoomMeasureState(
  val running: Boolean = false,
  val roomName: String = "",
  val samplesTaken: Int = 0,
  val totalSamples: Int = 10,
  val latestSig: Int? = null,
)

data class CaptureState(
  val mac: String = "",
  val active: Boolean = false,
  val secondsRemaining: Int = 0,
  val readyMac: String? = null,
)

data class AppUpdateUiState(
  val checking: Boolean = false,
  val info: AppReleaseInfo? = null,
  val updateAvailable: Boolean = false,
  val error: String? = null,
  val downloading: Boolean = false,
  val downloadedBytes: Long = 0L,
  val totalBytes: Long = 0L,
  val downloadedVersion: String? = null,
  val downloadedFilePath: String? = null,
  val installing: Boolean = false,
)

data class SshUpdateUiState(
  val host: String = "",
  val port: Int = 22,
  val user: String = "root",
  val savePassword: Boolean = false,
  val password: String = "",
  val branch: String = "main",
  val running: Boolean = false,
  val activeLabel: String = "",
  val logs: List<String> = emptyList(),
  val lastSuccess: Boolean? = null,
  val error: String? = null,
)

data class LookoutUiState(
  val routerUrl: String = LookoutPrefs.DEFAULT_ROUTER_URL,
  val accessKey: String = "",
  val needsAuth: Boolean = false,
  val authError: String? = null,
  val isConnecting: Boolean = true,
  val connectionError: String? = null,
  val selectedTab: MainTab = MainTab.DASHBOARD,
  val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
  val redactIps: Boolean = false,
  val pollSeconds: Int = 2,
  val state: LookoutState? = null,
  val insights: InsightsData? = null,
  val insightsLoading: Boolean = false,
  val perf: PerfData? = null,
  val perfLoading: Boolean = false,
  val channels: ChannelsData? = null,
  val channelsLoading: Boolean = false,
  val chanBusy: Boolean = false,
  val vpnData: VpnPageData? = null,
  val vpnLoading: Boolean = false,
  val vpnBusy: Boolean = false,
  val remoteStatus: RemoteAccessStatus? = null,
  val cloudSync: CloudSyncData? = null,
  val routerUpdate: RouterOtaUpdate? = null,
  val routerUpdateChecking: Boolean = false,
  val sshUpdate: SshUpdateUiState = SshUpdateUiState(),
  val dayUsage: DayUsage? = null,
  val selectedDay: String? = null,
  val dayLoading: Boolean = false,
  val wifiSurvey: WifiSurvey? = null,
  val roomMeasure: RoomMeasureState = RoomMeasureState(),
  val selectedDeviceMac: String? = null,
  val capture: CaptureState = CaptureState(),
  val appUpdate: AppUpdateUiState = AppUpdateUiState(),
  val adBusy: Boolean = false,
  val bannerMessage: String? = null,
)

class LookoutViewModel(application: Application) : AndroidViewModel(application) {
  private val prefs = LookoutPrefs(application)
  private val api = LookoutApiClient()
  private val sshUpdater = RouterSshUpdater()

  private val _ui = MutableStateFlow(
    LookoutUiState(
      routerUrl = prefs.routerUrl,
      accessKey = prefs.accessKey,
      themeMode = prefs.themeMode,
      redactIps = prefs.redactIps,
      pollSeconds = prefs.pollSeconds,
      needsAuth = prefs.accessKey.isBlank(),
      isConnecting = prefs.accessKey.isNotBlank(),
      sshUpdate = SshUpdateUiState(
        host = prefs.sshHost.ifBlank { extractHost(prefs.routerUrl) },
        port = prefs.sshPort,
        user = prefs.sshUser,
        savePassword = prefs.sshSavePassword,
        password = prefs.sshPassword,
        branch = prefs.sshBranch,
      ),
    ),
  )
  val ui: StateFlow<LookoutUiState> = _ui.asStateFlow()

  private var pollJob: Job? = null
  private var captureJob: Job? = null
  private var measureJob: Job? = null

  init {
    startPolling()
    viewModelScope.launch {
      AppUpdater.events.collect { ev ->
        when (ev) {
          UpdateInstallEvent.PromptDisplayed -> {
            _ui.update { it.copy(appUpdate = it.appUpdate.copy(installing = true, error = null)) }
          }
          UpdateInstallEvent.Succeeded -> {
            _ui.update {
              it.copy(
                appUpdate = it.appUpdate.copy(installing = false),
                bannerMessage = "Update installed",
              )
            }
          }
          is UpdateInstallEvent.Failed -> {
            _ui.update {
              it.copy(
                appUpdate = it.appUpdate.copy(installing = false, error = ev.message),
                bannerMessage = ev.message,
              )
            }
          }
        }
      }
    }
  }

  fun selectTab(tab: MainTab) {
    _ui.update { it.copy(selectedTab = tab) }
    val cur = _ui.value
    if (tab == MainTab.INSIGHTS) {
      if (cur.insights == null) loadInsights()
      if (cur.perf == null) loadPerf()
      val day = cur.selectedDay ?: cur.state?.days?.lastOrNull()
      if (day != null && cur.dayUsage?.day != day) loadDay(day)
    } else if (tab == MainTab.NETWORK) {
      if (cur.insights == null) loadInsights()
      if (cur.channels == null) loadChannels()
      if (cur.vpnData == null) loadVpn()
      refreshWifiSurvey()
    } else if (tab == MainTab.SETTINGS) {
      loadSettingsExtras()
      if (cur.appUpdate.info == null && !cur.appUpdate.checking) {
        checkForUpdates(silent = true)
      }
    }
  }

  fun openDevice(mac: String?) {
    _ui.update { it.copy(selectedDeviceMac = mac) }
  }

  fun clearBanner() {
    _ui.update { it.copy(bannerMessage = null) }
  }

  fun showBanner(msg: String) {
    _ui.update { it.copy(bannerMessage = msg) }
  }

  fun signIn(routerUrl: String, accessKey: String) {
    val cleanUrl = routerUrl.trim().trimEnd('/').ifBlank { LookoutPrefs.DEFAULT_ROUTER_URL }
    val cleanKey = accessKey.trim()
    if (cleanKey.isBlank()) {
      _ui.update { it.copy(authError = "Enter your router access key") }
      return
    }
    prefs.routerUrl = cleanUrl
    prefs.accessKey = cleanKey
    _ui.update {
      it.copy(
        routerUrl = cleanUrl,
        accessKey = cleanKey,
        authError = null,
        connectionError = null,
        isConnecting = true,
      )
    }
    viewModelScope.launch {
      try {
        val state = api.fetchState(cleanUrl, cleanKey)
        _ui.update {
          it.copy(
            state = state,
            needsAuth = false,
            isConnecting = false,
            authError = null,
            connectionError = null,
          )
        }
        restartPolling()
      } catch (e: UnauthorizedException) {
        _ui.update {
          it.copy(
            needsAuth = true,
            isConnecting = false,
            authError = e.message ?: "Access key rejected by router",
          )
        }
      } catch (e: Exception) {
        _ui.update {
          it.copy(
            isConnecting = false,
            authError = "Could not reach router: ${e.message ?: "connection error"}",
          )
        }
      }
    }
  }

  fun signOut() {
    pollJob?.cancel()
    prefs.clearKey()
    _ui.update {
      it.copy(
        accessKey = "",
        needsAuth = true,
        state = null,
        insights = null,
        dayUsage = null,
        wifiSurvey = null,
        selectedDeviceMac = null,
        authError = null,
      )
    }
  }

  fun updateThemeMode(mode: AppThemeMode) {
    prefs.themeMode = mode
    _ui.update { it.copy(themeMode = mode) }
  }

  fun updateRedactIps(enabled: Boolean) {
    prefs.redactIps = enabled
    _ui.update { it.copy(redactIps = enabled) }
  }

  fun updatePollSeconds(sec: Int) {
    val clamped = sec.coerceIn(2, 10)
    prefs.pollSeconds = clamped
    _ui.update { it.copy(pollSeconds = clamped) }
    restartPolling()
  }

  fun updateRouterUrl(url: String) {
    val clean = url.trim().trimEnd('/').ifBlank { LookoutPrefs.DEFAULT_ROUTER_URL }
    prefs.routerUrl = clean
    _ui.update { it.copy(routerUrl = clean) }
    refreshNow()
  }

  fun refreshNow() {
    viewModelScope.launch { pollOnce() }
  }

  private fun restartPolling() {
    pollJob?.cancel()
    startPolling()
  }

  private fun startPolling() {
    pollJob?.cancel()
    pollJob = viewModelScope.launch {
      while (isActive) {
        val cur = _ui.value
        if (!cur.needsAuth && cur.accessKey.isNotBlank()) {
          pollOnce()
        }
        delay(_ui.value.pollSeconds * 1000L)
      }
    }
  }

  private suspend fun pollOnce() {
    val cur = _ui.value
    if (cur.accessKey.isBlank()) {
      _ui.update { it.copy(needsAuth = true, isConnecting = false) }
      return
    }
    try {
      val st = api.fetchState(cur.routerUrl, cur.accessKey)
      _ui.update {
        it.copy(
          state = st,
          needsAuth = false,
          isConnecting = false,
          connectionError = null,
          selectedDay = it.selectedDay ?: st.days.lastOrNull(),
        )
      }
    } catch (e: UnauthorizedException) {
      _ui.update {
        it.copy(
          needsAuth = true,
          isConnecting = false,
          authError = e.message ?: "Access key expired or invalid",
        )
      }
    } catch (e: Exception) {
      _ui.update {
        it.copy(
          isConnecting = false,
          connectionError = "Router unreachable (${e.message ?: "timeout"})",
        )
      }
    }
  }

  fun loadInsights() {
    val cur = _ui.value
    if (cur.accessKey.isBlank() || cur.insightsLoading) return
    _ui.update { it.copy(insightsLoading = true) }
    viewModelScope.launch {
      try {
        val ins = api.fetchInsights(cur.routerUrl, cur.accessKey, withMap = true)
        _ui.update { it.copy(insights = ins, insightsLoading = false) }
      } catch (e: Exception) {
        _ui.update {
          it.copy(
            insightsLoading = false,
            bannerMessage = "Failed to load insights: ${e.message ?: "error"}",
          )
        }
      }
    }
  }

  fun loadDay(date: String) {
    val cur = _ui.value
    if (cur.accessKey.isBlank()) return
    _ui.update { it.copy(selectedDay = date, dayLoading = true) }
    viewModelScope.launch {
      try {
        val d = api.fetchDay(cur.routerUrl, cur.accessKey, date)
        _ui.update { it.copy(dayUsage = d, dayLoading = false) }
      } catch (e: Exception) {
        _ui.update {
          it.copy(
            dayLoading = false,
            bannerMessage = "Could not load $date: ${e.message ?: "error"}",
          )
        }
      }
    }
  }

  fun refreshWifiSurvey() {
    val cur = _ui.value
    if (cur.accessKey.isBlank()) return
    viewModelScope.launch {
      runCatching { api.fetchWifi(cur.routerUrl, cur.accessKey) }
        .onSuccess { survey -> _ui.update { it.copy(wifiSurvey = survey) } }
    }
  }

  fun measureRoom(roomName: String) {
    val clean = roomName.trim()
    if (clean.isBlank() || _ui.value.roomMeasure.running) return
    measureJob?.cancel()
    measureJob = viewModelScope.launch {
      _ui.update {
        it.copy(
          roomMeasure = RoomMeasureState(
            running = true,
            roomName = clean,
            samplesTaken = 0,
            totalSamples = 10,
          ),
        )
      }
      val cur = _ui.value
      val sigs = mutableListOf<Int>()
      val links = mutableListOf<Double>()
      val rts = mutableListOf<Int>()
      var band = "5"
      var devLabel: String? = null
      try {
        for (step in 1..10) {
          val w = api.fetchWifi(cur.routerUrl, cur.accessKey)
          val sta = w.sta
          if (sta != null) {
            sigs += sta.sig
            if (sta.linkTx > 0) links += sta.linkTx
            rts += sta.retryPct
            band = sta.band
            devLabel = w.mac
          }
          _ui.update {
            it.copy(
              wifiSurvey = w,
              roomMeasure = it.roomMeasure.copy(
                samplesTaken = step,
                latestSig = sta?.sig,
              ),
            )
          }
          if (step < 10) delay(550L)
        }
        if (sigs.isEmpty()) {
          _ui.update {
            it.copy(
              roomMeasure = RoomMeasureState(),
              bannerMessage = "Move onto router Wi-Fi (5 GHz or 2.4 GHz) to measure room signal.",
            )
          }
          return@launch
        }
        val medSig = sigs.sorted()[sigs.size / 2]
        val medLink = if (links.isNotEmpty()) links.sorted()[links.size / 2] else null
        val medRt = if (rts.isNotEmpty()) rts.sorted()[rts.size / 2] else 0
        val updated = api.saveWifiRoom(
          baseUrl = cur.routerUrl,
          accessKey = cur.accessKey,
          room = clean,
          band = band,
          sig = medSig,
          link = medLink?.let { (it * 10.0).roundToInt() / 10.0 },
          rt = medRt,
          dev = devLabel,
        )
        _ui.update {
          it.copy(
            wifiSurvey = updated,
            roomMeasure = RoomMeasureState(),
            bannerMessage = "Saved $clean ($band GHz: $medSig dBm)",
          )
        }
      } catch (e: Exception) {
        _ui.update {
          it.copy(
            roomMeasure = RoomMeasureState(),
            bannerMessage = "Room measurement failed: ${e.message ?: "error"}",
          )
        }
      }
    }
  }

  fun deleteWifiRoom(roomName: String) {
    val cur = _ui.value
    viewModelScope.launch {
      try {
        val updated = api.deleteWifiRoom(cur.routerUrl, cur.accessKey, roomName)
        _ui.update {
          it.copy(
            wifiSurvey = updated,
            bannerMessage = "Removed $roomName",
          )
        }
      } catch (e: Exception) {
        _ui.update { it.copy(bannerMessage = "Couldn't remove room: ${e.message}") }
      }
    }
  }

  fun renameDevice(mac: String, newName: String, deviceType: String? = null) {
    val cur = _ui.value
    viewModelScope.launch {
      try {
        api.renameDevice(cur.routerUrl, cur.accessKey, mac, newName.trim(), deviceType)
        pollOnce()
        val msg = when {
          deviceType != null -> "Updated device details"
          newName.isBlank() -> "Cleared custom name"
          else -> "Renamed to $newName"
        }
        _ui.update { it.copy(bannerMessage = msg) }
      } catch (e: Exception) {
        _ui.update { it.copy(bannerMessage = "Rename failed: ${e.message}") }
      }
    }
  }

  fun setDevicePrivacy(mac: String, enabled: Boolean) {
    val cur = _ui.value
    viewModelScope.launch {
      try {
        api.setDevicePrivacy(cur.routerUrl, cur.accessKey, mac, enabled)
        pollOnce()
        _ui.update { it.copy(bannerMessage = if (enabled) "Privacy mode enabled for device" else "Privacy mode disabled") }
      } catch (e: Exception) {
        _ui.update { it.copy(bannerMessage = "Privacy update failed: ${e.message}") }
      }
    }
  }

  fun eraseDeviceHistory(mac: String) {
    val cur = _ui.value
    viewModelScope.launch {
      try {
        api.eraseDeviceHistory(cur.routerUrl, cur.accessKey, mac)
        pollOnce()
        _ui.update { it.copy(bannerMessage = "Device history erased") }
      } catch (e: Exception) {
        _ui.update { it.copy(bannerMessage = "Erase failed: ${e.message}") }
      }
    }
  }

  fun kickDevice(mac: String) {
    val cur = _ui.value
    viewModelScope.launch {
      try {
        api.kickDevice(cur.routerUrl, cur.accessKey, mac)
        pollOnce()
        _ui.update { it.copy(bannerMessage = "Device kicked from Wi-Fi") }
      } catch (e: Exception) {
        _ui.update { it.copy(bannerMessage = "Kick failed: ${e.message}") }
      }
    }
  }

  fun loadPerf() {
    val cur = _ui.value
    if (cur.accessKey.isBlank() || cur.perfLoading) return
    _ui.update { it.copy(perfLoading = true) }
    viewModelScope.launch {
      runCatching { api.fetchPerf(cur.routerUrl, cur.accessKey) }
        .onSuccess { p -> _ui.update { it.copy(perf = p, perfLoading = false) } }
        .onFailure { _ui.update { it.copy(perfLoading = false) } }
    }
  }

  fun loadChannels() {
    val cur = _ui.value
    if (cur.accessKey.isBlank() || cur.channelsLoading) return
    _ui.update { it.copy(channelsLoading = true) }
    viewModelScope.launch {
      runCatching { api.fetchChannels(cur.routerUrl, cur.accessKey) }
        .onSuccess { c -> _ui.update { it.copy(channels = c, channelsLoading = false) } }
        .onFailure { _ui.update { it.copy(channelsLoading = false) } }
    }
  }

  fun changeRadioChannel(band: String, ch: Int, width: Int?) {
    val cur = _ui.value
    if (cur.chanBusy) return
    _ui.update { it.copy(chanBusy = true) }
    viewModelScope.launch {
      try {
        api.setRadioChannel(cur.routerUrl, cur.accessKey, band, ch, width)
        pollOnce()
        val updated = api.fetchChannels(cur.routerUrl, cur.accessKey)
        _ui.update { it.copy(channels = updated, chanBusy = false, bannerMessage = "Applied ${band} GHz channel $ch") }
      } catch (e: Exception) {
        _ui.update { it.copy(chanBusy = false, bannerMessage = "Channel change failed: ${e.message}") }
      }
    }
  }

  fun loadVpn() {
    val cur = _ui.value
    if (cur.accessKey.isBlank() || cur.vpnLoading) return
    _ui.update { it.copy(vpnLoading = true) }
    viewModelScope.launch {
      runCatching { api.fetchVpn(cur.routerUrl, cur.accessKey) }
        .onSuccess { v -> _ui.update { it.copy(vpnData = v, vpnLoading = false) } }
        .onFailure { _ui.update { it.copy(vpnLoading = false) } }
    }
  }

  fun setDeviceVpn(mac: String, via: String?) {
    val cur = _ui.value
    if (cur.vpnBusy) return
    _ui.update { it.copy(vpnBusy = true) }
    viewModelScope.launch {
      try {
        api.setVpnDevice(cur.routerUrl, cur.accessKey, mac, via)
        pollOnce()
        _ui.update {
          it.copy(
            vpnBusy = false,
            bannerMessage = if (via.isNullOrBlank()) "Device uses direct internet" else "Routed device through VPN",
          )
        }
      } catch (e: Exception) {
        _ui.update { it.copy(vpnBusy = false, bannerMessage = "VPN routing failed: ${e.message}") }
      }
    }
  }

  fun adoptVpnTunnel(dev: String?, exit: String?) {
    val cur = _ui.value
    if (cur.vpnBusy) return
    _ui.update { it.copy(vpnBusy = true) }
    viewModelScope.launch {
      try {
        api.adoptVpnTunnel(cur.routerUrl, cur.accessKey, dev, exit)
        pollOnce()
        val updated = api.fetchVpn(cur.routerUrl, cur.accessKey)
        _ui.update { it.copy(vpnData = updated, vpnBusy = false, bannerMessage = "Tunnel adopted") }
      } catch (e: Exception) {
        _ui.update { it.copy(vpnBusy = false, bannerMessage = "Adopt failed: ${e.message}") }
      }
    }
  }

  fun loadSettingsExtras() {
    val cur = _ui.value
    if (cur.accessKey.isBlank()) return
    viewModelScope.launch {
      runCatching { api.fetchRemoteStatus(cur.routerUrl, cur.accessKey) }
        .onSuccess { r -> _ui.update { it.copy(remoteStatus = r) } }
      runCatching { api.fetchCloudSync(cur.routerUrl, cur.accessKey) }
        .onSuccess { s -> _ui.update { it.copy(cloudSync = s) } }
      runCatching { api.fetchRouterUpdate(cur.routerUrl, cur.accessKey, checkNow = false) }
        .onSuccess { u -> _ui.update { it.copy(routerUpdate = u) } }
    }
  }

  fun checkRouterUpdates() {
    val cur = _ui.value
    if (cur.accessKey.isBlank() || cur.routerUpdateChecking) return
    _ui.update { it.copy(routerUpdateChecking = true) }
    viewModelScope.launch {
      try {
        val u = api.fetchRouterUpdate(cur.routerUrl, cur.accessKey, checkNow = true)
        _ui.update { it.copy(routerUpdate = u, routerUpdateChecking = false) }
      } catch (e: Exception) {
        _ui.update { it.copy(routerUpdateChecking = false, bannerMessage = "Router update check failed: ${e.message}") }
      }
    }
  }

  fun setDnsProvider(provider: String) {
    val cur = _ui.value
    viewModelScope.launch {
      try {
        api.setDnsProvider(cur.routerUrl, cur.accessKey, provider)
        pollOnce()
        _ui.update { it.copy(bannerMessage = "DNS provider updated") }
      } catch (e: Exception) {
        _ui.update { it.copy(bannerMessage = "DNS change failed: ${e.message}") }
      }
    }
  }

  fun setPerDeviceDomains(enabled: Boolean) {
    val cur = _ui.value
    viewModelScope.launch {
      try {
        api.setPerDeviceDomains(cur.routerUrl, cur.accessKey, enabled)
        pollOnce()
        _ui.update { it.copy(bannerMessage = if (enabled) "Per-device site lists enabled" else "Per-device site lists disabled") }
      } catch (e: Exception) {
        _ui.update { it.copy(bannerMessage = "Setting update failed: ${e.message}") }
      }
    }
  }

  fun updateSshConfig(
    host: String,
    port: Int,
    user: String,
    savePassword: Boolean,
    password: String,
    branch: String,
  ) {
    prefs.sshHost = host
    prefs.sshPort = port
    prefs.sshUser = user
    prefs.sshSavePassword = savePassword
    prefs.sshPassword = password
    prefs.sshBranch = branch
    _ui.update {
      it.copy(
        sshUpdate = it.sshUpdate.copy(
          host = host.trim().ifBlank { extractHost(it.routerUrl) },
          port = port.coerceIn(1, 65535),
          user = user.trim().ifBlank { "root" },
          savePassword = savePassword,
          password = password,
          branch = branch.trim().ifBlank { "main" },
        ),
      )
    }
  }

  fun runSshAction(preset: SshCommandPreset, passwordOverride: String? = null) {
    val curSsh = _ui.value.sshUpdate
    if (curSsh.running) return
    val state = _ui.value.state
    val host = curSsh.host.trim().ifBlank { state?.router?.lanIp ?: extractHost(_ui.value.routerUrl) }
    val port = curSsh.port.coerceIn(1, 65535)
    val user = curSsh.user.trim().ifBlank { "root" }
    val password = passwordOverride ?: curSsh.password

    _ui.update {
      it.copy(
        sshUpdate = it.sshUpdate.copy(
          host = host,
          running = true,
          activeLabel = preset.label,
          logs = listOf("$ ${preset.command}"),
          lastSuccess = null,
          error = null,
        ),
      )
    }

    viewModelScope.launch {
      val result = sshUpdater.runCommand(
        host = host,
        port = port,
        username = user,
        password = password,
        command = preset.command,
      ) { line ->
        _ui.update { st ->
          val nextLogs = (st.sshUpdate.logs + line).takeLast(160)
          st.copy(sshUpdate = st.sshUpdate.copy(logs = nextLogs))
        }
      }
      val ok = result.exitCode == 0
      _ui.update { st ->
        st.copy(
          sshUpdate = st.sshUpdate.copy(
            running = false,
            lastSuccess = ok,
            error = result.error,
          ),
          bannerMessage = if (ok) {
            "${preset.label} completed on $host"
          } else {
            "SSH ${preset.label} failed: ${result.error ?: "error"}"
          },
        )
      }
      if (ok && preset != SshCommandPreset.CHECK_STATUS) {
        delay(2000L)
        pollOnce()
        loadSettingsExtras()
      }
    }
  }

  private fun extractHost(url: String): String {
    return runCatching { URI(url).host }.getOrNull()?.takeIf { !it.isNullOrBlank() } ?: "192.168.2.1"
  }

  fun toggleDeviceBlock(mac: String, block: Boolean) {
    val cur = _ui.value
    viewModelScope.launch {
      try {
        api.setDeviceBlocked(cur.routerUrl, cur.accessKey, mac, block)
        pollOnce()
        _ui.update {
          it.copy(
            bannerMessage = if (block) "Device internet paused" else "Device unblocked",
          )
        }
      } catch (e: Exception) {
        _ui.update { it.copy(bannerMessage = "Block update failed: ${e.message}") }
      }
    }
  }

  fun startPacketCapture(device: DeviceInfo) {
    if (_ui.value.capture.active) return
    val cur = _ui.value
    captureJob?.cancel()
    captureJob = viewModelScope.launch {
      try {
        val resp = api.startCapture(cur.routerUrl, cur.accessKey, device.mac, device.ip)
        val waitSec = resp.readyIn.coerceIn(5, 60)
        _ui.update {
          it.copy(
            capture = CaptureState(
              mac = device.mac,
              active = true,
              secondsRemaining = waitSec,
              readyMac = null,
            ),
            bannerMessage = "Capturing packets for ${device.displayName} (${waitSec}s)…",
          )
        }
        for (s in waitSec downTo 1) {
          delay(1000L)
          _ui.update { st ->
            st.copy(capture = st.capture.copy(secondsRemaining = s - 1))
          }
        }
        _ui.update {
          it.copy(
            capture = CaptureState(
              mac = device.mac,
              active = false,
              secondsRemaining = 0,
              readyMac = device.mac,
            ),
            bannerMessage = "Packet capture ready to save (.pcap)",
          )
        }
      } catch (e: Exception) {
        _ui.update {
          it.copy(
            capture = CaptureState(),
            bannerMessage = "Capture failed: ${e.message}",
          )
        }
      }
    }
  }

  suspend fun fetchPcapBytes(mac: String): ByteArray {
    val cur = _ui.value
    return api.downloadPcap(cur.routerUrl, cur.accessKey, mac)
  }

  fun adguardService(action: String) {
    val cur = _ui.value
    if (cur.adBusy) return
    _ui.update { it.copy(adBusy = true) }
    viewModelScope.launch {
      try {
        api.adguardService(cur.routerUrl, cur.accessKey, action)
        pollOnce()
        _ui.update { it.copy(adBusy = false, bannerMessage = "AdGuard Home ${action}ed") }
      } catch (e: Exception) {
        _ui.update { it.copy(adBusy = false, bannerMessage = "AdGuard $action failed: ${e.message}") }
      }
    }
  }

  fun toggleAdProtection(enable: Boolean) {
    val state = _ui.value.state ?: return
    when (state.activeAdEngine()) {
      "adguard" -> updateAdguardOption(protection = enable, message = if (enable) "AdGuard protection resumed" else "AdGuard protection paused")
      "adblock-lean-plus" -> {
        val act = if (enable) (if (state.adblockLean.paused) "resume" else "start") else "pause"
        adblockLeanService(act)
      }
      else -> {
        val cur = _ui.value
        _ui.update { it.copy(adBusy = true) }
        viewModelScope.launch {
          try {
            api.setAdblock(cur.routerUrl, cur.accessKey, enable)
            pollOnce()
            _ui.update { it.copy(adBusy = false, bannerMessage = if (enable) "Ad blocker enabled" else "Ad blocker turned off") }
          } catch (e: Exception) {
            _ui.update { it.copy(adBusy = false, bannerMessage = "Ad blocker failed: ${e.message}") }
          }
        }
      }
    }
  }

  fun adblockLeanService(action: String) {
    val cur = _ui.value
    if (cur.adBusy) return
    _ui.update { it.copy(adBusy = true) }
    viewModelScope.launch {
      try {
        api.adblockLeanService(cur.routerUrl, cur.accessKey, action)
        pollOnce()
        _ui.update { it.copy(adBusy = false, bannerMessage = "adblock-lean-plus: $action") }
      } catch (e: Exception) {
        _ui.update { it.copy(adBusy = false, bannerMessage = "adblock-lean-plus $action failed: ${e.message}") }
      }
    }
  }

  fun updateAdblockLeanOption(
    dohBlock: Boolean? = null,
    encryptedDns: Boolean? = null,
    statsMode: String? = null,
    message: String = "adblock-lean-plus updated",
  ) {
    val cur = _ui.value
    if (cur.adBusy) return
    _ui.update { it.copy(adBusy = true) }
    viewModelScope.launch {
      try {
        api.updateAdblockLeanSettings(
          baseUrl = cur.routerUrl,
          accessKey = cur.accessKey,
          dohBlock = dohBlock,
          encryptedDns = encryptedDns,
          statsMode = statsMode,
        )
        pollOnce()
        _ui.update { it.copy(adBusy = false, bannerMessage = message) }
      } catch (e: Exception) {
        _ui.update { it.copy(adBusy = false, bannerMessage = "adblock-lean-plus update failed: ${e.message}") }
      }
    }
  }

  fun updateAdguardOption(
    protection: Boolean? = null,
    filtering: Boolean? = null,
    safebrowsing: Boolean? = null,
    parental: Boolean? = null,
    safesearch: Boolean? = null,
    querylog: Boolean? = null,
    upstreams: List<String>? = null,
    message: String = "AdGuard Home updated",
  ) {
    val cur = _ui.value
    if (cur.adBusy) return
    _ui.update { it.copy(adBusy = true) }
    viewModelScope.launch {
      try {
        api.updateAdguardSettings(
          baseUrl = cur.routerUrl,
          accessKey = cur.accessKey,
          protection = protection,
          filtering = filtering,
          safebrowsing = safebrowsing,
          parental = parental,
          safesearch = safesearch,
          querylog = querylog,
          upstreams = upstreams,
        )
        fun matchesTarget(ag: AdguardState?): Boolean {
          if (ag == null) return false
          if (protection != null && ag.protection != protection) return false
          if (filtering != null && ag.filtering != filtering) return false
          if (safebrowsing != null && ag.safebrowsing != safebrowsing) return false
          if (parental != null && ag.parental != parental) return false
          if (safesearch != null && ag.safesearch != safesearch) return false
          if (querylog != null && ag.querylog != querylog) return false
          if (upstreams != null && ag.upstreams != upstreams) return false
          return true
        }
        for (attempt in 0 until 3) {
          pollOnce()
          if (matchesTarget(_ui.value.state?.adguard)) break
          delay(700L)
        }
        val applied = matchesTarget(_ui.value.state?.adguard)
        _ui.update {
          it.copy(
            adBusy = false,
            bannerMessage = if (applied) {
              message
            } else {
              "Router didn't apply AdGuard change yet — update Lookout router scripts"
            },
          )
        }
      } catch (e: Exception) {
        _ui.update { it.copy(adBusy = false, bannerMessage = "AdGuard update failed: ${e.message}") }
      }
    }
  }

  fun updateAdblockLists() {
    val cur = _ui.value
    if (cur.adBusy) return
    _ui.update { it.copy(adBusy = true) }
    viewModelScope.launch {
      try {
        api.updateAdblock(cur.routerUrl, cur.accessKey)
        pollOnce()
        _ui.update { it.copy(adBusy = false, bannerMessage = "Block list update started") }
      } catch (e: Exception) {
        _ui.update { it.copy(adBusy = false, bannerMessage = "Update failed: ${e.message}") }
      }
    }
  }

  fun setAdblockAllow(domain: String, allow: Boolean) {
    val clean = domain.trim().lowercase()
    if (clean.isBlank()) return
    val cur = _ui.value
    viewModelScope.launch {
      try {
        api.setAdblockAllow(cur.routerUrl, cur.accessKey, clean, allow)
        pollOnce()
        _ui.update {
          it.copy(
            bannerMessage = if (allow) "Allowed $clean" else "Blocked $clean again",
          )
        }
      } catch (e: Exception) {
        _ui.update { it.copy(bannerMessage = "Failed: ${e.message}") }
      }
    }
  }

  fun checkForUpdates(silent: Boolean = false) {
    if (_ui.value.appUpdate.checking) return
    _ui.update {
      it.copy(appUpdate = it.appUpdate.copy(checking = true, error = null))
    }
    viewModelScope.launch {
      try {
        val info = api.fetchLatestRelease()
        val newer = LookoutJsonParser.isNewerVersion(info.version, BuildConfig.VERSION_NAME)
        _ui.update {
          it.copy(
            appUpdate = it.appUpdate.copy(
              checking = false,
              info = info,
              updateAvailable = newer,
              error = null,
            ),
            bannerMessage = if (!silent) {
              if (newer) "Update v${info.version} available" else "You are on the latest version"
            } else {
              it.bannerMessage
            },
          )
        }
      } catch (e: Exception) {
        _ui.update {
          it.copy(
            appUpdate = it.appUpdate.copy(
              checking = false,
              error = "Could not check GitHub updates: ${e.message ?: "network error"}",
            ),
          )
        }
      }
    }
  }

  fun downloadUpdate() {
    val cur = _ui.value.appUpdate
    val info = cur.info ?: return
    val url = info.apkUrl ?: return
    if (cur.downloading || cur.installing) return

    _ui.update {
      it.copy(
        appUpdate = it.appUpdate.copy(
          downloading = true,
          downloadedBytes = 0L,
          totalBytes = info.apkSizeBytes,
          downloadedFilePath = null,
          downloadedVersion = null,
          error = null,
        ),
      )
    }
    viewModelScope.launch {
      try {
        val ctx = getApplication<Application>()
        val dest = AppUpdater.updateApkFile(ctx)
        api.downloadApk(url, dest, info.apkSizeBytes) { done, total ->
          _ui.update { st ->
            st.copy(
              appUpdate = st.appUpdate.copy(
                downloadedBytes = done,
                totalBytes = total,
              ),
            )
          }
        }
        _ui.update {
          it.copy(
            appUpdate = it.appUpdate.copy(
              downloading = false,
              downloadedFilePath = dest.absolutePath,
              downloadedVersion = info.version,
              error = null,
            ),
            bannerMessage = "Update v${info.version} ready to upgrade",
          )
        }
      } catch (e: Exception) {
        _ui.update {
          it.copy(
            appUpdate = it.appUpdate.copy(
              downloading = false,
              error = "Download failed: ${e.message ?: "network error"}",
            ),
          )
        }
      }
    }
  }

  fun installDownloadedUpdate() {
    val cur = _ui.value.appUpdate
    val path = cur.downloadedFilePath ?: return
    val file = java.io.File(path)
    if (!file.exists()) {
      _ui.update {
        it.copy(
          appUpdate = it.appUpdate.copy(
            downloadedFilePath = null,
            error = "Downloaded APK not found. Please download again.",
          ),
        )
      }
      return
    }
    _ui.update { it.copy(appUpdate = it.appUpdate.copy(installing = true, error = null)) }
    viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
      AppUpdater.installApkInApp(getApplication(), file)
    }
  }

  override fun onCleared() {
    super.onCleared()
    pollJob?.cancel()
    captureJob?.cancel()
    measureJob?.cancel()
  }
}

fun AdguardState.hasCustomUpstreams(presetUpstreams: List<String>): Boolean =
  upstreams == presetUpstreams
