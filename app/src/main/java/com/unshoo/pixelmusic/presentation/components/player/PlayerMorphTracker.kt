package com.unshoo.pixelmusic.presentation.components.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp

/**
 * Exact Mini Player geometry constants matching UnifiedPlayerSheetShared.kt:
 * MiniPlayerHeight = 64.dp, padding(start = 10.dp, end = 12.dp, top = 8.dp, bottom = 8.dp)
 */
internal object MiniPlayerMorphMetrics {
    val ArtSize: Dp = 44.dp
    val ArtLeft: Dp = 10.dp
    val ArtTop: Dp = 10.dp
    val SongInfoLeft: Dp = 66.dp
    val SongInfoTop: Dp = 14.dp
    val ButtonSize: Dp = 36.dp
    val ButtonTop: Dp = 14.dp
    val EndPadding: Dp = 12.dp
    val ButtonGap: Dp = 8.dp
    val IconSize: Dp = 22.dp
    val ButtonCorner: Dp = ButtonSize / 2
}

internal data class MiniPlayerMorphColors(
    val playContainer: Color,
    val playContent: Color,
    val skipContainer: Color,
    val skipContent: Color
)

internal val LocalMiniPlayerMorphColors = staticCompositionLocalOf<MiniPlayerMorphColors?> { null }

/**
 * Live window/root bounds of the collapsed Expressive inline mini player so the full player's
 * shared-element morph flies art, title/artist, and buttons directly to/from the inline dock.
 * Plain mutable holder (zero Snapshot writes during layout/draw) for 120 fps motion.
 */
@Stable
internal class InlineDockMorphSource {
    var isActive: Boolean = false
    var compactMode: Boolean = false
    var pillRect: Rect = Rect.Zero
    var artRect: Rect = Rect.Zero
    var songInfoRect: Rect = Rect.Zero
    var prevRect: Rect = Rect.Zero
    var playRect: Rect = Rect.Zero
    var nextRect: Rect = Rect.Zero
    var playIconSizePx: Float = 0f
    var skipIconSizePx: Float = 0f
    var hasPill: Boolean = false
    var hasArt: Boolean = false
    var hasSongInfo: Boolean = false
    var hasPrev: Boolean = false
    var hasPlay: Boolean = false
    var hasNext: Boolean = false
    var playContainerColor: Color = Color.Unspecified
    var playContentColor: Color = Color.Unspecified
    var skipContainerColor: Color = Color.Unspecified
    var skipContentColor: Color = Color.Unspecified
    var pillContainerColor: Color = Color.Unspecified
    var dragHandler: com.unshoo.pixelmusic.presentation.components.scoped.SheetVerticalDragGestureHandler? = null
}

internal val LocalInlineDockMorphSource = staticCompositionLocalOf<InlineDockMorphSource?> { null }

internal enum class MiniTransportSlot { PREVIOUS, PLAY_PAUSE, NEXT }

/**
 * Non-state holder for the FullPlayer root LayoutCoordinates and dimensions.
 * Avoids Snapshot writes during layout and captures untransformed coordinates outside graphicsLayer.
 */
internal class LayoutCoordsHolder {
    var coords: LayoutCoordinates? = null
    var widthPx: Float = 0f
    var heightPx: Float = 0f
    var originInRoot: Offset = Offset.Zero
}

internal class MorphElementBounds(
    var offset: Offset = Offset.Zero,
    var size: IntSize = IntSize.Zero,
    var hasBounds: Boolean = false
)

internal fun Modifier.captureRootCoords(holder: LayoutCoordsHolder): Modifier =
    this.layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        layout(placeable.width, placeable.height) {
            holder.coords = coordinates
            holder.widthPx = placeable.width.toFloat()
            holder.heightPx = placeable.height.toFloat()
            coordinates?.let {
                if (it.isAttached) holder.originInRoot = it.positionInRoot()
            }
            placeable.place(0, 0)
        }
    }

