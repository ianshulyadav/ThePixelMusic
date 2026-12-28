package com.unshoo.pixelmusic.presentation.stats

import com.unshoo.pixelmusic.R
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.unshoo.pixelmusic.presentation.components.SmartImage
import com.unshoo.pixelmusic.ui.theme.ExpTitleTypography
import com.unshoo.pixelmusic.utils.shapes.RoundedStarShape

/** Scalloped "cookie" outline used for icon badges, rank badges and genre initials. */
val ScallopShape: Shape = RoundedStarShape(sides = 9, curve = 0.08, rotation = 0f)

/** The seal-with-a-tick that marks the peak bar or cell. */
@Composable
fun PeakSeal(tint: Color, modifier: Modifier = Modifier, size: Dp = 22.dp) {
    Icon(
        imageVector = Icons.Rounded.Verified,
        contentDescription = null,
        tint = tint,
        modifier = modifier.size(size)
    )
}

@Composable
fun ScallopIcon(
    icon: ImageVector,
    container: Color,
    content: Color,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(ScallopShape)
            .background(container),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(size * 0.5f))
    }
}

@Composable
fun StatsSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = ExpTitleTypography.titleLarge.copy(fontSize = 24.sp),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        trailing?.invoke()
    }
}

/** Big coloured card at the top of a screen: icon + title, a large number and a dark chip. */
@Composable
fun HeroStatCard(
    title: String,
    value: String,
    chip: String?,
    icon: ImageVector,
    container: Color,
    content: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(28.dp))
            .background(container)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ScallopIcon(icon = icon, container = content, content = container, size = 30.dp)
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = value,
            style = ExpTitleTypography.displayMedium.copy(fontSize = 38.sp),
            fontWeight = FontWeight.Bold,
            color = content,
            maxLines = 1
        )
        if (chip != null) {
            Text(
                text = chip,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = Color.White.copy(alpha = 0.92f),
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            )
        }
    }
}

/** Square-ish grid tile: scalloped icon, a value, its label and an optional footnote. */
@Composable
fun MetricTile(
    icon: ImageVector,
    accent: Color,
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    filledIcon: Boolean = false,
    shape: Shape = RoundedCornerShape(24.dp)
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .clip(shape)
            .background(scheme.surfaceContainer)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        ScallopIcon(
            icon = icon,
            container = if (filledIcon) accent else accent.copy(alpha = 0.22f),
            content = if (filledIcon) scheme.surface else accent,
            size = 38.dp
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = value,
            style = ExpTitleTypography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = scheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Medium,
            color = scheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (supporting != null) {
            Text(
                text = supporting,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

/** Two or more options in a pill track; the selected one fills with primary. */
@Composable
fun PillToggle(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    fillWidth: Boolean = false,
    height: Dp = 40.dp,
    container: Color = MaterialTheme.colorScheme.surfaceContainerHigh
) {
    Row(
        modifier = modifier
            .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
            .clip(CircleShape)
            .background(container)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        options.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            val bg by animateColorAsState(
                if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                label = "pillBg"
            )
            val fg by animateColorAsState(
                if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                label = "pillFg"
            )
            Box(
                modifier = Modifier
                    .then(if (fillWidth) Modifier.weight(1f) else Modifier)
                    .height(height)
                    .clip(CircleShape)
                    .background(bg)
                    .clickable { onSelect(index) }
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = fg,
                    maxLines = 1
                )
            }
        }
    }
}

/** Scrollable row of pill chips; selected one is primary, the rest sit on surfaceContainer. */
@Composable
fun PillChipRow(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    outlined: Boolean = false,
    leadingIconForSelected: ImageVector? = null
) {
    val scheme = MaterialTheme.colorScheme
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 20.dp)
    ) {
        itemsIndexed(options) { index, label ->
            val selected = index == selectedIndex
            val bg by animateColorAsState(
                when {
                    selected && outlined -> scheme.tertiaryContainer
                    selected -> scheme.primary
                    outlined -> Color.Transparent
                    else -> scheme.surfaceContainer
                },
                label = "chipBg"
            )
            val fg = when {
                selected && outlined -> scheme.onTertiaryContainer
                selected -> scheme.onPrimary
                else -> scheme.onSurface
            }
            Row(
                modifier = Modifier
                    .height(44.dp)
                    .clip(CircleShape)
                    .background(bg)
                    .then(
                        if (outlined && !selected) Modifier.border(1.dp, scheme.outlineVariant, CircleShape)
                        else Modifier
                    )
                    .clickable { onSelect(index) }
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (selected && leadingIconForSelected != null) {
                    Icon(leadingIconForSelected, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = fg,
                    maxLines = 1
                )
            }
        }
    }
}

/** Thick rounded share bar used under ranked rows. */
@Composable
fun ShareBar(
    fraction: Float,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    track: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    height: Dp = 5.dp
) {
    val animated by animateFloatAsState(fraction.coerceIn(0f, 1f), spring(stiffness = Spring.StiffnessLow), label = "share")
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(CircleShape)
            .background(track)
    ) {
        if (animated > 0f) {
            Box(
                Modifier
                    .fillMaxWidth(animated.coerceAtLeast(0.03f))
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}

/** One ranked entry: rank, leading art, title/subtitle with share bar, value on the right. */
@Composable
fun RankedRow(
    rank: Int,
    title: String,
    subtitle: String,
    value: String,
    valueSupporting: String,
    fraction: Float,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(18.dp),
    leading: @Composable () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(scheme.surfaceContainer)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = rank.toString(),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = scheme.onSurfaceVariant,
            modifier = Modifier.widthIn(min = 16.dp),
            textAlign = TextAlign.Center
        )
        leading()
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            ShareBar(fraction = fraction)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
                maxLines = 1
            )
            Text(
                text = valueSupporting,
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

/** Grouped list shape: big outer corners on the first and last rows, small between. */
fun groupedShape(index: Int, count: Int, outer: Dp = 22.dp, inner: Dp = 8.dp): Shape {
    val top = if (index == 0) outer else inner
    val bottom = if (index == count - 1) outer else inner
    return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
}

@Composable
fun ArtCover(model: Any?, size: Dp = 48.dp, corner: Dp = 12.dp, modifier: Modifier = Modifier) {
    SmartImage(
        model = model,
        contentDescription = null,
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(corner)),
        shape = RoundedCornerShape(corner)
    )
}

fun initialsOf(name: String): String = name.split(" ")
    .filter { it.isNotBlank() }
    .take(2)
    .joinToString("") { it.first().uppercaseChar().toString() }
    .ifBlank { "?" }

/** Artist photo when we have one, otherwise initials on a tertiary circle. */
@Composable
fun ArtistBubble(name: String, imageUrl: String?, size: Dp = 48.dp) {
    if (!imageUrl.isNullOrBlank()) {
        SmartImage(
            model = imageUrl,
            contentDescription = name,
            modifier = Modifier
                .size(size)
                .clip(CircleShape),
            shape = CircleShape
        )
    } else {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.tertiaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = initialsOf(name),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onTertiaryContainer
            )
        }
    }
}

