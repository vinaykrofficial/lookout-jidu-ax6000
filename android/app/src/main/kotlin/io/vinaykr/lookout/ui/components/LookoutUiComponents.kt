package io.vinaykr.lookout.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.vinaykr.lookout.R
import io.vinaykr.lookout.data.DeviceInfo
import io.vinaykr.lookout.data.Formatters
import io.vinaykr.lookout.ui.theme.LocalLookoutColors

@Composable
fun LookoutCard(
  modifier: Modifier = Modifier,
  onClick: (() -> Unit)? = null,
  contentPadding: PaddingValues = PaddingValues(16.dp),
  content: @Composable ColumnScope.() -> Unit,
) {
  val semantic = LocalLookoutColors.current
  val baseModifier = modifier.fillMaxWidth()
  Card(
    modifier = if (onClick != null) baseModifier.clickable(onClick = onClick) else baseModifier,
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, semantic.cardBorder),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
  ) {
    Column(modifier = Modifier.padding(contentPadding), content = content)
  }
}

@Composable
fun SectionHeader(
  title: String,
  trailing: String? = null,
  trailingColor: Color? = null,
) {
  val semantic = LocalLookoutColors.current
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = title,
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.SemiBold,
      color = MaterialTheme.colorScheme.onSurface,
    )
    if (!trailing.isNullOrBlank()) {
      Text(
        text = trailing,
        style = MaterialTheme.typography.labelLarge,
        color = trailingColor ?: semantic.mutedText,
      )
    }
  }
}

@Composable
fun StatusPill(
  text: String,
  dotColor: Color,
  modifier: Modifier = Modifier,
) {
  val semantic = LocalLookoutColors.current
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(999.dp),
    color = semantic.pillSurface,
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Box(
        modifier = Modifier
          .size(7.dp)
          .clip(CircleShape)
          .background(dotColor),
      )
      Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
fun SegmentedPills(
  options: List<String>,
  selectedIndex: Int,
  onSelect: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val semantic = LocalLookoutColors.current
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(14.dp),
    color = semantic.pillSurface,
  ) {
    Row(
      modifier = Modifier.padding(4.dp),
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      options.forEachIndexed { idx, label ->
        val selected = idx == selectedIndex
        Surface(
          modifier = Modifier
            .weight(1f)
            .clip(RoundedCornerShape(10.dp))
            .clickable { onSelect(idx) },
          shape = RoundedCornerShape(10.dp),
          color = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
          shadowElevation = if (selected && !semantic.isDark) 1.dp else 0.dp,
        ) {
          Box(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = label,
              style = MaterialTheme.typography.labelLarge,
              fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
              color = if (selected) MaterialTheme.colorScheme.onSurface else semantic.mutedText,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
    }
  }
}

@Composable
fun KeyValueRow(
  label: String,
  value: String,
  valueColor: Color? = null,
) {
  val semantic = LocalLookoutColors.current
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 5.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodyMedium,
      color = semantic.mutedText,
    )
    Spacer(modifier = Modifier.width(12.dp))
    Text(
      text = value,
      style = MaterialTheme.typography.bodyMedium,
      fontWeight = FontWeight.Medium,
      color = valueColor ?: MaterialTheme.colorScheme.onSurface,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
fun IspBadge(isp: String?, org: String?, modifier: Modifier = Modifier) {
  val semantic = LocalLookoutColors.current
  val label = Formatters.ispDisplayName(isp, org)
  val low = "${isp.orEmpty()} ${org.orEmpty()} $label".lowercase()
  val drawableRes = when {
    "excitel" in low -> R.drawable.isp_excitel
    "airtel" in low || "bharti" in low -> R.drawable.isp_airtel
    "jio" in low || "reliance" in low -> R.drawable.isp_jio
    Regex("\\bact\\b").containsMatchIn(low) || "act fibernet" in low || "atria" in low -> R.drawable.isp_act
    "tata" in low -> R.drawable.isp_tataplay
    "you broadband" in low -> R.drawable.isp_you
    else -> null
  }
  Row(
    modifier = modifier,
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Surface(
      modifier = Modifier.size(26.dp),
      shape = RoundedCornerShape(7.dp),
      color = Color.White,
      border = BorderStroke(1.dp, semantic.cardBorder),
    ) {
      if (drawableRes != null) {
        Image(
          painter = painterResource(drawableRes),
          contentDescription = "$label logo",
          contentScale = ContentScale.Crop,
          modifier = Modifier
            .fillMaxSize()
            .padding(if (drawableRes == R.drawable.isp_excitel || drawableRes == R.drawable.isp_tataplay) 2.dp else 0.dp),
        )
      } else {
        Image(
          painter = painterResource(R.drawable.isp_generic),
          contentDescription = "$label logo",
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize(),
        )
      }
    }
    Text(
      text = label,
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.SemiBold,
      color = MaterialTheme.colorScheme.onSurface,
    )
  }
}

fun deviceIconFor(d: DeviceInfo): ImageVector {
  val text = "${d.displayName} ${d.host.orEmpty()} ${d.md?.model.orEmpty()} ${d.md?.manufacturer.orEmpty()}".lowercase()
  return when {
    d.wired && ("archer" in text || "router" in text || "switch" in text || "tl-" in text || "ap" in text) -> LookoutIcons.Router
    "tv" in text || "firetv" in text || "bravia" in text || "tizen" in text -> LookoutIcons.Tv
    "macbook" in text || "laptop" in text || "pc" in text || "desktop" in text || "ryzen" in text || "thinkpad" in text -> LookoutIcons.Laptop
    d.wired -> LookoutIcons.Wired
    else -> LookoutIcons.Phone
  }
}

@Composable
fun DeviceIconBadge(
  icon: ImageVector,
  tint: Color,
  modifier: Modifier = Modifier,
) {
  val semantic = LocalLookoutColors.current
  Box(
    modifier = modifier
      .size(38.dp)
      .clip(RoundedCornerShape(11.dp))
      .background(semantic.pillSurface),
    contentAlignment = Alignment.Center,
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = tint,
      modifier = Modifier.size(20.dp),
    )
  }
}
