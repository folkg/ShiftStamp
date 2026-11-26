package com.shiftcalendar.app.ui.onboarding

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.google.common.truth.Truth.assertThat
import com.shiftcalendar.app.ui.theme.ShiftCalendarTheme
import com.shiftcalendar.core.domain.fake.FakeCalendarSource
import com.shiftcalendar.core.domain.fake.FakeSettingsRepository
import com.shiftcalendar.core.domain.fake.FakeShiftTypeRepository
import com.shiftcalendar.core.domain.model.ArgbColor
import com.shiftcalendar.core.domain.model.CalendarDescriptor
import com.shiftcalendar.core.domain.model.CalendarId
import com.shiftcalendar.core.domain.port.IdGenerator
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class OnboardingScreenUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `completes 4-step onboarding flow and persists settings and starter shift types`() {
        var seq = 1
        val shiftsCal =
            CalendarDescriptor(
                CalendarId("1"),
                "Shifts",
                "user@gmail.com",
                ArgbColor(0xFF1E88E5.toInt()),
                isWritable = true,
            )
        val personalCal =
            CalendarDescriptor(
                CalendarId("2"),
                "Personal",
                "user@gmail.com",
                ArgbColor(0xFF00897B.toInt()),
                isWritable = true,
            )
        val holidaysCal =
            CalendarDescriptor(
                CalendarId("3"),
                "Holidays",
                "user@gmail.com",
                ArgbColor(0xFF8E24AA.toInt()),
                isWritable = false,
            )

        val calendarSource = FakeCalendarSource(listOf(holidaysCal, personalCal, shiftsCal))
        val settingsRepo = FakeSettingsRepository()
        val typeRepo = FakeShiftTypeRepository()
        val viewModel =
            OnboardingViewModel(
                calendarSource = calendarSource,
                settingsRepository = settingsRepo,
                shiftTypeRepository = typeRepo,
                idGenerator = IdGenerator { "starter-${seq++}" },
            )
        var completed = false

        composeRule.setContent {
            ShiftCalendarTheme {
                val state by viewModel.uiState.collectAsState()
                OnboardingScreen(
                    uiState = state,
                    onGrantPermission = { viewModel.syncPermission(true) },
                    onOpenAppSettings = {},
                    onRefreshCalendars = viewModel::refreshCalendars,
                    onCreateLocalCalendar = viewModel::createLocalCalendar,
                    onSelectTargetCalendar = viewModel::selectTargetCalendar,
                    onToggleOverlayCalendar = viewModel::toggleOverlayCalendar,
                    onStepChange = viewModel::goToStep,
                    onAddStarterType = viewModel::addStarterType,
                    onUpdateStarterType = viewModel::updateStarterType,
                    onRemoveStarterType = viewModel::removeStarterType,
                    onFinish = { viewModel.finishOnboarding { completed = true } },
                )
            }
        }
        composeRule.waitForIdle()

        // Step 1: Permission
        composeRule.onNodeWithTag("onboarding_grant_btn").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        // Step 2: Writable + read-only calendars shown; read-only badged "View only" while writable preselected
        composeRule.onNodeWithTag("target_cal_3").assertIsDisplayed()
        composeRule.onNodeWithTag("read_only_badge", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("onboarding_calendar_list").performScrollToNode(hasTestTag("target_cal_1"))
        composeRule.onNodeWithTag("target_cal_1").assertIsDisplayed()
        composeRule.onNodeWithTag("onboarding_create_local_btn").assertDoesNotExist()
        composeRule.onNodeWithTag("onboarding_sync_help_btn").performClick()
        composeRule.onNodeWithTag("calendar_sync_help_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("sync_help_create_local_btn").assertIsDisplayed()
        composeRule.onNodeWithText("Got it").performClick()
        composeRule.onNodeWithTag("onboarding_next_to_overlays_btn").performClick()
        composeRule.waitForIdle()

        // Step 3: Pick Personal + Holidays as overlays
        composeRule.onNodeWithTag("overlay_cal_2").performClick()
        composeRule.onNodeWithTag("overlay_cal_3").performClick()
        composeRule.onNodeWithTag("onboarding_next_to_types_btn").performClick()
        composeRule.waitForIdle()

        // Step 4: Starter shift types visible -> Start
        composeRule.onNodeWithText("Day").assertIsDisplayed()
        composeRule.onNodeWithTag("onboarding_start_btn").performClick()
        composeRule.waitForIdle()

        assertThat(completed).isTrue()
        val settings = runBlocking { settingsRepo.observeSettings().first() }
        assertThat(settings.onboardingCompleted).isTrue()
        assertThat(settings.targetCalendarId).isEqualTo(CalendarId("1"))
        assertThat(settings.overlayCalendarIds).containsExactly(CalendarId("2"), CalendarId("3"))

        val savedTypes = runBlocking { typeRepo.observeTypes().first() }
        assertThat(savedTypes.map { type -> type.name }).containsExactly("Day", "Night", "Off").inOrder()
    }
}
