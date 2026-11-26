package com.shiftcalendar.app.ui.home

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import com.google.common.truth.Truth.assertThat
import com.shiftcalendar.app.ui.theme.ShiftCalendarTheme
import com.shiftcalendar.core.domain.fake.FakeExternalEventSource
import com.shiftcalendar.core.domain.fake.FakeSettingsRepository
import com.shiftcalendar.core.domain.fake.FakeShiftStore
import com.shiftcalendar.core.domain.fake.FakeShiftTypeRepository
import com.shiftcalendar.core.domain.model.ArgbColor
import com.shiftcalendar.core.domain.model.CalendarId
import com.shiftcalendar.core.domain.model.ExternalCalendarEvent
import com.shiftcalendar.core.domain.model.ShiftAssignment
import com.shiftcalendar.core.domain.model.ShiftAvailability
import com.shiftcalendar.core.domain.model.ShiftId
import com.shiftcalendar.core.domain.model.UserSettings
import com.shiftcalendar.core.domain.port.IdGenerator
import com.shiftcalendar.core.domain.usecase.AssignShiftsUseCase
import com.shiftcalendar.core.domain.usecase.CopyPreviousMonthUseCase
import com.shiftcalendar.core.domain.usecase.ReconcileShiftTypesUseCase
import com.shiftcalendar.core.domain.usecase.StarterShiftTypes
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class HomeScreenUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val zoneId = ZoneId.of("America/Chicago")
    private val clock = Clock.fixed(Instant.parse("2026-11-15T12:00:00Z"), zoneId)
    private val calendarId = CalendarId("cal-shifts")
    private val overlayId = CalendarId("cal-personal")
    private var seq = 1
    private val starterTypes = StarterShiftTypes.createDefaults(IdGenerator { "t-${seq++}" })

    private fun createViewModel(): Pair<HomeViewModel, FakeShiftStore> {
        val store = FakeShiftStore()
        val ext =
            FakeExternalEventSource(
                listOf(
                    ExternalCalendarEvent(
                        providerEventId = "ev-1",
                        calendarId = overlayId,
                        title = "Dentist Appointment",
                        startDate = LocalDate.of(2026, 11, 16),
                        endDateInclusive = LocalDate.of(2026, 11, 16),
                        startTime = LocalTime.of(9, 0),
                        endTime = LocalTime.of(10, 0),
                        isAllDay = false,
                        calendarColor = ArgbColor(0xFF00897B.toInt()),
                    ),
                ),
            )
        val typeRepo = FakeShiftTypeRepository(starterTypes)
        val settingsRepo =
            FakeSettingsRepository(
                UserSettings(
                    targetCalendarId = calendarId,
                    overlayCalendarIds = setOf(overlayId),
                    onboardingCompleted = true,
                ),
            )
        val vm =
            HomeViewModel(
                shiftStore = store,
                externalEventSource = ext,
                shiftTypeRepository = typeRepo,
                settingsRepository = settingsRepo,
                useCases =
                    HomeUseCases(
                        assignShifts = AssignShiftsUseCase(store, IdGenerator { "s-${seq++}" }),
                        copyPreviousMonth = CopyPreviousMonthUseCase(store, IdGenerator { "c-${seq++}" }),
                        reconcileShiftTypes = ReconcileShiftTypesUseCase(typeRepo),
                    ),
                clock = clock,
                zoneId = zoneId,
            )
        return vm to store
    }

    @Test
    fun `stamp mode auto-advances and undo restores prior state`() {
        val (vm, store) = createViewModel()
        composeRule.setContent {
            ShiftCalendarTheme {
                HomeRoute(onNavigateToShiftTypes = {}, viewModel = vm)
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("enter_stamp_btn").performClick()
        composeRule.onNodeWithTag("stamp_mode_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("stamp_clear_next_btn").assertTextContains("Remove")

        // Tap DAY -> stamps Nov 15 and advances to Nov 16
        composeRule.onNodeWithTag("stamp_btn_DAY").performClick()
        composeRule.waitForIdle()
        assertThat(store.snapshot(calendarId)[LocalDate.of(2026, 11, 15)]?.typeId)
            .isEqualTo(starterTypes[0].id)

        // Tap Undo -> reverts Nov 15
        composeRule.onNodeWithTag("stamp_undo_btn").performClick()
        composeRule.waitForIdle()
        assertThat(store.snapshot(calendarId)).isEmpty()

        composeRule.onNodeWithTag("stamp_done_btn").performClick()
        composeRule.onNodeWithTag("stamp_mode_bar").assertDoesNotExist()
    }

    @Test
    fun `multi-select uses scattered taps only without drag selection and batch applies`() {
        val (vm, store) = createViewModel()
        runBlocking {
            store.seed(
                calendarId,
                listOf(
                    ShiftAssignment(
                        id = ShiftId("existing-12"),
                        date = LocalDate.of(2026, 11, 12),
                        typeId = starterTypes[0].id,
                        schedule = starterTypes[0].defaultSchedule,
                        availability = ShiftAvailability.FREE,
                        typeSnapshot = starterTypes[0].toSnapshot(),
                    ),
                ),
            )
        }

        composeRule.setContent {
            ShiftCalendarTheme {
                HomeRoute(onNavigateToShiftTypes = {}, viewModel = vm)
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("day_2026-11-10").performTouchInput { longClick() }
        composeRule.onNodeWithTag("multi_select_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("multi_select_count").assertTextContains("1 selected")
        composeRule.onNodeWithTag("multi_select_done_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("multi_select_clear_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("batch_clear_btn").assertTextContains("Remove")

        // Swiping across a day cell does NOT drag-select extra days
        composeRule.onNodeWithTag("day_2026-11-10").performTouchInput { swipeRight() }
        composeRule.onNodeWithTag("multi_select_count").assertTextContains("1 selected")

        // Clear selection from bottom bar -> resets to 0 selected, then re-select scattered dates
        composeRule.onNodeWithTag("multi_select_clear_btn").performClick()
        composeRule.onNodeWithTag("multi_select_count").assertTextContains("0 selected")
        composeRule.onNodeWithTag("day_2026-11-10").performClick()
        composeRule.onNodeWithTag("multi_select_count").assertTextContains("1 selected")

        // Tap scattered second date with existing shift
        composeRule.onNodeWithTag("day_2026-11-12").performClick()
        composeRule.onNodeWithTag("multi_select_count").assertTextContains("2 selected")

        composeRule.onNodeWithTag("batch_btn_N").performClick()
        composeRule.onNodeWithTag("replace_confirm_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("confirm_replace_btn").performClick()
        composeRule.waitForIdle()

        val snapshot = store.snapshot(calendarId)
        assertThat(snapshot.keys).containsExactly(LocalDate.of(2026, 11, 10), LocalDate.of(2026, 11, 12))
        assertThat(snapshot[LocalDate.of(2026, 11, 12)]?.typeId).isEqualTo(starterTypes[1].id)
    }

    @Test
    fun `day detail sheet displays overlay events and supports editing and clearing`() {
        val (vm, store) = createViewModel()
        composeRule.setContent {
            ShiftCalendarTheme {
                HomeRoute(onNavigateToShiftTypes = {}, viewModel = vm)
            }
        }
        composeRule.waitForIdle()

        // Tap Nov 16 which has Dentist Appointment overlay
        composeRule.onNodeWithTag("day_2026-11-16").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("day_detail_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("detail_done_btn").assertDoesNotExist()

        // Assign Day shift in 1 tap from chip -> auto-dismisses sheet so updated tile shows immediately
        composeRule.onNodeWithTag("detail_chip_DAY").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        assertThat(store.snapshot(calendarId)[LocalDate.of(2026, 11, 16)]?.typeId)
            .isEqualTo(starterTypes[0].id)
        composeRule.onNodeWithTag("day_detail_sheet").assertDoesNotExist()

        // Reopen sheet to edit instance note and verify custom schedule flag is set
        composeRule.onNodeWithTag("day_2026-11-16").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("edit_instance_btn").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("instance_note_field").performScrollTo()
        composeRule.onNodeWithTag("instance_note_field").performSemanticsAction(SemanticsActions.SetText) { setText ->
            setText(
                androidx.compose.ui.text
                    .AnnotatedString("Clinic cover"),
            )
        }
        composeRule
            .onNodeWithTag(
                "save_instance_btn",
            ).performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        val edited = store.snapshot(calendarId)[LocalDate.of(2026, 11, 16)]
        assertThat(edited?.hasCustomSchedule).isTrue()
        assertThat(edited?.note).isEqualTo("Clinic cover")

        // Overlay event renders in full inside sheet
        composeRule.onNodeWithTag("overlay_event_ev-1").performScrollTo().assertIsDisplayed()

        // Remove shift
        composeRule.onNodeWithTag("remove_shift_btn").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        assertThat(store.snapshot(calendarId)).isEmpty()
    }
}
