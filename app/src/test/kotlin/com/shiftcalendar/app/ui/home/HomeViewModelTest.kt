package com.shiftcalendar.app.ui.home

import com.google.common.truth.Truth.assertThat
import com.shiftcalendar.core.domain.fake.FakeCalendarSource
import com.shiftcalendar.core.domain.fake.FakeExternalEventSource
import com.shiftcalendar.core.domain.fake.FakeSettingsRepository
import com.shiftcalendar.core.domain.fake.FakeShiftStore
import com.shiftcalendar.core.domain.fake.FakeShiftTypeRepository
import com.shiftcalendar.core.domain.model.ArgbColor
import com.shiftcalendar.core.domain.model.CalendarDescriptor
import com.shiftcalendar.core.domain.model.CalendarId
import com.shiftcalendar.core.domain.model.MinutesOfDay
import com.shiftcalendar.core.domain.model.ShiftAssignment
import com.shiftcalendar.core.domain.model.ShiftAvailability
import com.shiftcalendar.core.domain.model.ShiftId
import com.shiftcalendar.core.domain.model.ShiftSchedule
import com.shiftcalendar.core.domain.model.ShiftTypeId
import com.shiftcalendar.core.domain.model.ShiftTypeSnapshot
import com.shiftcalendar.core.domain.model.ShortCode
import com.shiftcalendar.core.domain.model.StoreError
import com.shiftcalendar.core.domain.model.StoreResult
import com.shiftcalendar.core.domain.model.UserSettings
import com.shiftcalendar.core.domain.port.IdGenerator
import com.shiftcalendar.core.domain.port.ShiftStore
import com.shiftcalendar.core.domain.usecase.AssignShiftsUseCase
import com.shiftcalendar.core.domain.usecase.CopyPreviousMonthUseCase
import com.shiftcalendar.core.domain.usecase.ReconcileShiftTypesUseCase
import com.shiftcalendar.core.domain.usecase.StarterShiftTypes
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {
    private val testDispatcher = StandardTestDispatcher()
    private val zoneId = ZoneId.of("America/Chicago")
    private val fixedInstant = Instant.parse("2026-11-30T12:00:00Z")
    private val clock = Clock.fixed(fixedInstant, zoneId)
    private val calendarId = CalendarId("cal-shifts")
    private val readOnlyCalendarId = CalendarId("cal-readonly")
    private val writableDescriptor =
        CalendarDescriptor(calendarId, "Shifts", "user@gmail.com", ArgbColor(0xFF1E88E5.toInt()), isWritable = true)
    private val readOnlyDescriptor =
        CalendarDescriptor(
            readOnlyCalendarId,
            "Shared Rota",
            "rota@company.com",
            ArgbColor(0xFF8E24AA.toInt()),
            isWritable = false,
        )
    private var seq = 1
    private val idGen = IdGenerator { "id-${seq++}" }
    private val starterTypes = StarterShiftTypes.createDefaults(IdGenerator { "type-${seq++}" })

    private lateinit var shiftStore: FakeShiftStore
    private lateinit var externalEventSource: FakeExternalEventSource
    private lateinit var shiftTypeRepo: FakeShiftTypeRepository
    private lateinit var settingsRepo: FakeSettingsRepository
    private lateinit var calendarSource: FakeCalendarSource
    private lateinit var viewModel: HomeViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        shiftStore = FakeShiftStore()
        externalEventSource = FakeExternalEventSource()
        shiftTypeRepo = FakeShiftTypeRepository(starterTypes)
        calendarSource = FakeCalendarSource(listOf(writableDescriptor, readOnlyDescriptor))
        settingsRepo =
            FakeSettingsRepository(
                UserSettings(targetCalendarId = calendarId, onboardingCompleted = true),
            )
        viewModel =
            HomeViewModel(
                shiftStore = shiftStore,
                externalEventSource = externalEventSource,
                shiftTypeRepository = shiftTypeRepo,
                settingsRepository = settingsRepo,
                useCases =
                    HomeUseCases(
                        assignShifts = AssignShiftsUseCase(shiftStore, idGen),
                        copyPreviousMonth = CopyPreviousMonthUseCase(shiftStore, idGen),
                        reconcileShiftTypes = ReconcileShiftTypesUseCase(shiftTypeRepo),
                        calendarSource = calendarSource,
                    ),
                clock = clock,
                zoneId = zoneId,
            )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `stamp mode advances across month boundary and undo reverts cursor and shift`() =
        runTest {
            advanceUntilIdle()
            viewModel.onAction(HomeAction.EnterStampMode)
            val initialMode = viewModel.uiState.value.entryMode as HomeEntryMode.Stamp
            assertThat(initialMode.cursorDate).isEqualTo(LocalDate.of(2026, 11, 30))

            // Stamp Nov 30 -> cursor auto-advances to Dec 1 and visibleMonth changes to Dec
            viewModel.onAction(HomeAction.StampShift(starterTypes[0]))
            advanceUntilIdle()

            val afterStamp = viewModel.uiState.value
            val stampMode = afterStamp.entryMode as HomeEntryMode.Stamp
            assertThat(stampMode.cursorDate).isEqualTo(LocalDate.of(2026, 12, 1))
            assertThat(afterStamp.visibleMonth).isEqualTo(YearMonth.of(2026, 12))
            assertThat(shiftStore.snapshot(calendarId)[LocalDate.of(2026, 11, 30)]?.typeId)
                .isEqualTo(starterTypes[0].id)

            // Stamp Undo steps back to Nov 30 and clears the stamped shift
            viewModel.onAction(HomeAction.StampUndo)
            advanceUntilIdle()

            val afterUndo = viewModel.uiState.value
            assertThat((afterUndo.entryMode as HomeEntryMode.Stamp).cursorDate)
                .isEqualTo(LocalDate.of(2026, 11, 30))
            assertThat(afterUndo.visibleMonth).isEqualTo(YearMonth.of(2026, 11))
            assertThat(shiftStore.snapshot(calendarId)).isEmpty()
        }

    @Test
    fun `multi-select across scattered dates prompts once on overwrite and undo restores exact prior state`() =
        runTest {
            val d1 = LocalDate.of(2026, 11, 10)
            val d2 = LocalDate.of(2026, 11, 20)
            val d3 = LocalDate.of(2026, 12, 5)
            val existingD2 =
                ShiftAssignment(
                    id = ShiftId("pre-d2"),
                    date = d2,
                    typeId = starterTypes[0].id,
                    schedule = starterTypes[0].defaultSchedule,
                    availability = ShiftAvailability.FREE,
                )
            shiftStore.seed(calendarId, listOf(existingD2))
            advanceUntilIdle()

            viewModel.onAction(HomeAction.DayLongPressed(d1))
            viewModel.onAction(HomeAction.DayTapped(d2))
            viewModel.onAction(HomeAction.DayTapped(d3))

            val selecting = viewModel.uiState.value.entryMode as HomeEntryMode.MultiSelect
            assertThat(selecting.selectedDates).containsExactly(d1, d2, d3)

            viewModel.onAction(HomeAction.BatchApplyShift(starterTypes[1]))
            val confirming = viewModel.uiState.value.entryMode as HomeEntryMode.MultiSelect
            assertThat(confirming.pendingReplaceType).isEqualTo(starterTypes[1])
            assertThat(confirming.conflictCount).isEqualTo(1)

            viewModel.onAction(HomeAction.ConfirmBatchReplace)
            advanceUntilIdle()

            assertThat(viewModel.uiState.value.entryMode).isEqualTo(HomeEntryMode.View)
            assertThat(shiftStore.snapshot(calendarId).keys).containsExactly(d1, d2, d3)
            assertThat(shiftStore.snapshot(calendarId)[d2]?.typeId).isEqualTo(starterTypes[1].id)

            // Undo restores d2 back to starterTypes[0] and clears d1 & d3
            viewModel.onAction(HomeAction.UndoSnackbar)
            advanceUntilIdle()

            val restored = shiftStore.snapshot(calendarId)
            assertThat(restored.keys).containsExactly(d2)
            assertThat(restored[d2]?.typeId).isEqualTo(starterTypes[0].id)
        }

    @Test
    fun `auto-reconstructs unknown shift type carrying snapshot when shifts load`() =
        runTest {
            val remoteTypeId = ShiftTypeId("remote-eve")
            val remoteAssignment =
                ShiftAssignment(
                    id = ShiftId("remote-shift-1"),
                    date = LocalDate.of(2026, 11, 28),
                    typeId = remoteTypeId,
                    schedule = ShiftSchedule.Timed(MinutesOfDay(15 * 60), MinutesOfDay(23 * 60)),
                    availability = ShiftAvailability.BUSY,
                    typeSnapshot =
                        ShiftTypeSnapshot(
                            id = remoteTypeId,
                            name = "Evening",
                            shortCode = ShortCode("EVE"),
                            color = ArgbColor(0xFFEF6C00.toInt()),
                            availability = ShiftAvailability.BUSY,
                        ),
                )
            shiftStore.seed(calendarId, listOf(remoteAssignment))
            advanceUntilIdle()

            val types = shiftTypeRepo.observeTypes().first()
            assertThat(types.any { type -> type.id == remoteTypeId && type.shortCode == ShortCode("EVE") }).isTrue()
        }

    @Test
    fun `RefreshData re-subscribes observeRange and clears PermissionDenied banner once restored`() =
        runTest {
            var observeCalls = 0
            var permissionGranted = false
            val recoveringStore =
                object : ShiftStore by shiftStore {
                    override fun observeRange(
                        calendarId: CalendarId,
                        from: LocalDate,
                        to: LocalDate,
                    ): Flow<StoreResult<Map<LocalDate, ShiftAssignment>>> {
                        observeCalls++
                        return if (!permissionGranted) {
                            flowOf(StoreResult.Failure(StoreError.PermissionDenied))
                        } else {
                            shiftStore.observeRange(calendarId, from, to)
                        }
                    }
                }
            val recoveringVm =
                HomeViewModel(
                    shiftStore = recoveringStore,
                    externalEventSource = externalEventSource,
                    shiftTypeRepository = shiftTypeRepo,
                    settingsRepository = settingsRepo,
                    useCases =
                        HomeUseCases(
                            assignShifts = AssignShiftsUseCase(recoveringStore, idGen),
                            copyPreviousMonth = CopyPreviousMonthUseCase(recoveringStore, idGen),
                            reconcileShiftTypes = ReconcileShiftTypesUseCase(shiftTypeRepo),
                            calendarSource = calendarSource,
                        ),
                    clock = clock,
                    zoneId = zoneId,
                )
            advanceUntilIdle()
            val callsBeforeRefresh = observeCalls
            assertThat(recoveringVm.uiState.value.errorBanner).isEqualTo(HomeErrorBanner.PermissionDenied)
            assertThat(callsBeforeRefresh).isGreaterThan(0)

            permissionGranted = true
            recoveringVm.onAction(HomeAction.RefreshData)
            advanceUntilIdle()

            assertThat(observeCalls).isGreaterThan(callsBeforeRefresh)
            assertThat(recoveringVm.uiState.value.errorBanner).isEqualTo(HomeErrorBanner.None)
        }

    @Test
    fun `optimistic UI updates appear immediately before store write finishes and rollback on failure`() =
        runTest {
            val writeGate = CompletableDeferred<StoreResult<Unit>>()
            val gatedStore =
                object : ShiftStore by shiftStore {
                    override suspend fun upsert(
                        calendarId: CalendarId,
                        assignment: ShiftAssignment,
                        eventTitle: String,
                    ): StoreResult<Unit> = writeGate.await()
                }
            val vm =
                HomeViewModel(
                    shiftStore = gatedStore,
                    externalEventSource = externalEventSource,
                    shiftTypeRepository = shiftTypeRepo,
                    settingsRepository = settingsRepo,
                    useCases =
                        HomeUseCases(
                            assignShifts = AssignShiftsUseCase(gatedStore, idGen),
                            copyPreviousMonth = CopyPreviousMonthUseCase(gatedStore, idGen),
                            reconcileShiftTypes = ReconcileShiftTypesUseCase(shiftTypeRepo),
                            calendarSource = calendarSource,
                        ),
                    clock = clock,
                    zoneId = zoneId,
                )
            advanceUntilIdle()

            val targetDate = LocalDate.of(2026, 11, 20)
            vm.onAction(HomeAction.AssignDayFromDetail(targetDate, starterTypes[0]))
            testScheduler.runCurrent()

            // Visible immediately while CalendarProvider IPC write is still suspended
            assertThat(
                vm.uiState.value.assignments[targetDate]
                    ?.typeId,
            ).isEqualTo(starterTypes[0].id)

            writeGate.complete(StoreResult.Failure(StoreError.ProviderFailure("Disk full")))
            advanceUntilIdle()

            assertThat(vm.uiState.value.assignments[targetDate]).isNull()
            assertThat(vm.uiState.value.errorBanner).isEqualTo(HomeErrorBanner.ProviderFailure("Disk full"))
        }

    @Test
    fun `JumpToToday increments scrollRequestId while VisibleMonthChanged does not`() =
        runTest {
            advanceUntilIdle()
            assertThat(viewModel.uiState.value.scrollRequestId).isEqualTo(0L)

            val dec = YearMonth.of(2026, 12)
            viewModel.onAction(HomeAction.VisibleMonthChanged(dec))
            advanceUntilIdle()
            assertThat(viewModel.uiState.value.visibleMonth).isEqualTo(dec)
            assertThat(viewModel.uiState.value.scrollRequestId).isEqualTo(0L)

            viewModel.onAction(HomeAction.JumpToToday)
            advanceUntilIdle()
            assertThat(viewModel.uiState.value.visibleMonth).isEqualTo(YearMonth.of(2026, 11))
            assertThat(viewModel.uiState.value.scrollRequestId).isEqualTo(1L)
        }

    @Test
    fun `read-only shift calendar sets isReadOnlyCalendar and blocks write actions`() =
        runTest {
            advanceUntilIdle()
            assertThat(viewModel.uiState.value.isReadOnlyCalendar).isFalse()

            settingsRepo.setTargetCalendarId(readOnlyCalendarId)
            advanceUntilIdle()

            assertThat(viewModel.uiState.value.isReadOnlyCalendar).isTrue()

            val targetDate = LocalDate.of(2026, 11, 20)
            viewModel.onAction(HomeAction.EnterStampMode)
            viewModel.onAction(HomeAction.DayLongPressed(targetDate))
            viewModel.onAction(HomeAction.AssignDayFromDetail(targetDate, starterTypes[0]))
            viewModel.onAction(HomeAction.OpenCopyPreviousMonth)
            advanceUntilIdle()

            assertThat(viewModel.uiState.value.entryMode).isEqualTo(HomeEntryMode.View)
            assertThat(shiftStore.snapshot(readOnlyCalendarId)).isEmpty()
        }
}
