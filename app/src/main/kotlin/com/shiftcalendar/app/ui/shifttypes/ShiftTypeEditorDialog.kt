package com.shiftcalendar.app.ui.shifttypes

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shiftcalendar.app.ui.components.ShiftTimePickerDialog
import com.shiftcalendar.app.ui.theme.ShiftColorPalette
import com.shiftcalendar.core.domain.model.ArgbColor
import com.shiftcalendar.core.domain.model.MinutesOfDay
import com.shiftcalendar.core.domain.model.ShiftAvailability
import com.shiftcalendar.core.domain.model.ShiftSchedule
import com.shiftcalendar.core.domain.model.ShiftType
import com.shiftcalendar.core.domain.model.ShortCode
import com.shiftcalendar.core.domain.time.ScheduleCalculator

@Composable
fun ShiftTypeEditorDialog(
    existingType: ShiftType?,
    onSave: (ShiftTypeDraft) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val initialTimed = existingType?.defaultSchedule as? ShiftSchedule.Timed
    var name by remember(existingType) { mutableStateOf(existingType?.name.orEmpty()) }
    var shortCodeText by remember(existingType) { mutableStateOf(existingType?.shortCode?.value.orEmpty()) }
    var codeManuallyEdited by remember(existingType) { mutableStateOf(existingType != null) }
    var isAllDay by remember(existingType) { mutableStateOf(existingType?.defaultSchedule is ShiftSchedule.AllDay) }
    var startTime by remember(existingType) { mutableStateOf(initialTimed?.start ?: MinutesOfDay(DEFAULT_START_MIN)) }
    var endTime by remember(existingType) { mutableStateOf(initialTimed?.end ?: MinutesOfDay(DEFAULT_END_MIN)) }
    var selectedColor by remember(existingType) {
        mutableStateOf(existingType?.color ?: ShiftColorPalette.presets.first())
    }
    var hexInput by remember(existingType) { mutableStateOf(formatHexRgb(selectedColor)) }
    var isBusy by remember(existingType) { mutableStateOf(existingType?.availability == ShiftAvailability.BUSY) }
    var pickingStart by remember { mutableStateOf(false) }
    var pickingEnd by remember { mutableStateOf(false) }

    val trimmedCode = shortCodeText.trim()
    val canSave = name.trim().isNotEmpty() && trimmedCode.isNotEmpty() && trimmedCode.length <= ShortCode.MAX_LENGTH

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier.testTag("shift_type_editor_dialog"),
        title = { Text(text = if (existingType == null) "New Shift Type" else "Edit Shift Type") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (existingType != null) {
                    Text(
                        text = "Changes apply to today and future shifts. Past shifts stay unchanged.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                NameAndCodeInputs(
                    name = name,
                    shortCodeText = shortCodeText,
                    onChangeName = { updated ->
                        name = updated
                        if (!codeManuallyEdited) shortCodeText = suggestShortCode(updated)
                    },
                    onChangeCode = { updated ->
                        codeManuallyEdited = true
                        if (updated.length <= ShortCode.MAX_LENGTH) shortCodeText = updated.uppercase()
                    },
                )
                ScheduleEditorSection(
                    isAllDay = isAllDay,
                    startTime = startTime,
                    endTime = endTime,
                    onToggleAllDay = { checked -> isAllDay = checked },
                    onPickStart = { pickingStart = true },
                    onPickEnd = { pickingEnd = true },
                )
                ColorPickerSection(
                    selectedColor = selectedColor,
                    hexInput = hexInput,
                    previewCode = trimmedCode.ifEmpty { "DAY" },
                    onSelectColor = { argb ->
                        selectedColor = argb
                        hexInput = formatHexRgb(argb)
                    },
                    onChangeHexInput = { input ->
                        hexInput = input
                        parseHexColor(input)?.let { parsed -> selectedColor = parsed }
                    },
                )
                AvailabilityToggleRow(
                    isBusy = isBusy,
                    onToggleBusy = { checked -> isBusy = checked },
                )
            }
        },
        confirmButton = {
            Button(
                enabled = canSave,
                onClick = {
                    val schedule = if (isAllDay) ShiftSchedule.AllDay else ShiftSchedule.Timed(startTime, endTime)
                    val availability = if (isBusy) ShiftAvailability.BUSY else ShiftAvailability.FREE
                    onSave(ShiftTypeDraft(name.trim(), ShortCode(trimmedCode), schedule, selectedColor, availability))
                },
                modifier = Modifier.testTag("save_shift_type_btn"),
            ) {
                Text(text = "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(text = "Cancel") }
        },
    )

    EditorTimePickers(
        pickingStart = pickingStart,
        pickingEnd = pickingEnd,
        startTime = startTime,
        endTime = endTime,
        onConfirmStart = { picked ->
            startTime = picked
            pickingStart = false
        },
        onConfirmEnd = { picked ->
            endTime = picked
            pickingEnd = false
        },
        onDismissStart = { pickingStart = false },
        onDismissEnd = { pickingEnd = false },
    )
}

@Composable
private fun NameAndCodeInputs(
    name: String,
    shortCodeText: String,
    onChangeName: (String) -> Unit,
    onChangeCode: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = name,
            onValueChange = onChangeName,
            label = { Text(text = "Name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("type_name_input"),
        )
        OutlinedTextField(
            value = shortCodeText,
            onValueChange = onChangeCode,
            label = { Text(text = "Short code (1–6 chars)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("type_code_input"),
        )
    }
}

@Composable
private fun AvailabilityToggleRow(
    isBusy: Boolean,
    onToggleBusy: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = "Busy in Google Calendar")
        Switch(
            checked = isBusy,
            onCheckedChange = onToggleBusy,
            modifier = Modifier.testTag("type_busy_switch"),
        )
    }
}

@Composable
private fun EditorTimePickers(
    pickingStart: Boolean,
    pickingEnd: Boolean,
    startTime: MinutesOfDay,
    endTime: MinutesOfDay,
    onConfirmStart: (MinutesOfDay) -> Unit,
    onConfirmEnd: (MinutesOfDay) -> Unit,
    onDismissStart: () -> Unit,
    onDismissEnd: () -> Unit,
) {
    if (pickingStart) {
        ShiftTimePickerDialog(
            title = "Start time",
            initialTime = startTime,
            onConfirm = onConfirmStart,
            onDismiss = onDismissStart,
        )
    }
    if (pickingEnd) {
        ShiftTimePickerDialog(
            title = "End time",
            initialTime = endTime,
            onConfirm = onConfirmEnd,
            onDismiss = onDismissEnd,
        )
    }
}

@Composable
private fun ScheduleEditorSection(
    isAllDay: Boolean,
    startTime: MinutesOfDay,
    endTime: MinutesOfDay,
    onToggleAllDay: (Boolean) -> Unit,
    onPickStart: () -> Unit,
    onPickEnd: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = "All day")
            Switch(
                checked = isAllDay,
                onCheckedChange = onToggleAllDay,
                modifier = Modifier.testTag("type_all_day_switch"),
            )
        }
        if (!isAllDay) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(onClick = onPickStart, modifier = Modifier.weight(1f)) {
                    Text(text = "Start ${startTime.formatted24h()}")
                }
                OutlinedButton(onClick = onPickEnd, modifier = Modifier.weight(1f)) {
                    Text(text = "End ${endTime.formatted24h()}")
                }
            }
            if (endTime.value <= startTime.value) {
                Text(
                    text = "+1 day (overnight shift)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorPickerSection(
    selectedColor: ArgbColor,
    hexInput: String,
    previewCode: String,
    onSelectColor: (ArgbColor) -> Unit,
    onChangeHexInput: (String) -> Unit,
) {
    val foregroundColor =
        if (ScheduleCalculator.shouldUseLightForeground(selectedColor)) {
            Color.White
        } else {
            Color(DARK_PREVIEW_TEXT_ARGB)
        }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier =
                    Modifier
                        .size(width = 72.dp, height = 40.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(selectedColor.value)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = previewCode,
                    color = foregroundColor,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                )
            }
            OutlinedTextField(
                value = hexInput,
                onValueChange = onChangeHexInput,
                label = { Text(text = "Custom hex") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ShiftColorPalette.presets.forEach { preset ->
                val isSelected = preset == selectedColor
                val checkTint =
                    if (ScheduleCalculator.shouldUseLightForeground(preset)) {
                        Color.White
                    } else {
                        Color(DARK_PREVIEW_TEXT_ARGB)
                    }
                Box(
                    modifier =
                        Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(Color(preset.value))
                            .border(
                                width = if (isSelected) 2.dp else 0.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                shape = CircleShape,
                            ).clickable { onSelectColor(preset) },
                    contentAlignment = Alignment.Center,
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            tint = checkTint,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    }
}

private fun suggestShortCode(name: String): String =
    name
        .filter { ch -> ch.isLetterOrDigit() }
        .uppercase()
        .take(SUGGESTED_CODE_LEN)

private fun formatHexRgb(color: ArgbColor): String = "#%06X".format(color.value and RGB_MASK)

private fun parseHexColor(input: String): ArgbColor? {
    val clean = input.trim().removePrefix("#")
    if (clean.length != HEX_RGB_LENGTH) return null
    val rgb = clean.toIntOrNull(HEX_RADIX) ?: return null
    return ArgbColor(OPAQUE_ALPHA_MASK or rgb)
}

private const val DEFAULT_START_MIN = 7 * 60
private const val DEFAULT_END_MIN = 19 * 60
private const val SUGGESTED_CODE_LEN = 3
private const val RGB_MASK = 0xFFFFFF
private const val HEX_RGB_LENGTH = 6
private const val HEX_RADIX = 16
private const val OPAQUE_ALPHA_MASK = 0xFF000000.toInt()
private const val DARK_PREVIEW_TEXT_ARGB = 0xFF111318
