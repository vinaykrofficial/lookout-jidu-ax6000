package io.vinaykr.lookout.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

object Formatters {
  fun mbpsValue(bps: Double): String {
    val v = bps / 1_000_000.0
    return when {
      v >= 100 -> String.format(Locale.US, "%.0f", v)
      v >= 1.0 -> String.format(Locale.US, "%.1f", v)
      v >= 0.01 -> String.format(Locale.US, "%.2f", v)
      v > 0 -> "<0.01"
      else -> "0"
    }
  }

  fun mbpsWithUnit(bps: Double): String = "${mbpsValue(bps)} Mbps"

  fun mbpsFromRawMbps(v: Double): String = when {
    v >= 100 -> String.format(Locale.US, "%.0f", v)
    v >= 1.0 -> String.format(Locale.US, "%.1f", v)
    v >= 0.01 -> String.format(Locale.US, "%.2f", v)
    v > 0 -> "<0.01"
    else -> "0"
  }

  fun bytes(b: Long): String {
    val v = b.toDouble()
    return when {
      v >= 1e12 -> String.format(Locale.US, "%.2f TB", v / 1e12)
      v >= 1e9 -> String.format(Locale.US, "%.1f GB", v / 1e9)
      v >= 1e6 -> String.format(Locale.US, "%.1f MB", v / 1e6)
      v >= 1e3 -> "${(v / 1e3).roundToInt()} KB"
      else -> "$b B"
    }
  }

  fun kb(k: Long): String {
    val v = k / 1000.0
    return when {
      v >= 1000 -> String.format(Locale.US, "%.1f GB", v / 1000.0)
      v >= 100 -> "${v.roundToInt()} MB"
      v >= 1 -> String.format(Locale.US, "%.1f MB", v)
      else -> "$k KB"
    }
  }

  fun duration(sec: Long): String {
    val s = max(0L, sec)
    val d = s / 86400
    val h = (s % 86400) / 3600
    val m = (s % 3600) / 60
    return when {
      d > 0 -> "${d}d ${h}h ${m}m"
      h > 0 -> "${h}h ${m.toString().padStart(2, '0')}m"
      else -> "${m}m ${(s % 60).toString().padStart(2, '0')}s"
    }
  }

  fun ago(tsSec: Long, nowSec: Long = System.currentTimeMillis() / 1000L): String {
    if (tsSec <= 0) return "—"
    val diff = max(0L, nowSec - tsSec)
    return when {
      diff < 60 -> "just now"
      diff < 3600 -> "${diff / 60} min ago"
      diff < 86400 -> "${diff / 3600}h ago"
      else -> clockDate(tsSec)
    }
  }

  fun clock(tsSec: Long): String = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(tsSec * 1000L))

  fun clockDate(tsSec: Long): String = SimpleDateFormat("MMM d, HH:mm", Locale.US).format(Date(tsSec * 1000L))

  fun isRandomMac(mac: String): Boolean {
    if (mac.length < 2) return false
    val c = mac[1].lowercaseChar()
    return c == '2' || c == '6' || c == 'a' || c == 'e'
  }

  fun redactIp(ip: String, redact: Boolean): String {
    if (!redact || ip.isBlank()) return ip
    val parts = ip.split(".")
    return if (parts.size == 4) "${parts[0]}.${parts[1]}.•.•" else "•••"
  }

  fun redactMac(mac: String, redact: Boolean): String {
    if (!redact || mac.length < 8) return mac
    return "${mac.take(8)}:••:••:••"
  }

  fun ispDisplayName(isp: String?, org: String?): String {
    val s = "${isp.orEmpty()} ${org.orEmpty()}".lowercase(Locale.US)
    return when {
      "excitel" in s -> "Excitel"
      "airtel" in s || "bharti" in s -> "Airtel"
      "jio" in s || "reliance" in s -> "Jio"
      Regex("\\bact\\b").containsMatchIn(s) || "act fibernet" in s || "atria" in s -> "ACT Fibernet"
      "bsnl" in s -> "BSNL"
      "hathway" in s -> "Hathway"
      "tata" in s -> "Tata Play Fiber"
      "you broadband" in s -> "YOU Broadband"
      else -> isp?.takeIf { it.isNotBlank() } ?: org?.takeIf { it.isNotBlank() } ?: "ISP"
    }
  }

  fun signalLabel(dbm: Int?): String = when {
    dbm == null -> "Wired"
    dbm >= -55 -> "Excellent"
    dbm >= -67 -> "Good"
    dbm >= -75 -> "Fair"
    else -> "Weak"
  }

  fun countryName(code: String): String = when (code) {
    "IN" -> "India"
    "US" -> "United States"
    "SG" -> "Singapore"
    "GB" -> "United Kingdom"
    "DE" -> "Germany"
    "NL" -> "Netherlands"
    "FR" -> "France"
    "IE" -> "Ireland"
    "JP" -> "Japan"
    "KR" -> "South Korea"
    "HK" -> "Hong Kong"
    "CA" -> "Canada"
    "AU" -> "Australia"
    "CN" -> "China"
    "RU" -> "Russia"
    "IL" -> "Israel"
    "BR" -> "Brazil"
    "ZA" -> "South Africa"
    "CH" -> "Switzerland"
    "AE" -> "UAE"
    "PL" -> "Poland"
    "ES" -> "Spain"
    "FI" -> "Finland"
    "CY" -> "Cyprus"
    "AZ" -> "Azerbaijan"
    "?M" -> "Resolving…"
    "?U" -> "Local / Unrouted"
    "?N" -> "Anycast / CDN"
    "?A" -> "Carrier / Reserved"
    else -> if (code.startsWith("?")) "Other ($code)" else Locale.Builder().setRegion(code).build().displayCountry.ifBlank { code }
  }

  fun absInt(v: Int): Int = abs(v)
}