internal fun Modifier.captureUntransformedBounds(
    rootHolder: LayoutCoordsHolder?,
    bounds: MorphElementBounds
): Modifier =
    this.layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        layout(placeable.width, placeable.height) {
            val childCoords = coordinates
            val rootCoords = rootHolder?.coords
            if (childCoords != null && rootCoords != null && childCoords.isAttached && rootCoords.isAttached) {
                bounds.offset = rootCoords.localPositionOf(childCoords, Offset.Zero)
                bounds.size = IntSize(placeable.width, placeable.height)
                bounds.hasBounds = true
            }
            placeable.place(0, 0)
        }
    }

internal data class ArtworkMorphSample(
    val rawFraction: Float,
    val sizeT: Float,
    val posT: Float,
    val nonArtAlpha: Float
)

/**
 * Stateless monotonic smooth morph curve driven directly in graphicsLayer (draw phase).
 * Mirrors Test's ArtworkMorphTracker so drag reversals never hitch and non-morphing chrome
 * fades cleanly while art, title/artist, and transport buttons stay fully opaque in flight.
 */
internal class ArtworkMorphTracker {
    /** Shared untransformed bounds of the full-player artwork so title morphing always clears it. */
    val artBounds = MorphElementBounds()
    var inlineDockSource: InlineDockMorphSource? = null
    var rootCoordsHolder: LayoutCoordsHolder? = null

    private fun activeInlineSource(): InlineDockMorphSource? = inlineDockSource?.takeIf { it.isActive }

    fun resolveMiniArtRect(defaultLeftPx: Float, defaultTopPx: Float, defaultSizePx: Float): Rect {
        val inlineSrc = activeInlineSource()
        if (inlineSrc != null && inlineSrc.hasArt) {
            val origin = rootCoordsHolder?.originInRoot ?: Offset.Zero
            return inlineSrc.artRect.translate(-origin.x, -origin.y)
        }
        return Rect(defaultLeftPx, defaultTopPx, defaultLeftPx + defaultSizePx, defaultTopPx + defaultSizePx)
    }

    fun evaluate(rawFraction: Float): ArtworkMorphSample {
        val f = rawFraction.coerceIn(0f, 1f)
        val smooth = f * f * (3f - 2f * f)
        // Keep size and position curves synchronized so open and close feel fluid and unified.
        val sizeT = lerp(f, smooth, 0.30f).coerceIn(0f, 1f)
        val posT = lerp(f, smooth, 0.25f).coerceIn(0f, 1f)
        // Fade non-morphing chrome (top bar, heart, seek bar, timestamps, bottom toolbar)
        // over f = 0.68..1.00 so it clears before the shrinking card clips edges or meets the title.
        val rawNonArt = ((f - 0.68f) / 0.32f).coerceIn(0f, 1f)
        val nonArtAlpha = rawNonArt * rawNonArt * (3f - 2f * rawNonArt)
        return ArtworkMorphSample(
            rawFraction = f,
            sizeT = sizeT,
            posT = posT,
            nonArtAlpha = nonArtAlpha
        )
    }

    /**
     * Live bottom Y edge of the morphing artwork in FullPlayer root coordinates,
     * used to keep the title/artist strictly below the expanding artwork at every frame.
     */
    fun currentArtBottomPx(
        s: ArtworkMorphSample,
        miniArtTopPx: Float,
        miniArtSizePx: Float
    ): Float? {
        if (!artBounds.hasBounds || artBounds.size.height <= 0) return null
        val curTop = lerp(miniArtTopPx, artBounds.offset.y, s.posT)
        val curH = lerp(miniArtSizePx, artBounds.size.height.toFloat(), s.sizeT)
        return curTop + curH
    }

