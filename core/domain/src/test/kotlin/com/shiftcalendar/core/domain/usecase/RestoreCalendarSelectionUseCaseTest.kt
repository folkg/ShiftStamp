package com.shiftcalendar.core.domain.usecase

import com.google.common.truth.Truth.assertThat
import com.shiftcalendar.core.domain.fake.FakeCalendarSource
import com.shiftcalendar.core.domain.fake.FakeSettingsRepository
import com.shiftcalendar.core.domain.model.ArgbColor
import com.shiftcalendar.core.domain.model.CalendarAccountCategory
import com.shiftcalendar.core.domain.model.CalendarDescriptor
import com.shiftcalendar.core.domain.model.CalendarId
import com.shiftcalendar.core.domain.model.CalendarIdentity
import com.shiftcalendar.core.domain.model.UserSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test

class RestoreCalendarSelectionUseCaseTest {
    @Test
    fun `rebinds target and overlay calendar IDs when numeric device IDs change after restore`() =
        runTest {
            val shiftsIdentity = CalendarIdentity("Shifts", "user@gmail.com", CalendarAccountCategory.GOOGLE)
            val outlookIdentity =
                CalendarIdentity("Team Calendar", "user@company.com", CalendarAccountCategory.OUTLOOK)

            val settingsRepo =
                FakeSettingsRepository(
                    UserSettings(
                        targetCalendarId = CalendarId("3"),
                        overlayCalendarIds = setOf(CalendarId("4")),
                        onboardingCompleted = true,
                        targetCalendarIdentity = shiftsIdentity,
                        overlayCalendarIdentities = setOf(outlookIdentity),
                    ),
                )
            val calendarSource =
                FakeCalendarSource(
                    listOf(
                        CalendarDescriptor(
                            id = CalendarId("7"),
                            displayName = "Shifts",
                            accountLabel = "user@gmail.com",
                            color = ArgbColor(0xFF1E88E5.toInt()),
                            isWritable = true,
                            category = CalendarAccountCategory.GOOGLE,
                        ),
                        CalendarDescriptor(
                            id = CalendarId("8"),
                            displayName = "Team Calendar",
                            accountLabel = "user@company.com",
                            color = ArgbColor(0xFF00897B.toInt()),
                            isWritable = false,
                            category = CalendarAccountCategory.OUTLOOK,
                        ),
                    ),
                )

            RestoreCalendarSelectionUseCase(calendarSource, settingsRepo).invoke()

            val updated = settingsRepo.observeSettings().first()
            assertThat(updated.targetCalendarId).isEqualTo(CalendarId("7"))
            assertThat(updated.overlayCalendarIds).containsExactly(CalendarId("8"))
        }

    @Test
    fun `does not overwrite target ID when existing numeric ID already matches saved identity`() =
        runTest {
            val shiftsIdentity = CalendarIdentity("Shifts", "user@gmail.com", CalendarAccountCategory.GOOGLE)
            val settingsRepo =
                FakeSettingsRepository(
                    UserSettings(
                        targetCalendarId = CalendarId("1"),
                        onboardingCompleted = true,
                        targetCalendarIdentity = shiftsIdentity,
                    ),
                )
            val calendarSource =
                FakeCalendarSource(
                    listOf(
                        CalendarDescriptor(
                            id = CalendarId("1"),
                            displayName = "Shifts",
                            accountLabel = "user@gmail.com",
                            color = ArgbColor(0xFF1E88E5.toInt()),
                            isWritable = true,
                            category = CalendarAccountCategory.GOOGLE,
                        ),
                    ),
                )

            RestoreCalendarSelectionUseCase(calendarSource, settingsRepo).invoke()

            val updated = settingsRepo.observeSettings().first()
            assertThat(updated.targetCalendarId).isEqualTo(CalendarId("1"))
        }
}
