package io.vinaykr.lookout.ui.components

import android.content.Context
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.vinaykr.lookout.ui.theme.LocalLookoutColors
import org.json.JSONObject
import kotlin.math.abs

private data class AppIconEntry(
  val name: String,
  val bg: String?,
  val fg: String?,
  val pathData: String?,
  val isGoogleG: Boolean,
  val hasBorder: Boolean,
  val imgDataUri: String?,
) {
  val parsedPath: Path? by lazy {
    pathData?.let { raw ->
      runCatching { PathParser().parsePathString(raw).toPath() }.getOrNull()
    }
  }

  val decodedBitmap: ImageBitmap? by lazy {
    val uri = imgDataUri ?: return@lazy null
    val b64 = uri.substringAfter("base64,", "")
    if (b64.isEmpty()) return@lazy null
    runCatching {
      val bytes = Base64.decode(b64, Base64.DEFAULT)
      BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    }.getOrNull()
  }
}

private object AppIconRegistry {
  @Volatile
  private var cacheExact: Map<String, AppIconEntry>? = null

  @Volatile
  private var cacheLower: Map<String, AppIconEntry>? = null

  private val googlePaths: List<Pair<Color, Path>> by lazy {
    listOf(
      Color(0xFFFFC107) to "M43.6 20.1H42V20H24v8h11.3c-1.6 4.7-6.1 8-11.3 8-6.6 0-12-5.4-12-12s5.4-12 12-12c3.1 0 5.8 1.2 8 3l5.7-5.7C34 6.1 29.3 4 24 4 13 4 4 13 4 24s9 20 20 20 20-9 20-20c0-1.3-.1-2.6-.4-3.9z",
      Color(0xFFFF3D00) to "m6.3 14.7 6.6 4.8C14.7 15.1 19 12 24 12c3.1 0 5.8 1.2 8 3l5.7-5.7C34 6.1 29.3 4 24 4 16.3 4 9.7 8.3 6.3 14.7z",
      Color(0xFF4CAF50) to "M24 44c5.2 0 9.9-2 13.4-5.2l-6.2-5.2c-2 1.5-4.6 2.4-7.2 2.4-5.2 0-9.6-3.3-11.3-7.9l-6.5 5C9.5 39.6 16.2 44 24 44z",
      Color(0xFF1976D2) to "M43.6 20.1H42V20H24v8h11.3c-.8 2.2-2.2 4.2-4.1 5.6l6.2 5.2C37 39.2 44 34 44 24c0-1.3-.1-2.6-.4-3.9z",
    ).map { (c, p) -> c to PathParser().parsePathString(p).toPath() }
  }

  fun find(context: Context, appName: String): AppIconEntry? {
    ensureLoaded(context)
    return cacheExact?.get(appName) ?: cacheLower?.get(appName.trim().lowercase())
  }

  fun googleVectors(): List<Pair<Color, Path>> = googlePaths

  private fun ensureLoaded(context: Context) {
    if (cacheExact != null) return
    synchronized(this) {
      if (cacheExact != null) return
      val exact = LinkedHashMap<String, AppIconEntry>(140)
      val lower = LinkedHashMap<String, AppIconEntry>(140)
      runCatching {
        val raw = context.assets.open("app_icons.json").bufferedReader().use { it.readText() }
        val root = JSONObject(raw)
        val keys = root.keys()
        while (keys.hasNext()) {
          val k = keys.next()
          val obj = root.optJSONObject(k) ?: continue
          val entry = AppIconEntry(
            name = k,
            bg = obj.optString("bg", "").takeIf { it.isNotBlank() },
            fg = obj.optString("fg", "").takeIf { it.isNotBlank() },
            pathData = obj.optString("p", "").takeIf { it.isNotBlank() },
            isGoogleG = obj.optInt("g", 0) == 1,
            hasBorder = obj.optInt("border", 0) == 1,
            imgDataUri = obj.optString("img", "").takeIf { it.isNotBlank() },
          )
          exact[k] = entry
          lower[k.trim().lowercase()] = entry
        }
      }
      cacheExact = exact
      cacheLower = lower
    }
  }
}