    /**
     * Applies a collision-free title/artist morph directly in graphicsLayer:
     * - f in [0.00, 0.04]: cleanly fades out at MiniPlayer's slot before artwork reaches x = 66.dp.
     * - f in (0.04, 0.16): invisible while expanding artwork sweeps past the mini title slot.
     * - f in [0.16, 1.00): emerges flush-left strictly below the live artwork bottom edge and settles smoothly.
     */
    fun applyTitleMorph(
        scope: GraphicsLayerScope,
        fraction: Float,
        titleBounds: MorphElementBounds,
        miniSongInfoLeftPx: Float,
        miniSongInfoTopPx: Float,
        miniArtTopPx: Float,
        miniArtSizePx: Float,
        artGapPx: Float,
        miniScale: Float
    ) {
        val s = evaluate(fraction)
        if (s.rawFraction >= 0.999f) {
            scope.transformOrigin = TransformOrigin.Center
            scope.scaleX = 1f
            scope.scaleY = 1f
            scope.translationX = 0f
            scope.translationY = 0f
            scope.alpha = 1f
            return
        }
        val inlineSrc = activeInlineSource()
        val origin = rootCoordsHolder?.originInRoot ?: Offset.Zero
        val hasMiniTitle = inlineSrc == null || inlineSrc.hasSongInfo
        val startInfoLeft = if (inlineSrc != null && inlineSrc.hasSongInfo) inlineSrc.songInfoRect.left - origin.x else miniSongInfoLeftPx
        val startInfoTop = if (inlineSrc != null && inlineSrc.hasSongInfo) inlineSrc.songInfoRect.top - origin.y else miniSongInfoTopPx
        val startArtTop = if (inlineSrc != null && inlineSrc.hasArt) inlineSrc.artRect.top - origin.y else miniArtTopPx
        val startArtSize = if (inlineSrc != null && inlineSrc.hasArt) inlineSrc.artRect.height else miniArtSizePx
        val startScale = if (inlineSrc != null && inlineSrc.compactMode) 0.50f else miniScale
        val destX = titleBounds.offset.x
        val destY = titleBounds.offset.y
        if (!hasMiniTitle) {
            // Non-compact inline dock has no title/artist text: fade cleanly in place (zero
            // downward translation into the seekbar) only after the flying artwork clears destY.
            val emerge = ((s.rawFraction - 0.72f) / 0.24f).coerceIn(0f, 1f)
            val smoothEmerge = emerge * emerge * (3f - 2f * emerge)
            val artBottom = currentArtBottomPx(s, startArtTop, startArtSize)
            val clearAlpha = if (artBottom != null && s.rawFraction < 0.95f) {
                val clearance = ((destY - artBottom) / artGapPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
                clearance * clearance * (3f - 2f * clearance)
            } else {
                1f
            }
            val finalAlpha = smoothEmerge * clearAlpha
            val scale = lerp(0.95f, 1f, finalAlpha)
            scope.transformOrigin = TransformOrigin(0f, 0.5f)
            scope.scaleX = scale
            scope.scaleY = scale
            scope.translationX = 0f
            scope.translationY = 0f
            scope.alpha = finalAlpha
            return
        }
        if (s.rawFraction <= 0.04f) {
            scope.transformOrigin = TransformOrigin(0f, 0f)
            scope.scaleX = startScale
            scope.scaleY = startScale
            scope.translationX = startInfoLeft - destX
            scope.translationY = startInfoTop - destY
            scope.alpha = 1f - (s.rawFraction / 0.04f)
            return
        }
        if (s.rawFraction < 0.16f) {
            scope.transformOrigin = TransformOrigin(0f, 0f)
            scope.scaleX = 0.86f
            scope.scaleY = 0.86f
            scope.translationX = 0f
            scope.translationY = 0f
            scope.alpha = 0f
            return
        }
        val emerge = ((s.rawFraction - 0.16f) / 0.24f).coerceIn(0f, 1f)
        val smoothEmerge = emerge * emerge * (3f - 2f * emerge)
        val scale = lerp(0.86f, 1f, smoothEmerge)
        val rawY = lerp(startInfoTop, destY, s.posT)
        val artBottom = currentArtBottomPx(s, startArtTop, startArtSize)
        val targetY = if (artBottom != null && s.rawFraction < 0.95f) maxOf(rawY, artBottom + artGapPx) else rawY
        scope.transformOrigin = TransformOrigin(0f, 0f)
        scope.scaleX = scale
        scope.scaleY = scale
        scope.translationX = 0f
        scope.translationY = targetY - destY
        scope.alpha = smoothEmerge
    }
}

/**
 * Hardware-backed Outline.Rounded shape whose rx/ry compensate for non-uniform scaleX/scaleY
 * so morphing pill corners stay circular throughout the transition (zero SW Path Mask).
 */
internal data class DynamicMorphRoundedShape(
    val rxPx: Float,
    val ryPx: Float
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val rx = rxPx.coerceIn(0f, size.width * 0.5f)
        val ry = ryPx.coerceIn(0f, size.height * 0.5f)
        return Outline.Rounded(
            RoundRect(Rect(0f, 0f, size.width, size.height), CornerRadius(rx, ry))
        )
    }
}

