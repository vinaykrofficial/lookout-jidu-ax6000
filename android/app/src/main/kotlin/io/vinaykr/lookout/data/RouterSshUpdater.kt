package io.vinaykr.lookout.data

import com.jcraft.jsch.ChannelExec
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session
import java.io.BufferedReader
import java.io.InputStreamReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class SshCommandPreset(val label: String, val description: String, val command: String) {
  UPDATE_MAIN(
    label = "Update (main)",
    description = "Pull latest stable Lookout JIDU installer from main",
    command = "if command -v curl >/dev/null 2>&1; then curl -fsSL https://raw.githubusercontent.com/vinaykrofficial/lookout-jidu-ax6000/main/install.sh | sh; elif command -v uclient-fetch >/dev/null 2>&1; then uclient-fetch -qO- https://raw.githubusercontent.com/vinaykrofficial/lookout-jidu-ax6000/main/install.sh | sh; else wget -qO- https://raw.githubusercontent.com/vinaykrofficial/lookout-jidu-ax6000/main/install.sh | sh; fi",
  ),
  UPDATE_DEV(
    label = "Update (developement)",
    description = "Pull latest developement branch test build",
    command = "if command -v curl >/dev/null 2>&1; then curl -fsSL https://raw.githubusercontent.com/vinaykrofficial/lookout-jidu-ax6000/developement/install.sh | LOOKOUT_BRANCH=developement sh; elif command -v uclient-fetch >/dev/null 2>&1; then uclient-fetch -qO- https://raw.githubusercontent.com/vinaykrofficial/lookout-jidu-ax6000/developement/install.sh | LOOKOUT_BRANCH=developement sh; else wget -qO- https://raw.githubusercontent.com/vinaykrofficial/lookout-jidu-ax6000/developement/install.sh | LOOKOUT_BRANCH=developement sh; fi",
  ),
  CHECK_STATUS(
    label = "Check Status",
    description = "Check installed version, daemon state, AdGuard, and /overlay free space",
    command = "echo '=== Version ==='; cat /usr/share/lookout/VERSION 2>/dev/null || echo 'no VERSION'; echo '=== Service ==='; /etc/init.d/lookout status 2>/dev/null || ps | grep -E 'lookoutd|httpd' | grep -v grep; echo '=== AdGuard ==='; pidof AdGuardHome || echo 'not running'; echo '=== Overlay ==='; df -h /overlay 2>/dev/null || df -h /",
  ),
}

data class SshRunResult(
  val exitCode: Int,
  val output: String,
  val error: String? = null,
)

class RouterSshUpdater {
  suspend fun runCommand(
    host: String,
    port: Int,
    username: String,
    password: String,
    command: String,
    onLine: (String) -> Unit,
  ): SshRunResult = withContext(Dispatchers.IO) {
    val cleanHost = host.trim()
    val cleanUser = username.trim().ifBlank { "root" }
    val cleanPort = port.coerceIn(1, 65535)
    if (cleanHost.isBlank()) {
      return@withContext SshRunResult(-1, "", "SSH host is empty")
    }

    var session: Session? = null
    var channel: ChannelExec? = null
    val log = StringBuilder()

    try {
      val jsch = JSch()
      session = jsch.getSession(cleanUser, cleanHost, cleanPort).apply {
        if (password.isNotEmpty()) setPassword(password)
        setConfig("StrictHostKeyChecking", "no")
        setConfig("PreferredAuthentications", "password,keyboard-interactive,publickey")
        timeout = 15_000
      }
      onLine("Connecting to $cleanUser@$cleanHost:$cleanPort…")
      session.connect(15_000)
      onLine("Connected. Running command…")

      val wrapped = "($command) 2>&1"
      channel = (session.openChannel("exec") as ChannelExec).apply {
        setCommand(wrapped)
        setPty(true)
        inputStream = null
      }

      val stdout = channel.inputStream
      channel.connect(15_000)

      BufferedReader(InputStreamReader(stdout, Charsets.UTF_8)).use { reader ->
        while (true) {
          val line = reader.readLine() ?: break
          val clean = line.replace(ANSI_REGEX, "").trimEnd()
          if (clean.isNotEmpty()) {
            log.appendLine(clean)
            onLine(clean)
          }
        }
      }

      var waited = 0
      while (!channel.isClosed && waited < 2000) {
        Thread.sleep(50)
        waited += 50
      }
      val exit = channel.exitStatus
      SshRunResult(
        exitCode = exit,
        output = log.toString(),
        error = if (exit == 0) null else "Command exited with code $exit",
      )
    } catch (e: Exception) {
      val msg = e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
      onLine("ERROR: $msg")
      SshRunResult(-1, log.toString(), msg)
    } finally {
      runCatching { channel?.disconnect() }
      runCatching { session?.disconnect() }
    }
  }

  companion object {
    private val ANSI_REGEX = Regex("\\x1B\\[[0-9;]*[A-Za-z]")
  }
}
