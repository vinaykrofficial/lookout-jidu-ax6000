package io.vinaykr.lookout.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import io.vinaykr.lookout.BuildConfig
import io.vinaykr.lookout.R
import java.io.File
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

sealed interface UpdateInstallEvent {
  data object PromptDisplayed : UpdateInstallEvent
  data object Succeeded : UpdateInstallEvent
  data class Failed(val message: String) : UpdateInstallEvent
}

object AppUpdater {
  private const val TAG = "LookoutUpdater"
  private const val CHANNEL_ID = "lookout_updates"
  const val UPDATE_NOTIF_ID = 4104
  const val ACTION_INSTALL_STATUS = "io.vinaykr.lookout.INSTALL_STATUS"

  private val _events = MutableSharedFlow<UpdateInstallEvent>(extraBufferCapacity = 8)
  val events: SharedFlow<UpdateInstallEvent> = _events.asSharedFlow()

  internal fun emitEvent(event: UpdateInstallEvent) {
    _events.tryEmit(event)
  }

  fun updateApkFile(context: Context): File {
    val dir = File(context.cacheDir, "updates").apply { mkdirs() }
    return File(dir, "lookout-update.apk")
  }

  fun installApkInApp(context: Context, apkFile: File) {
    val installer = context.packageManager.packageInstaller
    val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
      setSize(apkFile.length())
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
      }
    }
    val sessionId = installer.createSession(params)
    val session = installer.openSession(sessionId)
    try {
      session.openWrite("base.apk", 0, apkFile.length()).use { out ->
        apkFile.inputStream().use { input ->
          input.copyTo(out, bufferSize = 16 * 1024)
        }
        session.fsync(out)
      }

      LookoutPrefs(context).pendingAutoRelaunch = true

      val statusIntent = Intent(context, InstallStatusReceiver::class.java).apply {
        action = ACTION_INSTALL_STATUS
      }
      val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
      } else {
        PendingIntent.FLAG_UPDATE_CURRENT
      }
      val pendingIntent = PendingIntent.getBroadcast(context, sessionId, statusIntent, flags)
      session.commit(pendingIntent.intentSender)
    } catch (e: Exception) {
      LookoutPrefs(context).pendingAutoRelaunch = false
      runCatching { session.abandon() }
      emitEvent(UpdateInstallEvent.Failed(e.message ?: "Could not start installer"))
    } finally {
      session.close()
    }
  }

  fun relaunchAfterUpdate(context: Context) {
    val prefs = LookoutPrefs(context)
    if (!prefs.pendingAutoRelaunch) return
    prefs.pendingAutoRelaunch = false

    val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
      addFlags(
        Intent.FLAG_ACTIVITY_NEW_TASK or
          Intent.FLAG_ACTIVITY_CLEAR_TOP or
          Intent.FLAG_ACTIVITY_CLEAR_TASK,
      )
    } ?: return

    runCatching {
      context.startActivity(launch)
    }.onFailure {
      Log.w(TAG, "Direct relaunch blocked/failed; posting notification", it)
    }

    // Also post a high-priority tap-to-open notification for Android 14+ strict BAL devices;
    // MainActivity clears this automatically if direct startActivity succeeded.
    postUpdateReadyNotification(context, launch)
  }

  fun cancelUpdateNotification(context: Context) {
    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
    nm.cancel(UPDATE_NOTIF_ID)
  }

  private fun postUpdateReadyNotification(context: Context, launchIntent: Intent) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      val granted = ContextCompat.checkSelfPermission(
        context,
        android.Manifest.permission.POST_NOTIFICATIONS,
      ) == PackageManager.PERMISSION_GRANTED
      if (!granted) return
    }
    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
    val channel = NotificationChannel(
      CHANNEL_ID,
      "App Updates",
      NotificationManager.IMPORTANCE_HIGH,
    ).apply {
      description = "Notifies when an in-app update completes"
    }
    nm.createNotificationChannel(channel)

    val piFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    val contentPi = PendingIntent.getActivity(context, UPDATE_NOTIF_ID, launchIntent, piFlags)

    val notif = NotificationCompat.Builder(context, CHANNEL_ID)
      .setSmallIcon(R.mipmap.ic_launcher_round)
      .setContentTitle("Lookout-JIDU updated to v${BuildConfig.VERSION_NAME}")
      .setContentText("Tap to relaunch the updated app")
      .setPriority(NotificationCompat.PRIORITY_HIGH)
      .setCategory(NotificationCompat.CATEGORY_STATUS)
      .setAutoCancel(true)
      .setContentIntent(contentPi)
      .build()

    runCatching { nm.notify(UPDATE_NOTIF_ID, notif) }
      .onFailure { Log.w(TAG, "Failed to post update notification", it) }
  }
}

class InstallStatusReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
    when (status) {
      PackageInstaller.STATUS_PENDING_USER_ACTION -> {
        @Suppress("DEPRECATION")
        val confirmIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
        } else {
          intent.getParcelableExtra(Intent.EXTRA_INTENT)
        }
        if (confirmIntent != null) {
          confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
          runCatching {
            context.startActivity(confirmIntent)
            AppUpdater.emitEvent(UpdateInstallEvent.PromptDisplayed)
          }.onFailure { err ->
            LookoutPrefs(context).pendingAutoRelaunch = false
            AppUpdater.emitEvent(UpdateInstallEvent.Failed(err.message ?: "Unable to open installer prompt"))
          }
        }
      }

      PackageInstaller.STATUS_SUCCESS -> {
        AppUpdater.emitEvent(UpdateInstallEvent.Succeeded)
        AppUpdater.relaunchAfterUpdate(context)
      }

      PackageInstaller.STATUS_FAILURE_ABORTED -> {
        LookoutPrefs(context).pendingAutoRelaunch = false
        AppUpdater.emitEvent(UpdateInstallEvent.Failed("Update cancelled"))
      }

      else -> {
        LookoutPrefs(context).pendingAutoRelaunch = false
        val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
          ?: "Install failed (status $status)"
        AppUpdater.emitEvent(UpdateInstallEvent.Failed(msg))
      }
    }
  }
}

class UpdateRelaunchReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
    Log.i("LookoutUpdater", "MY_PACKAGE_REPLACED received; pendingAutoRelaunch=${LookoutPrefs(context).pendingAutoRelaunch}")
    AppUpdater.relaunchAfterUpdate(context)
  }
}
