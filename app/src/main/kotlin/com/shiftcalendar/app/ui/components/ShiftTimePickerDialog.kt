package com.shiftcalendar.app.ui.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.shiftcalendar.core.domain.model.MinutesOfDay

private const val MINUTES_PER_HOUR = 60

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShiftTimePickerDialog(
    title: String,
    initialTime: MinutesOfDay,
    onConfirm: (MinutesOfDay) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state =
        rememberTimePickerState(
            initialHour = initialTime.value / MINUTES_PER_HOUR,
            initialMinute = initialTime.value % MINUTES_PER_HOUR,
            is24Hour = true,
        )
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier,
        title = { Text(text = title) },
        text = { TimePicker(state = state) },
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirm(MinutesOfDay(state.hour * MINUTES_PER_HOUR + state.minute))
                },
            ) {
                Text(text = "OK")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "Cancel")
            }
        },
    )
}