internal fun Modifier.morphTransportButton(
    slot: MiniTransportSlot,
    bounds: MorphElementBounds,
    morphTracker: ArtworkMorphTracker?,
    expansionFractionProvider: (() -> Float)?,
    rootCoordsHolder: LayoutCoordsHolder?,
    miniBtnSizePx: Float,
    miniBtnTopPx: Float,
    miniEndPadPx: Float,
    miniGapPx: Float,
    miniCornerDpProvider: () -> Dp,
    fullCornerDpProvider: () -> Dp,
    sourceColor: Color?,
    targetColor: Color,
    pressScaleProvider: () -> Float = { 1f },
    exactWidthProvider: ((Float) -> Float)? = null,
    exactLeftProvider: ((Float) -> Float)? = null
): Modifier = this
    .captureUntransformedBounds(rootCoordsHolder, bounds)
    .graphicsLayer {
        val fullCornerPx = fullCornerDpProvider().toPx().coerceAtMost(minOf(size.width, size.height) * 0.5f)
        if (morphTracker == null || expansionFractionProvider == null || !bounds.hasBounds || size.width <= 0f || size.height <= 0f) {
            val press = pressScaleProvider()
            transformOrigin = TransformOrigin.Center
            scaleX = press
            scaleY = press
            translationX = 0f
            translationY = 0f
            clip = true
            shape = DynamicMorphRoundedShape(fullCornerPx, fullCornerPx)
            return@graphicsLayer
        }

        val s = morphTracker.evaluate(expansionFractionProvider())
        if (s.rawFraction >= 0.999f) {
            val press = pressScaleProvider()
            transformOrigin = TransformOrigin.Center
            scaleX = press
            scaleY = press
            translationX = 0f
            translationY = 0f
            clip = true
            shape = DynamicMorphRoundedShape(fullCornerPx, fullCornerPx)
            return@graphicsLayer
        }

        val cw = rootCoordsHolder?.widthPx?.takeIf { it > 0f } ?: (size.width * 3f)
        val inlineSrc = morphTracker.inlineDockSource?.takeIf { it.isActive }
        val inlineRect = when (slot) {
            MiniTransportSlot.PREVIOUS -> inlineSrc?.takeIf { it.hasPrev }?.prevRect
            MiniTransportSlot.PLAY_PAUSE -> inlineSrc?.takeIf { it.hasPlay }?.playRect
            MiniTransportSlot.NEXT -> inlineSrc?.takeIf { it.hasNext }?.nextRect
        }?.let { r ->
            val origin = rootCoordsHolder?.originInRoot ?: Offset.Zero
            r.translate(-origin.x, -origin.y)
        }
        val miniNextLeftPx = (cw - miniEndPadPx - miniBtnSizePx).coerceAtLeast(0f)
        val miniPlayLeftPx = (miniNextLeftPx - miniGapPx - miniBtnSizePx).coerceAtLeast(0f)
        val miniPrevLeftPx = (miniPlayLeftPx - miniGapPx - miniBtnSizePx).coerceAtLeast(0f)
        val defaultMiniLeftPx = when (slot) {
            MiniTransportSlot.PREVIOUS -> miniPrevLeftPx
            MiniTransportSlot.PLAY_PAUSE -> miniPlayLeftPx
            MiniTransportSlot.NEXT -> miniNextLeftPx
        }
        val startW = inlineRect?.width ?: miniBtnSizePx
        val startH = inlineRect?.height ?: miniBtnSizePx
        val startLeft = inlineRect?.left ?: defaultMiniLeftPx
        val startTop = inlineRect?.top ?: miniBtnTopPx
        val destX = bounds.offset.x
        val destY = bounds.offset.y
        val targetW = exactWidthProvider?.invoke(size.width) ?: size.width
        val targetX = exactLeftProvider?.invoke(destX) ?: destX
        val curW = lerp(startW, targetW, s.sizeT)
        val curH = lerp(startH, size.height, s.sizeT)
        val sx = (curW / size.width).coerceAtLeast(0.01f)
        val sy = (curH / size.height).coerceAtLeast(0.01f)
        transformOrigin = TransformOrigin(0f, 0f)
        scaleX = sx
        scaleY = sy
        val clampedLeft = lerp(startLeft, targetX, s.posT).coerceIn(0f, (cw - curW).coerceAtLeast(0f))
        translationX = clampedLeft - destX
        translationY = lerp(startTop, destY, s.posT) - destY
        val miniCornerPx = if (inlineRect != null) {
            minOf(startW, startH) * 0.5f
        } else {
            miniCornerDpProvider().toPx().coerceAtMost(miniBtnSizePx * 0.5f)
        }
        val targetVisualR = lerp(miniCornerPx, fullCornerPx, s.sizeT)
        val rx = (targetVisualR / sx).coerceIn(0f, size.width * 0.5f)
        val ry = (targetVisualR / sy).coerceIn(0f, size.height * 0.5f)
        clip = true
        shape = DynamicMorphRoundedShape(rx, ry)
    }
    .drawBehind {
        val inlineSrc = morphTracker?.inlineDockSource?.takeIf { it.isActive }
        val resolvedSourceColor = when {
            inlineSrc != null && slot == MiniTransportSlot.PLAY_PAUSE && inlineSrc.playContainerColor != Color.Unspecified ->
                inlineSrc.playContainerColor
            inlineSrc != null && slot != MiniTransportSlot.PLAY_PAUSE && inlineSrc.skipContainerColor != Color.Unspecified ->
                inlineSrc.skipContainerColor
            else -> sourceColor
        }
        val color = if (
            morphTracker != null &&
            expansionFractionProvider != null &&
            resolvedSourceColor != null &&
            resolvedSourceColor != Color.Unspecified
        ) {
            val t = morphTracker.evaluate(expansionFractionProvider()).sizeT
            lerpColor(resolvedSourceColor, targetColor, t)
        } else {
            targetColor
        }
        drawRect(color)
    }

