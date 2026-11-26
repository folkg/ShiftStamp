package com.shiftcalendar.app.ui.shifttypes

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.google.common.truth.Truth.assertThat
import com.shiftcalendar.app.ui.theme.ShiftCalendarTheme
import com.shiftcalendar.core.domain.fake.FakeSettingsRepository
import com.shiftcalendar.core.domain.fake.FakeShiftStore
import com.shiftcalendar.core.domain.fake.FakeShiftTypeRepository
import com.shiftcalendar.core.domain.model.CalendarId
import com.shiftcalendar.core.domain.model.ShiftAssignment
import com.shiftcalendar.core.domain.model.ShiftAvailability
import com.shiftcalendar.core.domain.model.ShiftId
import com.shiftcalendar.core.domain.model.ShiftSchedule
import com.shiftcalendar.core.domain.model.UserSettings
import com.shiftcalendar.core.domain.port.IdGenerator
import com.shiftcalendar.core.domain.usecase.DeleteShiftTypeUseCase
import com.shiftcalendar.core.domain.usecase.StarterShiftTypes
import com.shiftcalendar.core.domain.usecase.UpdateShiftTypeUseCase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class ShiftTypesScreenUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val zoneId = ZoneId.of("America/Chicago")
    private val clock = Clock.fixed(Instant.parse("2026-11-25T12:00:00Z"), zoneId)
    private val calendarId = CalendarId("cal-shifts")

    @Test
    fun `creates new all-day busy type and shows delete-blocked dialog for in-use type`() {
        var seq = 1
        val starter = StarterShiftTypes.createDefaults(IdGenerator { "t-${seq++}" })
        val store = FakeShiftStore()
        val repo = FakeShiftTypeRepository(starter)
        runBlocking {
            store.seed(
                calendarId,
                listOf(
                    ShiftAssignment(
                        id = ShiftId("used-1"),
                        date = LocalDate.of(2026, 11, 20),
                        typeId = starter[0].id,
                        schedule = starter[0].defaultSchedule,
                        availability = ShiftAvailability.FREE,
                    ),
                ),
            )
        }
        val viewModel =
            ShiftTypesViewModel(
                shiftTypeRepository = repo,
                settingsRepository = FakeSettingsRepository(UserSettings(targetCalendarId = calendarId)),
                updateShiftTypeUseCase = UpdateShiftTypeUseCase(repo, store),
                deleteShiftTypeUseCase = DeleteShiftTypeUseCase(repo, store),
                idGenerator = IdGenerator { "created-${seq++}" },
                clock = clock,
            )

        composeRule.setContent {
            ShiftCalendarTheme {
                ShiftTypesRoute(onBack = {}, viewModel = viewModel)
            }
        }
        composeRule.waitForIdle()

        // Attempt deleting Day type that has an assignment -> blocked dialog appears
        composeRule.onNodeWithTag("delete_type_DAY").performClick()
        composeRule.onNodeWithTag("delete_blocked_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("OK").performClick()

        // Create a new All-Day Busy shift type
        composeRule.onNodeWithTag("add_shift_type_fab").performClick()
        composeRule.onNodeWithTag("shift_type_editor_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("type_name_input").performTextInput("Vacation")
        composeRule.onNodeWithTag("type_all_day_switch").performScrollTo().performClick()
        composeRule.onNodeWithTag("type_busy_switch").performScrollTo().performClick()
        composeRule.onNodeWithTag("save_shift_type_btn").performClick()
        composeRule.waitForIdle()

        val allTypes = runBlocking { repo.observeTypes().first() }
        val vacation = allTypes.firstOrNull { type -> type.name == "Vacation" }
        assertThat(vacation).isNotNull()
        assertThat(vacation?.shortCode?.value).isEqualTo("VAC")
        assertThat(vacation?.defaultSchedule).isEqualTo(ShiftSchedule.AllDay)
        assertThat(vacation?.availability).isEqualTo(ShiftAvailability.BUSY)
    }
}