private fun parseHexColor(hex: String?): Color? {
  if (hex.isNullOrBlank() || !hex.startsWith("#")) return null
  val raw = hex.substring(1)
  return runCatching {
    when (raw.length) {
      3 -> {
        val r = raw[0].digitToInt(16) * 17
        val g = raw[1].digitToInt(16) * 17
        val b = raw[2].digitToInt(16) * 17
        Color(r, g, b)
      }
      6 -> Color(0xFF000000L or raw.toLong(16))
      8 -> Color(raw.toLong(16))
      else -> null
    }
  }.getOrNull()
}

/**
 * Renders the brand icon for [appName] from bundled `assets/app_icons.json`
 * (SVG vector paths, 4-color Google G, or base64 PNGs) with a clean initial-letter fallback.
 */
@Composable
fun AppIconBadge(
  appName: String,
  modifier: Modifier = Modifier,
  size: Dp = 22.dp,
) {
  val context = LocalContext.current
  val semantic = LocalLookoutColors.current
  val entry = remember(appName) { AppIconRegistry.find(context, appName) }
  val corner = (size.value * 0.27f).coerceAtLeast(4f).dp
  val shape = RoundedCornerShape(corner)

  val bmp = entry?.decodedBitmap
  if (bmp != null) {
    Surface(
      modifier = modifier.size(size),
      shape = shape,
      color = Color.White,
      border = if (entry.hasBorder) BorderStroke(0.75.dp, semantic.cardBorder) else null,
    ) {
      Image(
        bitmap = bmp,
        contentDescription = "$appName icon",
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
      )
    }
    return
  }

  if (entry != null && entry.isGoogleG) {
    val gPaths = remember { AppIconRegistry.googleVectors() }
    Surface(
      modifier = modifier.size(size),
      shape = shape,
      color = Color.White,
      border = BorderStroke(0.75.dp, semantic.cardBorder),
    ) {
      Canvas(
        modifier = Modifier
          .fillMaxSize()
          .padding((size.value * 0.16f).dp),
      ) {
        scale(scaleX = this.size.width / 48f, scaleY = this.size.height / 48f, pivot = Offset.Zero) {
          gPaths.forEach { (color, path) -> drawPath(path = path, color = color) }
        }
      }
    }
    return
  }

  val svgPath = entry?.parsedPath
  if (entry != null && svgPath != null) {
    val isGradient = entry.bg?.startsWith("radial-gradient") == true
    val bgColor = parseHexColor(entry.bg) ?: Color(0xFF334155)
    val fgColor = parseHexColor(entry.fg) ?: Color.White
    val boxMod = if (isGradient) {
      modifier
        .size(size)
        .clip(shape)
        .background(
          Brush.linearGradient(
            colors = listOf(Color(0xFFFDF497), Color(0xFFFD5949), Color(0xFFD6249F), Color(0xFF285AEB)),
            start = Offset(0f, Float.POSITIVE_INFINITY),
            end = Offset(Float.POSITIVE_INFINITY, 0f),
          ),
        )
    } else {
      modifier
        .size(size)
        .clip(shape)
        .background(bgColor)
        .let { if (entry.hasBorder) it.border(0.75.dp, semantic.cardBorder, shape) else it }
    }
    Box(
      modifier = boxMod.padding((size.value * 0.18f).dp),
      contentAlignment = Alignment.Center,
    ) {
      Canvas(modifier = Modifier.fillMaxSize()) {
        scale(scaleX = this.size.width / 24f, scaleY = this.size.height / 24f, pivot = Offset.Zero) {
          drawPath(path = svgPath, color = fgColor)
        }
      }
    }
    return
  }

  // Fallback monogram badge when no brand logo is present
  val palette = remember {
    listOf(
      Color(0xFF2563EB),
      Color(0xFF0D9488),
      Color(0xFF7C3AED),
      Color(0xFFEA580C),
      Color(0xFF0284C7),
      Color(0xFF16A34A),
    )
  }
  val bg = palette[abs(appName.hashCode()) % palette.size]
  val letter = appName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"
  Box(
    modifier = modifier
      .size(size)
      .clip(shape)
      .background(bg.copy(alpha = 0.14f))
      .border(0.75.dp, bg.copy(alpha = 0.28f), shape),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = letter,
      style = MaterialTheme.typography.labelSmall.copy(
        fontSize = (size.value * 0.48f).coerceIn(9f, 14f).sp,
        fontWeight = FontWeight.Bold,
      ),
      color = bg,
    )
  }
}
