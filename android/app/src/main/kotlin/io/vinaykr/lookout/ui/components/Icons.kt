package io.vinaykr.lookout.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** Lightweight vector icon primitives (zero material-icons-extended APK overhead). */
object LookoutIcons {

  private fun icon(name: String, block: ImageVector.Builder.() -> Unit): ImageVector =
    ImageVector.Builder(
      name = name,
      defaultWidth = 24.dp,
      defaultHeight = 24.dp,
      viewportWidth = 24f,
      viewportHeight = 24f,
    ).apply(block).build()

  val Dashboard: ImageVector by lazy {
    icon("Dashboard") {
      strokePath("M3,12 H7 L10,5 L14,19 L17,12 H21")
    }
  }

  val Devices: ImageVector by lazy {
    icon("Devices") {
      strokePath("M4,5 H16 V15 H4 Z")
      strokePath("M8,19 H12")
      strokePath("M10,15 V19")
      strokePath("M18,9 H21 V20 H18 Z")
    }
  }

  val Network: ImageVector by lazy {
    icon("Network") {
      strokePath("M12,12 m-2.2,0 a2.2,2.2 0 1,0 4.4,0 a2.2,2.2 0 1,0 -4.4,0")
      strokePath("M7.5,7.5 A6.4,6.4 0 0,1 16.5,7.5")
      strokePath("M4.5,4.5 A10.6,10.6 0 0,1 19.5,4.5")
      strokePath("M12,14.2 V20 M8,20 H16")
    }
  }

  val Insights: ImageVector by lazy {
    icon("Insights") {
      strokePath("M4,19 V12 M9,19 V8 M14,19 V14 M19,19 V5")
    }
  }

  val Settings: ImageVector by lazy {
    icon("Settings") {
      strokePath("M4,7 H20 M4,12 H20 M4,17 H20")
      fillCircle(9f, 7f, 2f)
      fillCircle(15f, 12f, 2f)
      fillCircle(10f, 17f, 2f)
    }
  }

  val Shield: ImageVector by lazy {
    icon("Shield") {
      strokePath("M12,3 L19,6 V11.5 C19,16.2 15.8,19.7 12,21 C8.2,19.7 5,16.2 5,11.5 V6 Z")
      strokePath("M9.2,12.2 L11.2,14.2 L15,10")
    }
  }

  val Lock: ImageVector by lazy {
    icon("Lock") {
      strokePath("M6,11 H18 V20 H6 Z")
      strokePath("M8.5,11 V7.5 A3.5,3.5 0 0,1 15.5,7.5 V11")
    }
  }

  val Refresh: ImageVector by lazy {
    icon("Refresh") {
      strokePath("M20,12 A8,8 0 1,1 17.6,6.3")
      strokePath("M14,6.5 H19.5 V1.5")
    }
  }

  val Search: ImageVector by lazy {
    icon("Search") {
      strokePath("M11,11 m-6.5,0 a6.5,6.5 0 1,0 13,0 a6.5,6.5 0 1,0 -13,0")
      strokePath("M16,16 L20.5,20.5")
    }
  }

  val Close: ImageVector by lazy {
    icon("Close") {
      strokePath("M6,6 L18,18 M18,6 L6,18")
    }
  }

  val Back: ImageVector by lazy {
    icon("Back") {
      strokePath("M15,5 L8,12 L15,19")
    }
  }

  val Phone: ImageVector by lazy {
    icon("Phone") {
      strokePath("M7,3 H17 V21 H7 Z")
      strokePath("M10.5,18 H13.5")
    }
  }

  val Laptop: ImageVector by lazy {
    icon("Laptop") {
      strokePath("M5,5 H19 V15 H5 Z")
      strokePath("M2.5,18 H21.5")
    }
  }

  val Router: ImageVector by lazy {
    icon("Router") {
      strokePath("M4,14 H20 V20 H4 Z")
      strokePath("M7,14 V7 M17,14 V7")
      fillCircle(8f, 17f, 1f)
      fillCircle(11.5f, 17f, 1f)
    }
  }

  val Wired: ImageVector by lazy {
    icon("Wired") {
      strokePath("M4,9 H20 V17 H4 Z")
      strokePath("M8,9 V6 M12,9 V6 M16,9 V6 M9,17 V20 M15,17 V20")
    }
  }

