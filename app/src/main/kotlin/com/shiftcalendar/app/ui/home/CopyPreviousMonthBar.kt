package com.shiftcalendar.app.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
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

@Composable
fun CopyPreviousMonthBar(
    mode: HomeEntryMode.CopyPreview,
    onAction: (HomeAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeEntries = mode.entries.filter { entry -> entry.targetDate !in mode.excludedDates }
    val overwriteCount = activeEntries.count { entry -> entry.existingTarget != null }
    val haptics = LocalHapticFeedback.current

    Surface(
        modifier = modifier.fillMaxWidth().testTag("copy_preview_bar"),
        tonalElevation = 4.dp,
        shadowElevation = 6.dp,
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Tap dates to exclude (${activeEntries.size} shifts)",
                    style = MaterialTheme.typography.titleSmall,
                )
                if (overwriteCount > 0) {
                    Text(
                        text = "$overwriteCount existing shifts will be replaced",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                }
            }
            TextButton(onClick = { onAction(HomeAction.ExitEntryMode) }) {
                Text(text = "Cancel")
            }
            Button(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onAction(HomeAction.ApplyCopyPreviousMonth)
                },
                enabled = activeEntries.isNotEmpty(),
                modifier = Modifier.testTag("apply_copy_btn"),
            ) {
                Text(text = "Apply")
            }
        }
    }
}
