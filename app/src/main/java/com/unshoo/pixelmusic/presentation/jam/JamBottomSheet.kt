package com.unshoo.pixelmusic.presentation.jam

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.People
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.unshoo.pixelmusic.presentation.screens.TabAnimation
import com.unshoo.pixelmusic.presentation.viewmodel.PlayerViewModel
import com.unshoo.pixelmusic.ui.theme.GoogleSansRounded
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Opens/closes the Jam tray from anywhere (player ⋮ menu, invite links, notifications). */
object JamSheetController {
    private val _visible = MutableStateFlow(false)
    val visible: StateFlow<Boolean> = _visible.asStateFlow()

    fun open() {
        _visible.value = true
    }

    fun close() {
        _visible.value = false
    }
}

/**
 * The Jam tray: same look as the Cast sheet ("Connect device"), but only for Jam. Before a session
 * the bottom tabs switch between HOST and JOIN (where Cast shows CONTROLS / DEVICES); during a
 * session the tray shows the live Jam.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JamBottomSheet(
    playerViewModel: PlayerViewModel,
    onDismiss: () -> Unit,
    onNavigateToJamSetup: () -> Unit,
    jamViewModel: JamViewModel = hiltViewModel()
) {
    val currentRoom by jamViewModel.currentRoom.collectAsStateWithLifecycle()
    var tab by remember { mutableIntStateOf(0) } // 0 = Host, 1 = Join
    val inSession = currentRoom != null

    val configuration = LocalConfiguration.current
    val safeInsets = WindowInsets.safeDrawing.asPaddingValues()
    val maxContentHeight = (
        configuration.screenHeightDp.dp - safeInsets.calculateTopPadding() - safeInsets.calculateBottomPadding() - 212.dp
        ).coerceAtLeast(280.dp)

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = { BottomSheetDefaults.DragHandle() },
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 12.dp
    ) {
        CompositionLocalProvider(LocalOverscrollFactory provides null) {
            Column(modifier = Modifier.fillMaxWidth().padding(bottom = 18.dp)) {
                Box(
                    modifier = Modifier
                        .padding(horizontal = 20.dp)
                        .background(MaterialTheme.colorScheme.surfaceContainerLow, CircleShape)
                ) {
                    Text(
                        modifier = Modifier.padding(start = 6.dp, end = 8.dp),
                        text = "Jam",
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.SemiBold)
                    )
                }

                Spacer(Modifier.height(8.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateContentSize(tween(durationMillis = 280, easing = FastOutSlowInEasing), alignment = Alignment.TopCenter)
                ) {
                    CastJamTabContent(
                        maxContentHeight = maxContentHeight,
                        jamViewModel = jamViewModel,
                        playerViewModel = playerViewModel,
                        onNavigateToJamSetup = onNavigateToJamSetup,
                        hostJoinTab = tab
                    )
                }

                if (!inSession) {
                    PrimaryTabRow(
                        selectedTabIndex = tab,
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .padding(5.dp),
                        containerColor = Color.Transparent,
                        divider = {},
                        indicator = {}
                    ) {
                        JamTab(index = 0, selected = tab, label = "HOST", icon = Icons.Rounded.Headphones, origin = TransformOrigin(0f, 0.5f)) { tab = 0 }
                        JamTab(index = 1, selected = tab, label = "JOIN", icon = Icons.Rounded.People, origin = TransformOrigin(1f, 0.5f)) { tab = 1 }
                    }
                }
            }
        }
    }
}

@Composable
private fun JamTab(
    index: Int,
    selected: Int,
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    origin: TransformOrigin,
    onClick: () -> Unit
) {
    TabAnimation(
        index = index,
        title = label,
        selectedIndex = selected,
        onClick = onClick,
        transformOrigin = origin
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            Icon(icon, contentDescription = label, modifier = Modifier.padding(horizontal = 4.dp))
            Spacer(Modifier.width(4.dp))
            Text(label, fontFamily = GoogleSansRounded, fontWeight = FontWeight.Bold)
        }
    }
}