internal fun Modifier.morphTransportIcon(
    bounds: MorphElementBounds,
    morphTracker: ArtworkMorphTracker?,
    expansionFractionProvider: (() -> Float)?,
    miniBtnSizePx: Float,
    miniIconSizePx: Float,
    fullIconSize: Dp,
    exactWidthProvider: ((Float) -> Float)? = null,
    slot: MiniTransportSlot? = null,
): Modifier = this.graphicsLayer {
    val bw = bounds.size.width.toFloat()
    val bh = bounds.size.height.toFloat()
    if (morphTracker == null || expansionFractionProvider == null || bw <= 0f || bh <= 0f) {
        scaleX = 1f
        scaleY = 1f
        return@graphicsLayer
    }
    val s = morphTracker.evaluate(expansionFractionProvider())
    if (s.rawFraction >= 0.999f) {
        scaleX = 1f
        scaleY = 1f
        return@graphicsLayer
    }
    val inlineSrc = morphTracker.inlineDockSource?.takeIf { it.isActive }
    val resolvedStartW = when {
        inlineSrc != null && slot == MiniTransportSlot.PLAY_PAUSE && inlineSrc.hasPlay -> inlineSrc.playRect.width
        inlineSrc != null && slot == MiniTransportSlot.PREVIOUS && inlineSrc.hasPrev -> inlineSrc.prevRect.width
        inlineSrc != null && slot == MiniTransportSlot.NEXT && inlineSrc.hasNext -> inlineSrc.nextRect.width
        inlineSrc != null && inlineSrc.hasPlay -> inlineSrc.playRect.width
        else -> miniBtnSizePx
    }
    val resolvedStartH = when {
        inlineSrc != null && slot == MiniTransportSlot.PLAY_PAUSE && inlineSrc.hasPlay -> inlineSrc.playRect.height
        inlineSrc != null && slot == MiniTransportSlot.PREVIOUS && inlineSrc.hasPrev -> inlineSrc.prevRect.height
        inlineSrc != null && slot == MiniTransportSlot.NEXT && inlineSrc.hasNext -> inlineSrc.nextRect.height
        inlineSrc != null && inlineSrc.hasPlay -> inlineSrc.playRect.height
        else -> miniBtnSizePx
    }
    val resolvedStartIconPx = when {
        inlineSrc != null && slot == MiniTransportSlot.PLAY_PAUSE && inlineSrc.playIconSizePx > 0f -> inlineSrc.playIconSizePx
        inlineSrc != null && slot != MiniTransportSlot.PLAY_PAUSE && inlineSrc.skipIconSizePx > 0f -> inlineSrc.skipIconSizePx
        else -> miniIconSizePx
    }
    val targetW = exactWidthProvider?.invoke(bw) ?: bw
    val parentScaleX = lerp(resolvedStartW, targetW, s.sizeT) / bw
    val parentScaleY = lerp(resolvedStartH, bh, s.sizeT) / bh
    val fullIconPx = fullIconSize.toPx().coerceAtLeast(1f)
    val desiredScale = lerp(resolvedStartIconPx / fullIconPx, 1f, s.sizeT)
    scaleX = if (parentScaleX > 0.001f) desiredScale / parentScaleX else 1f
    scaleY = if (parentScaleY > 0.001f) desiredScale / parentScaleY else 1f
}

