package io.vinaykr.lookout.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import io.vinaykr.lookout.data.AppThemeMode

private val DarkScheme = darkColorScheme(
  primary = LookoutBlueLight,
  onPrimary = Color.White,
  primaryContainer = Color(0xFF112A4A),
  onPrimaryContainer = Color(0xFFD6E6FF),
  secondary = LookoutCyan,
  onSecondary = Color.Black,
  secondaryContainer = Color(0xFF132F36),
  onSecondaryContainer = Color(0xFFC4F3F8),
  tertiary = LookoutGreen,
  background = DarkBackground,
  onBackground = DarkTextPrimary,
  surface = DarkSurface,
  onSurface = DarkTextPrimary,
  surfaceVariant = DarkSurfaceVariant,
  onSurfaceVariant = DarkTextSecondary,
  outline = DarkOutline,
  error = LookoutRed,
)

private val LightScheme = lightColorScheme(
  primary = LookoutBlue,
  onPrimary = Color.White,
  primaryContainer = Color(0xFFDCEAFF),
  onPrimaryContainer = Color(0xFF002154),
  secondary = Color(0xFF0B94A2),
  onSecondary = Color.White,
  secondaryContainer = Color(0xFFD7F3F7),
  onSecondaryContainer = Color(0xFF00363C),
  tertiary = Color(0xFF1E9E4D),
  background = LightBackground,
  onBackground = LightTextPrimary,
  surface = LightSurface,
  onSurface = LightTextPrimary,
  surfaceVariant = LightSurfaceVariant,
  onSurfaceVariant = LightTextSecondary,
  outline = LightOutline,
  error = Color(0xFFD93B3B),
)

@Composable
fun LookoutJIDUTheme(
  themeMode: AppThemeMode = AppThemeMode.SYSTEM,
  content: @Composable () -> Unit,
) {
  val darkTheme = when (themeMode) {
    AppThemeMode.DARK -> true
    AppThemeMode.LIGHT -> false
    AppThemeMode.SYSTEM -> isSystemInDarkTheme()
  }
  val scheme = if (darkTheme) DarkScheme else LightScheme
  val semantic = if (darkTheme) DarkSemanticColors else LightSemanticColors

  val view = LocalView.current
  if (!view.isInEditMode) {
    SideEffect {
      val window = (view.context as? Activity)?.window ?: return@SideEffect
      WindowCompat.getInsetsController(window, view).apply {
        isAppearanceLightStatusBars = !darkTheme
        isAppearanceLightNavigationBars = !darkTheme
      }
    }
  }

  CompositionLocalProvider(LocalLookoutColors provides semantic) {
    MaterialTheme(
      colorScheme = scheme,
      typography = Typography,
      content = content,
    )
  }
}
