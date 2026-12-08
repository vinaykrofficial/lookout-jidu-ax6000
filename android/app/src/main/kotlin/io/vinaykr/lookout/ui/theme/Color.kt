package io.vinaykr.lookout.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

val LookoutBlue = Color(0xFF006FFF)
val LookoutBlueLight = Color(0xFF3B8EFF)
val LookoutGreen = Color(0xFF38C46A)
val LookoutAmber = Color(0xFFF2B33D)
val LookoutRed = Color(0xFFEF5A5A)
val LookoutCyan = Color(0xFF1DB5C4)
val LookoutPurple = Color(0xFF8B6CFF)

val DarkBackground = Color(0xFF0E1014)
val DarkSurface = Color(0xFF161920)
val DarkSurfaceVariant = Color(0xFF20242E)
val DarkOutline = Color(0xFF2C3240)
val DarkTextPrimary = Color(0xFFF2F4F8)
val DarkTextSecondary = Color(0xFF9BA3B4)

val LightBackground = Color(0xFFF3F5F9)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFE9EDF5)
val LightOutline = Color(0xFFD6DCE8)
val LightTextPrimary = Color(0xFF11141B)
val LightTextSecondary = Color(0xFF5D667A)

@Immutable
data class LookoutSemanticColors(
  val isDark: Boolean,
  val accent: Color,
  val upAccent: Color,
  val wifiAccent: Color,
  val good: Color,
  val warn: Color,
  val bad: Color,
  val cardBorder: Color,
  val mutedText: Color,
  val chartGrid: Color,
  val pillSurface: Color,
)

val DarkSemanticColors = LookoutSemanticColors(
  isDark = true,
  accent = LookoutBlueLight,
  upAccent = LookoutPurple,
  wifiAccent = LookoutCyan,
  good = LookoutGreen,
  warn = LookoutAmber,
  bad = LookoutRed,
  cardBorder = DarkOutline,
  mutedText = DarkTextSecondary,
  chartGrid = Color(0xFF262B36),
  pillSurface = Color(0xFF222733),
)

val LightSemanticColors = LookoutSemanticColors(
  isDark = false,
  accent = LookoutBlue,
  upAccent = Color(0xFF6B4EFF),
  wifiAccent = Color(0xFF0B94A2),
  good = Color(0xFF1E9E4D),
  warn = Color(0xFFC98A12),
  bad = Color(0xFFD93B3B),
  cardBorder = LightOutline,
  mutedText = LightTextSecondary,
  chartGrid = Color(0xFFE3E8F2),
  pillSurface = Color(0xFFE8EEF8),
)

val LocalLookoutColors = staticCompositionLocalOf { DarkSemanticColors }
