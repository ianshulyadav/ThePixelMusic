package com.unshoo.pixelmusic.presentation.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private val TabSmoothMorphEasing = CubicBezierEasing(0.32f, 0f, 0.18f, 1f)
private val TabColorAnimSpec = tween<Color>(durationMillis = 200, easing = TabSmoothMorphEasing)

private val LibraryTabRowEdgePadding = 12.dp
private val LibraryTabOuterPadding = 4.dp
private val LibraryTabPillHeight = 48.dp
private val LibraryTabSlotHeight = LibraryTabPillHeight + LibraryTabOuterPadding * 2
private val LibraryTabMinSlotWidth = 90.dp
private val LibraryTabLabelHorizontalPadding = 16.dp
private val LibraryCapsuleMaxSquash = 2.0.dp
private val LibraryCapsuleMaxBloom = 1.0.dp
private val LibraryCapsuleMaxCornerMorph = 0.dp

internal const val LIBRARY_CAPSULE_DRAG_STRETCH = 0.26f

// Cohesive calm-bouncy springs matched to HorizontalPager's stiffness (~400f):
// leading edge reaches softly ahead with ~4% cushion overshoot while the trailing edge follows
// smoothly close behind so the capsule stays compact, pill-shaped, and in sync with page motion.
private val CapsuleLeadSpring = spring<Float>(
    dampingRatio = 0.72f,
    stiffness = 480f,
)
private val CapsuleTrailSpring = spring<Float>(
    dampingRatio = 0.78f,
    stiffness = 360f,
)
private val CapsuleDragSpring = spring<Float>(
    dampingRatio = 0.86f,
    stiffness = 1100f,
)
private val TabRowScrollAnimSpec = spring<Float>(
    dampingRatio = 0.86f,
    stiffness = 380f,
)

internal fun libraryPillBaseAlpha(slot: CapsuleBounds, left: Float, right: Float): Float {
    val overlap = (min(slot.right, max(left, right)) - max(slot.left, min(left, right))).coerceAtLeast(0f)
    val coverage = overlap / slot.width.coerceAtLeast(1f)
    return ((0.85f - coverage) / 0.35f).coerceIn(0f, 1f)
}

internal data class CapsuleBounds(
    val left: Float,
    val right: Float,
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val center: Float get() = (left + right) * 0.5f
}

internal data class CapsuleTransform(
    val verticalInsetPx: Float,
    val cornerRadiusPx: Float,
)

private class TabBoundsRegistry(count: Int) {
    val left = FloatArray(count)
    val right = FloatArray(count)
    var pillTop by mutableFloatStateOf(0f)
    var pillBottom by mutableFloatStateOf(0f)
    var rowWidth by mutableFloatStateOf(0f)
    var version by mutableIntStateOf(0)
    private val measured = BooleanArray(count)

    val isReady: Boolean
        get() = measured.isNotEmpty() && measured.all { it } && pillBottom > pillTop

    fun update(index: Int, newLeft: Float, newRight: Float, newTop: Float, newBottom: Float) {
        if (index !in measured.indices) return
        val changed = !measured[index] ||
            abs(left[index] - newLeft) > 0.5f ||
            abs(right[index] - newRight) > 0.5f ||
            abs(pillTop - newTop) > 0.5f ||
            abs(pillBottom - newBottom) > 0.5f
        if (!changed) return
        left[index] = newLeft
        right[index] = newRight
        pillTop = newTop
        pillBottom = newBottom
        measured[index] = true
        version++
    }

    fun boundsAt(index: Int): CapsuleBounds? {
        if (index !in measured.indices || !measured[index]) return null
        return CapsuleBounds(left[index], right[index])
    }

    fun allBounds(): List<CapsuleBounds>? {
        if (!isReady) return null
        return List(measured.size) { CapsuleBounds(left[it], right[it]) }
    }