/** Genre initials inside a scalloped badge. */
@Composable
fun GenreBubble(name: String, size: Dp = 48.dp) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(ScallopShape)
            .background(MaterialTheme.colorScheme.tertiaryContainer),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = initialsOf(name),
            style = if (size > 60.dp) ExpTitleTypography.headlineMedium else MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onTertiaryContainer
        )
    }
}

data class RhythmBar(val label: String, val value: Double)

/**
 * Tall pill bars on dark tracks. The highest bar carries the [PeakSeal]; tapping a bar
 * selects it and its label turns bold.
 */
@Composable
fun RhythmBarChart(
    bars: List<RhythmBar>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    chartHeight: Dp = 190.dp,
    labelFor: (Int, RhythmBar) -> String = { _, bar -> bar.label }
) {
    val scheme = MaterialTheme.colorScheme
    val maxValue = bars.maxOfOrNull { it.value }?.takeIf { it > 0.0 } ?: 1.0
    val peakIndex = bars.indices.maxByOrNull { bars[it].value }?.takeIf { bars[it].value > 0.0 }
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val count = bars.size.coerceAtLeast(1)
        val spacing = if (count > 8) 6.dp else 10.dp
        val barWidth = ((maxWidth - spacing * (count - 1)) / count).coerceIn(10.dp, 44.dp)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            bars.forEachIndexed { index, bar ->
                val target = (bar.value / maxValue).toFloat().coerceIn(0f, 1f)
                val fraction by animateFloatAsState(
                    targetValue = target,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessLow),
                    label = "bar$index"
                )
                val selected = index == selectedIndex
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .width(barWidth + 4.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onSelect(index) }
                ) {
                    Box(
                        modifier = Modifier
                            .width(barWidth)
                            .height(chartHeight)
                            .clip(CircleShape)
                            .background(scheme.surfaceContainerHighest),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        if (target > 0f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height((chartHeight * fraction).coerceAtLeast(barWidth))
                                    .clip(CircleShape)
                                    .background(if (selected || index == peakIndex) scheme.primary else scheme.primary.copy(alpha = 0.7f)),
                                contentAlignment = Alignment.TopCenter
                            ) {
                                if (index == peakIndex) {
                                    PeakSeal(
                                        tint = scheme.onPrimary,
                                        size = (barWidth * 0.62f).coerceIn(12.dp, 24.dp),
                                        modifier = Modifier.padding(top = (barWidth * 0.18f).coerceAtMost(6.dp))
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = labelFor(index, bar),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = if (count > 8) 9.sp else 11.sp),
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) scheme.onSurface else scheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

/** Short card shown under a section title when its info button is tapped. */
@Composable
fun InfoNote(text: String, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        IconButton(onClick = onDismiss) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = stringResource(R.string.ui_label_dismiss),
                tint = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

/** Placeholder card for sections without data in the chosen range. */
@Composable
fun EmptyStatsNote(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}
