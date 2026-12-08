package io.vinaykr.lookout.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.vinaykr.lookout.data.Formatters
import io.vinaykr.lookout.ui.theme.LocalLookoutColors
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

data class CountryTrafficEntry(
  val code: String,
  val bytes: Long,
  val pct: Double,
  val isHome: Boolean,
)

private data class ProjectedPin(
  val entry: CountryTrafficEntry,
  val xPx: Float,
  val yPx: Float,
  val z: Float,
  val showLabel: Boolean,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InteractiveGlobeCard(
  countries: List<CountryTrafficEntry>,
  selectedCountry: String?,
  onSelectCountry: (String?) -> Unit,
  modifier: Modifier = Modifier,
) {
  val semantic = LocalLookoutColors.current
  val scope = rememberCoroutineScope()

  val homeCoords = WorldMapData.countryCoords["IN"] ?: (79.6f to 22.9f)
  val lam = remember { Animatable(homeCoords.first) }
  val phi = remember { Animatable(18f) }

  fun rotateTo(targetLon: Float, targetLat: Float) {
    scope.launch {
      val curL = lam.value
      val dl = (((targetLon - curL + 540f) % 360f) + 360f) % 360f - 180f
      val targetPhi = (targetLat * 0.7f).coerceIn(-45f, 52f)
      launch {
        lam.animateTo(curL + dl, tween(650, easing = FastOutSlowInEasing))
      }
      launch {
        phi.animateTo(targetPhi, tween(650, easing = FastOutSlowInEasing))
      }
    }
  }

  val rad = (PI / 180.0).toFloat()
  val landDots = remember { WorldMapData.landDots }
  val density = LocalDensity.current

  val validCountries = remember(countries) {
    countries.filter { WorldMapData.countryCoords.containsKey(it.code) && it.bytes > 0L }
  }

  LookoutCard(modifier = modifier) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "Where Your Data Goes",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text = "Drag globe to spin • Tap a country to inspect",
          style = MaterialTheme.typography.labelMedium,
          color = semantic.mutedText,
        )
      }
      Surface(
        shape = RoundedCornerShape(999.dp),
        color = semantic.pillSurface,
        modifier = Modifier.clickable {
          rotateTo(homeCoords.first, homeCoords.second)
          onSelectCountry("IN")
        },
      ) {
        Text(
          text = "Center Home",
          style = MaterialTheme.typography.labelLarge,
          color = semantic.accent,
          fontWeight = FontWeight.SemiBold,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        )
      }
    }

    Spacer(modifier = Modifier.height(10.dp))

    BoxWithConstraints(
      modifier = Modifier
        .fillMaxWidth()
        .height(290.dp)
        .pointerInput(Unit) {
          detectDragGestures { change, dragAmount ->
            change.consume()
            val sens = 0.38f
            scope.launch {
              lam.snapTo(lam.value - dragAmount.x * sens)
              phi.snapTo((phi.value + dragAmount.y * sens).coerceIn(-55f, 65f))
            }
          }
        },
    ) {
      val widthPx = with(density) { maxWidth.toPx() }
      val heightPx = with(density) { maxHeight.toPx() }
      val radius = max(72f, min(widthPx, heightPx) * 0.45f)
      val cx = widthPx / 2f
      val cy = heightPx / 2f

      val lamRad = lam.value * rad
      val phiRad = phi.value * rad
      val sinPhi = sin(phiRad)
      val cosPhi = cos(phiRad)

      fun project(lonDeg: Float, latDeg: Float, h: Float = 1f): Triple<Float, Float, Float> {
        val dl = lonDeg * rad - lamRad
        val p = latDeg * rad
        val cp = cos(p)
        val sp = sin(p)
        val x = cp * sin(dl)
        val y = cosPhi * sp - sinPhi * cp * cos(dl)
        val z = sinPhi * sp + cosPhi * cp * cos(dl)
        return Triple(cx + radius * h * x, cy - radius * h * y, z)
      }

      fun slerp(aLon: Float, aLat: Float, bLon: Float, bLat: Float, t: Float): Triple<Float, Float, Float> {
        val ar1 = aLon * rad
        val ap1 = aLat * rad
        val ar2 = bLon * rad
        val ap2 = bLat * rad
        val ax = cos(ap1) * cos(ar1)
        val ay = cos(ap1) * sin(ar1)
        val az = sin(ap1)
        val bx = cos(ap2) * cos(ar2)
        val by = cos(ap2) * sin(ar2)
        val bz = sin(ap2)
        val dot = (ax * bx + ay * by + az * bz).coerceIn(-1f, 1f)
        val d = acos(dot)
        val s = sin(d).takeIf { it > 1e-4f } ?: 1f
        val k1 = if (d > 1e-4f) sin((1f - t) * d) / s else 1f - t
        val k2 = if (d > 1e-4f) sin(t * d) / s else t
        val px = k1 * ax + k2 * bx
        val py = k1 * ay + k2 * by
        val pz = (k1 * az + k2 * bz).coerceIn(-1f, 1f)
        return Triple(atan2(py, px) / rad, asin(pz) / rad, d)
      }

      val seaInner = if (semantic.isDark) Color(0xFF172742) else Color(0xFFE7F0FC)
      val seaOuter = if (semantic.isDark) Color(0xFF0A111E) else Color(0xFFC5DAF6)
      val landColor = if (semantic.isDark) Color(0xFF56739C) else Color(0xFF5B80B5)
      val ringColor = semantic.cardBorder

      val pins = remember(validCountries, lam.value, phi.value, widthPx, heightPx) {
        val visible = ArrayList<ProjectedPin>()
        val labelBoxes = ArrayList<FloatArray>()
        val pillW = with(density) { 56.dp.toPx() }
        val pillH = with(density) { 22.dp.toPx() }
        validCountries.forEachIndexed { idx, entry ->
          val (lon, lat) = WorldMapData.countryCoords[entry.code] ?: return@forEachIndexed
          val (px, py, z) = project(lon, lat)
          val wantLabel = entry.isHome || entry.code == selectedCountry || (idx < 6 && entry.pct >= 0.8)
          val canFit = wantLabel && z > 0.14f && labelBoxes.none { box ->
            px < box[0] + pillW && px + pillW > box[0] && py < box[1] + pillH && py + pillH > box[1]
          }
          if (canFit) labelBoxes.add(floatArrayOf(px, py))
          visible.add(ProjectedPin(entry, px, py, z, canFit))
        }
        visible
      }

      Canvas(modifier = Modifier.fillMaxSize()) {
        // Ocean sphere
        drawCircle(
          brush = Brush.radialGradient(
            colors = listOf(seaInner, seaOuter),
            center = Offset(cx - radius * 0.35f, cy - radius * 0.38f),
            radius = radius * 1.15f,
          ),
          radius = radius,
          center = Offset(cx, cy),
        )
        drawCircle(
          color = ringColor,
          radius = radius,
          center = Offset(cx, cy),
          style = Stroke(width = 1.5f),
        )

        // Subtle equator / meridian guide
        drawLine(
          color = ringColor.copy(alpha = 0.25f),
          start = Offset(cx - radius, cy),
          end = Offset(cx + radius, cy),
          strokeWidth = 1f,
        )

        // Dotted continents
        val dotRadius = max(1.6f, (radius * WorldMapData.STEP.toFloat() * rad * 0.32f))
        for (dot in landDots) {
          val dl = dot.lonRad - lamRad
          val cl = cos(dl)
          val z = sinPhi * dot.sinLat + cosPhi * dot.cosLat * cl
          if (z <= 0f) continue
          val x = dot.cosLat * sin(dl)
          val y = cosPhi * dot.sinLat - sinPhi * dot.cosLat * cl
          drawCircle(
            color = landColor.copy(alpha = (0.28f + 0.72f * z).coerceIn(0f, 1f)),
            radius = dotRadius * (0.55f + 0.45f * z),
            center = Offset(cx + radius * x, cy - radius * y),
          )
        }

        // Great-circle SLERP arcs from Home -> destination countries
        val homeProj = project(homeCoords.first, homeCoords.second)
        if (homeProj.third > 0.05f) {
          validCountries.filter { !it.isHome }.forEach { c ->
            val target = WorldMapData.countryCoords[c.code] ?: return@forEach
            val targetProj = project(target.first, target.second)
            if (targetProj.third <= 0.02f) return@forEach

            val arcColor = if (c.code == selectedCountry) semantic.warn else semantic.accent
            val strokeW = (1.6f + (c.pct.toFloat() / 8f)).coerceAtMost(5.5f)
            val arcAlpha = (0.42f + (c.pct.toFloat() / 30f)).coerceAtMost(0.95f)
            val path = Path()
            var penDown = false
            val steps = 36
            for (i in 0..steps) {
              val t = i / steps.toFloat()
              val (sLon, sLat, dist) = slerp(homeCoords.first, homeCoords.second, target.first, target.second, t)
              val lift = 1f + sin(PI.toFloat() * t) * min(0.14f, dist * 0.1f)
              val (ax, ay, _) = project(sLon, sLat, lift)
              val (_, _, baseZ) = project(sLon, sLat, 1f)
              if (baseZ > 0.02f) {
                if (!penDown) {
                  path.moveTo(ax, ay)
                  penDown = true
                } else {
                  path.lineTo(ax, ay)
                }
              } else {
                penDown = false
              }
            }
            drawPath(
              path = path,
              color = arcColor.copy(alpha = arcAlpha),
              style = Stroke(width = strokeW, cap = StrokeCap.Round),
            )
          }
        }

        // Country surface dots
        pins.forEach { pin ->
          if (pin.z <= 0.08f) return@forEach
          val isSel = pin.entry.code == selectedCountry
          val dotColor = when {
            pin.entry.isHome -> semantic.good
            isSel -> semantic.warn
            else -> semantic.accent
          }
          val r = when {
            pin.entry.isHome -> 8f
            isSel -> 7.5f
            pin.entry.pct >= 5 -> 6f
            else -> 4.2f
          }
          drawCircle(
            color = dotColor.copy(alpha = 0.28f),
            radius = r + 5f,
            center = Offset(pin.xPx, pin.yPx),
          )
          drawCircle(
            color = dotColor,
            radius = r,
            center = Offset(pin.xPx, pin.yPx),
          )
        }
      }

      // Clickable country label pills
      pins.filter { it.z > 0.12f && it.showLabel }.forEach { pin ->
        val isSel = pin.entry.code == selectedCountry
        val labelColor = when {
          pin.entry.isHome -> semantic.good
          isSel -> semantic.warn
          else -> semantic.accent
        }
        val pctLabel = if (pin.entry.pct >= 1.0) "${pin.entry.pct.roundToInt()}%" else "<1%"
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
          border = BorderStroke(1.dp, if (isSel || pin.entry.isHome) labelColor else semantic.cardBorder),
          modifier = Modifier
            .offset {
              IntOffset(
                x = (pin.xPx + 8f).roundToInt().coerceIn(4, max(4, (widthPx - 140f).roundToInt())),
                y = (pin.yPx - 24f).roundToInt().coerceIn(4, max(4, (heightPx - 56f).roundToInt())),
              )
            }
            .clickable {
              val coords = WorldMapData.countryCoords[pin.entry.code]
              if (coords != null) rotateTo(coords.first, coords.second)
              onSelectCountry(pin.entry.code)
            },
        ) {
          Text(
            text = "${pin.entry.code} $pctLabel",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
          )
        }
      }
    }

    // "Behind the globe" quick-rotate chips
    val behind = remember(validCountries, lam.value, phi.value) {
      validCountries.filter { entry ->
        val (lon, lat) = WorldMapData.countryCoords[entry.code] ?: return@filter false
        val dl = lon * rad - lam.value * rad
        val p = lat * rad
        val z = sin(phi.value * rad) * sin(p) + cos(phi.value * rad) * cos(p) * cos(dl)
        z <= 0.12f
      }.take(6)
    }
    if (behind.isNotEmpty()) {
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = "Behind the globe (tap to turn):",
        style = MaterialTheme.typography.labelMedium,
        color = semantic.mutedText,
      )
      Spacer(modifier = Modifier.height(4.dp))
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        behind.forEach { entry ->
          Surface(
            shape = RoundedCornerShape(999.dp),
            color = semantic.pillSurface,
            modifier = Modifier.clickable {
              WorldMapData.countryCoords[entry.code]?.let { rotateTo(it.first, it.second) }
              onSelectCountry(entry.code)
            },
          ) {
            Text(
              text = "${Formatters.countryName(entry.code)} (${entry.code})",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            )
          }
        }
      }
    }
  }
}
