package com.shiftcalendar.core.domain.fake

import com.shiftcalendar.core.domain.model.CalendarId
import com.shiftcalendar.core.domain.model.CalendarIdentity
import com.shiftcalendar.core.domain.model.UserSettings
import com.shiftcalendar.core.domain.model.WeekStartPreference
import com.shiftcalendar.core.domain.port.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** In-memory [SettingsRepository] for unit tests. */
public class FakeSettingsRepository(
    initialSettings: UserSettings = UserSettings(),
) : SettingsRepository {
    private val settingsFlow = MutableStateFlow(initialSettings)

    override fun observeSettings(): Flow<UserSettings> = settingsFlow

    override suspend fun setTargetCalendarId(calendarId: CalendarId?) {
        settingsFlow.update { current -> current.copy(targetCalendarId = calendarId) }
    }

    override suspend fun setTargetCalendarIdentity(identity: CalendarIdentity?) {
        settingsFlow.update { current -> current.copy(targetCalendarIdentity = identity) }
    }

    override suspend fun setOverlayCalendarIds(calendarIds: Set<CalendarId>) {
        settingsFlow.update { current -> current.copy(overlayCalendarIds = calendarIds) }
    }

    override suspend fun setOverlayCalendarIdentities(identities: Set<CalendarIdentity>) {
        settingsFlow.update { current -> current.copy(overlayCalendarIdentities = identities) }
    }

    override suspend fun setWeekStart(weekStart: WeekStartPreference) {
        settingsFlow.update { current -> current.copy(weekStart = weekStart) }
    }

    override suspend fun setOnboardingCompleted(completed: Boolean) {
        settingsFlow.update { current -> current.copy(onboardingCompleted = completed) }
    }
}
