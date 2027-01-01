@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.unshoo.pixelmusic.presentation.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.data.preferences.dataStore
import com.unshoo.pixelmusic.presentation.components.ExpressivePlayPausePosition
import com.unshoo.pixelmusic.presentation.components.MiniPlayerHeight
import com.unshoo.pixelmusic.presentation.components.UiEffectPreferenceKeys
import com.unshoo.pixelmusic.presentation.components.resolveExpressivePlayPausePosition
import com.unshoo.pixelmusic.presentation.viewmodel.PlayerViewModel
import com.unshoo.pixelmusic.ui.theme.LocalPixelMusicDarkTheme
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

internal enum class PlayerVariant(val label: Int, val detail: Int) {
    DEFAULT(R.string.setcat_now_playing_layout_classic, R.string.player_default_detail),
    EXPRESSIVE(R.string.setcat_now_playing_layout_expressive, R.string.player_expressive_detail),
    KINETIC(R.string.setcat_now_playing_layout_kinetic, R.string.player_kinetic_detail),
}

@Composable
internal fun currentPlayerLayout(): PlayerVariant {
    val context = LocalContext.current.applicationContext
    val layout by remember(context) {
        context.dataStore.data.map { prefs ->
            when {
                prefs[UiEffectPreferenceKeys.NOW_PLAYING_KINETIC_LAYOUT] == true -> PlayerVariant.KINETIC
                prefs[UiEffectPreferenceKeys.NOW_PLAYING_EXPRESSIVE_LAYOUT] == true -> PlayerVariant.EXPRESSIVE
                else -> PlayerVariant.DEFAULT
            }
        }
    }.collectAsStateWithLifecycle(PlayerVariant.DEFAULT)
    return layout
}

@Composable
internal fun PlayerLayoutItem(onClick: () -> Unit) {
    val variant = currentPlayerLayout()
    val c = MaterialTheme.colorScheme
    val label = stringResource(R.string.setcat_now_playing_layout_label)
    Surface(onClick = onClick, modifier = Modifier.fillMaxWidth().settingsHighlight(label),
        color = c.surfaceContainer, shape = RoundedCornerShape(4.dp)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(Modifier.size(48.dp).background(c.secondaryContainer.copy(alpha = .6f), CircleShape),
                contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Layers, null, tint = c.secondary)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(stringResource(R.string.setcat_now_playing_layout_desc),
                    style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
                Text(stringResource(variant.label), Modifier.background(c.surface, CircleShape)
                    .padding(horizontal = 12.dp, vertical = 5.dp), color = c.primary,
                    style = MaterialTheme.typography.labelLarge)
            }
            PlayerLayoutThumb(variant, c, width = 30.dp, selected = true)
        }
    }
}

