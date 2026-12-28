package com.unshoo.pixelmusic.presentation.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.presentation.components.blur.BlurredArtworkImage
import com.unshoo.pixelmusic.ui.theme.GoogleSansRounded

internal const val MAX_SHARE_LINES = 5

/** Line numbers distinguish repeated choruses. Always print in the original reading order. */
internal fun toggleShareLine(selection: List<Int>, index: Int): List<Int> = when {
    index in selection -> selection - index
    selection.size >= MAX_SHARE_LINES -> selection
    else -> (selection + index).sorted()
}

@Composable
internal fun ShareStudio(
    title: String,
    dark: Boolean,
    onDarkChange: (Boolean) -> Unit,
    hasLyrics: Boolean,
    lyricsMode: Boolean,
    onModeChange: (Boolean) -> Unit,
    onClose: () -> Unit,
    preview: @Composable () -> Unit,
    tools: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val header: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 8.dp)) {
                Text(stringResource(R.string.share_sheet_title), style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold, fontFamily = GoogleSansRounded, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(title, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Row(Modifier.clip(CircleShape).background(colors.surfaceContainerHighest).padding(3.dp)) {
                for (night in listOf(false, true)) {
                    val selected = dark == night
                    Box(
                        Modifier.size(42.dp, 36.dp).clip(CircleShape)
                            .background(if (selected) colors.primary else Color.Transparent)
                            .selectable(selected, role = Role.RadioButton) { onDarkChange(night) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(if (night) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                            stringResource(if (night) R.string.ui_label_dark_theme else R.string.ui_label_light_theme),
                            Modifier.size(19.dp), tint = if (selected) colors.onPrimary else colors.onSurfaceVariant)
                    }
                }
            }
            Spacer(Modifier.width(8.dp))
            FilledTonalIconButton(onClick = onClose) {
                Icon(Icons.Rounded.Close, stringResource(R.string.cd_close), Modifier.size(19.dp))
            }
        }
        // Keep the preview at the same position while lyric parsing finishes.
        // Only availability changes, never the height of the header.
        Row(Modifier.fillMaxWidth().clip(CircleShape).background(colors.surfaceContainerHigh).padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (lyrics in listOf(false, true)) {
                val active = lyricsMode == lyrics
                val bg by animateColorAsState(if (active) colors.primary else colors.surfaceContainerHighest,
                    tween(180), label = "shareMode")
                val enabled = !lyrics || hasLyrics
                val ink = when {
                    active -> colors.onPrimary
                    enabled -> colors.onSurfaceVariant
                    else -> colors.onSurface.copy(alpha = 0.38f)
                }
                Row(
                    Modifier.weight(1f).heightIn(min = 42.dp)
                        .semantics { selected = active }
                        .optionPress(ink, restingCorner = 21.dp, active = active, enabled = enabled) { onModeChange(lyrics) }
                        .background(bg).padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(if (lyrics) Icons.Rounded.Lyrics else Icons.Rounded.MusicNote, null, Modifier.size(18.dp), tint = ink)
                    Text(stringResource(if (lyrics) R.string.share_card_tab_lyrics else R.string.share_card_tab_song),
                        style = MaterialTheme.typography.labelLarge, color = ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp)) {
        val gaps = Arrangement.spacedBy(8.dp)
        when {
            maxWidth >= 520.dp && maxWidth > maxHeight -> {
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    Box(Modifier.weight(0.42f).fillMaxHeight()) { preview() }
                    Column(Modifier.weight(0.58f).verticalScroll(rememberScrollState()), verticalArrangement = gaps) {
                        header()
                        tools()
                    }
                }
            }
            maxHeight < 520.dp || LocalDensity.current.fontScale > 1.45f -> {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = gaps) {
                    header()
                    Box(Modifier.fillMaxWidth().height(296.dp)) { preview() }
                    tools()
                }
            }
            else -> Column(Modifier.fillMaxSize(), verticalArrangement = gaps) {
                header()
                Box(Modifier.weight(1f).fillMaxWidth()) { preview() }
                tools()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ShareThemePicker(
    scheme: ColorScheme,
    artwork: ImageBitmap?,
    theme: ShareThemeStyle,
    selectedLineCount: Int,
    onSelectLyrics: () -> Unit,
    onChange: (ShareThemeStyle) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val names = stringArrayResource(R.array.share_theme_names)
    val shapes = listOf(
        MaterialShapes.Cookie9Sided.toShape(), MaterialShapes.Clover4Leaf.toShape(),
        RoundedCornerShape(12.dp), CircleShape, MaterialShapes.Flower.toShape(),
    )
    val brushes = remember(scheme) {
        listOf(
            Brush.verticalGradient(listOf(scheme.primaryContainer, scheme.surfaceContainerLowest)),
            Brush.linearGradient(listOf(scheme.primary, scheme.tertiaryContainer)),
            Brush.linearGradient(listOf(scheme.secondaryContainer, scheme.primaryContainer)),
            Brush.radialGradient(listOf(scheme.primaryContainer, scheme.surfaceContainerLowest)),
            Brush.linearGradient(listOf(scheme.tertiary, scheme.secondary, scheme.primary)),
        )
    }
    BoxWithConstraints(Modifier.fillMaxWidth().height(48.dp)) {
        // Keep the editor reachable even in a narrow split-screen window.
        val minimum = 52.dp + 46.dp * ShareThemeStyle.entries.size
        val strip = if (maxWidth >= minimum) Modifier.fillMaxWidth()
            else Modifier.horizontalScroll(rememberScrollState()).width(minimum)
        Row(strip, verticalAlignment = Alignment.CenterVertically) {
            // Reuse the label slot so editing lyrics never takes height away from the preview.
            if (selectedLineCount > 0) {
                val label = stringResource(R.string.share_select_lyrics_title)
                val count = "$selectedLineCount / $MAX_SHARE_LINES"
                BoxWithConstraints(
                    Modifier.weight(1f).padding(end = 4.dp).height(48.dp)
                        .optionPress(colors.onPrimaryContainer, restingCorner = 24.dp, onClick = onSelectLyrics)
                        .background(colors.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    val style = MaterialTheme.typography.labelMedium
                    val textWidth = rememberTextMeasurer().measure(count, style, softWrap = false).size.width
                    val showCount = textWidth + with(LocalDensity.current) { 35.dp.roundToPx() } <= constraints.maxWidth
                    Row(
                        Modifier.clearAndSetSemantics { contentDescription = "$label, $count" },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(Icons.Rounded.Edit, null, Modifier.size(18.dp), tint = colors.onPrimaryContainer)
                        if (showCount) {
                            Text(count, style = style, color = colors.onPrimaryContainer, maxLines = 1)
                        }
                    }
                }
            } else {
                Text(stringResource(R.string.share_card_theme), style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            ShareThemeStyle.entries.forEachIndexed { i, style ->
                val chosen = style == theme
                val label = names[i]
                Box(Modifier.size(46.dp, 48.dp).clip(CircleShape)
                    .selectable(chosen, role = Role.RadioButton) { onChange(style) }
                    .semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
                    Box(Modifier.size(36.dp).clip(shapes[i]).background(brushes[i]), contentAlignment = Alignment.Center) {
                        if (style == ShareThemeStyle.BLURRED_ARTWORK && artwork != null) {
                            BlurredArtworkImage(artwork, Modifier.fillMaxSize())
                        }
                        if (chosen) Icon(Icons.Rounded.Check, null,
                            Modifier.size(22.dp).background(colors.surface, CircleShape).padding(3.dp), tint = colors.onSurface)
                    }
                }
            }
        }
    }
}

@Composable
internal fun ShareActions(
    snap: ImageBitmap?,
    instagram: ImageBitmap?,
    canCopyMusic: Boolean,
    canCopyApp: Boolean,
    onCopyMusic: () -> Unit,
    onCopyApp: () -> Unit,
    onSnap: () -> Unit,
    onInstagram: () -> Unit,
    onSave: () -> Unit,
    onMore: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val targets = listOfNotNull(
        snap?.let { Triple(it, R.string.share_action_snapchat, onSnap) },
        instagram?.let { Triple(it, R.string.share_action_instagram, onInstagram) },
    )
    val count = targets.size + listOf(canCopyApp, canCopyMusic).count { it } + 2
    BoxWithConstraints(Modifier.fillMaxWidth().background(colors.surfaceContainerHigh, RoundedCornerShape(28.dp))
        .padding(4.dp)) {
        // A single dock for regular phones. Wrap before targets shrink below 48 dp.
        val wrap = maxWidth < (count * 52 - 4).dp
        val showLinkLabel = wrap || maxWidth >= ((count - 1) * 52 + 60).dp
        val showActionLabels = wrap || maxWidth >= ((count - 2) * 52 + 252).dp
        val links: @Composable RowScope.() -> Unit = {
            if (canCopyApp) {
                CopyLinkButton(showLinkLabel, onCopyApp)
            }
            if (canCopyMusic) {
                DockButton(stringResource(R.string.share_action_copy_yt_link), false, onClick = onCopyMusic) {
                    Icon(painterResource(R.drawable.ic_youtube_music), null, Modifier.size(28.dp), tint = Color.Unspecified)
                }
            }
            targets.forEach { (icon, label, click) ->
                DockButton(stringResource(label), false, onClick = click) {
                    Image(icon, null, Modifier.size(29.dp).clip(RoundedCornerShape(9.dp)), contentScale = ContentScale.Fit)
                }
            }
        }
        val actions: @Composable RowScope.() -> Unit = {
            DockButton(stringResource(R.string.share_action_download_card), showActionLabels, onClick = onSave) {
                Icon(Icons.Rounded.Download, null, Modifier.size(21.dp))
            }
            DockButton(stringResource(R.string.share_action_more_apps), showActionLabels, primary = true, onClick = onMore) {
                Icon(Icons.Rounded.Share, null, Modifier.size(20.dp))
            }
        }
        val spacing = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)
        if (wrap) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = spacing, content = links)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = spacing, content = actions)
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = spacing) {
                links()
                actions()
            }
        }
    }
}

@Composable
private fun RowScope.CopyLinkButton(allowLabel: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val title = stringResource(R.string.action_copy)
    val description = stringResource(R.string.share_copy_link)
    val style = MaterialTheme.typography.labelSmall
    val iconSize = 17.dp
    val gap = 4.dp
    val width = if (allowLabel) Modifier.weight(1f) else Modifier.width(48.dp)
    BoxWithConstraints(
        width.height(48.dp)
            .optionPress(colors.onSurface, restingCorner = 24.dp, onClick = onClick)
            .background(colors.surfaceContainerHighest)
            .padding(5.dp),
        contentAlignment = Alignment.Center,
    ) {
        // Use the actual space left after the other apps, padding and pixel rounding.
        val showLabel = if (allowLabel) {
            val size = rememberTextMeasurer().measure(title, style, softWrap = false, maxLines = 1).size
            with(LocalDensity.current) {
                size.width + gap.roundToPx() + iconSize.roundToPx() <= constraints.maxWidth &&
                    size.height <= constraints.maxHeight
            }
        } else false
        Row(
            Modifier.clearAndSetSemantics { contentDescription = description },
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.ContentCopy, null, Modifier.size(iconSize), tint = colors.onSurface)
            if (showLabel) Text(title, style = style, color = colors.onSurface, maxLines = 1, softWrap = false)
        }
    }
}

@Composable
private fun RowScope.DockButton(
    label: String,
    showLabel: Boolean,
    primary: Boolean = false,
    onClick: () -> Unit,
    icon: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val ink = if (primary) colors.onPrimary else colors.onSurface
    val title = label.replace('\n', ' ')
    val width = if (showLabel) Modifier.weight(1f) else Modifier.width(48.dp)
    Row(width.heightIn(min = 48.dp)
        .optionPress(ink, restingCorner = 24.dp, onClick = onClick)
        .background(if (primary) colors.primary else colors.surfaceContainerHighest)
        .padding(horizontal = 5.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.semantics { if (!showLabel) contentDescription = title }) {
            CompositionLocalProvider(LocalContentColor provides ink, content = icon)
        }
        if (showLabel) Text(title, Modifier.weight(1f, fill = false), color = ink,
            style = MaterialTheme.typography.labelMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun LyricsPicker(
    lines: List<String>,
    selection: List<Int>,
    onCancel: () -> Unit,
    onDone: (List<Int>) -> Unit,
) {
    var draft by remember(lines) { mutableStateOf(selection) }
    val colors = MaterialTheme.colorScheme
    val list = rememberLazyListState(initialFirstVisibleItemIndex = ((selection.firstOrNull() ?: 0) - 1).coerceAtLeast(0))
    BackHandler(onBack = onCancel)
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.share_select_lyrics_title), style = MaterialTheme.typography.titleLarge,
                    fontFamily = GoogleSansRounded, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.ui_message_maximum_5_lines_allowed),
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            FilledTonalIconButton(onClick = onCancel) {
                Icon(Icons.Rounded.Close, stringResource(R.string.cd_close))
            }
        }
        LazyColumn(state = list, modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            itemsIndexed(lines, key = { i, _ -> i }) { index, line ->
                val checked = index in draft
                val enabled = checked || draft.size < MAX_SHARE_LINES
                val bg by animateColorAsState(if (checked) colors.primaryContainer else colors.surfaceContainerHigh,
                    tween(180), label = "lineFill")
                val radius by animateDpAsState(if (checked) 26.dp else 9.dp, tween(200), label = "lineShape")
                val shape = RoundedCornerShape(
                    topStart = if (index == 0) 26.dp else radius, topEnd = if (index == 0) 26.dp else radius,
                    bottomStart = if (index == lines.lastIndex) 26.dp else radius,
                    bottomEnd = if (index == lines.lastIndex) 26.dp else radius,
                )
                val ink = if (checked) colors.onPrimaryContainer else colors.onSurface
                Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).clip(shape).background(bg)
                    .toggleable(value = checked, enabled = enabled, role = Role.Checkbox) { draft = toggleShareLine(draft, index) }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(27.dp).background(if (checked) colors.primary else colors.surfaceContainerHighest, CircleShape),
                        contentAlignment = Alignment.Center) {
                        if (checked) Icon(Icons.Rounded.Check, null, Modifier.size(17.dp), tint = colors.onPrimary)
                        else Text((index + 1).toString(), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                    }
                    Text(line, color = ink.copy(alpha = if (enabled) 1f else 0.5f), style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Normal)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(enabled = draft.isNotEmpty(), onClick = { draft = emptyList() }) {
                Text(stringResource(R.string.ui_label_clear))
            }
            Button(modifier = Modifier.weight(1f).heightIn(min = 50.dp), enabled = draft.isNotEmpty(),
                onClick = { onDone(draft) }) {
                Icon(Icons.Rounded.Check, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.action_done) + "  ·  " + draft.size + " / " + MAX_SHARE_LINES)
            }
        }
    }
}