    fun interpolateRestWidthAt(centerX: Float): Float {
        val count = measured.size
        if (count == 0) return 0f
        if (count == 1) return (right[0] - left[0]).coerceAtLeast(0f)
        val firstCenter = (left[0] + right[0]) * 0.5f
        val lastCenter = (left[count - 1] + right[count - 1]) * 0.5f
        val ascending = lastCenter >= firstCenter
        if (ascending) {
            if (centerX <= firstCenter) return (right[0] - left[0]).coerceAtLeast(0f)
            if (centerX >= lastCenter) return (right[count - 1] - left[count - 1]).coerceAtLeast(0f)
        } else {
            if (centerX >= firstCenter) return (right[0] - left[0]).coerceAtLeast(0f)
            if (centerX <= lastCenter) return (right[count - 1] - left[count - 1]).coerceAtLeast(0f)
        }
        for (i in 0 until count - 1) {
            val aCenter = (left[i] + right[i]) * 0.5f
            val bCenter = (left[i + 1] + right[i + 1]) * 0.5f
            val low = min(aCenter, bCenter)
            val high = max(aCenter, bCenter)
            if (centerX in low..high) {
                val span = abs(bCenter - aCenter).coerceAtLeast(1f)
                val f = (abs(centerX - aCenter) / span).coerceIn(0f, 1f)
                val aWidth = (right[i] - left[i]).coerceAtLeast(0f)
                val bWidth = (right[i + 1] - left[i + 1]).coerceAtLeast(0f)
                return lerpFloat(aWidth, bWidth, f)
            }
        }
        return (right[count - 1] - left[count - 1]).coerceAtLeast(0f)
    }
}

private data class CapsuleMotionTarget(
    val left: Float,
    val right: Float,
    val targetIndex: Int,
    val dragging: Boolean,
)

