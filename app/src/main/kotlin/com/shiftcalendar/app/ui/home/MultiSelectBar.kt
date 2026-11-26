package com.shiftcalendar.app.ui.home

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
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.shiftcalendar.core.domain.model.ShiftType
import kotlinx.collections.immutable.ImmutableList

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MultiSelectBar(
    mode: HomeEntryMode.MultiSelect,
    shiftTypes: ImmutableList<ShiftType>,
    onAction: (HomeAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth().testTag("multi_select_bar"),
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
            if (mode.pendingReplaceType != null) {
                Row(
                    modifier = Modifier.fillMaxWidth().testTag("replace_confirm_banner"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Replace existing shifts on ${mode.conflictCount} of these days?",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    TextButton(onClick = { onAction(HomeAction.DismissBatchReplace) }) {
                        Text(text = "Cancel")
                    }
                    Button(
                        onClick = { onAction(HomeAction.ConfirmBatchReplace) },
                        modifier = Modifier.testTag("confirm_replace_btn"),
                    ) {
                        Text(text = "Replace")
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "${mode.selectedDates.size} selected",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.testTag("multi_select_count"),
                    )
                    ModeDoneButton(
                        onClick = { onAction(HomeAction.ExitEntryMode) },
                        modifier = Modifier.testTag("multi_select_done_btn"),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    TextButton(
                        onClick = { onAction(HomeAction.ClearMultiSelection) },
                        enabled = mode.selectedDates.isNotEmpty(),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("multi_select_clear_btn"),
                    ) {
                        Text(text = "Clear selection")
                    }
                    RemoveShiftButton(
                        onClick = { onAction(HomeAction.ClearSelectedShifts) },
                        enabled = mode.selectedDates.isNotEmpty(),
                        modifier = Modifier.testTag("batch_clear_btn"),
                    )
                }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    shiftTypes.forEach { shiftType ->
                        ShiftPaletteButton(
                            shiftType = shiftType,
                            onClick = { onAction(HomeAction.BatchApplyShift(shiftType)) },
                            modifier = Modifier.testTag("batch_btn_${shiftType.shortCode.value}"),
                        )
                    }
                }
            }
        }
    }
}
