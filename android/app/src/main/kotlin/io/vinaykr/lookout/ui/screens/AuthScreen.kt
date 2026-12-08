package io.vinaykr.lookout.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import io.vinaykr.lookout.ui.components.LookoutCard
import io.vinaykr.lookout.ui.components.LookoutIcons
import io.vinaykr.lookout.ui.theme.LocalLookoutColors

@Composable
fun AuthScreen(
  initialUrl: String,
  initialKey: String,
  isConnecting: Boolean,
  error: String?,
  onConnect: (url: String, key: String) -> Unit,
) {
  val semantic = LocalLookoutColors.current
  var url by remember(initialUrl) { mutableStateOf(initialUrl) }
  var key by remember(initialKey) { mutableStateOf(initialKey) }
  var showKey by remember { mutableStateOf(false) }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(24.dp),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth(),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
      Icon(
        imageVector = LookoutIcons.Dashboard,
        contentDescription = null,
        tint = semantic.accent,
        modifier = Modifier.size(44.dp),
      )
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
          text = "Lookout-JIDU",
          style = MaterialTheme.typography.headlineMedium,
          fontWeight = FontWeight.Bold,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = "Connect to your OpenWrt router to monitor devices, bandwidth, AdGuard Home, and Wi-Fi.",
          style = MaterialTheme.typography.bodyMedium,
          color = semantic.mutedText,
        )
      }

      LookoutCard {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(
              imageVector = LookoutIcons.Lock,
              contentDescription = null,
              tint = semantic.accent,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text = "Router Connection",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold,
            )
          }

          OutlinedTextField(
            value = url,
            onValueChange = { url = it },
            label = { Text("Router URL") },
            placeholder = { Text("http://192.168.2.1:8080") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
          )

          OutlinedTextField(
            value = key,
            onValueChange = { key = it },
            label = { Text("Access key") },
            placeholder = { Text("Paste router nd_key") },
            singleLine = true,
            visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
              androidx.compose.material3.TextButton(onClick = { showKey = !showKey }) {
                Text(if (showKey) "Hide" else "Show")
              }
            },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
          )

          if (!error.isNullOrBlank()) {
            Text(
              text = error,
              style = MaterialTheme.typography.bodyMedium,
              color = semantic.bad,
            )
          }

          Button(
            onClick = { onConnect(url, key) },
            enabled = !isConnecting,
            modifier = Modifier
              .fillMaxWidth()
              .height(48.dp),
            shape = RoundedCornerShape(12.dp),
          ) {
            if (isConnecting) {
              CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onPrimary,
              )
            } else {
              Text("Connect to Router", fontWeight = FontWeight.SemiBold)
            }
          }

          Text(
            text = "Tip: On your router over SSH, run:\ncat /etc/lookout/key",
            style = MaterialTheme.typography.labelMedium,
            color = semantic.mutedText,
          )
        }
      }
    }
  }
}
