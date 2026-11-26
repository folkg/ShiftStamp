package com.shiftcalendar.app.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shiftcalendar.core.domain.model.ShiftType
import com.shiftcalendar.core.domain.time.ScheduleCalculator
import kotlinx.collections.immutable.ImmutableList

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StampModeBar(
    mode: HomeEntryMode.Stamp,
    shiftTypes: ImmutableList<ShiftType>,
    onAction: (HomeAction) -> Unit,
    modifier: Modifier = Modifier,
) {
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
            ) {
                shiftTypes.forEach { shiftType ->
                    ShiftPaletteButton(
                        shiftType = shiftType,
                        onClick = { onAction(HomeAction.StampShift(shiftType)) },
                        modifier = Modifier.testTag("stamp_btn_${shiftType.shortCode.value}"),
                    )
                }
            }
        }
    }
}

@Composable
private fun StampControlRow(
    mode: HomeEntryMode.Stamp,
    onAction: (HomeAction) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = formatDateHeader(mode.cursorDate),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.testTag("stamp_cursor_label"),
            )
            ModeDoneButton(
                onClick = { onAction(HomeAction.ExitEntryMode) },
                modifier = Modifier.testTag("stamp_done_btn"),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { onAction(HomeAction.StampBack) },
                    modifier = Modifier.testTag("stamp_back_btn"),
                ) {
                    Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                IconButton(
                    onClick = { onAction(HomeAction.StampSkip) },
                    modifier = Modifier.testTag("stamp_skip_btn"),
                ) {
                    Icon(imageVector = Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Skip")
                }
                IconButton(
                    onClick = { onAction(HomeAction.StampUndo) },
                    enabled = mode.canUndo,
                    modifier = Modifier.testTag("stamp_undo_btn"),
                ) {
                    Icon(imageVector = Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo")
                }
            }
            RemoveShiftButton(
                onClick = { onAction(HomeAction.StampClearAndNext) },
                modifier = Modifier.testTag("stamp_clear_next_btn"),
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
internal fun RemoveShiftButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val borderAlpha = if (enabled) REMOVE_BORDER_ENABLED_ALPHA else REMOVE_BORDER_DISABLED_ALPHA
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = borderAlpha)),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
        modifier = modifier,
    ) {
        Icon(
            imageVector = Icons.Outlined.Delete,
            contentDescription = null,
            modifier = Modifier.size(ACTION_ICON_SIZE_DP.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(text = "Remove")
    }
}

@Composable
fun ShiftPaletteButton(
    shiftType: ShiftType,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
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
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        colors =
            ButtonDefaults.buttonColors(
                containerColor = bgColor,
                contentColor = contentColor,
            ),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = shiftType.shortCode.value,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                maxLines = 1,
                softWrap = false,
            )
            Text(
                text = formatCompactSchedule(shiftType.defaultSchedule),
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private const val PALETTE_DARK_TEXT_ARGB = 0xFF111318
private const val ACTION_ICON_SIZE_DP = 18
private const val REMOVE_BORDER_ENABLED_ALPHA = 0.5f
private const val REMOVE_BORDER_DISABLED_ALPHA = 0.2f
