package com.shiftcalendar.app.ui.home

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.google.common.truth.Truth.assertThat
import com.shiftcalendar.app.ui.theme.ShiftCalendarTheme
import com.shiftcalendar.core.domain.model.CalendarId
import com.shiftcalendar.core.domain.model.ShiftAssignment
import com.shiftcalendar.core.domain.model.ShiftAvailability
import com.shiftcalendar.core.domain.model.ShiftId
import com.shiftcalendar.core.domain.model.ShiftSchedule
import com.shiftcalendar.core.domain.model.ShiftTypeId
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate
import java.time.YearMonth

@RunWith(RobolectricTestRunner::class)
class HomeErrorStatesUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `renders permission recovery banner and invokes permission request`() {
        var permissionRequested = false
        composeRule.setContent {
            ShiftCalendarTheme {
                HomeScreen(
                    uiState =
                        HomeUiState(
                            visibleMonth = YearMonth.of(2026, 11),
                            today = LocalDate.of(2026, 11, 15),
                            errorBanner = HomeErrorBanner.PermissionDenied,
                        ),
                    onAction = {},
                    onNavigateToShiftTypes = {},
                    onRequestCalendarPermission = { permissionRequested = true },
                )
            }
        }
        composeRule.onNodeWithTag("error_permission_banner").assertIsDisplayed()
        composeRule.onNodeWithText("Grant").performClick()
        assertThat(permissionRequested).isTrue()
    }

    @Test
    fun `renders deleted calendar recovery banner, empty shift types banner, and fallback question tile`() {
        var routedToSettings = false
        var routedToShiftTypes = false
        val legacyDate = LocalDate.of(2026, 11, 18)
        val unknownAssignment =
            ShiftAssignment(
                id = ShiftId("legacy-1"),
                date = legacyDate,
                typeId = ShiftTypeId("missing-type"),
                schedule = ShiftSchedule.AllDay,
                availability = ShiftAvailability.FREE,
                typeSnapshot = null,
            )

        composeRule.setContent {
            ShiftCalendarTheme {
                HomeScreen(
                    uiState =
                        HomeUiState(
                            visibleMonth = YearMonth.of(2026, 11),
                            today = LocalDate.of(2026, 11, 15),
                            targetCalendarId = CalendarId("1"),
                            shiftTypes = persistentListOf(),
                            assignments = persistentMapOf(legacyDate to unknownAssignment),
                            errorBanner = HomeErrorBanner.TargetCalendarMissing,
                        ),
                    onAction = {},
                    onNavigateToShiftTypes = { routedToShiftTypes = true },
                    onNavigateToSettings = { routedToSettings = true },
                )
            }
        }

        composeRule.onNodeWithTag("error_missing_calendar_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("empty_shift_types_banner").assertIsDisplayed()
        composeRule.onNodeWithText("?").assertIsDisplayed()

        composeRule.onNodeWithText("Choose calendar").performClick()
        assertThat(routedToSettings).isTrue()

        composeRule.onNodeWithText("Add type").performClick()
        assertThat(routedToShiftTypes).isTrue()
    }
}
