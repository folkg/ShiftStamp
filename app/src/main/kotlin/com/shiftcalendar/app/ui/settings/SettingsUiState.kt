package com.shiftcalendar.app.ui.settings

import androidx.compose.runtime.Immutable
import com.shiftcalendar.core.domain.model.CalendarDescriptor
import com.shiftcalendar.core.domain.model.CalendarId
import com.shiftcalendar.core.domain.model.WeekStartPreference
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf

@Immutable
data class SettingsStatusMessage(
    val id: Long,
    val text: String,
)

@Immutable
data class SettingsUiState(
    val targetCalendarId: CalendarId? = null,
    val targetCalendarSummary: String = "Not selected",
    val isTargetCalendarReadOnly: Boolean = false,
    val overlayCalendarIds: ImmutableSet<CalendarId> = persistentSetOf(),
    val overlaySummary: String = "None",
    val weekStart: WeekStartPreference = WeekStartPreference.SYSTEM,
    val availableCalendars: ImmutableList<CalendarDescriptor> = persistentListOf(),
    val isLoadingCalendars: Boolean = false,
    val isCreatingLocalCalendar: Boolean = false,
    val statusMessage: SettingsStatusMessage? = null,
)
