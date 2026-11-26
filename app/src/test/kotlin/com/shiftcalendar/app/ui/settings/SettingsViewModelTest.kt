package com.shiftcalendar.app.ui.settings

import com.google.common.truth.Truth.assertThat
import com.shiftcalendar.core.domain.fake.FakeCalendarSource
import com.shiftcalendar.core.domain.fake.FakeSettingsRepository
import com.shiftcalendar.core.domain.fake.FakeShiftTypeRepository
import com.shiftcalendar.core.domain.model.ArgbColor
import com.shiftcalendar.core.domain.model.CalendarDescriptor
import com.shiftcalendar.core.domain.model.CalendarId
import com.shiftcalendar.core.domain.model.ImportSummary
import com.shiftcalendar.core.domain.model.UserSettings
import com.shiftcalendar.core.domain.model.WeekStartPreference
import com.shiftcalendar.core.domain.port.IdGenerator
import com.shiftcalendar.core.domain.port.ShiftTypeRepository
import com.shiftcalendar.core.domain.usecase.StarterShiftTypes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val cal1 =
        CalendarDescriptor(CalendarId("1"), "Shifts", "user@gmail.com", ArgbColor(0xFF1E88E5.toInt()), true)
    private val cal2 =
        CalendarDescriptor(CalendarId("2"), "Personal", "user@gmail.com", ArgbColor(0xFF00897B.toInt()), true)

    private lateinit var settingsRepo: FakeSettingsRepository
    private lateinit var calendarSource: FakeCalendarSource
    private lateinit var typeRepo: FakeShiftTypeRepository
    private lateinit var viewModel: SettingsViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        settingsRepo = FakeSettingsRepository(UserSettings(targetCalendarId = cal1.id, onboardingCompleted = true))
        calendarSource = FakeCalendarSource(listOf(cal1, cal2))
        var seq = 1
        typeRepo = FakeShiftTypeRepository(StarterShiftTypes.createDefaults(IdGenerator { "t-${seq++}" }))
        viewModel =
            SettingsViewModel(
                settingsRepository = settingsRepo,
                calendarSource = calendarSource,
                shiftTypeRepository = typeRepo,
                ioDispatcher = dispatcher,
            )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `updates target calendar, overlays, and week start preference`() =
        runTest {
            advanceUntilIdle()
            assertThat(viewModel.uiState.value.targetCalendarSummary).isEqualTo("Shifts (user@gmail.com)")

            viewModel.selectTargetCalendar(cal2.id)
            viewModel.toggleOverlayCalendar(cal1.id)
            viewModel.setWeekStart(WeekStartPreference.MONDAY)
            advanceUntilIdle()

            val saved = settingsRepo.observeSettings().first()
            assertThat(saved.targetCalendarId).isEqualTo(cal2.id)
            assertThat(saved.overlayCalendarIds).containsExactly(cal1.id)
            assertThat(saved.weekStart).isEqualTo(WeekStartPreference.MONDAY)
        }

    @Test
    fun `exports and imports shift types json with clean status handling`() =
        runTest {
            val outStream = ByteArrayOutputStream()
            viewModel.exportShiftTypes { outStream }
            advanceUntilIdle()

            assertThat(outStream.toString(Charsets.UTF_8.name())).isEqualTo("[]")
            assertThat(
                viewModel.uiState.value.statusMessage
                    ?.text,
            ).isEqualTo("Shift types backup saved.")

            val inStream = ByteArrayInputStream("""{"schemaVersion":1,"types":[]}""".toByteArray(Charsets.UTF_8))
            viewModel.importShiftTypes { inStream }
            advanceUntilIdle()
            assertThat(
                viewModel.uiState.value.statusMessage
                    ?.text,
            ).contains("Restored")

            val failingRepo =
                object : ShiftTypeRepository by typeRepo {
                    override suspend fun importFromJson(json: String): ImportSummary =
                        throw IllegalArgumentException("Unsupported schema")
                }
            val failingVm =
                SettingsViewModel(
                    settingsRepository = settingsRepo,
                    calendarSource = calendarSource,
                    shiftTypeRepository = failingRepo,
                    ioDispatcher = dispatcher,
                )
            failingVm.importShiftTypes { ByteArrayInputStream("bad".toByteArray()) }
            advanceUntilIdle()
            assertThat(
                failingVm.uiState.value.statusMessage
                    ?.text,
            ).isEqualTo("Unsupported schema")
        }

    @Test
    fun `createLocalCalendar creates writable local calendar and selects it as target`() =
        runTest {
            advanceUntilIdle()
            viewModel.createLocalCalendar()
            advanceUntilIdle()

            val saved = settingsRepo.observeSettings().first()
            assertThat(saved.targetCalendarId).isEqualTo(CalendarId("local-3"))
            assertThat(viewModel.uiState.value.targetCalendarSummary).isEqualTo("Shifts (On this device)")
            assertThat(
                viewModel.uiState.value.statusMessage
                    ?.text,
            ).isEqualTo("Local 'Shifts' calendar ready.")
        }

    @Test
    fun `isTargetCalendarReadOnly reflects whether selected shift calendar is writable`() =
        runTest {
            val readOnlyCal =
                CalendarDescriptor(
                    id = CalendarId("3"),
                    displayName = "Shared Holidays",
                    accountLabel = "holidays@group.calendar",
                    color = ArgbColor(0xFF8E24AA.toInt()),
                    isWritable = false,
                )
            val vm =
                SettingsViewModel(
                    settingsRepository = settingsRepo,
                    calendarSource = FakeCalendarSource(listOf(cal1, cal2, readOnlyCal)),
                    shiftTypeRepository = typeRepo,
                    ioDispatcher = dispatcher,
                )
            advanceUntilIdle()
            assertThat(vm.uiState.value.isTargetCalendarReadOnly).isFalse()

            vm.selectTargetCalendar(readOnlyCal.id)
            advanceUntilIdle()
            assertThat(vm.uiState.value.isTargetCalendarReadOnly).isTrue()

            vm.selectTargetCalendar(cal2.id)
            advanceUntilIdle()
            assertThat(vm.uiState.value.isTargetCalendarReadOnly).isFalse()
        }
}
