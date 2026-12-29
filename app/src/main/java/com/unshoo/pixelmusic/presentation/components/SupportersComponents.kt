package com.unshoo.pixelmusic.presentation.components

import android.provider.Settings
import androidx.compose.foundation.MarqueeAnimationMode
import androidx.compose.foundation.MarqueeSpacing
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.VolunteerActivism
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import kotlin.math.roundToInt
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.data.supporters.Supporter
import com.unshoo.pixelmusic.data.supporters.SupportersState
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape
import java.text.DecimalFormat

/** Gap between donation sentences: 6 en spaces, roughly the width of 6 letters. */
private const val TickerGapLetters = 6
private val TickerSeparator = " ".repeat(TickerGapLetters)
private const val TickerMinChars = 90

/** "$8", "₹500", "€12.50", "CHF 20". */
fun Supporter.formattedAmount(): String {
    val number = DecimalFormat(if (amount % 1.0 == 0.0) "#,##0" else "#,##0.00").format(amount)
    val symbol = when (currency.uppercase()) {
        "USD" -> "$"
        "INR" -> "₹"
        "EUR" -> "€"
        "GBP" -> "£"
        "JPY" -> "¥"
        "" -> ""
        else -> return "${currency.uppercase()} $number"
    }
    return symbol + number
}

@Composable
private fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }
}

/**
 * Slim one-line band that slowly scrolls supporter thank-yous right to left.
 * Renders nothing when there are no supporters; stays static when system animations are off.
 */
@Composable
fun SupportersTicker(
    supporters: List<Supporter>,
    modifier: Modifier = Modifier,
) {
    if (supporters.isEmpty()) return
    val phrases = stringArrayResource(R.array.supporters_ticker_phrases)
    val entryTemplate = stringResource(R.string.supporters_ticker_entry)
    val reducedMotion = rememberReducedMotion()

    // Green like the 💚 emoji, a shade darker on light themes so it stays readable.
    val amountGreen = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) {
        Color(0xFF6DD47E)
    } else {
        Color(0xFF2E8B3E)
    }

    val entries = remember(supporters, phrases, entryTemplate) {
        supporters.mapIndexed { index, supporter ->
            val amount = "+" + supporter.formattedAmount()
            val text = String.format(entryTemplate, supporter.formattedAmount(), supporter.name, phrases[index % phrases.size])
            text to text.indexOf(amount).takeIf { it >= 0 }?.let { it until it + amount.length }
        }
    }
    val sentence = remember(entries) { entries.joinToString(TickerSeparator) { it.first } }
    // basicMarquee only moves overflowing text, so short lists are repeated to keep the band alive.
    val tickerText = remember(entries, amountGreen, reducedMotion) {
        buildAnnotatedString {
            fun appendRound() {
                entries.forEachIndexed { i, (text, amountRange) ->
                    if (i > 0) append(TickerSeparator)
                    val base = length
                    append(text)
                    amountRange?.let {
                        addStyle(
                            SpanStyle(color = amountGreen, fontWeight = FontWeight.Bold),
                            base + it.first,
                            base + it.last + 1,
                        )
                    }
                }
            }
            appendRound()
            if (!reducedMotion) {
                while (length < TickerMinChars) {
                    append(TickerSeparator)
                    appendRound()
                }
            }
        }
    }
    val tickerCd = stringResource(R.string.supporters_ticker_cd, sentence)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { contentDescription = tickerCd },
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Text(
            text = tickerText,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            overflow = if (reducedMotion) TextOverflow.Ellipsis else TextOverflow.Clip,
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (reducedMotion) {
                        Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                    } else {
                        Modifier
                            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                            .drawWithContent {
                                drawContent()
                                if (size.width > 0f) {
                                    val fadeFraction = (24.dp.toPx() / size.width).coerceIn(0f, 0.25f)
                                    drawRect(
                                        brush = Brush.horizontalGradient(
                                            0f to Color.Transparent,
                                            fadeFraction to Color.Black,
                                            1f - fadeFraction to Color.Black,
                                            1f to Color.Transparent,
                                        ),
                                        blendMode = BlendMode.DstIn,
                                    )
                                }
                            }
                            .basicMarquee(
                                iterations = Int.MAX_VALUE,
                                animationMode = MarqueeAnimationMode.Immediately,
                                repeatDelayMillis = 0,
                                initialDelayMillis = 400,
                                // Same gap where the loop wraps around.
                                spacing = MarqueeSpacing { _, _ -> (12.sp.toPx() * 0.5f * TickerGapLetters).roundToInt() },
                                velocity = 26.dp,
                            )
                            .padding(vertical = 7.dp)
                    },
                ),
        )
    }
}