  val Tv: ImageVector by lazy {
    icon("Tv") {
      strokePath("M3,6 H21 V16 H3 Z")
      strokePath("M8,20 H16 M12,16 V20")
    }
  }

  val Edit: ImageVector by lazy {
    icon("Edit") {
      strokePath("M4,20 H8 L18.5,9.5 L14.5,5.5 L4,16 Z")
    }
  }

  val Download: ImageVector by lazy {
    icon("Download") {
      strokePath("M12,4 V15 M7,11 L12,16 L17,11")
      strokePath("M4,19 H20")
    }
  }

  val Delete: ImageVector by lazy {
    icon("Delete") {
      strokePath("M5,7 H19 M9,7 V4 H15 V7 M7,7 L8,20 H16 L17,7")
    }
  }

  private fun ImageVector.Builder.strokePath(pathData: String) {
    path(
      fill = null,
      stroke = SolidColor(Color.Black),
      strokeLineWidth = 1.9f,
      strokeLineCap = StrokeCap.Round,
      strokeLineJoin = StrokeJoin.Round,
      pathFillType = PathFillType.NonZero,
    ) {
      parseSvgCommands(pathData)
    }
  }

  private fun ImageVector.Builder.fillCircle(cx: Float, cy: Float, r: Float) {
    path(fill = SolidColor(Color.Black)) {
      moveTo(cx - r, cy)
      arcTo(r, r, 0f, isMoreThanHalf = true, isPositiveArc = true, cx + r, cy)
      arcTo(r, r, 0f, isMoreThanHalf = true, isPositiveArc = true, cx - r, cy)
      close()
    }
  }
}

private fun androidx.compose.ui.graphics.vector.PathBuilder.parseSvgCommands(d: String) {
  val tokens = Regex("[A-Za-z]|[-+]?\\d*\\.?\\d+").findAll(d).map { it.value }.toList()
  var i = 0
  var curX = 0f
  var curY = 0f
  while (i < tokens.size) {
    val cmd = tokens[i]
    i++
    when (cmd) {
      "M" -> {
        curX = tokens[i].toFloat()
        curY = tokens[i + 1].toFloat()
        moveTo(curX, curY)
        i += 2
      }
      "m" -> {
        curX += tokens[i].toFloat()
        curY += tokens[i + 1].toFloat()
        moveTo(curX, curY)
        i += 2
      }
      "L" -> {
        curX = tokens[i].toFloat()
        curY = tokens[i + 1].toFloat()
        lineTo(curX, curY)
        i += 2
      }
      "H" -> {
        curX = tokens[i].toFloat()
        horizontalLineTo(curX)
        i += 1
      }
      "V" -> {
        curY = tokens[i].toFloat()
        verticalLineTo(curY)
        i += 1
      }
      "C" -> {
        val x1 = tokens[i].toFloat()
        val y1 = tokens[i + 1].toFloat()
        val x2 = tokens[i + 2].toFloat()
        val y2 = tokens[i + 3].toFloat()
        curX = tokens[i + 4].toFloat()
        curY = tokens[i + 5].toFloat()
        curveTo(x1, y1, x2, y2, curX, curY)
        i += 6
      }
      "A" -> {
        val rx = tokens[i].toFloat()
        val ry = tokens[i + 1].toFloat()
        val rot = tokens[i + 2].toFloat()
        val large = tokens[i + 3].toFloat() != 0f
        val sweep = tokens[i + 4].toFloat() != 0f
        curX = tokens[i + 5].toFloat()
        curY = tokens[i + 6].toFloat()
        arcTo(rx, ry, rot, large, sweep, curX, curY)
        i += 7
      }
      "a" -> {
        val rx = tokens[i].toFloat()
        val ry = tokens[i + 1].toFloat()
        val rot = tokens[i + 2].toFloat()
        val large = tokens[i + 3].toFloat() != 0f
        val sweep = tokens[i + 4].toFloat() != 0f
        curX += tokens[i + 5].toFloat()
        curY += tokens[i + 6].toFloat()
        arcTo(rx, ry, rot, large, sweep, curX, curY)
        i += 7
      }
      "Z", "z" -> close()
    }
  }
}
