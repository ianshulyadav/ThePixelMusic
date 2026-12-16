// Layout adapted from Mochy Music 10.2.2 (87696b2), GPL-3.0. See THIRD_PARTY_NOTICES.md.
@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.unshoo.pixelmusic.presentation.screens.lossless

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.unshoo.pixelmusic.R
import com.unshoo.pixelmusic.data.addons.MonochromeInstancePool
import com.unshoo.pixelmusic.data.lossless.SourceCheckResult
import com.unshoo.pixelmusic.data.lossless.constants.AppleMusicQuality
import com.unshoo.pixelmusic.presentation.viewmodel.LosslessSourcesUiState
import com.unshoo.pixelmusic.presentation.viewmodel.PoolCounts
import kotlin.math.abs
import kotlin.math.sin

@Composable
internal fun AppleMusicModuleScreen(
    state: LosslessSourcesUiState,
    poolCounts: PoolCounts,
    isBusy: Boolean,
    checkResult: SourceCheckResult?,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectQuality: (AppleMusicQuality) -> Unit,
    onCheckServer: () -> Unit,
    onSignInWeb: () -> Unit,
    onSignOut: () -> Unit,
    onOpenTokensDialog: () -> Unit,
    onOpenPoolSettings: () -> Unit,
    onOrder: () -> Unit,
) {
    val signedIn = state.appleMediaUserToken.isNotBlank()
    ModulePage(
        "Apple Music", Icons.Rounded.MusicNote, stringResource(R.string.module_apple_details),
        state.appleEnabled && state.losslessEnabled, onToggleEnabled, onOrder,
    ) {
        SectionTitle(stringResource(R.string.module_account))
        ModuleGroup {
            Text(stringResource(if (signedIn) R.string.module_connected else R.string.module_signed_out),
                style = MaterialTheme.typography.titleMedium)
            Button(onClick = onSignInWeb, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(if (signedIn) R.string.module_sign_in_again else R.string.lossless_applemusic_login))
            }
            if (signedIn) {
                OutlinedButton(onClick = onSignOut, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.module_sign_out))
                }
            }
            TextButton(onClick = onOpenTokensDialog) { Text(stringResource(R.string.module_manual)) }
        }
        LinkRow(Icons.Outlined.Cloud, stringResource(R.string.module_pool),
            pluralStringResource(R.plurals.module_pool_accounts, poolCounts.apple, poolCounts.apple), onOpenPoolSettings)

        SectionTitle(stringResource(R.string.module_quality))
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            // Existing preference values map to the web player's ctrp256 and ctrp64 variants.
            val low = state.appleQuality == AppleMusicQuality.AAC
            QualityRow(stringResource(R.string.module_aac), !low) { onSelectQuality(AppleMusicQuality.LOSSLESS) }
            QualityRow(stringResource(R.string.module_he_aac), low) { onSelectQuality(AppleMusicQuality.AAC) }
        }
        Hint(stringResource(R.string.module_quality_hint))
        CheckAction(stringResource(R.string.module_test_apple), isBusy, checkResult, onCheckServer)
    }
}

@Composable
internal fun MonochromeModuleScreen(
    state: LosslessSourcesUiState,
    isBusy: Boolean,
    checkResult: SourceCheckResult?,
    onToggleEnabled: (Boolean) -> Unit,
    onCheckServer: () -> Unit,
    onOpenServersDialog: () -> Unit,
    onOrder: () -> Unit,
) {
    ModulePage(
        "Monochrome", Icons.Rounded.GraphicEq, stringResource(R.string.module_mono_details),
        state.monochromeEnabled && state.losslessEnabled, onToggleEnabled, onOrder,
    ) {
        SectionTitle(stringResource(R.string.module_servers))
        ModuleGroup {
            val defaults = MonochromeInstancePool.DEFAULT_INSTANCES
            val custom = state.monochromeCustomInstances.lines().filter { it.isNotBlank() }
            (custom + defaults).distinct().forEach { server ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Outlined.Dns, null, tint = MaterialTheme.colorScheme.primary)
                    Column(Modifier.weight(1f)) {
                        Text(server.removePrefix("https://"), style = MaterialTheme.typography.titleSmall)
                        Hint(stringResource(if (server in defaults) R.string.module_builtin else R.string.module_custom))
                    }
                }
            }
            FilledTonalButton(onClick = onOpenServersDialog, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.module_edit_servers))
            }
        }
        CheckAction(stringResource(R.string.module_test_mono), isBusy, checkResult, onCheckServer)
        Hint(stringResource(R.string.module_mono_hint))
    }
}