/**
 * Draw-phase icon tint crossfade between Mini Player and Full Player button icon colors.
 * Zero recompositions per frame and zero offscreen saveLayers.
 */
@Composable
internal fun MorphCrossfadeIcon(
    morphTracker: ArtworkMorphTracker?,
    expansionFractionProvider: (() -> Float)?,
    sourceTint: Color?,
    targetTint: Color,
    sourceContainerColor: Color? = null,
    targetContainerColor: Color? = null,
    content: @Composable (tint: Color, modifier: Modifier) -> Unit
) {
    if (morphTracker != null && expansionFractionProvider != null && sourceTint != null && sourceTint != targetTint) {
        val polarityInverted = sourceContainerColor != null && targetContainerColor != null &&
            (sourceContainerColor.luminance() - targetContainerColor.luminance()) *
            (sourceTint.luminance() - targetTint.luminance()) < -0.02f
        androidx.compose.foundation.layout.Box {
            content(
                sourceTint,
                Modifier.graphicsLayer {
                    val t = morphTracker.evaluate(expansionFractionProvider()).sizeT
                    alpha = if (polarityInverted) {
                        // Switch cleanly across the midpoint so a light-on-dark icon never cancels
                        // against a dark-on-light background transition into the same mid-tone RGB.
                        ((0.50f - t) / 0.04f).coerceIn(0f, 1f)
                    } else {
                        1f - t
                    }
                }
            )
            content(
                targetTint,
                Modifier.graphicsLayer {
                    val t = morphTracker.evaluate(expansionFractionProvider()).sizeT
                    alpha = if (polarityInverted) {
                        ((t - 0.50f) / 0.04f).coerceIn(0f, 1f)
                    } else {
                        t
                    }
                }
            )
        }
    } else {
        content(targetTint, Modifier)
    }
}
