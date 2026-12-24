package com.shiftcalendar.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.shiftcalendar.app.ui.components.NotSyncedCalendarBadge
import com.shiftcalendar.app.ui.components.NotSyncedCalendarHintCard
import com.shiftcalendar.app.ui.components.ReadOnlyCalendarBadge
import com.shiftcalendar.app.ui.components.groupCalendarsByCategory
import com.shiftcalendar.core.domain.model.CalendarDescriptor
import com.shiftcalendar.core.domain.model.CalendarId
import com.shiftcalendar.core.domain.model.WeekStartPreference
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableSet

@Composable
fun TargetCalendarPickerDialog(
    calendars: ImmutableList<CalendarDescriptor>,
    selectedId: CalendarId?,
    onSelect: (CalendarId) -> Unit,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    isCreatingLocalCalendar: Boolean = false,
    onCreateLocalCalendar: () -> Unit = {},
    onOpenSyncHelp: () -> Unit = {},
) {
    val grouped = remember(calendars) { groupCalendarsByCategory(calendars) }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier.testTag("target_calendar_picker_dialog"),
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(text = "Select Shift Calendar")
                IconButton(onClick = onRefresh) {
                    Icon(imageVector = Icons.Filled.Refresh, contentDescription = "Refresh")
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Pick a synced or local calendar to edit shifts, or a shared calendar to view.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (grouped.isEmpty()) {
                    Text(
                        text = "No calendars found yet.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    OutlinedButton(
                        onClick = onCreateLocalCalendar,
                        enabled = !isCreatingLocalCalendar,
                        modifier = Modifier.fillMaxWidth().testTag("settings_create_local_btn"),
                    ) {
                        Icon(imageVector = Icons.Filled.Add, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = "Create local 'Shifts' calendar")
                    }
                } else {
                    LazyColumn(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                                .heightIn(max = DIALOG_LIST_MAX_DP.dp)
                                .testTag("settings_target_calendar_list"),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        grouped.forEach { group ->
                            item(key = "hdr_${group.category.name}") {
                                Text(
                                    text = group.title,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
                                )
                            }
                            items(items = group.calendars, key = { cal -> cal.id.value }) { cal ->
                                Row(
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                onSelect(cal.id)
                                                onDismiss()
                                            }.padding(vertical = 6.dp)
                                            .testTag("settings_target_option_${cal.id.value}"),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        modifier =
                                            Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(Color(cal.color.value)),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(text = cal.displayName, style = MaterialTheme.typography.bodyLarge)
                                        Text(
                                            text = cal.accountLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    when {
                                        !cal.isSynced -> {
                                            NotSyncedCalendarBadge()
                                            Spacer(modifier = Modifier.width(6.dp))
                                        }

                                        !cal.isWritable -> {
                                            ReadOnlyCalendarBadge()
                                            Spacer(modifier = Modifier.width(6.dp))
                                        }
                                    }
                                    RadioButton(selected = cal.id == selectedId, onClick = null)
                                }
                            }
                        }
                    }
                }
                TextButton(
                    onClick = onOpenSyncHelp,
                    modifier = Modifier.testTag("picker_sync_help_btn"),
                ) {
                    Text(text = "Missing a calendar? Sync tips")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(text = "Close") }
        },
    )
}

@Composable
fun OverlayCalendarsPickerDialog(
    calendars: ImmutableList<CalendarDescriptor>,
    selectedIds: ImmutableSet<CalendarId>,
    onToggle: (CalendarId) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    excludedCalendarId: CalendarId? = null,
    onRefresh: () -> Unit = {},
) {
    val candidates =
        remember(calendars, excludedCalendarId) {
            if (excludedCalendarId == null) {
                calendars
            } else {
                calendars.filter { cal -> cal.id != excludedCalendarId }
            }
        }
    val grouped = remember(candidates) { groupCalendarsByCategory(candidates) }
    val hasUnsynced = candidates.any { cal -> !cal.isSynced }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier.testTag("overlay_calendar_picker_dialog"),
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(text = "Overlay Calendars")
                IconButton(onClick = onRefresh) {
                    Icon(imageVector = Icons.Filled.Refresh, contentDescription = "Refresh")
                }
            }
        },
        text = {
            if (grouped.isEmpty()) {
                Text(text = "No calendars found on device.")
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LazyColumn(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                                .heightIn(max = DIALOG_LIST_MAX_DP.dp)
                                .testTag("settings_overlay_calendar_list"),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        grouped.forEach { group ->
                            item(key = "ov_hdr_${group.category.name}") {
                                Text(
                                    text = group.title,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
                                )
                            }
                            items(items = group.calendars, key = { cal -> "ov_${cal.id.value}" }) { cal ->
                                val checked = cal.id in selectedIds
                                Row(
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .clickable { onToggle(cal.id) }
                                            .padding(vertical = 6.dp)
                                            .testTag("settings_overlay_option_${cal.id.value}"),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        modifier =
                                            Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(Color(cal.color.value)),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(text = cal.displayName, style = MaterialTheme.typography.bodyLarge)
                                        Text(
                                            text = cal.accountLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    if (!cal.isSynced) {
                                        NotSyncedCalendarBadge()
                                        Spacer(modifier = Modifier.width(6.dp))
                                    }
                                    Checkbox(checked = checked, onCheckedChange = null)
                                }
                            }
                        }
                    }
                    if (hasUnsynced) {
                        NotSyncedCalendarHintCard()
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(text = "Done") }
        },
    )
}

@Composable
fun WeekStartPickerDialog(
    selected: WeekStartPreference,
    onSelect: (WeekStartPreference) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier.testTag("week_start_picker_dialog"),
        title = { Text(text = "Week Start Day") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                WeekStartPreference.entries.forEach { option ->
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelect(option)
                                    onDismiss()
                                }.padding(vertical = 8.dp)
                                .testTag("week_start_option_${option.name}"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = option == selected, onClick = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = weekStartLabel(option), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(text = "Cancel") }
        },
    )
}

fun weekStartLabel(preference: WeekStartPreference): String =
    when (preference) {
        WeekStartPreference.SYSTEM -> "System default"
        WeekStartPreference.SUNDAY -> "Sunday"
        WeekStartPreference.MONDAY -> "Monday"
    }

private const val DIALOG_LIST_MAX_DP = 320
