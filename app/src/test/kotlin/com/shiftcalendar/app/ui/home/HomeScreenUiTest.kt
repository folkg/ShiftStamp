package com.shiftcalendar.app.ui.home

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import com.google.common.truth.Truth.assertThat
import com.kizitonwose.calendar.core.CalendarDay
import com.kizitonwose.calendar.core.DayPosition
import com.shiftcalendar.app.ui.theme.ShiftCalendarTheme
import com.shiftcalendar.core.domain.fake.FakeCalendarSource
import com.shiftcalendar.core.domain.fake.FakeExternalEventSource
import com.shiftcalendar.core.domain.fake.FakeSettingsRepository
import com.shiftcalendar.core.domain.fake.FakeShiftStore
import com.shiftcalendar.core.domain.fake.FakeShiftTypeRepository
import com.shiftcalendar.core.domain.model.ArgbColor
import com.shiftcalendar.core.domain.model.CalendarDescriptor
import com.shiftcalendar.core.domain.model.CalendarId
import com.shiftcalendar.core.domain.model.ExternalCalendarEvent
import com.shiftcalendar.core.domain.model.ShiftAssignment
import com.shiftcalendar.core.domain.model.ShiftAvailability
import com.shiftcalendar.core.domain.model.ShiftId
import com.shiftcalendar.core.domain.model.ShiftTypeId
import com.shiftcalendar.core.domain.model.ShiftTypeSnapshot
import com.shiftcalendar.core.domain.model.ShortCode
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
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class HomeScreenUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val zoneId = ZoneId.of("America/Chicago")
    private val clock = Clock.fixed(Instant.parse("2026-11-15T12:00:00Z"), zoneId)
    private val calendarId = CalendarId("cal-shifts")
    private val readOnlyCalendarId = CalendarId("cal-readonly")
    private val overlayId = CalendarId("cal-personal")
    private var seq = 1
    private val starterTypes = StarterShiftTypes.createDefaults(IdGenerator { "t-${seq++}" })

    private fun createViewModel(targetCalendarId: CalendarId = calendarId): Pair<HomeViewModel, FakeShiftStore> {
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
        val calendarSource =
            FakeCalendarSource(
                listOf(
                    CalendarDescriptor(calendarId, "Shifts", "user@gmail.com", ArgbColor(0xFF1E88E5.toInt()), true),
                    CalendarDescriptor(
                        readOnlyCalendarId,
                        "Rota",
                        "team@org.com",
                        ArgbColor(0xFF8E24AA.toInt()),
                        false,
                    ),
                ),
            )
        val settingsRepo =
            FakeSettingsRepository(
                UserSettings(
                    targetCalendarId = targetCalendarId,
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
                        calendarSource = calendarSource,
                    ),
                clock = clock,
                zoneId = zoneId,
            )
        return vm to store
    }

    @Test
    fun `stamp mode auto-advances and disables Remove on empty days`() {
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
        composeRule.onNodeWithTag("stamp_clear_next_btn").assertIsNotEnabled()

        // Tap DAY -> stamps Nov 15 and advances to Nov 16
        composeRule.onNodeWithTag("stamp_btn_DAY").performClick()
        composeRule.waitForIdle()
        assertThat(store.snapshot(calendarId)[LocalDate.of(2026, 11, 15)]?.typeId)
            .isEqualTo(starterTypes[0].id)

        // Step back to Nov 15 -> Remove tile is now enabled
        composeRule.onNodeWithTag("stamp_back_btn").performClick()
        composeRule.onNodeWithTag("stamp_clear_next_btn").assertIsEnabled()

        // Tap Undo twice/once -> first test Remove tile clears Nov 15, then Undo restores it, then Undo reverts stamp
        composeRule.onNodeWithTag("stamp_clear_next_btn").performClick()
        composeRule.waitForIdle()
        assertThat(store.snapshot(calendarId)).isEmpty()

        composeRule.onNodeWithTag("stamp_undo_btn").performClick()
        composeRule.waitForIdle()
        assertThat(store.snapshot(calendarId)[LocalDate.of(2026, 11, 15)]?.typeId)
            .isEqualTo(starterTypes[0].id)

        composeRule.onNodeWithTag("stamp_undo_btn").performClick()
        composeRule.waitForIdle()
        assertThat(store.snapshot(calendarId)).isEmpty()

        composeRule.onNodeWithTag("stamp_done_btn").performClick()
        composeRule.onNodeWithTag("stamp_mode_bar").assertDoesNotExist()
    }

    @Test
    fun `multi-select uses InputChip, disables Remove until shift selected, and batch applies`() {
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
        composeRule.onNodeWithTag("multi_select_clear_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("multi_select_count", useUnmergedTree = true).assertTextContains("1 selected")
        composeRule.onNodeWithTag("multi_select_done_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("batch_clear_btn").assertTextContains("Remove")
        composeRule.onNodeWithTag("batch_clear_btn").assertIsNotEnabled()

        // Swiping across a day cell does NOT drag-select extra days
        composeRule.onNodeWithTag("day_2026-11-10").performTouchInput { swipeRight() }
        composeRule.onNodeWithTag("multi_select_count", useUnmergedTree = true).assertTextContains("1 selected")

        // Clear selection via InputChip -> resets to 0 selected and disables chip & Remove
        composeRule.onNodeWithTag("multi_select_clear_btn").performClick()
        composeRule.onNodeWithTag("multi_select_count", useUnmergedTree = true).assertTextContains("0 selected")
        composeRule.onNodeWithTag("multi_select_clear_btn").assertIsNotEnabled()
        composeRule.onNodeWithTag("batch_clear_btn").assertIsNotEnabled()

        // Select empty Nov 10 + assigned Nov 12 -> Remove becomes enabled
        composeRule.onNodeWithTag("day_2026-11-10").performClick()
        composeRule.onNodeWithTag("batch_clear_btn").assertIsNotEnabled()
        composeRule.onNodeWithTag("day_2026-11-12").performClick()
        composeRule.onNodeWithTag("multi_select_count", useUnmergedTree = true).assertTextContains("2 selected")
        composeRule.onNodeWithTag("batch_clear_btn").assertIsEnabled()

        composeRule.onNodeWithTag("batch_btn_N").performClick()
        composeRule.onNodeWithTag("replace_confirm_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("confirm_replace_btn").performClick()
        composeRule.waitForIdle()

        val snapshot = store.snapshot(calendarId)
        assertThat(snapshot.keys).containsExactly(LocalDate.of(2026, 11, 10), LocalDate.of(2026, 11, 12))
        assertThat(snapshot[LocalDate.of(2026, 11, 12)]?.typeId).isEqualTo(starterTypes[1].id)
    }

    @Test
    fun `day detail sheet shows smart assign label and supports editing and clearing`() {
        val (vm, store) = createViewModel()
        composeRule.setContent {
            ShiftCalendarTheme {
                HomeRoute(onNavigateToShiftTypes = {}, viewModel = vm)
            }
        }
        composeRule.waitForIdle()

        // Tap Nov 16 which has Dentist Appointment overlay and no shift -> "Assign shift"
        composeRule.onNodeWithTag("day_2026-11-16").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("day_detail_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("detail_done_btn").assertDoesNotExist()
        composeRule.onNodeWithTag("detail_assign_header").assertTextEquals("Assign shift")

        // Assign Day shift in 1 tap from chip -> auto-dismisses sheet so updated tile shows immediately
        composeRule.onNodeWithTag("detail_chip_DAY").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        assertThat(store.snapshot(calendarId)[LocalDate.of(2026, 11, 16)]?.typeId)
            .isEqualTo(starterTypes[0].id)
        composeRule.onNodeWithTag("day_detail_sheet").assertDoesNotExist()

        // Reopen sheet when shift exists -> "Switch shift"
        composeRule.onNodeWithTag("day_2026-11-16").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("detail_assign_header").performScrollTo().assertTextEquals("Switch shift")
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

    @Test
    fun `read-only calendar hides edit actions and opens view-only detail sheet`() {
        val (vm, store) = createViewModel(targetCalendarId = readOnlyCalendarId)
        runBlocking {
            store.seed(
                readOnlyCalendarId,
                listOf(
                    ShiftAssignment(
                        id = ShiftId("ro-16"),
                        date = LocalDate.of(2026, 11, 16),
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
                HomeRoute(onNavigateToShiftTypes = {}, onNavigateToSettings = {}, viewModel = vm)
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("enter_stamp_btn").assertDoesNotExist()
        composeRule.onNodeWithTag("day_2026-11-10").performTouchInput { longClick() }
        composeRule.onNodeWithTag("multi_select_bar").assertDoesNotExist()

        composeRule.onNodeWithTag("home_overflow_btn").performClick()
        composeRule.onNodeWithTag("menu_shift_types").assertDoesNotExist()
        composeRule.onNodeWithTag("menu_copy_month").assertDoesNotExist()
        composeRule.onNodeWithTag("menu_settings").assertIsDisplayed()

        composeRule.onNodeWithTag("day_2026-11-16").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("day_detail_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("read_only_badge").assertIsDisplayed()
        composeRule.onNodeWithTag("remove_shift_btn").assertDoesNotExist()
        composeRule.onNodeWithTag("edit_instance_btn").assertDoesNotExist()
        composeRule.onNodeWithTag("detail_assign_header").assertDoesNotExist()
        composeRule.onNodeWithTag("overlay_event_ev-1").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `computeMonthlyShiftCounts counts visible month only and hides zero-count types`() {
        val extTypeId = ShiftTypeId("ext-swg")
        val assignments =
            mapOf(
                LocalDate.of(2026, 11, 5) to
                    ShiftAssignment(
                        id = ShiftId("a1"),
                        date = LocalDate.of(2026, 11, 5),
                        typeId = starterTypes[0].id,
                        schedule = starterTypes[0].defaultSchedule,
                        availability = ShiftAvailability.FREE,
                    ),
                LocalDate.of(2026, 11, 6) to
                    ShiftAssignment(
                        id = ShiftId("a2"),
                        date = LocalDate.of(2026, 11, 6),
                        typeId = starterTypes[0].id,
                        schedule = starterTypes[0].defaultSchedule,
                        availability = ShiftAvailability.FREE,
                    ),
                LocalDate.of(2026, 11, 7) to
                    ShiftAssignment(
                        id = ShiftId("a3"),
                        date = LocalDate.of(2026, 11, 7),
                        typeId = extTypeId,
                        schedule = starterTypes[2].defaultSchedule,
                        availability = ShiftAvailability.FREE,
                        typeSnapshot =
                            ShiftTypeSnapshot(
                                id = extTypeId,
                                name = "Swing Shift",
                                shortCode = ShortCode("SWG"),
                                color = ArgbColor(0xFFEF8C00.toInt()),
                                availability = ShiftAvailability.FREE,
                            ),
                    ),
                // Next month should be ignored
                LocalDate.of(2026, 12, 1) to
                    ShiftAssignment(
                        id = ShiftId("dec-1"),
                        date = LocalDate.of(2026, 12, 1),
                        typeId = starterTypes[1].id,
                        schedule = starterTypes[1].defaultSchedule,
                        availability = ShiftAvailability.BUSY,
                    ),
            )

        val counts =
            computeMonthlyShiftCounts(
                month = YearMonth.of(2026, 11),
                assignments = assignments,
                shiftTypes = starterTypes,
                shiftTypesById = starterTypes.associateBy { item -> item.id },
            )

        assertThat(counts)
            .containsExactly(
                MonthlyShiftCount(starterTypes[0].id, starterTypes[0].name, starterTypes[0].color, 2),
                MonthlyShiftCount(extTypeId, "Swing Shift", ArgbColor(0xFFEF8C00.toInt()), 1),
            ).inOrder()
    }

    @Test
    fun `monthly shift count strip hides on empty month and displays full names with counts`() {
        val (vm, store) = createViewModel()
        composeRule.setContent {
            ShiftCalendarTheme {
                HomeRoute(onNavigateToShiftTypes = {}, viewModel = vm)
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("monthly_shift_summary").assertDoesNotExist()

        runBlocking {
            store.seed(
                calendarId,
                listOf(
                    ShiftAssignment(
                        id = ShiftId("s-10"),
                        date = LocalDate.of(2026, 11, 10),
                        typeId = starterTypes[0].id,
                        schedule = starterTypes[0].defaultSchedule,
                        availability = ShiftAvailability.FREE,
                        typeSnapshot = starterTypes[0].toSnapshot(),
                    ),
                    ShiftAssignment(
                        id = ShiftId("s-11"),
                        date = LocalDate.of(2026, 11, 11),
                        typeId = starterTypes[0].id,
                        schedule = starterTypes[0].defaultSchedule,
                        availability = ShiftAvailability.FREE,
                        typeSnapshot = starterTypes[0].toSnapshot(),
                    ),
                    ShiftAssignment(
                        id = ShiftId("s-12"),
                        date = LocalDate.of(2026, 11, 12),
                        typeId = starterTypes[1].id,
                        schedule = starterTypes[1].defaultSchedule,
                        availability = ShiftAvailability.BUSY,
                        typeSnapshot = starterTypes[1].toSnapshot(),
                    ),
                ),
            )
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("monthly_shift_summary").assertIsDisplayed()
        composeRule.onNodeWithTag("month_count_${starterTypes[0].id.value}").assertTextContains("2")
        composeRule.onNodeWithTag("month_count_${starterTypes[0].id.value}").assertTextContains("Day")
        composeRule.onNodeWithTag("month_count_${starterTypes[1].id.value}").assertTextContains("1")
        composeRule.onNodeWithTag("month_count_${starterTypes[1].id.value}").assertTextContains("Night")
        // Zero-count Off shift type is hidden
        composeRule.onNodeWithTag("month_count_${starterTypes[2].id.value}").assertDoesNotExist()
        composeRule.onNodeWithText("Off").assertDoesNotExist()
    }

    @Test
    fun `snackbar lifts Stamp FAB above bar and swiping dismisses it back to rest`() {
        val (vm, _) = createViewModel()
        composeRule.setContent {
            ShiftCalendarTheme {
                HomeRoute(onNavigateToShiftTypes = {}, viewModel = vm)
            }
        }
        composeRule.waitForIdle()

        val restingFabBounds = composeRule.onNodeWithTag("enter_stamp_btn").getUnclippedBoundsInRoot()

        // Assign a shift via day detail sheet to trigger the undo snackbar
        composeRule.onNodeWithTag("day_2026-11-16").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("detail_chip_DAY").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()

        // Snackbar is shown and Stamp FAB remains visible above it
        composeRule.onNodeWithTag("dismissible_snackbar").assertIsDisplayed()
        composeRule.onNodeWithTag("enter_stamp_btn").assertIsDisplayed()
        val liftedFabBounds = composeRule.onNodeWithTag("enter_stamp_btn").getUnclippedBoundsInRoot()
        val snackbarBounds = composeRule.onNodeWithTag("dismissible_snackbar").getUnclippedBoundsInRoot()
        assertThat(liftedFabBounds.top.value).isLessThan(restingFabBounds.top.value)
        assertThat(liftedFabBounds.bottom.value).isAtMost(snackbarBounds.top.value)

        // Swiping the snackbar dismisses it and returns the FAB to its resting position
        composeRule.onNodeWithTag("dismissible_snackbar").performTouchInput { swipeRight() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dismissible_snackbar").assertDoesNotExist()
        val restoredFabBounds = composeRule.onNodeWithTag("enter_stamp_btn").getUnclippedBoundsInRoot()
        assertThat(restoredFabBounds.top.value).isWithin(1f).of(restingFabBounds.top.value)
    }

    @Test
    fun `month title stays visible in Stamp Mode and Done offers Undo snackbar for session`() {
        val (vm, store) = createViewModel()
        composeRule.setContent {
            ShiftCalendarTheme {
                HomeRoute(onNavigateToShiftTypes = {}, viewModel = vm)
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("enter_stamp_btn").performClick()
        composeRule.waitForIdle()

        // Month title remains visible instead of being replaced by "Stamp Mode"
        composeRule.onNodeWithTag("month_title").assertIsDisplayed()
        composeRule.onNodeWithText("Stamp Mode").assertDoesNotExist()

        // Stamp Nov 15 and Nov 16, then tap Done
        composeRule.onNodeWithTag("stamp_btn_DAY").performClick()
        composeRule.onNodeWithTag("stamp_btn_N").performClick()
        composeRule.waitForIdle()
        assertThat(store.snapshot(calendarId)).hasSize(2)

        composeRule.onNodeWithTag("stamp_done_btn").performClick()
        composeRule.waitForIdle()

        // Undo snackbar appears for the completed stamp session and reverts both shifts
        composeRule.onNodeWithText("Updated 2 shifts").assertIsDisplayed()
        composeRule.onNodeWithText("Undo").performClick()
        composeRule.waitForIdle()
        assertThat(store.snapshot(calendarId)).isEmpty()
    }

    @Test
    fun `resolveCellCornerFlags identifies all four outer corners of a month grid`() {
        // December 2026 with Sunday start:
        // Row 0: Nov 29 (InDate, Sun) .. Dec 5 (MonthDate, Sat)
        // Last row: Dec 27 (MonthDate, Sun) .. Dec 31 (MonthDate, Thu), Jan 1-2 (OutDate, Fri-Sat)
        assertThat(
            resolveCellCornerFlags(CalendarDay(LocalDate.of(2026, 11, 29), DayPosition.InDate), DayOfWeek.SUNDAY),
        ).isEqualTo(DayCellCornerFlags(isTopStart = true))

        assertThat(
            resolveCellCornerFlags(CalendarDay(LocalDate.of(2026, 12, 5), DayPosition.MonthDate), DayOfWeek.SUNDAY),
        ).isEqualTo(DayCellCornerFlags(isTopEnd = true))

        assertThat(
            resolveCellCornerFlags(CalendarDay(LocalDate.of(2026, 12, 27), DayPosition.MonthDate), DayOfWeek.SUNDAY),
        ).isEqualTo(DayCellCornerFlags(isBottomStart = true))

        assertThat(
            resolveCellCornerFlags(CalendarDay(LocalDate.of(2027, 1, 2), DayPosition.OutDate), DayOfWeek.SUNDAY),
        ).isEqualTo(DayCellCornerFlags(isBottomEnd = true))

        assertThat(
            resolveCellCornerFlags(CalendarDay(LocalDate.of(2026, 12, 15), DayPosition.MonthDate), DayOfWeek.SUNDAY),
        ).isEqualTo(DayCellCornerFlags())
    }
}