@Composable
private fun ModulePage(
    name: String,
    icon: ImageVector,
    summary: String,
    enabled: Boolean,
    toggle: (Boolean) -> Unit,
    order: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val fill by animateColorAsState(if (enabled) colors.primaryContainer else colors.surfaceContainerHigh, label = "moduleFill")
    val corner by animateDpAsState(if (enabled) 28.dp else 16.dp, spring(), label = "moduleCorner")
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.fillMaxWidth()) {
            Surface(shape = RoundedCornerShape(32.dp), color = colors.secondaryContainer) {
                Canvas(Modifier.fillMaxWidth().height(116.dp)) {
                    drawRect(Brush.linearGradient(listOf(colors.tertiaryContainer, colors.primaryContainer)))
                    val step = size.width / 48
                    repeat(48) { index ->
                        val x = step * (index + 0.5f)
                        val amplitude = size.height * (0.035f + 0.30f * abs(sin(index * 0.31f) * sin(index * 0.14f)))
                        drawLine(colors.onPrimaryContainer.copy(alpha = 0.20f),
                            Offset(x, center.y - amplitude), Offset(x, center.y + amplitude),
                            strokeWidth = step * 0.54f, cap = StrokeCap.Round)
                    }
                }
            }
            Surface(
                modifier = Modifier.padding(start = 16.dp, top = 68.dp).size(80.dp),
                color = colors.primary, shape = MaterialShapes.Cookie12Sided.toShape(),
            ) {
                Box(contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(40.dp)) }
            }
        }
        Text(name, Modifier.padding(horizontal = 8.dp).semantics { heading() },
            style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Hint(summary)
        Spacer(Modifier.height(4.dp))
        Surface(
            checked = enabled, onCheckedChange = toggle, shape = RoundedCornerShape(corner),
            color = fill, contentColor = if (enabled) colors.onPrimaryContainer else colors.onSurface,
            modifier = Modifier.fillMaxWidth().semantics { role = Role.Switch },
        ) {
            Row(Modifier.padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.module_use, name), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Switch(checked = enabled, onCheckedChange = null)
            }
        }
        LinkRow(Icons.Outlined.SwapVert, stringResource(R.string.module_order), stringResource(R.string.module_order_hint), order)
        content()
    }
}

@Composable
private fun ModuleGroup(content: @Composable ColumnScope.() -> Unit) {
    Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

@Composable
private fun SectionTitle(value: String) {
    Text(value, Modifier.padding(start = 8.dp, top = 16.dp).semantics { heading() },
        style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
}

@Composable
private fun Hint(value: String) {
    Text(value, Modifier.padding(horizontal = 8.dp), style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun LinkRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Surface(onClick = onClick, color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.large) {
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Rounded.ChevronRight, null)
        }
    }
}

@Composable
private fun QualityRow(title: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val corner by animateDpAsState(if (selected) 26.dp else 12.dp, spring(), label = "qualityCorner")
    Surface(selected = selected, onClick = onClick, shape = RoundedCornerShape(corner),
        color = if (selected) colors.secondaryContainer else colors.surfaceContainer,
        modifier = Modifier.semantics { role = Role.RadioButton }) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            RadioButton(selected = selected, onClick = null)
        }
    }
}

@Composable
private fun CheckAction(label: String, busy: Boolean, result: SourceCheckResult?, check: () -> Unit) {
    SectionTitle(stringResource(R.string.module_more))
    FilledTonalButton(onClick = check, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
        if (busy) LoadingIndicator(Modifier.size(24.dp)) else Icon(Icons.Outlined.Refresh, null)
        Spacer(Modifier.width(10.dp))
        Text(if (busy) stringResource(R.string.module_testing) else label)
    }
    if (!busy && result != null) {
        Text(result.summary, Modifier.padding(8.dp).semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodyMedium,
            color = if (result.healthy) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
    }
}
