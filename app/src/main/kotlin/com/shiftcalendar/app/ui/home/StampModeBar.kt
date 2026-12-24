package com.shiftcalendar.app.ui.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shiftcalendar.app.ui.theme.ShiftMotion
import com.shiftcalendar.core.domain.model.ShiftType
import com.shiftcalendar.core.domain.time.ScheduleCalculator
import kotlinx.collections.immutable.ImmutableList

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StampModeBar(
    mode: HomeEntryMode.Stamp,
    shiftTypes: ImmutableList<ShiftType>,
    hasShiftOnCursor: Boolean,
    onAction: (HomeAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    Surface(
        modifier = modifier.fillMaxWidth().testTag("stamp_mode_bar"),
        tonalElevation = 4.dp,
        shadowElevation = 6.dp,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            StampControlRow(mode = mode, onAction = onAction)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                shiftTypes.forEach { shiftType ->
                    ShiftPaletteButton(
                        shiftType = shiftType,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onAction(HomeAction.StampShift(shiftType))
                        },
                        modifier = Modifier.testTag("stamp_btn_${shiftType.shortCode.value}"),
                    )
                }
                RemovePaletteTile(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onAction(HomeAction.StampClearAndNext)
                    },
                    enabled = hasShiftOnCursor,
                    modifier = Modifier.testTag("stamp_clear_next_btn"),
                )
            }
        }
    }
}

@Composable
private fun StampControlRow(
    mode: HomeEntryMode.Stamp,
    onAction: (HomeAction) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onAction(HomeAction.StampBack)
                },
                modifier = Modifier.testTag("stamp_back_btn"),
            ) {
                Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            AnimatedContent(
                targetState = mode.cursorDate,
                transitionSpec = {
                    val isForward = targetState.isAfter(initialState)
                    val enter =
                        slideInHorizontally(animationSpec = ShiftMotion.spatialFastIntOffset()) { width ->
                            if (isForward) width / CURSOR_SLIDE_DIVISOR else -width / CURSOR_SLIDE_DIVISOR
                        } + fadeIn(animationSpec = ShiftMotion.effectEnterFloat())
                    val exit =
                        slideOutHorizontally(animationSpec = ShiftMotion.spatialFastIntOffset()) { width ->
                            if (isForward) -width / CURSOR_SLIDE_DIVISOR else width / CURSOR_SLIDE_DIVISOR
                        } + fadeOut(animationSpec = ShiftMotion.effectExitFloat())
                    (enter togetherWith exit).using(SizeTransform(clip = true))
                },
                modifier = Modifier.weight(1f, fill = false),
                label = "stamp_cursor_date_anim",
            ) { cursorDate ->
                Text(
                    text = formatDateHeader(cursorDate),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("stamp_cursor_label"),
                )
            }
            IconButton(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onAction(HomeAction.StampSkip)
                },
                modifier = Modifier.testTag("stamp_skip_btn"),
            ) {
                Icon(imageVector = Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Skip")
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            IconButton(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onAction(HomeAction.StampUndo)
                },
                enabled = mode.canUndo,
                modifier = Modifier.testTag("stamp_undo_btn"),
            ) {
                Icon(imageVector = Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo")
            }
            ModeDoneButton(
                onClick = { onAction(HomeAction.ExitEntryMode) },
                modifier = Modifier.testTag("stamp_done_btn"),
            )
        }
    }
}

@Composable
internal fun ModeDoneButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FilledTonalButton(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
        modifier = modifier,
    ) {
        Icon(
            imageVector = Icons.Filled.Check,
            contentDescription = null,
            modifier = Modifier.size(ACTION_ICON_SIZE_DP.dp),
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(text = "Done")
    }
}

@Composable
internal fun RemovePaletteTile(
    onClick: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val borderColor =
        if (enabled) {
            MaterialTheme.colorScheme.error.copy(alpha = REMOVE_BORDER_ENABLED_ALPHA)
        } else {
            MaterialTheme.colorScheme.outlineVariant
        }
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(PALETTE_TILE_CORNER_DP.dp),
        colors =
            ButtonDefaults.outlinedButtonColors(
                contentColor = MaterialTheme.colorScheme.error,
                disabledContentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = DISABLED_CONTENT_ALPHA),
            ),
        border = BorderStroke(1.dp, borderColor),
        contentPadding =
            PaddingValues(
                horizontal = PALETTE_HORIZONTAL_PADDING_DP.dp,
                vertical = PALETTE_VERTICAL_PADDING_DP.dp,
            ),
        modifier =
            modifier
                .widthIn(min = PALETTE_TILE_MIN_WIDTH_DP.dp)
                .heightIn(min = PALETTE_TILE_MIN_HEIGHT_DP.dp),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier.heightIn(min = PALETTE_TOP_SLOT_DP.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = null,
                    modifier = Modifier.size(ACTION_ICON_SIZE_DP.dp),
                )
            }
            Text(
                text = "Remove",
                fontSize = SHIFT_TIME_SP.sp,
                lineHeight = SHIFT_CAPTION_LINE_HEIGHT_SP.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
fun ShiftPaletteButton(
    shiftType: ShiftType,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val bgColor = Color(shiftType.color.value)
    val contentColor =
        if (ScheduleCalculator.shouldUseLightForeground(shiftType.color)) {
            Color.White
        } else {
            Color(PALETTE_DARK_TEXT_ARGB)
        }
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier =
            modifier
                .widthIn(min = PALETTE_TILE_MIN_WIDTH_DP.dp)
                .heightIn(min = PALETTE_TILE_MIN_HEIGHT_DP.dp),
        shape = RoundedCornerShape(PALETTE_TILE_CORNER_DP.dp),
        colors =
            ButtonDefaults.buttonColors(
                containerColor = bgColor,
                contentColor = contentColor,
            ),
        contentPadding =
            PaddingValues(
                horizontal = PALETTE_HORIZONTAL_PADDING_DP.dp,
                vertical = PALETTE_VERTICAL_PADDING_DP.dp,
            ),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier.heightIn(min = PALETTE_TOP_SLOT_DP.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = shiftType.shortCode.value,
                    fontWeight = FontWeight.Bold,
                    fontSize = SHIFT_CODE_SP.sp,
                    lineHeight = SHIFT_CODE_LINE_HEIGHT_SP.sp,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            Text(
                text = formatCompactSchedule(shiftType.defaultSchedule),
                fontSize = SHIFT_TIME_SP.sp,
                lineHeight = SHIFT_CAPTION_LINE_HEIGHT_SP.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private const val PALETTE_DARK_TEXT_ARGB = 0xFF111318
private const val ACTION_ICON_SIZE_DP = 18
private const val CURSOR_SLIDE_DIVISOR = 4
private const val PALETTE_TILE_MIN_WIDTH_DP = 64
private const val PALETTE_TILE_MIN_HEIGHT_DP = 52
private const val PALETTE_TOP_SLOT_DP = 20
private const val PALETTE_HORIZONTAL_PADDING_DP = 12
private const val PALETTE_VERTICAL_PADDING_DP = 8
private const val PALETTE_TILE_CORNER_DP = 10
private const val SHIFT_CODE_SP = 14
private const val SHIFT_CODE_LINE_HEIGHT_SP = 18
private const val SHIFT_TIME_SP = 10
private const val SHIFT_CAPTION_LINE_HEIGHT_SP = 14
private const val DISABLED_CONTENT_ALPHA = 0.38f
private const val REMOVE_BORDER_ENABLED_ALPHA = 0.5f
