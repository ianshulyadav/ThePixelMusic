package com.unshoo.pixelmusic.presentation.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.ui.graphics.TransformOrigin

// Material 3 Expressive easing curves kept exported for AppNavigation root transitions.
val EmphasizedEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
val EmphasizedDecelerateEasing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
val EmphasizedAccelerateEasing = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

// Saurav-style calm, unhurried two-phase zoom curves (zero spring overshoot, GPU-only scale + fade).
val SmoothZoomOutEasing = CubicBezierEasing(0.32f, 0.0f, 0.2f, 1.0f)
val SmoothZoomInEasing = CubicBezierEasing(0.22f, 0.68f, 0.18f, 1.0f)

const val TRANSITION_DURATION = 420

private val ScreenEnterTransition: EnterTransition = scaleIn(
    animationSpec = tween(durationMillis = 320, delayMillis = 80, easing = SmoothZoomInEasing),
    initialScale = 0.88f,
    transformOrigin = TransformOrigin.Center,
) + fadeIn(
    animationSpec = tween(durationMillis = 270, delayMillis = 80, easing = SmoothZoomInEasing),
)

private val ScreenExitTransition: ExitTransition = scaleOut(
    animationSpec = tween(durationMillis = 280, easing = SmoothZoomOutEasing),
    targetScale = 0.90f,
    transformOrigin = TransformOrigin.Center,
) + fadeOut(
    animationSpec = tween(durationMillis = 220, delayMillis = 40, easing = SmoothZoomOutEasing),
)

private val ScreenPopEnterTransition: EnterTransition = scaleIn(
    animationSpec = tween(durationMillis = 320, delayMillis = 70, easing = SmoothZoomInEasing),
    initialScale = 0.90f,
    transformOrigin = TransformOrigin.Center,
) + fadeIn(
    animationSpec = tween(durationMillis = 260, delayMillis = 70, easing = SmoothZoomInEasing),
)

private val ScreenPopExitTransition: ExitTransition = scaleOut(
    animationSpec = tween(durationMillis = 270, easing = SmoothZoomOutEasing),
    targetScale = 0.88f,
    transformOrigin = TransformOrigin.Center,
) + fadeOut(
    animationSpec = tween(durationMillis = 210, easing = SmoothZoomOutEasing),
)

/** Smooth two-phase zoom-in entry for detail and Settings screens (matches Saurav, zero bounce). */
fun enterTransition(): EnterTransition = ScreenEnterTransition

/** Smooth background recede when pushing a detail or Settings screen. */
fun exitTransition(): ExitTransition = ScreenExitTransition

/** Smooth re-entry when popping back from a detail or Settings screen. */
fun popEnterTransition(): EnterTransition = ScreenPopEnterTransition

/** Smooth zoom-out + fade dismiss for detail and Settings screens (matches Saurav). */
fun popExitTransition(): ExitTransition = ScreenPopExitTransition

fun settingsPopExitTransition(): ExitTransition = ScreenPopExitTransition

fun settingsPopEnterTransition(): EnterTransition = ScreenPopEnterTransition
