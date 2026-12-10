package io.vinaykr.lookout.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import io.vinaykr.lookout.ui.theme.LocalLookoutColors
import kotlin.math.max

@Composable
fun MiniSparkline(
  values: List<Double>,
  color: Color,
  modifier: Modifier = Modifier,
) {
  Canvas(modifier = modifier) {
    if (values.size < 2) return@Canvas
    val mx = max(values.maxOrNull() ?: 1.0, 1.0)
    val mn = values.minOrNull() ?: 0.0
    val span = max(mx - mn, 0.1)
    val w = size.width
    val h = size.height
    val linePath = Path()
    val fillPath = Path()
    values.forEachIndexed { idx, v ->
      val x = idx.toFloat() / (values.size - 1) * w
      val y = h - ((v - mn) / span).toFloat() * (h - 6f) - 3f
      if (idx == 0) {
        linePath.moveTo(x, y)
        fillPath.moveTo(x, h)
        fillPath.lineTo(x, y)
      } else {
        linePath.lineTo(x, y)
        fillPath.lineTo(x, y)
      }
      if (idx == values.lastIndex) {
        fillPath.lineTo(x, h)
        fillPath.close()
      }
    }
    drawPath(
      path = fillPath,
      brush = Brush.verticalGradient(listOf(color.copy(alpha = 0.28f), Color.Transparent)),
    )
    drawPath(
      path = linePath,
      color = color,
      style = Stroke(width = 2.5f, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
  }
}

@Composable
fun DualLineChart(
  primary: List<Double>,
  secondary: List<Double> = emptyList(),
  primaryColor: Color,
  secondaryColor: Color,
  modifier: Modifier = Modifier,
  barsMode: Boolean = false,
) {
  val colors = LocalLookoutColors.current
  Canvas(modifier = modifier) {
    val w = size.width
    val h = size.height
    val padV = 8f
    val usableH = h - padV * 2

    // Horizontal reference lines
    for (step in 1..3) {
      val y = padV + usableH * (step / 4f)
      drawLine(
        color = colors.chartGrid,
        start = Offset(0f, y),
        end = Offset(w, y),
        strokeWidth = 1f,
      )
    }

    if (primary.isEmpty()) return@Canvas

    if (barsMode) {
      val mx = max(primary.maxOrNull() ?: 1.0, 1.0)
      val barW = max(2f, (w / primary.size) * 0.7f)
      val stepX = w / primary.size
      primary.forEachIndexed { idx, v ->
        val bh = (v / mx).toFloat() * usableH
        val x = idx * stepX + (stepX - barW) / 2f
        drawRoundRect(
          color = primaryColor,
          topLeft = Offset(x, h - padV - bh),
          size = Size(barW, max(2f, bh)),
          cornerRadius = CornerRadius(3f, 3f),
        )
      }
      return@Canvas
    }

    val mx = max(
      max(primary.maxOrNull() ?: 1.0, secondary.maxOrNull() ?: 1.0),
      1.0,
    )

    fun buildPaths(series: List<Double>): Pair<Path, Path> {
      val line = Path()
      val fill = Path()
      val count = max(series.size, 2)
      series.forEachIndexed { idx, v ->
        val x = if (series.size == 1) w else idx.toFloat() / (count - 1) * w
        val y = h - padV - ((v / mx).toFloat() * usableH)
        if (idx == 0) {
          line.moveTo(x, y)
          fill.moveTo(x, h - padV)
          fill.lineTo(x, y)
        } else {
          line.lineTo(x, y)
          fill.lineTo(x, y)
        }
        if (idx == series.lastIndex) {
          fill.lineTo(x, h - padV)
          fill.close()
        }
      }
      return line to fill
    }

    if (primary.size >= 2) {
      val (line, fill) = buildPaths(primary)
      drawPath(
        path = fill,
        brush = Brush.verticalGradient(listOf(primaryColor.copy(alpha = 0.25f), Color.Transparent)),
      )
      drawPath(
        path = line,
        color = primaryColor,
        style = Stroke(width = 3.2f, cap = StrokeCap.Round, join = StrokeJoin.Round),
      )
    }

    if (secondary.size >= 2) {
      val (line, _) = buildPaths(secondary)
      drawPath(
        path = line,
        color = secondaryColor,
        style = Stroke(width = 2.4f, cap = StrokeCap.Round, join = StrokeJoin.Round),
      )
    }
  }
}

@Composable
fun BarSeriesChart(
  values: List<Double>,
  barColor: (Double) -> Color,
  modifier: Modifier = Modifier,
) {
  val colors = LocalLookoutColors.current
  Canvas(modifier = modifier) {
    if (values.isEmpty()) return@Canvas
    val mx = max(values.maxOrNull() ?: 1.0, 1.0)
    val w = size.width
    val h = size.height
    drawLine(colors.chartGrid, Offset(0f, h - 2f), Offset(w, h - 2f), strokeWidth = 1f)
    val slot = w / values.size
    val bw = max(3f, slot * 0.65f)
    values.forEachIndexed { idx, v ->
      val bh = ((v / mx).toFloat() * (h - 8f)).coerceAtLeast(if (v > 0) 3f else 0f)
      val x = idx * slot + (slot - bw) / 2f
      drawRoundRect(
        color = barColor(v),
        topLeft = Offset(x, h - 2f - bh),
        size = Size(bw, bh),
        cornerRadius = CornerRadius(4f, 4f),
      )
    }
  }
}

@Composable
fun HorizontalFractionBar(
  label: String,
  valueText: String,
  fraction: Float,
  color: Color,
  modifier: Modifier = Modifier,
  leading: (@Composable () -> Unit)? = null,
) {
  val semantic = LocalLookoutColors.current
  Column(modifier = modifier.fillMaxWidth()) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        modifier = Modifier.weight(1f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (leading != null) leading()
        Text(
          text = label,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
        )
      }
      Spacer(modifier = Modifier.width(8.dp))
      Text(
        text = valueText,
        style = MaterialTheme.typography.labelLarge,
        color = semantic.mutedText,
      )
    }
    Spacer(modifier = Modifier.height(5.dp))
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(6.dp)
        .clip(RoundedCornerShape(3.dp))
        .background(semantic.pillSurface),
    ) {
      Box(
        modifier = Modifier
          .fillMaxWidth(fraction.coerceIn(0f, 1f))
          .height(6.dp)
          .clip(RoundedCornerShape(3.dp))
          .background(color),
      )
    }
  }
}

@Composable
fun SignalBars(dbm: Int?, modifier: Modifier = Modifier) {
  val semantic = LocalLookoutColors.current
  val level = when {
    dbm == null -> 4
    dbm >= -55 -> 4
    dbm >= -67 -> 3
    dbm >= -76 -> 2
    else -> 1
  }
  val activeColor = when {
    dbm == null -> semantic.accent
    dbm >= -67 -> semantic.good
    dbm >= -75 -> semantic.warn
    else -> semantic.bad
  }
  Row(
    modifier = modifier,
    horizontalArrangement = Arrangement.spacedBy(2.dp),
    verticalAlignment = Alignment.Bottom,
  ) {
    for (bar in 1..4) {
      Box(
        modifier = Modifier
          .size(width = 3.dp, height = (4 + bar * 3).dp)
          .clip(RoundedCornerShape(1.5.dp))
          .background(if (bar <= level) activeColor else semantic.chartGrid),
      )
    }
  }
}