private data class TierStyle(val container: Color, val content: Color, val accent: Color)

@Composable
private fun tierStyle(index: Int): TierStyle = with(MaterialTheme.colorScheme) {
    when (index) {
        0 -> TierStyle(primaryContainer, onPrimaryContainer, primary)
        1 -> TierStyle(secondaryContainer, onSecondaryContainer, secondary)
        else -> TierStyle(tertiaryContainer, onTertiaryContainer, tertiary)
    }
}

private const val TopTierCount = 3

/** Supporters list for Licenses & Attribution: header, highlighted top tier, grouped rest, fallbacks. */
@Composable
fun SupportersSection(
    state: SupportersState,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 8.dp, end = 8.dp, bottom = 6.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.VolunteerActivism,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.supporters_section_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.supporters_section_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (state.isRefreshing) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            }
        }

        when {
            state.isLoading -> Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(72.dp),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator(modifier = Modifier.size(24.dp)) }

            state.supporters.isEmpty() -> SupportersEmptyState(offline = state.refreshFailed)

            else -> {
                val top = state.supporters.take(TopTierCount)
                val rest = state.supporters.drop(TopTierCount)
                top.forEachIndexed { index, supporter -> TopSupporterCard(index, supporter) }
                if (rest.isNotEmpty()) Spacer(Modifier.height(4.dp))
                rest.forEachIndexed { index, supporter ->
                    SupporterRow(
                        rank = TopTierCount + index + 1,
                        supporter = supporter,
                        shape = groupedShape(index, rest.size),
                    )
                }
                if (state.refreshFailed) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(start = 8.dp, top = 6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.supporters_offline_note),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

private fun groupedShape(index: Int, count: Int): RoundedCornerShape {
    val large = 20.dp
    val small = 6.dp
    return when {
        count == 1 -> RoundedCornerShape(large)
        index == 0 -> RoundedCornerShape(topStart = large, topEnd = large, bottomStart = small, bottomEnd = small)
        index == count - 1 -> RoundedCornerShape(topStart = small, topEnd = small, bottomStart = large, bottomEnd = large)
        else -> RoundedCornerShape(small)
    }
}

@Composable
private fun TopSupporterCard(index: Int, supporter: Supporter) {
    val style = tierStyle(index)
    Surface(
        shape = AbsoluteSmoothCornerShape(if (index == 0) 28.dp else 22.dp, 60),
        color = style.container,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = if (index == 0) 18.dp else 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = if (index == 0) AbsoluteSmoothCornerShape(16.dp, 60) else CircleShape,
                color = style.accent,
                modifier = Modifier.size(if (index == 0) 48.dp else 40.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (index == 0) {
                        Icon(
                            imageVector = Icons.Rounded.WorkspacePremium,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.size(26.dp),
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.supporters_rank, index + 1),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.surface,
                        )
                    }
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                if (index == 0) {
                    Text(
                        text = stringResource(R.string.supporters_top_badge),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = style.content.copy(alpha = 0.75f),
                    )
                }
                Text(
                    text = supporter.name,
                    style = if (index == 0) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = style.content,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                supporter.message?.takeIf { it.isNotBlank() }?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = style.content.copy(alpha = 0.8f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Text(
                text = supporter.formattedAmount(),
                style = if (index == 0) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = style.content,
            )
        }
    }
}

@Composable
private fun SupporterRow(rank: Int, supporter: Supporter, shape: RoundedCornerShape) {
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.size(34.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = stringResource(R.string.supporters_rank, rank),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = supporter.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                supporter.message?.takeIf { it.isNotBlank() }?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = supporter.formattedAmount(),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun SupportersEmptyState(offline: Boolean) {
    Surface(
        shape = AbsoluteSmoothCornerShape(20.dp, 60),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = if (offline) Icons.Rounded.CloudOff else Icons.Rounded.VolunteerActivism,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.supporters_empty_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(
                    if (offline) R.string.supporters_offline_note else R.string.supporters_empty_body,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