@Composable
internal fun LibraryTabRow(
    labels: List<String>,
    pagerState: PagerState,
    dragging: Boolean,
    tapTargetIndex: Int?,
    reducedMotion: Boolean,
    onTabSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    trailingContent: @Composable () -> Unit = {},
) {
    if (labels.isEmpty()) return
    val tabCount = labels.size
    val scheme = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val labelStyle = MaterialTheme.typography.labelLarge
    val scrollState = rememberScrollState()
    val registry = remember(tabCount) { TabBoundsRegistry(tabCount) }

    val leftAnim = remember(tabCount) { Animatable(0f) }
    val rightAnim = remember(tabCount) { Animatable(0f) }
    var hasInitialized by remember(tabCount) { mutableStateOf(false) }
    var viewportWidthPx by remember { mutableFloatStateOf(0f) }
    var lastScrolledIndex by remember(tabCount) { mutableIntStateOf(-1) }

    val pillPaddingPx = with(density) { LibraryTabOuterPadding.toPx() }
    val maxSquashPx = with(density) { LibraryCapsuleMaxSquash.toPx() }
    val maxBloomPx = with(density) { LibraryCapsuleMaxBloom.toPx() }
    val maxCornerMorphPx = with(density) { LibraryCapsuleMaxCornerMorph.toPx() }
    val capsulePath = remember { Path() }

    val currentDragging by rememberUpdatedState(dragging)
    val currentTapTarget by rememberUpdatedState(tapTargetIndex)

    val highlighted = libraryHighlightIndex(
        current = pagerState.currentPage.coerceIn(0, tabCount - 1),
        target = pagerState.targetPage.coerceIn(0, tabCount - 1),
        dragging = dragging,
        tapTarget = tapTargetIndex,
    ).coerceIn(0, tabCount - 1)

    LaunchedEffect(pagerState, registry, tabCount, reducedMotion) {
        var leftJob: Job? = null
        var rightJob: Job? = null
        var lastGoalLeft = Float.NaN
        var lastGoalRight = Float.NaN
        var lastDragging = false

        snapshotFlow {
            // Observe layout updates when pill widths/positions change (rotation, font scale, tab reorder).
            val layoutVersion = registry.version
            if (layoutVersion == 0 || !registry.isReady) return@snapshotFlow null
            val activeTapTarget = currentTapTarget
            val activeDragging = currentDragging && activeTapTarget == null
            val destIndex = (activeTapTarget ?: pagerState.targetPage).coerceIn(0, tabCount - 1)
            val goal = if (activeDragging) {
                val all = registry.allBounds() ?: return@snapshotFlow null
                val rawPage = (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                    .coerceIn(0f, (tabCount - 1).toFloat())
                computeLibraryCapsuleGoal(rawPage, all)
            } else {
                registry.boundsAt(destIndex)
            } ?: return@snapshotFlow null
            CapsuleMotionTarget(
                left = goal.left,
                right = goal.right,
                targetIndex = destIndex,
                dragging = activeDragging,
            )
        }
            .distinctUntilChanged()
            .collect { target ->
                if (target == null) return@collect
                val goalChanged = lastGoalLeft.isNaN() ||
                    abs(target.left - lastGoalLeft) > 0.5f ||
                    abs(target.right - lastGoalRight) > 0.5f ||
                    target.dragging != lastDragging

                if (!hasInitialized || reducedMotion) {
                    leftJob?.cancel()
                    rightJob?.cancel()
                    leftAnim.snapTo(target.left)
                    rightAnim.snapTo(target.right)
                    hasInitialized = true
                    lastGoalLeft = target.left
                    lastGoalRight = target.right
                    lastDragging = target.dragging
                    return@collect
                }
                if (!goalChanged) return@collect

                lastGoalLeft = target.left
                lastGoalRight = target.right
                lastDragging = target.dragging

                leftJob?.cancel()
                rightJob?.cancel()
                if (target.dragging) {
                    leftJob = launch { leftAnim.animateTo(target.left, CapsuleDragSpring) }
                    rightJob = launch { rightAnim.animateTo(target.right, CapsuleDragSpring) }
                } else {
                    val currentCenter = (leftAnim.value + rightAnim.value) * 0.5f
                    val goalCenter = (target.left + target.right) * 0.5f
                    val movingRight = goalCenter >= currentCenter
                    val leftSpec = if (movingRight) CapsuleTrailSpring else CapsuleLeadSpring
                    val rightSpec = if (movingRight) CapsuleLeadSpring else CapsuleTrailSpring
                    leftJob = launch { leftAnim.animateTo(target.left, leftSpec) }
                    rightJob = launch { rightAnim.animateTo(target.right, rightSpec) }
                }
            }
    }

    // Keep the sliding capsule comfortably centered in the scrollable strip using matching spring physics.
    LaunchedEffect(pagerState, registry, tabCount, reducedMotion, isRtl) {
        var scrollJob: Job? = null
        snapshotFlow {
            val layoutVersion = registry.version
            if (layoutVersion == 0 || !registry.isReady || viewportWidthPx <= 0f || registry.rowWidth <= 0f) {
                return@snapshotFlow null
            }
            val activeTapTarget = currentTapTarget
            val activeDragging = currentDragging && activeTapTarget == null
            val targetIndex = (activeTapTarget ?: pagerState.targetPage).coerceIn(0, tabCount - 1)
            val center = if (activeDragging) {
                val all = registry.allBounds() ?: return@snapshotFlow null
                val rawPage = (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                    .coerceIn(0f, (tabCount - 1).toFloat())
                computeLibraryCapsuleGoal(rawPage, all)?.center ?: return@snapshotFlow null
            } else {
                registry.boundsAt(targetIndex)?.center ?: return@snapshotFlow null
            }
            val maxScroll = (registry.rowWidth - viewportWidthPx).coerceAtLeast(0f)
            val desired = computeLibraryTabScrollOffset(
                capsuleCenterX = center,
                viewportWidthPx = viewportWidthPx,
                contentWidthPx = registry.rowWidth,
                isRtl = isRtl,
            ).coerceIn(0f, maxScroll).roundToInt()
            Triple(desired, targetIndex, activeDragging)
        }
            .distinctUntilChanged()
            .collect { data ->
                if (data == null) return@collect
                val (desiredScroll, targetIndex, activeDragging) = data
                val isInitial = lastScrolledIndex == -1
                val indexChanged = targetIndex != lastScrolledIndex
                if (!isInitial && !activeDragging && !indexChanged) return@collect
                lastScrolledIndex = targetIndex
                scrollJob?.cancel()
                scrollJob = launch {
                    if (isInitial || activeDragging || reducedMotion) {
                        scrollState.scrollTo(desiredScroll)
                    } else {
                        scrollState.animateScrollTo(desiredScroll, TabRowScrollAnimSpec)
                    }
                }
            }
    }

    Box(
        modifier = modifier
            .onPlaced { coords ->
                viewportWidthPx = coords.size.width.toFloat()
            }
            .horizontalScroll(scrollState),
    ) {
        // Layer 1: Base pills + interactive targets + trailing action (Edit).
        Row(
            modifier = Modifier.onPlaced { coords ->
                val w = coords.size.width.toFloat()
                if (abs(registry.rowWidth - w) > 0.5f) {
                    registry.rowWidth = w
                    registry.version++
                }
            },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(Modifier.width(LibraryTabRowEdgePadding))
            labels.forEachIndexed { index, label ->
                val interactionSource = remember(index) { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .widthIn(min = LibraryTabMinSlotWidth)
                        .height(LibraryTabSlotHeight)
                        .onPlaced { coords ->
                            val pos = coords.positionInParent()
                            registry.update(
                                index = index,
                                newLeft = pos.x + pillPaddingPx,
                                newRight = pos.x + coords.size.width - pillPaddingPx,
                                newTop = pos.y + pillPaddingPx,
                                newBottom = pos.y + coords.size.height - pillPaddingPx,
                            )
                        }
                        .padding(LibraryTabOuterPadding)
                        .clip(CircleShape)
                        .drawBehind {
                            // Fade out the fixed base before the moving pill squashes or overshoots.
                            val slot = registry.boundsAt(index)
                            val alpha = if (hasInitialized && slot != null) {
                                libraryPillBaseAlpha(slot, leftAnim.value, rightAnim.value)
                            } else if (index == highlighted) 0f else 1f
                            if (alpha > 0f) drawRect(scheme.surface, alpha = alpha)
                        }
                        .selectable(
                            selected = index == highlighted,
                            interactionSource = interactionSource,
                            indication = null,
                            role = Role.Tab,
                        ) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onTabSelected(index)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        modifier = Modifier.padding(horizontal = LibraryTabLabelHorizontalPadding),
                        color = scheme.onSurface,
                        style = labelStyle,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
            trailingContent()
            Spacer(Modifier.width(LibraryTabRowEdgePadding))
        }

        // Layer 2: Single traveling primary capsule with clipped contrasting labels so text swaps
        // cleanly along the pill edge with full rounded capsule ends at every frame.
        Row(
            modifier = Modifier
                .matchParentSize()
                .clearAndSetSemantics {}
                .drawWithContent {
                    if (registry.version == 0 || !registry.isReady) return@drawWithContent
                    val rawLeft: Float
                    val rawRight: Float
                    if (hasInitialized) {
                        rawLeft = leftAnim.value
                        rawRight = rightAnim.value
                    } else {
                        val fallback = registry.boundsAt(highlighted) ?: return@drawWithContent
                        rawLeft = fallback.left
                        rawRight = fallback.right
                    }
                    val baseTop = registry.pillTop
                    val baseBottom = registry.pillBottom
                    val baseHeight = (baseBottom - baseTop).coerceAtLeast(1f)
                    val orderedLeft = min(rawLeft, rawRight)
                    val orderedRight = max(rawLeft, rawRight)
                    val centerX = (orderedLeft + orderedRight) * 0.5f
                    val liveWidth = (orderedRight - orderedLeft).coerceAtLeast(baseHeight)
                    val drawLeft = centerX - liveWidth * 0.5f
                    val drawRight = centerX + liveWidth * 0.5f
                    val restWidth = registry.interpolateRestWidthAt(centerX)
                    val transform = computeLibraryCapsuleTransform(
                        liveWidthPx = liveWidth,
                        restWidthPx = restWidth,
                        baseHeightPx = baseHeight,
                        maxSquashPx = maxSquashPx,
                        maxBloomPx = maxBloomPx,
                        maxCornerMorphPx = maxCornerMorphPx,
                        reducedMotion = reducedMotion,
                    )
                    val top = baseTop + transform.verticalInsetPx
                    val bottom = baseBottom - transform.verticalInsetPx
                    val radius = CornerRadius(transform.cornerRadiusPx, transform.cornerRadiusPx)
                    capsulePath.reset()
                    capsulePath.addRoundRect(
                        RoundRect(
                            left = drawLeft,
                            top = top,
                            right = drawRight,
                            bottom = bottom,
                            cornerRadius = radius,
                        )
                    )
                    clipPath(capsulePath) {
                        drawRect(scheme.primary)
                        this@drawWithContent.drawContent()
                    }
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(Modifier.width(LibraryTabRowEdgePadding))
            labels.forEach { label ->
                Box(
                    modifier = Modifier
                        .widthIn(min = LibraryTabMinSlotWidth)
                        .height(LibraryTabSlotHeight)
                        .padding(LibraryTabOuterPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        modifier = Modifier.padding(horizontal = LibraryTabLabelHorizontalPadding),
                        color = scheme.onPrimary,
                        style = labelStyle,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

internal fun computeLibraryCapsuleGoal(
    pagePosition: Float,
    tabBounds: List<CapsuleBounds>,
    stretchFactor: Float = LIBRARY_CAPSULE_DRAG_STRETCH,
): CapsuleBounds? {
    if (tabBounds.isEmpty()) return null
    val maxIndex = tabBounds.lastIndex
    val clamped = pagePosition.coerceIn(0f, maxIndex.toFloat())
    val fromIndex = floor(clamped).toInt().coerceIn(0, maxIndex)
    val toIndex = (fromIndex + 1).coerceAtMost(maxIndex)
    if (fromIndex == toIndex) return tabBounds[fromIndex]

    val from = tabBounds[fromIndex]
    val to = tabBounds[toIndex]
    val t = (clamped - fromIndex).coerceIn(0f, 1f)
    // Smooth C1 bridge: leading edge eases ahead while trailing edge follows softly,
    // working symmetrically for both forward and reverse swipes in LTR and RTL.
    val arch = t * (1f - t)
    val isMovingRight = to.center >= from.center
    val leftT = (if (isMovingRight) t - stretchFactor * arch else t + stretchFactor * arch).coerceIn(0f, 1f)
    val rightT = (if (isMovingRight) t + stretchFactor * arch else t - stretchFactor * arch).coerceIn(0f, 1f)
    val left = lerpFloat(from.left, to.left, leftT)
    val right = lerpFloat(from.right, to.right, rightT)
    return CapsuleBounds(left = min(left, right), right = max(left, right))
}

internal fun computeLibraryCapsuleTransform(
    liveWidthPx: Float,
    restWidthPx: Float,
    baseHeightPx: Float,
    maxSquashPx: Float,
    maxBloomPx: Float,
    maxCornerMorphPx: Float,
    reducedMotion: Boolean,
): CapsuleTransform {
    val safeHeight = baseHeightPx.coerceAtLeast(1f)
    if (reducedMotion || restWidthPx <= 0f) {
        return CapsuleTransform(
            verticalInsetPx = 0f,
            cornerRadiusPx = safeHeight * 0.5f,
        )
    }
    val stretchRatio = (liveWidthPx - restWidthPx) / restWidthPx
    val verticalInsetPx = if (stretchRatio >= 0f) {
        maxSquashPx * (stretchRatio / 0.30f).coerceIn(0f, 1f)
    } else {
        -maxBloomPx * (-stretchRatio / 0.12f).coerceIn(0f, 1f)
    }
    val drawnHeight = (safeHeight - 2f * verticalInsetPx).coerceAtLeast(1f)
    val morphFraction = if (stretchRatio >= 0f) (stretchRatio / 0.30f).coerceIn(0f, 1f) else 0f
    val cornerRadiusPx = (drawnHeight * 0.5f - maxCornerMorphPx * morphFraction)
        .coerceIn(drawnHeight * 0.32f, drawnHeight * 0.5f)
    return CapsuleTransform(
        verticalInsetPx = verticalInsetPx,
        cornerRadiusPx = cornerRadiusPx,
    )
}

internal fun computeLibraryTabScrollOffset(
    capsuleCenterX: Float,
    viewportWidthPx: Float,
    contentWidthPx: Float,
    isRtl: Boolean,
): Float {
    val halfViewport = viewportWidthPx * 0.5f
    return if (isRtl) {
        contentWidthPx - capsuleCenterX - halfViewport
    } else {
        capsuleCenterX - halfViewport
    }
}

private fun lerpFloat(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction

internal fun libraryHighlightIndex(
    current: Int,
    target: Int,
    dragging: Boolean,
    tapTarget: Int? = null,
): Int = when {
    dragging -> current
    tapTarget != null -> tapTarget
    else -> target
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TabAnimation(
    modifier: Modifier = Modifier,
    index: Int,
    selectedColor: Color = MaterialTheme.colorScheme.primary,
    onSelectedColor: Color = MaterialTheme.colorScheme.onPrimary,
    unselectedColor: Color = MaterialTheme.colorScheme.surface,
    onUnselectedColor: Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
    title: String,
    selectedIndex: Int,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    val hapticFeedback = LocalHapticFeedback.current
    val isSelected = index == selectedIndex

    val backgroundColorState = animateColorAsState(
        targetValue = if (isSelected) selectedColor else unselectedColor,
        animationSpec = TabColorAnimSpec,
        label = "Tab Background Color",
    )
    val contentColor by animateColorAsState(
        targetValue = if (isSelected) onSelectedColor else onUnselectedColor,
        animationSpec = TabColorAnimSpec,
        label = "Tab Content Color",
    )
    val onTabClick = remember(hapticFeedback, onClick) {
        {
            hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        }
    }

    CompositionLocalProvider(LocalRippleConfiguration provides null) {
        Tab(
            modifier = modifier
                .padding(all = 4.dp)
                .clip(CircleShape)
                .drawBehind { drawRect(backgroundColorState.value) },
            selected = isSelected,
            text = content,
            onClick = onTabClick,
            selectedContentColor = contentColor,
            unselectedContentColor = contentColor,
        )
    }
}
