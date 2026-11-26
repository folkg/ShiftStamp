package com.shiftcalendar.data.local.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.shiftcalendar.core.domain.model.CalendarAccountCategory
import com.shiftcalendar.core.domain.model.CalendarId
import com.shiftcalendar.core.domain.model.CalendarIdentity
import com.shiftcalendar.core.domain.model.UserSettings
import com.shiftcalendar.core.domain.model.WeekStartPreference
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DataStoreSettingsRepositoryTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `persists target calendar, overlays, week start, and onboarding flag`() =
        runTest {
            val dataStore =
                PreferenceDataStoreFactory.create(
                    scope = backgroundScope,
                    produceFile = { tempFolder.newFile("test_settings.preferences_pb") },
                )
            val repository = DataStoreSettingsRepository(dataStore)

            repository.observeSettings().test {
                assertThat(awaitItem()).isEqualTo(UserSettings())

                repository.setTargetCalendarId(CalendarId("42"))
                assertThat(awaitItem().targetCalendarId).isEqualTo(CalendarId("42"))

                repository.setOverlayCalendarIds(setOf(CalendarId("7"), CalendarId("9")))
                assertThat(awaitItem().overlayCalendarIds)
                    .containsExactly(CalendarId("7"), CalendarId("9"))

                repository.setWeekStart(WeekStartPreference.MONDAY)
                assertThat(awaitItem().weekStart).isEqualTo(WeekStartPreference.MONDAY)

                repository.setOnboardingCompleted(true)
                assertThat(awaitItem().onboardingCompleted).isTrue()

                val targetId = CalendarIdentity("Shifts", "user@gmail.com", CalendarAccountCategory.GOOGLE)
                val overlayId = CalendarIdentity("Personal", "user@gmail.com", CalendarAccountCategory.GOOGLE)
                repository.setTargetCalendarIdentity(targetId)
                assertThat(awaitItem().targetCalendarIdentity).isEqualTo(targetId)

                repository.setOverlayCalendarIdentities(setOf(overlayId))
                val finalState = awaitItem()
                assertThat(finalState.onboardingCompleted).isTrue()
                assertThat(finalState.targetCalendarId).isEqualTo(CalendarId("42"))
                assertThat(finalState.overlayCalendarIdentities).containsExactly(overlayId)
                cancelAndIgnoreRemainingEvents()
            }
        }
}
