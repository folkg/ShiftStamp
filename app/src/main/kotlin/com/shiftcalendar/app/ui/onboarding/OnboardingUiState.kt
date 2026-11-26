package com.shiftcalendar.app.ui.onboarding

import androidx.compose.runtime.Immutable
import com.shiftcalendar.core.domain.model.CalendarDescriptor
import com.shiftcalendar.core.domain.model.CalendarId
import com.shiftcalendar.core.domain.model.ShiftType
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf

enum class OnboardingStep {
    PERMISSION,
    TARGET_CALENDAR,
    OVERLAY_CALENDARS,
    STARTER_TYPES,
}

@Immutable
data class OnboardingUiState(
    val step: OnboardingStep = OnboardingStep.PERMISSION,
    val hasCalendarPermission: Boolean = false,
    val calendars: ImmutableList<CalendarDescriptor> = persistentListOf(),
    val selectedTargetCalendarId: CalendarId? = null,
    val selectedOverlayCalendarIds: ImmutableSet<CalendarId> = persistentSetOf(),
    val starterTypes: ImmutableList<ShiftType> = persistentListOf(),
    val isLoadingCalendars: Boolean = false,
    val isCreatingLocalCalendar: Boolean = false,
    val errorMessage: String? = null,
)
