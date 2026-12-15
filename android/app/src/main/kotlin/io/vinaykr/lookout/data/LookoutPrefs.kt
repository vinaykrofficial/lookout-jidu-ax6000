package io.vinaykr.lookout.data

import android.content.Context
import android.content.SharedPreferences

class LookoutPrefs(context: Context) {
  private val prefs: SharedPreferences =
    context.getSharedPreferences("lookout_jidu_prefs", Context.MODE_PRIVATE)

  var routerUrl: String
    get() = prefs.getString(KEY_ROUTER_URL, DEFAULT_ROUTER_URL) ?: DEFAULT_ROUTER_URL
    set(value) {
      prefs.edit().putString(KEY_ROUTER_URL, value.trim().ifBlank { DEFAULT_ROUTER_URL }).apply()
    }

  var accessKey: String
    get() = prefs.getString(KEY_ACCESS_KEY, "") ?: ""
    set(value) {
      prefs.edit().putString(KEY_ACCESS_KEY, value.trim()).apply()
    }

  var themeMode: AppThemeMode
    get() {
      val name = prefs.getString(KEY_THEME_MODE, AppThemeMode.SYSTEM.name)
      return runCatching { AppThemeMode.valueOf(name ?: AppThemeMode.SYSTEM.name) }
        .getOrDefault(AppThemeMode.SYSTEM)
    }
    set(value) {
      prefs.edit().putString(KEY_THEME_MODE, value.name).apply()
    }

  var redactIps: Boolean
    get() = prefs.getBoolean(KEY_REDACT_IPS, false)
    set(value) {
      prefs.edit().putBoolean(KEY_REDACT_IPS, value).apply()
    }

  var pollSeconds: Int
    get() = prefs.getInt(KEY_POLL_SEC, 2).coerceIn(2, 10)
    set(value) {
      prefs.edit().putInt(KEY_POLL_SEC, value.coerceIn(2, 10)).apply()
    }

  var pendingAutoRelaunch: Boolean
    get() = prefs.getBoolean(KEY_AUTO_RELAUNCH, false)
    set(value) {
      prefs.edit().putBoolean(KEY_AUTO_RELAUNCH, value).commit()
    }

  var sshHost: String
    get() = prefs.getString(KEY_SSH_HOST, "") ?: ""
    set(value) {
      prefs.edit().putString(KEY_SSH_HOST, value.trim()).apply()
    }

  var sshPort: Int
    get() = prefs.getInt(KEY_SSH_PORT, 22).coerceIn(1, 65535)
    set(value) {
      prefs.edit().putInt(KEY_SSH_PORT, value.coerceIn(1, 65535)).apply()
    }

  var sshUser: String
    get() = prefs.getString(KEY_SSH_USER, "root")?.ifBlank { "root" } ?: "root"
    set(value) {
      prefs.edit().putString(KEY_SSH_USER, value.trim().ifBlank { "root" }).apply()
    }

  var sshBranch: String
    get() = prefs.getString(KEY_SSH_BRANCH, "main")?.ifBlank { "main" } ?: "main"
    set(value) {
      prefs.edit().putString(KEY_SSH_BRANCH, value.trim().ifBlank { "main" }).apply()
    }

  var sshSavePassword: Boolean
    get() = prefs.getBoolean(KEY_SSH_SAVE_PASS, false)
    set(value) {
      prefs.edit().putBoolean(KEY_SSH_SAVE_PASS, value).apply()
      if (!value) prefs.edit().remove(KEY_SSH_PASS).apply()
    }

  var sshPassword: String
    get() = if (sshSavePassword) (prefs.getString(KEY_SSH_PASS, "") ?: "") else ""
    set(value) {
      if (sshSavePassword) prefs.edit().putString(KEY_SSH_PASS, value).apply()
    }

  fun clearKey() {
    prefs.edit().remove(KEY_ACCESS_KEY).apply()
  }

  companion object {
    const val DEFAULT_ROUTER_URL = "http://192.168.2.1:8080"
    private const val KEY_ROUTER_URL = "router_url"
    private const val KEY_ACCESS_KEY = "access_key"
    private const val KEY_THEME_MODE = "theme_mode"
    private const val KEY_REDACT_IPS = "redact_ips"
    private const val KEY_POLL_SEC = "poll_sec"
    private const val KEY_AUTO_RELAUNCH = "pending_auto_relaunch"
    private const val KEY_SSH_HOST = "ssh_host"
    private const val KEY_SSH_PORT = "ssh_port"
    private const val KEY_SSH_USER = "ssh_user"
    private const val KEY_SSH_BRANCH = "ssh_branch"
    private const val KEY_SSH_SAVE_PASS = "ssh_save_pass"
    private const val KEY_SSH_PASS = "ssh_pass"
  }
}
