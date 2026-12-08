package com.shiftcalendar.app.ui.theme

import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize

/**
 * Shared app-wide UI motion tokens:
 * - Elements entering or leaving the screen use ease-out ([LinearOutSlowInEasing]) so they start fast.
 * - Elements moving across the screen use ease-in-out ([FastOutSlowInEasing]).
 * - All product UI animations share a crisp 200ms duration (< 300ms) so simultaneous transitions stay in sync.
 */
object ShiftMotion {
    const val DURATION_MS = 200

    val EnterExitEasing: Easing = LinearOutSlowInEasing
    val MoveEasing: Easing = FastOutSlowInEasing

    fun enterFloatSpec(): FiniteAnimationSpec<Float> = tween(durationMillis = DURATION_MS, easing = EnterExitEasing)

    fun exitFloatSpec(): FiniteAnimationSpec<Float> = tween(durationMillis = DURATION_MS, easing = EnterExitEasing)

    fun enterSizeSpec(): FiniteAnimationSpec<IntSize> = tween(durationMillis = DURATION_MS, easing = EnterExitEasing)

    fun exitSizeSpec(): FiniteAnimationSpec<IntSize> = tween(durationMillis = DURATION_MS, easing = EnterExitEasing)

    fun enterOffsetSpec(): FiniteAnimationSpec<IntOffset> =
        tween(durationMillis = DURATION_MS, easing = EnterExitEasing)

    fun exitOffsetSpec(): FiniteAnimationSpec<IntOffset> = tween(durationMillis = DURATION_MS, easing = EnterExitEasing)

    fun moveDpSpec(): FiniteAnimationSpec<Dp> = tween(durationMillis = DURATION_MS, easing = MoveEasing)

    fun moveOffsetSpec(): FiniteAnimationSpec<IntOffset> = tween(durationMillis = DURATION_MS, easing = MoveEasing)

    fun moveSizeSpec(): FiniteAnimationSpec<IntSize> = tween(durationMillis = DURATION_MS, easing = MoveEasing)
}
