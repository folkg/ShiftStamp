package com.shiftcalendar.app.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize

/**
 * Semantic Material 3 motion system split into Spatial (physics springs) and Effects (asymmetric easing):
 * - Spatial motion (bounds, size, offset, scale) uses critically damped springs so rapid interactions
 *   and reversals preserve velocity and never snap or fight.
 * - Effects motion (opacity, color) never bounces and uses asymmetric enter (EmphasizedDecelerate) vs.
 *   crisp exit (EmphasizedAccelerate) curves.
 * - Navigation uses Material Shared Axis X specs.
 */
object ShiftMotion {
    private const val STIFFNESS_FAST = 800f
    private const val STIFFNESS_DEFAULT = 500f
    private const val STIFFNESS_GENTLE = 350f
    private const val STIFFNESS_SNAPPY = 650f
    private const val DAMPING_SNAPPY = 0.78f

    const val EFFECT_ENTER_MS = 180
    const val EFFECT_EXIT_MS = 110
    const val EFFECT_COLOR_MS = 150
    const val NAV_DURATION_MS = 280
    const val NAV_ENTER_FADE_MS = 220
    const val NAV_ENTER_DELAY_MS = 60

    val EffectEnterEasing: Easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)
    val EffectExitEasing: Easing = CubicBezierEasing(0.3f, 0.0f, 0.8f, 0.15f)
    val NavEasing: Easing = CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f)

    // Spatial springs (non-bouncy, interruptible)
    fun <T> spatialFast(visibilityThreshold: T? = null): FiniteAnimationSpec<T> =
        spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = STIFFNESS_FAST,
            visibilityThreshold = visibilityThreshold,
        )

    fun <T> spatialDefault(visibilityThreshold: T? = null): FiniteAnimationSpec<T> =
        spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = STIFFNESS_DEFAULT,
            visibilityThreshold = visibilityThreshold,
        )

    fun <T> spatialGentle(visibilityThreshold: T? = null): FiniteAnimationSpec<T> =
        spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = STIFFNESS_GENTLE,
            visibilityThreshold = visibilityThreshold,
        )

    // Subtle tactile micro-spring ONLY for small confirmations (stamp tile pop, badge feedback)
    fun <T> spatialSnappy(visibilityThreshold: T? = null): FiniteAnimationSpec<T> =
        spring(
            dampingRatio = DAMPING_SNAPPY,
            stiffness = STIFFNESS_SNAPPY,
            visibilityThreshold = visibilityThreshold,
        )

    // Typed spatial convenience specs with proper Compose visibility thresholds
    fun spatialIntSize(): FiniteAnimationSpec<IntSize> = spatialDefault(IntSize.VisibilityThreshold)

    fun spatialIntOffset(): FiniteAnimationSpec<IntOffset> = spatialDefault(IntOffset.VisibilityThreshold)

    fun spatialFastIntOffset(): FiniteAnimationSpec<IntOffset> = spatialFast(IntOffset.VisibilityThreshold)

    fun spatialDp(): FiniteAnimationSpec<Dp> = spatialDefault(Dp.VisibilityThreshold)

    // Effects (opacity & color — never bounce, asymmetric enter vs exit)
    fun effectEnterFloat(delayMillis: Int = 0): FiniteAnimationSpec<Float> =
        tween(durationMillis = EFFECT_ENTER_MS, delayMillis = delayMillis, easing = EffectEnterEasing)

    fun effectExitFloat(): FiniteAnimationSpec<Float> =
        tween(durationMillis = EFFECT_EXIT_MS, easing = EffectExitEasing)

    fun effectColor(): FiniteAnimationSpec<Color> =
        tween(durationMillis = EFFECT_COLOR_MS, easing = FastOutSlowInEasing)

    // Navigation (Material Shared Axis X)
    fun navSlideOffset(): FiniteAnimationSpec<IntOffset> = tween(durationMillis = NAV_DURATION_MS, easing = NavEasing)

    fun navEnterFade(): FiniteAnimationSpec<Float> =
        tween(
            durationMillis = NAV_ENTER_FADE_MS,
            delayMillis = NAV_ENTER_DELAY_MS,
            easing = EffectEnterEasing,
        )

    fun navExitFade(): FiniteAnimationSpec<Float> = tween(durationMillis = EFFECT_EXIT_MS, easing = EffectExitEasing)
}
