package com.unshoo.pixelmusic.presentation.components.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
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
    val PlayCornerPlaying: Dp = 12.dp
    val PlayCornerPaused: Dp = 18.dp
    val SkipCorner: Dp = 18.dp
}

internal data class MiniPlayerMorphColors(
    val playContainer: Color,
    val playContent: Color,
    val skipContainer: Color,
    val skipContent: Color
)

internal val LocalMiniPlayerMorphColors = staticCompositionLocalOf<MiniPlayerMorphColors?> { null }

internal enum class MiniTransportSlot { PREVIOUS, PLAY_PAUSE, NEXT }

/**
 * Non-state holder for the FullPlayer root LayoutCoordinates and dimensions.
 * Avoids Snapshot writes during layout and captures untransformed coordinates outside graphicsLayer.
 */
internal class LayoutCoordsHolder {
    var coords: LayoutCoordinates? = null
    var widthPx: Float = 0f
    var heightPx: Float = 0f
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

    fun evaluate(rawFraction: Float): ArtworkMorphSample {
        val f = rawFraction.coerceIn(0f, 1f)
        val smooth = f * f * (3f - 2f * f)
        // Keep size and position curves synchronized so open and close feel fluid and unified.
        val sizeT = lerp(f, smooth, 0.30f).coerceIn(0f, 1f)
        val posT = lerp(f, smooth, 0.25f).coerceIn(0f, 1f)
        // Smoothly fade non-morphing chrome (top bar, heart, seek bar, timestamps, bottom toolbar)
        // over f = 0.56..1.00: wide enough to avoid abrupt pops, early enough to clear the flying pills.
        val rawNonArt = ((f - 0.56f) / 0.44f).coerceIn(0f, 1f)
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
        val destX = titleBounds.offset.x
        val destY = titleBounds.offset.y
        if (s.rawFraction <= 0.04f) {
            scope.transformOrigin = TransformOrigin(0f, 0f)
            scope.scaleX = miniScale
            scope.scaleY = miniScale
            scope.translationX = miniSongInfoLeftPx - destX
            scope.translationY = miniSongInfoTopPx - destY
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
        val rawY = lerp(miniSongInfoTopPx, destY, s.posT)
        val artBottom = currentArtBottomPx(s, miniArtTopPx, miniArtSizePx)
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
        val miniNextLeftPx = (cw - miniEndPadPx - miniBtnSizePx).coerceAtLeast(0f)
        val miniPlayLeftPx = (miniNextLeftPx - miniGapPx - miniBtnSizePx).coerceAtLeast(0f)
        val miniPrevLeftPx = (miniPlayLeftPx - miniGapPx - miniBtnSizePx).coerceAtLeast(0f)
        val miniLeftPx = when (slot) {
            MiniTransportSlot.PREVIOUS -> miniPrevLeftPx
            MiniTransportSlot.PLAY_PAUSE -> miniPlayLeftPx
            MiniTransportSlot.NEXT -> miniNextLeftPx
        }
        val destX = bounds.offset.x
        val destY = bounds.offset.y
        val targetW = exactWidthProvider?.invoke(size.width) ?: size.width
        val targetX = exactLeftProvider?.invoke(destX) ?: destX
        val curW = lerp(miniBtnSizePx, targetW, s.sizeT)
        val curH = lerp(miniBtnSizePx, size.height, s.sizeT)
        val sx = (curW / size.width).coerceAtLeast(0.01f)
        val sy = (curH / size.height).coerceAtLeast(0.01f)
        transformOrigin = TransformOrigin(0f, 0f)
        scaleX = sx
        scaleY = sy
        val clampedLeft = lerp(miniLeftPx, targetX, s.posT).coerceIn(0f, (cw - curW).coerceAtLeast(0f))
        translationX = clampedLeft - destX
        translationY = lerp(miniBtnTopPx, destY, s.posT) - destY
        val miniCornerPx = miniCornerDpProvider().toPx().coerceAtMost(miniBtnSizePx * 0.5f)
        val targetVisualR = lerp(miniCornerPx, fullCornerPx, s.sizeT)
        val rx = (targetVisualR / sx).coerceIn(0f, size.width * 0.5f)
        val ry = (targetVisualR / sy).coerceIn(0f, size.height * 0.5f)
        clip = true
        shape = DynamicMorphRoundedShape(rx, ry)
    }
    .drawBehind {
        val color = if (
            morphTracker != null &&
            expansionFractionProvider != null &&
            sourceColor != null &&
            sourceColor != Color.Unspecified
        ) {
            val t = morphTracker.evaluate(expansionFractionProvider()).sizeT
            lerpColor(sourceColor, targetColor, t)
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
    exactWidthProvider: ((Float) -> Float)? = null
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
    val targetW = exactWidthProvider?.invoke(bw) ?: bw
    val parentScaleX = lerp(miniBtnSizePx, targetW, s.sizeT) / bw
    val parentScaleY = lerp(miniBtnSizePx, bh, s.sizeT) / bh
    val fullIconPx = fullIconSize.toPx().coerceAtLeast(1f)
    val desiredScale = lerp(miniIconSizePx / fullIconPx, 1f, s.sizeT)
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
