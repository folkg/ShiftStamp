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
 * Shared UI motion tokens:
 * - Enter/exit transitions use ease-out ([LinearOutSlowInEasing]) so elements respond immediately.
 * - On-screen movement transitions use ease-in-out ([FastOutSlowInEasing]).
 * - All product UI durations stay under 300ms and share timing so simultaneous transitions stay in sync.
 */
object ShiftMotion {
    const val ENTER_DURATION_MS = 200
    const val EXIT_DURATION_MS = 180
    const val MOVE_DURATION_MS = 200

    val EnterExitEasing: Easing = LinearOutSlowInEasing
    val MoveEasing: Easing = FastOutSlowInEasing

    fun enterFloatSpec(): FiniteAnimationSpec<Float> =
        tween(durationMillis = ENTER_DURATION_MS, easing = EnterExitEasing)

    fun exitFloatSpec(): FiniteAnimationSpec<Float> = tween(durationMillis = EXIT_DURATION_MS, easing = EnterExitEasing)

    fun enterSizeSpec(): FiniteAnimationSpec<IntSize> =
        tween(durationMillis = ENTER_DURATION_MS, easing = EnterExitEasing)

    fun exitSizeSpec(): FiniteAnimationSpec<IntSize> =
        tween(durationMillis = EXIT_DURATION_MS, easing = EnterExitEasing)

    fun enterOffsetSpec(): FiniteAnimationSpec<IntOffset> =
        tween(durationMillis = ENTER_DURATION_MS, easing = EnterExitEasing)

    fun exitOffsetSpec(): FiniteAnimationSpec<IntOffset> =
        tween(durationMillis = EXIT_DURATION_MS, easing = EnterExitEasing)

    fun moveDpSpec(): FiniteAnimationSpec<Dp> = tween(durationMillis = MOVE_DURATION_MS, easing = MoveEasing)

    fun moveOffsetSpec(): FiniteAnimationSpec<IntOffset> = tween(durationMillis = MOVE_DURATION_MS, easing = MoveEasing)
}
