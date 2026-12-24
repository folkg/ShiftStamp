package com.shiftcalendar.app.ui.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.shiftcalendar.app.ui.theme.ShiftMotion
import com.shiftcalendar.core.domain.model.ShiftType
import kotlinx.collections.immutable.ImmutableList

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MultiSelectBar(
    mode: HomeEntryMode.MultiSelect,
    shiftTypes: ImmutableList<ShiftType>,
    hasRemovableShifts: Boolean,
    onAction: (HomeAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    Surface(
        modifier = modifier.fillMaxWidth().testTag("multi_select_bar"),
        tonalElevation = 4.dp,
        shadowElevation = 6.dp,
    ) {
        AnimatedContent(
            targetState = mode.pendingReplaceType != null,
            transitionSpec = {
                (
                    fadeIn(animationSpec = ShiftMotion.effectEnterFloat()) togetherWith
                        fadeOut(animationSpec = ShiftMotion.effectExitFloat())
                ).using(SizeTransform(clip = true) { _, _ -> ShiftMotion.spatialIntSize() })
            },
            modifier =
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            label = "multi_select_bar_mode",
        ) { isConfirmingReplace ->
            if (isConfirmingReplace) {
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
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onAction(HomeAction.ConfirmBatchReplace)
                        },
                        modifier = Modifier.testTag("confirm_replace_btn"),
                    ) {
                        Text(text = "Replace")
                    }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        InputChip(
                            selected = mode.selectedDates.isNotEmpty(),
                            onClick = { onAction(HomeAction.ClearMultiSelection) },
                            enabled = mode.selectedDates.isNotEmpty(),
                            label = {
                                Text(
                                    text = "${mode.selectedDates.size} selected",
                                    modifier = Modifier.testTag("multi_select_count"),
                                )
                            },
                            trailingIcon =
                                if (mode.selectedDates.isNotEmpty()) {
                                    {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = "Clear selection",
                                            modifier = Modifier.size(InputChipDefaults.IconSize),
                                        )
                                    }
                                } else {
                                    null
                                },
                            modifier = Modifier.testTag("multi_select_clear_btn"),
                        )
                        ModeDoneButton(
                            onClick = { onAction(HomeAction.ExitEntryMode) },
                            modifier = Modifier.testTag("multi_select_done_btn"),
                        )
                    }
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
                                    onAction(HomeAction.BatchApplyShift(shiftType))
                                },
                                modifier = Modifier.testTag("batch_btn_${shiftType.shortCode.value}"),
                                enabled = mode.selectedDates.isNotEmpty(),
                            )
                        }
                        RemovePaletteTile(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onAction(HomeAction.ClearSelectedShifts)
                            },
                            enabled = hasRemovableShifts,
                            modifier = Modifier.testTag("batch_clear_btn"),
                        )
                    }
                }
            }
        }
    }
}
