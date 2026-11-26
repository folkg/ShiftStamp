package com.shiftcalendar.app.ui.shifttypes

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import com.google.common.truth.Truth.assertThat
import com.shiftcalendar.app.ui.components.argbToHsv
import com.shiftcalendar.app.ui.theme.ShiftCalendarTheme
import com.shiftcalendar.app.ui.theme.ShiftColorPalette
import com.shiftcalendar.core.domain.fake.FakeSettingsRepository
import com.shiftcalendar.core.domain.fake.FakeShiftStore
import com.shiftcalendar.core.domain.fake.FakeShiftTypeRepository
import com.shiftcalendar.core.domain.model.ArgbColor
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

        // List rows show only shift name and schedule time without Free/Busy subtitle
        composeRule.onNodeWithText("07:00–19:00").assertIsDisplayed()
        composeRule.onNodeWithText("Free", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("Busy", substring = true).assertDoesNotExist()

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

    @Test
    fun `custom color picker replaces hex field and applies picked color`() {
        var seq = 1
        val repo = FakeShiftTypeRepository(StarterShiftTypes.createDefaults(IdGenerator { "t-${seq++}" }))
        val store = FakeShiftStore()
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

        composeRule.onNodeWithTag("add_shift_type_fab").performClick()
        composeRule.onNodeWithText("Custom hex").assertDoesNotExist()
        composeRule.onNodeWithTag("type_name_input").performTextInput("Swing")
        composeRule.onNodeWithTag("open_custom_color_btn").performScrollTo().performClick()
        composeRule.onNodeWithTag("custom_color_picker_dialog").assertIsDisplayed()

        composeRule.onNodeWithTag("custom_color_hue_bar").performTouchInput {
            click(Offset(visibleSize.width * 0.15f, visibleSize.height / 2f))
        }
        composeRule.onNodeWithTag("custom_color_sv_panel").performTouchInput {
            click(Offset(visibleSize.width * 0.8f, visibleSize.height * 0.2f))
        }
        composeRule.onNodeWithTag("custom_color_apply_btn").performClick()
        composeRule.onNodeWithTag("custom_color_picker_dialog").assertDoesNotExist()
        composeRule.onNodeWithTag("save_shift_type_btn").performClick()
        composeRule.waitForIdle()

        val saved = runBlocking { repo.observeTypes().first() }.firstOrNull { type -> type.name == "Swing" }
        assertThat(saved).isNotNull()
        assertThat(saved?.color).isNotEqualTo(ShiftColorPalette.presets.first())
    }

    @Test
    fun `argbToHsv converts primary red, green, blue and grey accurately`() {
        val (redH, redS, redV) = argbToHsv(ArgbColor(0xFFFF0000.toInt()))
        assertThat(redH).isWithin(0.1f).of(0f)
        assertThat(redS).isWithin(0.01f).of(1f)
        assertThat(redV).isWithin(0.01f).of(1f)

        val (greenH, _, _) = argbToHsv(ArgbColor(0xFF00FF00.toInt()))
        assertThat(greenH).isWithin(0.1f).of(120f)

        val (blueH, _, _) = argbToHsv(ArgbColor(0xFF0000FF.toInt()))
        assertThat(blueH).isWithin(0.1f).of(240f)

        val (greyH, greyS, greyV) = argbToHsv(ArgbColor(0xFF808080.toInt()))
        assertThat(greyH).isWithin(0.1f).of(0f)
        assertThat(greyS).isWithin(0.01f).of(0f)
        assertThat(greyV).isWithin(0.02f).of(0.50f)
    }
}