@Composable
internal fun PlayerSettingsPage(
    title: String, miniPlayer: Boolean, changed: Boolean, onBack: () -> Unit,
    onApply: () -> Unit, layout: PlayerVariant? = null,
    barTitle: String? = null, barStatus: String? = null,
    barPreview: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val bottom = if (miniPlayer) MiniPlayerHeight + 12.dp else 0.dp
    val showBarMeta = layout != null || barTitle != null
    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text(title, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    FilledTonalIconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.cd_back))
                    }
                },
                scrollBehavior = scroll,
            )
        },
        bottomBar = {
            Box(
                Modifier.fillMaxWidth().navigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottom + 10.dp),
                contentAlignment = if (!showBarMeta) Alignment.CenterEnd else Alignment.Center,
            ) {
                Surface(Modifier.widthIn(max = 520.dp),
                    shape = RoundedCornerShape(36.dp), shadowElevation = 4.dp,
                    color = if (!showBarMeta) MaterialTheme.colorScheme.secondaryContainer
                        else MaterialTheme.colorScheme.surfaceContainerHighest) {
                    Row(if (!showBarMeta) Modifier else Modifier.fillMaxWidth().padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        if (showBarMeta) {
                            if (barPreview != null) {
                                Box(Modifier.padding(start = 10.dp)) { barPreview() }
                            } else if (layout != null) {
                                PlayerLayoutThumb(
                                    variant = layout,
                                    c = LocalPreviewScheme.current ?: MaterialTheme.colorScheme,
                                    width = 24.dp,
                                    selected = true,
                                    modifier = Modifier.padding(start = 10.dp),
                                )
                            }
                            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                Text(barTitle ?: stringResource(layout!!.label), style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold)
                                Text(barStatus ?: stringResource(if (changed) R.string.player_pending else R.string.player_current),
                                    style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        Button(onClick = onApply, enabled = changed, modifier = Modifier.heightIn(min = 56.dp)) {
                            if (!changed) Icon(Icons.Rounded.Check, null, Modifier.size(18.dp))
                            Text(stringResource(if (changed) R.string.presentation_batch_f_apply else R.string.player_applied),
                                Modifier.padding(start = 4.dp))
                        }
                    }
                }
            }
        },
    ) { inset ->
        Column(
            Modifier.padding(inset).fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 560.dp).fillMaxWidth(), content = content)
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
internal fun PlayerSection(title: Int) {
    Text(stringResource(title), Modifier.padding(start = 12.dp, top = 20.dp, bottom = 8.dp),
        style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
}

@Composable
internal fun PlayerHint(text: Int) {
    Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(Icons.Rounded.Info, null, Modifier.size(18.dp), MaterialTheme.colorScheme.onSurfaceVariant)
        Text(stringResource(text), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun PlayerChoice(
    title: String, detail: String, selected: Boolean, onSelect: () -> Unit, icon: @Composable () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(if (selected) 26.dp else 5.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(if (selected) c.primaryContainer else c.surfaceContainer)
            .selectable(selected, role = Role.RadioButton, onClick = onSelect).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        icon()
        val ink = if (selected) c.onPrimaryContainer else c.onSurface
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = ink)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = ink.copy(alpha = .82f))
        }
        if (selected) Icon(Icons.Rounded.Verified, null, tint = c.onPrimaryContainer)
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun PlayerLayoutStyleScreen(playerViewModel: PlayerViewModel, onBackClick: () -> Unit) {
    val active = currentPlayerLayout()
    val context = LocalContext.current.applicationContext
    val activePlayPosition by remember(context) {
        context.dataStore.data.map { prefs ->
            prefs.resolveExpressivePlayPausePosition()
        }
    }.collectAsStateWithLifecycle(ExpressivePlayPausePosition.LEFT)
    val scope = rememberCoroutineScope()
    val pair by playerViewModel.activePlayerColorSchemePair.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme
    val scheme = (if (LocalPixelMusicDarkTheme.current) pair?.dark else pair?.light) ?: colors
    WithPlayerPreview(playerViewModel, scheme) {
        PlayerLayoutPicker(active, activePlayPosition, scheme, false, onBackClick) { choice, playPosition ->
            scope.launch {
                context.dataStore.edit {
                    it[UiEffectPreferenceKeys.NOW_PLAYING_EXPRESSIVE_LAYOUT] = choice == PlayerVariant.EXPRESSIVE
                    it[UiEffectPreferenceKeys.NOW_PLAYING_KINETIC_LAYOUT] = choice == PlayerVariant.KINETIC
                    it[UiEffectPreferenceKeys.EXPRESSIVE_PLAY_PAUSE_POSITION] = playPosition.key
                    it[UiEffectPreferenceKeys.EXPRESSIVE_PLAY_PAUSE_CENTER] =
                        playPosition == ExpressivePlayPausePosition.CENTER
                }
            }
        }
    }
}

@Composable
internal fun PlayerLayoutPicker(
    active: PlayerVariant,
    activePlayPosition: ExpressivePlayPausePosition,
    scheme: ColorScheme,
    miniPlayer: Boolean,
    onBackClick: () -> Unit,
    apply: (PlayerVariant, ExpressivePlayPausePosition) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    var pending by rememberSaveable { mutableStateOf<PlayerVariant?>(null) }
    var pendingPlayPosition by rememberSaveable { mutableStateOf<ExpressivePlayPausePosition?>(null) }
    val choice = pending ?: active
    val playPositionChoice = pendingPlayPosition ?: activePlayPosition
    val hasChanges = choice != active || playPositionChoice != activePlayPosition
    PlayerSettingsPage(
        stringResource(R.string.setcat_now_playing_layout_label),
        miniPlayer,
        hasChanges,
        onBackClick,
        layout = choice,
        barPreview = {
            PlayerLayoutThumb(
                variant = choice,
                c = scheme,
                width = 24.dp,
                selected = true,
                expressivePlayPosition = playPositionChoice,
            )
        },
        onApply = { apply(choice, playPositionChoice) },
    ) {
        Row(Modifier.fillMaxWidth().background(colors.surfaceContainerHigh, RoundedCornerShape(32.dp))
            .selectableGroup().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PlayerVariant.entries.forEach { variant ->
                val selected = choice == variant
                val scale by androidx.compose.animation.core.animateFloatAsState(
                    if (selected) 1f else .93f, label = "Layout preview"
                )
                Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp))
                    .selectable(selected, role = Role.RadioButton) { pending = variant }
                    .padding(2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    PlayerDiagram(
                        variant,
                        scheme,
                        Modifier.fillMaxWidth().graphicsLayer {
                            alpha = if (selected) 1f else .87f
                            scaleX = scale
                            scaleY = scaleX
                        }.border(
                            width = if (selected) 2.dp else 1.dp,
                            color = if (selected) colors.primary else colors.outlineVariant.copy(alpha = 0.28f),
                            shape = PlayerPreviewShape,
                        ),
                        expressivePlayPosition = playPositionChoice,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(variant.label), textAlign = TextAlign.Center,
                        modifier = Modifier.background(if (selected) colors.primary else Color.Transparent, CircleShape)
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        color = if (selected) colors.onPrimary else colors.onSurfaceVariant,
                        style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        androidx.compose.animation.AnimatedVisibility(
            visible = choice == PlayerVariant.EXPRESSIVE,
            enter = androidx.compose.animation.expandVertically(
                animationSpec = androidx.compose.animation.core.spring(
                    stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow
                )
            ) + androidx.compose.animation.fadeIn(),
            exit = androidx.compose.animation.shrinkVertically(
                animationSpec = androidx.compose.animation.core.spring(
                    stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow
                )
            ) + androidx.compose.animation.fadeOut(),
        ) {
            Column(Modifier.fillMaxWidth()) {
                PlayerSection(R.string.player_expressive_play_position_label)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val positions = listOf(
                        ExpressivePlayPausePosition.LEFT to R.string.player_expressive_play_left,
                        ExpressivePlayPausePosition.CENTER to R.string.player_expressive_play_center,
                        ExpressivePlayPausePosition.RIGHT to R.string.player_expressive_play_right,
                    )
                    positions.forEach { (position, labelRes) ->
                        ExpressivePlayPositionCard(
                            label = stringResource(labelRes),
                            position = position,
                            scheme = scheme,
                            selected = playPositionChoice == position,
                            onSelect = { pendingPlayPosition = position },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
        PlayerHint(R.string.player_layout_hint)
    }
}

@Composable
private fun ExpressivePlayPositionCard(
    label: String,
    position: ExpressivePlayPausePosition,
    scheme: ColorScheme,
    selected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val cornerRadius by androidx.compose.animation.core.animateDpAsState(
        targetValue = if (selected) 24.dp else 14.dp,
        animationSpec = androidx.compose.animation.core.spring(
            dampingRatio = 0.72f,
            stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow,
        ),
        label = "playPosCorner",
    )
    val containerColor by androidx.compose.animation.animateColorAsState(
        targetValue = if (selected) colors.primaryContainer else colors.surfaceContainer,
        animationSpec = androidx.compose.animation.core.spring(
            stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow,
        ),
        label = "playPosBg",
    )
    val contentColor by androidx.compose.animation.animateColorAsState(
        targetValue = if (selected) colors.onPrimaryContainer else colors.onSurface,
        animationSpec = androidx.compose.animation.core.spring(
            stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow,
        ),
        label = "playPosInk",
    )
    val borderColor by androidx.compose.animation.animateColorAsState(
        targetValue = if (selected) colors.primary else colors.outlineVariant.copy(alpha = 0.28f),
        animationSpec = androidx.compose.animation.core.spring(
            stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow,
        ),
        label = "playPosBorder",
    )
    val shape = RoundedCornerShape(cornerRadius)
    Surface(
        selected = selected,
        onClick = onSelect,
        modifier = modifier.heightIn(min = 96.dp),
        shape = shape,
        color = containerColor,
        contentColor = contentColor,
        border = androidx.compose.foundation.BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val playColor = if (selected) colors.primary else scheme.primary.copy(alpha = 0.85f)
                val skipColor = if (selected) {
                    colors.onPrimaryContainer.copy(alpha = 0.28f)
                } else {
                    colors.onSurfaceVariant.copy(alpha = 0.28f)
                }
                val order = when (position) {
                    ExpressivePlayPausePosition.LEFT -> listOf(true, false, false)
                    ExpressivePlayPausePosition.CENTER -> listOf(false, true, false)
                    ExpressivePlayPausePosition.RIGHT -> listOf(false, false, true)
                }
                order.forEach { isPlay ->
                    if (isPlay) {
                        Box(
                            Modifier
                                .weight(1.7f)
                                .height(20.dp)
                                .background(playColor, RoundedCornerShape(8.dp))
                        )
                    } else {
                        Box(
                            Modifier
                                .weight(1f)
                                .height(20.dp)
                                .background(skipColor, CircleShape)
                        )
                    }
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (selected) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                        tint = contentColor,
                    )
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = contentColor,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
internal fun PlayerDiagram(
    variant: PlayerVariant?,
    c: ColorScheme,
    modifier: Modifier,
    expressivePlayPosition: ExpressivePlayPausePosition? = null,
) {
    if (variant != null) {
        PlayerLayoutPreview(variant, c, modifier, expressivePlayPosition = expressivePlayPosition)
        return
    }
    Canvas(modifier.aspectRatio(360f / 780f).background(c.surface, RoundedCornerShape(12.dp))) {
        val unit = size.width / 100f
        fun pill(x: Int, y: Int, w: Int, h: Int, color: Color, radius: Int = 50) {
            drawRoundRect(color, Offset(x * unit, y * unit), Size(w * unit, h * unit), CornerRadius(radius * unit))
        }
        val ink = c.onPrimaryContainer
        val soft = ink.copy(alpha = .22f)
        pill(0, 0, 100, 190, c.surface, 16)
        val muted = c.onSurface.copy(alpha = .24f)
        pill(8, 12, 42, 7, muted)
        pill(78, 7, 14, 14, c.primary)
        pill(6, 28, 88, 30, c.primaryContainer, 10)
        pill(12, 38, 42, 5, soft)
        pill(12, 46, 28, 4, soft)
        pill(70, 34, 18, 18, c.primary)
        pill(6, 63, 42, 26, c.secondaryContainer, 8)
        pill(52, 63, 42, 26, c.tertiaryContainer, 8)
        repeat(2) { i ->
            pill(7, 96+i*20, 15, 15, muted, 5)
            pill(27, 98+i*20, 52, 4, muted)
            pill(27, 105+i*20, 32, 3, muted)
        }
        pill(6, 138, 88, 23, c.primaryContainer)
        pill(11, 142, 15, 15, c.primary)
        pill(31, 148, 37, 4, soft)
        pill(75, 143, 13, 13, c.primary)
        pill(6, 166, 88, 18, c.surfaceContainerHigh)
        repeat(4) { pill(15+it*21, 171, 8, 8, if (it == 0) c.primary else muted) }
    }
}
