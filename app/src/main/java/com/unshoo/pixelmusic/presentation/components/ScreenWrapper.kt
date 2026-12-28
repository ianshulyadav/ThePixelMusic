package com.unshoo.pixelmusic.presentation.components

import androidx.annotation.OptIn
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.draw.drawBehind
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.Alignment
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import com.unshoo.pixelmusic.presentation.navigation.Screen
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.util.UnstableApi
import androidx.navigation.compose.currentBackStackEntryAsState
import com.unshoo.pixelmusic.presentation.viewmodel.PlayerViewModel
import com.unshoo.pixelmusic.presentation.navigation.isMainRootRoute


@OptIn(UnstableApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ScreenWrapper(
    navController: androidx.navigation.NavController,
    playerViewModel: PlayerViewModel,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val lifecycleOwner = LocalLifecycleOwner.current

    // Lifecycle State — initialized from the entry's real state; previously the
    // initial value was hardcoded to false and then "fixed" by writing
    // `isResumed = true` in the middle of composition, which is undefined
    // behavior (a state write during the composition pass).
    var isResumed by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isResumed = true
            } else if (event == Lifecycle.Event.ON_PAUSE) {
                isResumed = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Visible entries is the public Navigation API designed for transition-aware stacking.
    // It stays stable while entries are entering / exiting, unlike the restricted currentBackStack.
    val visibleEntries by navController.visibleEntries.collectAsStateWithLifecycle()
    val myEntry = lifecycleOwner as? androidx.navigation.NavBackStackEntry
    val myIndex = visibleEntries.indexOfFirst { it.id == myEntry?.id }
    val topIndex = visibleEntries.indexOfLast {
        it.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
    }

    // currentBackStackEntry updates synchronously with navigate()/popBackStack(), so it
    // identifies the destination the user is moving TO. The incoming screen during a pop
    // shares STARTED state with the outgoing one for a few frames; without this check the
    // dim overlay would flash onto the screen the user is navigating back to.
    val currentBackStackEntry by navController.currentBackStackEntryAsState()
    val isNavigationTarget = myEntry != null && currentBackStackEntry?.id == myEntry.id
    val myRoute = myEntry?.destination?.route
    val isMainRootScreen = isMainRootRoute(myRoute)
    val hasVisibleNonMainRootScreen = visibleEntries.any { entry ->
        entry.destination.route?.let { route -> !isMainRootRoute(route) } == true
    }
    val shouldRunDepthEffects = !isMainRootScreen || hasVisibleNonMainRootScreen

    // ── INPUT ROUTING (hit-testing) FIX ───────────────────────────────────────────
    // While a transition runs, Navigation-Compose keeps BOTH destinations composed:
    //  • push: the old screen sits underneath, partially visible (parallax).
    //  • pop : the popped screen stays ON TOP of the screen you returned to until
    //          its exit transition fully settles and the entry is disposed.
    // Compose hit-testing delivers a tap to the topmost subtree first, so during
    // that window a tap meant for, say, "Appearance" on the Settings list lands on
    // the still-alive popped screen's row at the same coordinates ("App Theme")
    // and navigates to the wrong screen. The zombie is often already fully faded,
    // which is why it looks like "the previous screen still receives touch events".
    //
    // Hard rule: an entry may receive input only while it is the current
    // navigation target (the screen the user is moving TO) or it is RESUMED
    // (settled on top). Everything else — a background screen under a push and a
    // zombie screen under a pop — gets a touch-eating overlay on top of its
    // content for exactly as long as it is not a valid touch target. No timers,
    // no guessing: the gate clears itself the frame the lifecycle/nav state flips,
    // unlike the previous TRANSITION_DURATION-delayed overlay hack.
    // ── INPUT ROUTING (hit-testing) FIX ───────────────────────────────────────────
    // Only block input if this entry is strictly in the background (covered by a
    // higher entry in the visible stack) and is NOT the navigation target.
    val isCurrentDestination = myEntry != null && (currentBackStackEntry?.id == myEntry.id || currentBackStackEntry?.destination?.route == myRoute)
    val isInputBlocked = !isResumed && !isCurrentDestination && !isNavigationTarget && myEntry != null && myIndex != -1 && topIndex != -1 && myIndex < topIndex

    // Dim Logic:
    // If I am BACKGROUND (myIndex < topIndex) -> Dim.
    // If I am TOP (myIndex == topIndex) -> Clear.
    // If I am EXITING (myIndex > topIndex, effectively in front during pop) -> Clear.
    // If I am the navigation target (incoming during a pop) -> Clear.
    // Created entries are on their way out, so we keep them clear instead of dimming them for a frame.
    val shouldDim = remember(visibleEntries, myEntry, myIndex, topIndex, isNavigationTarget) {
        !isNavigationTarget &&
            myIndex != -1 &&
            topIndex != -1 &&
            myIndex < topIndex &&
            myEntry?.lifecycle?.currentState != Lifecycle.State.CREATED
    }

    // Draw-phase depth dim (matches Saurav): no per-frame RoundedCornerShape clip allocation
    // and zero recompositions while pushing/popping Settings or detail screens.
    val depthEasing = remember { CubicBezierEasing(0.25f, 0.1f, 0.25f, 1.0f) }
    val targetDim = if (shouldRunDepthEffects && shouldDim) 0.28f else 0f
    val dimAlphaState = animateFloatAsState(
        targetValue = targetDim,
        animationSpec = tween(durationMillis = 360, easing = depthEasing),
        label = "dimAlpha",
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Main tabs leave room for the navigation rail. Wide windows center single-column screens. The Box is always present (only its modifier
        // changes) so rotating doesn't reset the screen's remembered state.
        val windowLayout = LocalAppWindowLayout.current
        val contentModifier = when {
            windowLayout.useNavigationRail && isMainRootScreen ->
                Modifier.fillMaxSize().padding(start = windowLayout.navigationRailInset)
            windowLayout.windowWidth > LandscapeReadableContentWidth && isReadableWidthRoute(myRoute) ->
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxHeight()
                    .widthIn(max = LandscapeReadableContentWidth)
                    .fillMaxWidth()
            else -> Modifier.fillMaxSize()
        }
        val density = LocalDensity.current.density
        val motion = remember(myRoute, density) {
            when (myRoute) {
                Screen.Home.route, Screen.Explore.route, Screen.QuickPicksAll.route, Screen.Library.route -> FeedArtworkMotion(density)
                else -> null
            }
        }
        Box(modifier = if (motion == null) contentModifier else contentModifier.nestedScroll(motion)) {
            val tint = when (myRoute) {
                Screen.Home.route, Screen.Explore.route, Screen.QuickPicksAll.route -> {
                    val home = myRoute != Screen.Explore.route
                    if (LocalFeedColors.current?.enabled(home) == true &&
                        !com.unshoo.pixelmusic.ui.theme.LocalPerformanceModeEnabled.current
                    ) FeedTint.Blend else FeedTint.Disabled
                }
                else -> FeedTint.Default
            }
            CompositionLocalProvider(LocalFeedArtworkMotion provides motion, LocalFeedTint provides tint, content = content)
        }

        // Dim Layer Overlay
        // Always composed with alpha-driven visibility instead of a conditional node.
        // Conditionally adding/removing this Box when dimAlpha crosses 0 added a node to
        // the composition tree mid-transition and contributed to the outgoing-screen flash.
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val alpha = dimAlphaState.value
                    if (alpha > 0.005f) {
                        drawRect(color = Color.Black, alpha = alpha)
                    }
                }
        )

        // Input gate overlay (see comment above). As the topmost child of this
        // entry's subtree it consumes every pointer change on the Main pass, so the
        // screen's own clickables never see an unconsumed down event and can't
        // fire while this entry is leaving/covered. Because it only exists while
        // the entry is not a valid touch target, it also can never swallow the *next*
        // screen's taps once this entry is disposed.
        if (isInputBlocked) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                event.changes.forEach { it.consume() }
                            }
                        }
                    }
            )
        }
    }
}

/** Settings-style routes that read better as a centred column in landscape. */
private val readableWidthRoutePrefixes = listOf(
    "settings",
    "palette_style_settings",
    "experimental_settings",
    "customize_home",
    "blur_settings",
    "about",
    "licenses",
    "artist_settings",
    "delimiter_config",
    "word_delimiter_config",
    "filter_keywords_config",
    "device_capabilities",
    "smart_storage",
    "cloud_downloads",
    "nav_bar_corner_radius",
)

private fun isReadableWidthRoute(route: String?): Boolean {
    if (route == null) return false
    val base = route.substringBefore('/').substringBefore('?')
    return readableWidthRoutePrefixes.any { base == it || base.startsWith(it + "_") }
}
