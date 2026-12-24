package com.shiftcalendar.app.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import com.shiftcalendar.app.ui.components.ReadOnlyCalendarBadge
import com.shiftcalendar.app.ui.components.ShiftTimePickerDialog
import com.shiftcalendar.app.ui.theme.ShiftMotion
import com.shiftcalendar.core.domain.model.ExternalCalendarEvent
import com.shiftcalendar.core.domain.model.MinutesOfDay
import com.shiftcalendar.core.domain.model.ShiftAssignment
import com.shiftcalendar.core.domain.model.ShiftAvailability
import com.shiftcalendar.core.domain.model.ShiftSchedule
import com.shiftcalendar.core.domain.model.ShiftType
import kotlinx.collections.immutable.ImmutableList
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayDetailSheet(
    date: LocalDate,
    assignment: ShiftAssignment?,
    shiftType: ShiftType?,
    allShiftTypes: ImmutableList<ShiftType>,
    overlayEvents: ImmutableList<ExternalCalendarEvent>,
    onAction: (HomeAction) -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    isReadOnly: Boolean = false,
) {
    var isEditingInstance by remember(date, assignment?.id) { mutableStateOf(false) }
    var lastEditableAssignment by remember(date) { mutableStateOf(assignment) }
    if (assignment != null) {
        lastEditableAssignment = assignment
    }

    ModalBottomSheet(
        onDismissRequest = { onAction(HomeAction.CloseDayDetail) },
        sheetState = sheetState,
        modifier = modifier.testTag("day_detail_sheet"),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = formatDateHeader(date),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                if (isReadOnly) {
                    ReadOnlyCalendarBadge()
                }
            }

            ShiftSectionHeader(
                assignment = assignment,
                shiftType = shiftType,
                isEditing = isEditingInstance,
                isReadOnly = isReadOnly,
                onToggleEdit = { isEditingInstance = !isEditingInstance },
                onClear = { onAction(HomeAction.ClearDayFromDetail(date)) },
            )

            AnimatedVisibility(
                visible = !isReadOnly && isEditingInstance && assignment != null,
                enter =
                    expandVertically(
                        animationSpec = ShiftMotion.spatialIntSize(),
                        expandFrom = Alignment.Top,
                    ) + fadeIn(animationSpec = ShiftMotion.effectEnterFloat()),
                exit =
                    shrinkVertically(
                        animationSpec = ShiftMotion.spatialIntSize(),
                        shrinkTowards = Alignment.Top,
                    ) + fadeOut(animationSpec = ShiftMotion.effectExitFloat()),
                label = "instance_edit_form_visibility",
            ) {
                val editable = assignment ?: lastEditableAssignment ?: return@AnimatedVisibility
                InstanceEditForm(
                    assignment = editable,
                    onSave = { schedule, availability, note ->
                        onAction(HomeAction.SaveInstanceEdit(date, schedule, availability, note))
                        isEditingInstance = false
                    },
                    onCancel = { isEditingInstance = false },
                )
            }

            if (!isReadOnly) {
                QuickAssignRow(
                    selectedTypeId = assignment?.typeId,
                    shiftTypes = allShiftTypes,
                    onSelectType = { type -> onAction(HomeAction.AssignDayFromDetail(date, type)) },
                )
            }

            HorizontalDivider()

            OverlayEventsSection(overlayEvents = overlayEvents)

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun ShiftSectionHeader(
    assignment: ShiftAssignment?,
    shiftType: ShiftType?,
    isEditing: Boolean,
    isReadOnly: Boolean,
    onToggleEdit: () -> Unit,
    onClear: () -> Unit,
) {
    if (assignment == null) {
        Text(
            text = "No shift assigned.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }

    val title = shiftType?.name ?: assignment.typeSnapshot?.name ?: "Shift"
    val color = shiftType?.color?.value ?: assignment.typeSnapshot?.color?.value ?: FALLBACK_GRAY_ARGB
    val showCustomSchedule =
        assignment.hasCustomSchedule &&
            (shiftType == null || assignment.schedule != shiftType.defaultSchedule)

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        modifier =
                            Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(Color(color)),
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (assignment.availability == ShiftAvailability.BUSY) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                        ) {
                            Text(
                                text = "Busy",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                if (!isReadOnly) {
                    IconButton(
                        onClick = onClear,
                        modifier = Modifier.testTag("remove_shift_btn"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = "Remove shift",
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
            Text(
                text = formatDetailedSchedule(assignment.schedule),
                style = MaterialTheme.typography.bodyMedium,
            )
            if (showCustomSchedule) {
                Text(
                    text = "Custom time",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.tertiary,
                )
            }
            val noteText = assignment.note
            if (!noteText.isNullOrBlank()) {
                Text(
                    text = noteText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!isReadOnly) {
                OutlinedButton(
                    onClick = onToggleEdit,
                    modifier = Modifier.testTag("edit_instance_btn"),
                ) {
                    Text(text = if (isEditing) "Hide editor" else "Edit details")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickAssignRow(
    selectedTypeId: com.shiftcalendar.core.domain.model.ShiftTypeId?,
    shiftTypes: ImmutableList<ShiftType>,
    onSelectType: (ShiftType) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val assignHeaderText = if (selectedTypeId == null) "Assign shift" else "Switch shift"
        Text(
            text = assignHeaderText,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("detail_assign_header"),
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            shiftTypes.forEach { type ->
                FilterChip(
                    selected = type.id == selectedTypeId,
                    onClick = { onSelectType(type) },
                    leadingIcon = {
                        Box(
                            modifier =
                                Modifier
                                    .size(CHIP_DOT_SIZE_DP.dp)
                                    .clip(CircleShape)
                                    .background(Color(type.color.value)),
                        )
                    },
                    label = { Text(text = "${type.shortCode.value} · ${type.name}") },
                    modifier = Modifier.testTag("detail_chip_${type.shortCode.value}"),
                )
            }
        }
    }
}

@Composable
private fun InstanceEditForm(
    assignment: ShiftAssignment,
    onSave: (ShiftSchedule, ShiftAvailability, String?) -> Unit,
    onCancel: () -> Unit,
) {
    val initialTimed = assignment.schedule as? ShiftSchedule.Timed
    var isAllDay by remember(assignment.id) { mutableStateOf(assignment.schedule is ShiftSchedule.AllDay) }
    var startMin by remember(assignment.id) {
        mutableStateOf(initialTimed?.start ?: MinutesOfDay(DEFAULT_START_MINUTES))
    }
    var endMin by remember(assignment.id) {
        mutableStateOf(initialTimed?.end ?: MinutesOfDay(DEFAULT_END_MINUTES))
    }
    var isBusy by remember(assignment.id) { mutableStateOf(assignment.availability == ShiftAvailability.BUSY) }
    var note by remember(assignment.id) { mutableStateOf(assignment.note.orEmpty()) }
    var pickingStart by remember { mutableStateOf(false) }
    var pickingEnd by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(12.dp),
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text = "All day")
                Switch(checked = isAllDay, onCheckedChange = { checked -> isAllDay = checked })
            }
            AnimatedVisibility(
                visible = !isAllDay,
                enter =
                    expandVertically(
                        animationSpec = ShiftMotion.spatialIntSize(),
                        expandFrom = Alignment.Top,
                    ) + fadeIn(animationSpec = ShiftMotion.effectEnterFloat()),
                exit =
                    shrinkVertically(
                        animationSpec = ShiftMotion.spatialIntSize(),
                        shrinkTowards = Alignment.Top,
                    ) + fadeOut(animationSpec = ShiftMotion.effectExitFloat()),
                label = "instance_timed_controls",
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { pickingStart = true }, modifier = Modifier.weight(1f)) {
                        Text(text = "Start: ${startMin.formatted24h()}")
                    }
                    OutlinedButton(onClick = { pickingEnd = true }, modifier = Modifier.weight(1f)) {
                        val suffix = if (endMin.value <= startMin.value) " (+1)" else ""
                        Text(text = "End: ${endMin.formatted24h()}$suffix")
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text = "Mark as Busy")
                Switch(checked = isBusy, onCheckedChange = { checked -> isBusy = checked })
            }
            OutlinedTextField(
                value = note,
                onValueChange = { updated -> note = updated },
                label = { Text(text = "Note") },
                modifier = Modifier.fillMaxWidth().testTag("instance_note_field"),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onCancel) { Text(text = "Cancel") }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = {
                        val schedule =
                            if (isAllDay) ShiftSchedule.AllDay else ShiftSchedule.Timed(startMin, endMin)
                        val availability = if (isBusy) ShiftAvailability.BUSY else ShiftAvailability.FREE
                        onSave(schedule, availability, note)
                    },
                    modifier = Modifier.testTag("save_instance_btn"),
                ) {
                    Text(text = "Save")
                }
            }
        }
    }

    if (pickingStart) {
        ShiftTimePickerDialog(
            title = "Start time",
            initialTime = startMin,
            onConfirm = { picked ->
                startMin = picked
                pickingStart = false
            },
            onDismiss = { pickingStart = false },
        )
    }
    if (pickingEnd) {
        ShiftTimePickerDialog(
            title = "End time",
            initialTime = endMin,
            onConfirm = { picked ->
                endMin = picked
                pickingEnd = false
            },
            onDismiss = { pickingEnd = false },
        )
    }
}

@Composable
private fun OverlayEventsSection(overlayEvents: ImmutableList<ExternalCalendarEvent>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Other events",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
        )
        if (overlayEvents.isEmpty()) {
            Text(
                text = "No overlay events on this day.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            overlayEvents.forEach { event ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .testTag("overlay_event_${event.providerEventId}"),
                ) {
                    Box(
                        modifier =
                            Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(Color(event.calendarColor.value)),
                    )
                    Column {
                        Text(text = event.title, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = formatOverlayEventTime(event),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

private const val CHIP_DOT_SIZE_DP = 10
private const val DEFAULT_START_MINUTES = 7 * 60
private const val DEFAULT_END_MINUTES = 19 * 60
private const val FALLBACK_GRAY_ARGB = 0xFF78909C.toInt()
