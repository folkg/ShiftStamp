package com.shiftcalendar.app.ui.settings

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import com.google.common.truth.Truth.assertThat
import com.shiftcalendar.app.ui.theme.ShiftCalendarTheme
import com.shiftcalendar.core.domain.model.ArgbColor
import com.shiftcalendar.core.domain.model.CalendarDescriptor
import com.shiftcalendar.core.domain.model.CalendarId
import com.shiftcalendar.core.domain.model.WeekStartPreference
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SettingsScreenUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `renders provider info and updates target calendar, overlays, and week start`() {
        val cal1 = CalendarDescriptor(CalendarId("1"), "Shifts", "user@gmail.com", ArgbColor(0xFF1E88E5.toInt()), true)
        val cal2 =
            CalendarDescriptor(CalendarId("2"), "Personal", "user@gmail.com", ArgbColor(0xFF00897B.toInt()), true)
        val cal3 =
            CalendarDescriptor(CalendarId("3"), "Team Rota", "team@company.com", ArgbColor(0xFF8E24AA.toInt()), false)

        var selectedTarget: CalendarId? = null
        var toggledOverlay: CalendarId? = null
        var selectedWeekStart: WeekStartPreference? = null

        composeRule.setContent {
            ShiftCalendarTheme {
                SettingsScreen(
                    uiState =
                        SettingsUiState(
                            targetCalendarId = cal1.id,
                            targetCalendarSummary = "Shifts (user@gmail.com)",
                            overlayCalendarIds = persistentSetOf(),
                            overlaySummary = "None",
                            weekStart = WeekStartPreference.SYSTEM,
                            availableCalendars = persistentListOf(cal1, cal2, cal3),
                        ),
                    onBack = {},
                    onSelectTargetCalendar = { id -> selectedTarget = id },
                    onToggleOverlayCalendar = { id -> toggledOverlay = id },
                    onRefreshCalendars = {},
                    onSelectWeekStart = { pref -> selectedWeekStart = pref },
                    onTriggerExport = {},
                    onTriggerImport = {},
                    onDismissStatus = {},
                )
            }
        }

        // Redundant top-level sync tips and technical storage rows are removed
        composeRule.onNodeWithTag("settings_provider_row").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_sync_help_row").assertDoesNotExist()

        // Open Shift Calendar picker, open Sync Tips stacked over it, dismiss tips -> picker stays open
        composeRule.onNodeWithTag("settings_shift_calendar_row").performScrollTo().performClick()
        composeRule.onNodeWithTag("target_calendar_picker_dialog").assertIsDisplayed()
        composeRule
            .onNodeWithTag(
                "settings_target_calendar_list",
            ).performScrollToNode(hasTestTag("settings_target_option_3"))
        composeRule.onNodeWithTag("settings_target_option_3").assertIsDisplayed()
        composeRule.onNodeWithTag("read_only_badge", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("settings_create_local_btn").assertDoesNotExist()
        composeRule.onNodeWithTag("picker_sync_help_btn").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("calendar_sync_help_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("sync_help_create_local_btn").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("sync_help_device_sync_btn").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Got it").performClick()
        composeRule.onNodeWithTag("calendar_sync_help_dialog").assertDoesNotExist()
        composeRule.onNodeWithTag("target_calendar_picker_dialog").assertIsDisplayed()

        composeRule
            .onNodeWithTag(
                "settings_target_calendar_list",
            ).performScrollToNode(hasTestTag("settings_target_option_2"))
        composeRule.onNodeWithTag("settings_target_option_2").performClick()
        assertThat(selectedTarget).isEqualTo(cal2.id)

        // Toggle Overlay Calendar
        composeRule.onNodeWithTag("settings_overlay_calendars_row").performClick()
        composeRule.onNodeWithTag("settings_overlay_option_2").performClick()
        composeRule.onNodeWithText("Done").performClick()
        assertThat(toggledOverlay).isEqualTo(cal2.id)

        // Change Week Start Day
        composeRule.onNodeWithTag("settings_week_start_row").performClick()
        composeRule.onNodeWithTag("week_start_option_MONDAY").performClick()
        assertThat(selectedWeekStart).isEqualTo(WeekStartPreference.MONDAY)
    }

    @Test
    fun `displays View only badge on Shift Calendar row when target calendar is read-only`() {
        val calRo =
            CalendarDescriptor(CalendarId("3"), "Team Rota", "team@company.com", ArgbColor(0xFF8E24AA.toInt()), false)
        composeRule.setContent {
            ShiftCalendarTheme {
                SettingsScreen(
                    uiState =
                        SettingsUiState(
                            targetCalendarId = calRo.id,
                            targetCalendarSummary = "Team Rota (team@company.com)",
                            isTargetCalendarReadOnly = true,
                            availableCalendars = persistentListOf(calRo),
                        ),
                    onBack = {},
                    onSelectTargetCalendar = {},
                    onToggleOverlayCalendar = {},
                    onRefreshCalendars = {},
                    onSelectWeekStart = {},
                    onTriggerExport = {},
                    onTriggerImport = {},
                    onDismissStatus = {},
                )
            }
        }
        composeRule.onNodeWithTag("read_only_badge", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun `overlay picker flags unsynced calendars with badge and hint card`() {
        val syncedCal =
            CalendarDescriptor(CalendarId("1"), "Personal", "user@gmail.com", ArgbColor(0xFF00897B.toInt()), true)
        val unsyncedSubCal =
            CalendarDescriptor(
                id = CalendarId("9"),
                displayName = "Work Outlook (URL)",
                accountLabel = "user@gmail.com",
                color = ArgbColor(0xFF8E24AA.toInt()),
                isWritable = false,
                isSynced = false,
            )

        composeRule.setContent {
            ShiftCalendarTheme {
                OverlayCalendarsPickerDialog(
                    calendars = persistentListOf(syncedCal, unsyncedSubCal),
                    selectedIds = persistentSetOf(),
                    onToggle = {},
                    onDismiss = {},
                )
            }
        }

        composeRule.onNodeWithTag("overlay_calendar_picker_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("not_synced_badge", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("not_synced_hint_card").assertIsDisplayed()
        composeRule.onNodeWithTag("not_synced_open_calendar_btn").assertIsDisplayed()
    }
}
