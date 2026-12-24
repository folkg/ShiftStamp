package com.shiftcalendar.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.shiftcalendar.core.domain.model.CalendarId
import com.shiftcalendar.core.domain.model.ShiftAssignment
import com.shiftcalendar.core.domain.model.ShiftType
import com.shiftcalendar.core.domain.model.ShiftTypeId
import com.shiftcalendar.core.domain.model.StoreResult
import com.shiftcalendar.core.domain.model.UserSettings
import com.shiftcalendar.core.domain.port.CalendarSource
import com.shiftcalendar.core.domain.port.ExternalEventSource
import com.shiftcalendar.core.domain.port.SettingsRepository
import com.shiftcalendar.core.domain.port.ShiftStore
import com.shiftcalendar.core.domain.port.ShiftTypeRepository
import com.shiftcalendar.core.domain.usecase.AssignShiftsUseCase
import com.shiftcalendar.core.domain.usecase.CopyPreviousMonthUseCase
import com.shiftcalendar.core.domain.usecase.ReconcileShiftTypesUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import javax.inject.Inject

class HomeUseCases
    @Inject
    constructor(
        val assignShifts: AssignShiftsUseCase,
        val copyPreviousMonth: CopyPreviousMonthUseCase,
        val reconcileShiftTypes: ReconcileShiftTypesUseCase,
        val calendarSource: CalendarSource,
    )

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeViewModel
    @Inject
    constructor(
        private val shiftStore: ShiftStore,
        private val externalEventSource: ExternalEventSource,
        private val shiftTypeRepository: ShiftTypeRepository,
        private val settingsRepository: SettingsRepository,
        private val useCases: HomeUseCases,
        private val clock: Clock,
        private val zoneId: ZoneId,
    ) : ViewModel() {
        private val initialToday: LocalDate = LocalDate.now(clock)
        private val visibleMonthFlow = MutableStateFlow(YearMonth.from(initialToday))
        private val refreshTrigger = MutableStateFlow(0L)
        private val optimisticOverlay = HomeOptimisticOverlay()
        private val writeMutex = Mutex()
        private var snackbarSeq = 0L
        private var scrollRequestSeq = 0L
        private var latestAuthoritativeAssignments: Map<LocalDate, ShiftAssignment> = emptyMap()
        private var transientWriteError: HomeErrorBanner? = null

        private val mutableUiState =
            MutableStateFlow(
                HomeUiState(
                    visibleMonth = YearMonth.from(initialToday),
                    today = initialToday,
                    isInitialDataLoaded = false,
                ),
            )
        val uiState: StateFlow<HomeUiState> = mutableUiState.asStateFlow()

        private val stampSession =
            HomeStampSession(
                assignShiftsUseCase = useCases.assignShifts,
                mutableUiState = mutableUiState,
                onScrollToMonth = ::requestScrollToMonth,
                runMutation = ::runSerializedMutation,
            )

        private val bulkSession =
            HomeBulkSession(
                useCases = useCases,
                mutableUiState = mutableUiState,
                onShowSnackbar = ::showSnackbar,
                runMutation = ::runSerializedMutation,
            )

        init {
            observePipeline()
        }

        fun onAction(action: HomeAction) {
            when (action) {
                is HomeAction.VisibleMonthChanged -> {
                    visibleMonthFlow.value = action.month
                    mutableUiState.update { current -> current.copy(visibleMonth = action.month) }
                }

                HomeAction.JumpToToday -> {
                    jumpToToday()
                }

                HomeAction.JumpToUpcoming -> {
                    jumpToUpcoming()
                }

                is HomeAction.DayTapped -> {
                    onDayTapped(action.date)
                }

                is HomeAction.DayLongPressed -> {
                    enterMultiSelect(action.date)
                }

                HomeAction.ExitEntryMode -> {
                    stampSession.exitMode()?.let(bulkSession::recordStampSessionUndo)
                }

                is StampAction -> {
                    stampSession.handle(action)
                }

                is MultiSelectAction -> {
                    bulkSession.handleMultiSelect(action)
                }

                is DetailAction -> {
                    handleDetailAction(action)
                }

                is CopyAction -> {
                    bulkSession.handleCopy(action)
                }

                HomeAction.UndoSnackbar -> {
                    bulkSession.undoLastBulk()
                }

                HomeAction.DismissSnackbar -> {
                    mutableUiState.update { current -> current.copy(snackbar = null) }
                }

                HomeAction.RefreshData -> {
                    transientWriteError = null
                    optimisticOverlay.clearCompleted()
                    refreshTrigger.update { value -> value + 1L }
                }
            }
        }

        private fun observePipeline() {
            val settingsFlow = settingsRepository.observeSettings()
            val windowFlow =
                combine(settingsFlow, visibleMonthFlow, refreshTrigger) { settings, month, refreshSeq ->
                    PipelineWindowKey(
                        settings,
                        month.minusMonths(MONTH_BUFFER).atDay(1),
                        month.plusMonths(MONTH_BUFFER).atEndOfMonth(),
                        refreshSeq,
                    )
                }.distinctUntilChanged()
            val assignmentsFlow =
                windowFlow
                    .flatMapLatest { key ->
                        key.settings.targetCalendarId?.let { id -> shiftStore.observeRange(id, key.from, key.to) }
                            ?: flowOf(StoreResult.Success(emptyMap()))
                    }.onEach { result ->
                        if (result is StoreResult.Success) {
                            latestAuthoritativeAssignments = result.value
                            optimisticOverlay.reconcileWithAuthoritative(result.value)
                            useCases.reconcileShiftTypes(result.value.values)
                        }
                    }
            val eventsFlow =
                windowFlow.flatMapLatest { key ->
                    val ids = key.settings.overlayCalendarIds
                    if (ids.isEmpty()) {
                        flowOf(
                            StoreResult.Success(emptyMap()),
                        )
                    } else {
                        externalEventSource.observeEvents(ids, key.from, key.to)
                    }
                }
            var lastSignature: UpcomingSignature? = null
            combine(settingsFlow, refreshTrigger) { settings, refreshSeq -> settings.targetCalendarId to refreshSeq }
                .distinctUntilChanged()
                .onEach { (targetId, _) ->
                    val ro = HomeUiMapper.isCalendarReadOnly(targetId, useCases.calendarSource.listCalendars())
                    mutableUiState.update { current ->
                        current.copy(
                            isReadOnlyCalendar = ro,
                            entryMode = if (ro) HomeEntryMode.View else current.entryMode,
                        )
                    }
                }.launchIn(viewModelScope)
            combine(
                settingsFlow,
                shiftTypeRepository.observeTypes(),
                assignmentsFlow,
                eventsFlow,
                optimisticOverlay.flow,
            ) { settings, types, aRes, eRes, pending ->
                HomeUiMapper.projectPipeline(settings, types, aRes, eRes, visibleMonthFlow.value) to pending
            }.onEach { (projection, pending) ->
                lastSignature = applyPipelineProjection(projection, pending, lastSignature)
            }.launchIn(viewModelScope)
        }

        private suspend fun applyPipelineProjection(
            projection: PipelineProjection,
            pending: Map<LocalDate, PendingShiftMutation>,
            lastSignature: UpcomingSignature?,
        ): UpcomingSignature {
            val today = LocalDate.now(clock)
            val mergedAssignments = optimisticOverlay.mergeOnto(projection.assignments, pending)
            val effectiveError =
                if (projection.errorBanner != HomeErrorBanner.None) {
                    projection.errorBanner
                } else {
                    transientWriteError ?: HomeErrorBanner.None
                }
            mutableUiState.update { current ->
                val optimisticUpcoming =
                    HomeUiMapper.resolveOptimisticUpcoming(
                        currentUpcoming = current.upcomingShift,
                        mergedAssignments = mergedAssignments,
                        pending = pending,
                        typesMap = projection.shiftTypesById,
                        clock = clock,
                        zoneId = zoneId,
                    )
                current.copy(
                    today = today,
                    weekStart = projection.settings.weekStart,
                    targetCalendarId = projection.settings.targetCalendarId,
                    shiftTypes = projection.shiftTypes,
                    shiftTypesById = projection.shiftTypesById,
                    assignments = mergedAssignments,
                    overlayEventsByDate = projection.overlayEventsByDate,
                    upcomingShift = optimisticUpcoming,
                    errorBanner = effectiveError,
                    isInitialDataLoaded = true,
                )
            }
            val signature =
                UpcomingSignature(
                    projection.settings.targetCalendarId,
                    projection.shiftTypesById,
                    projection.assignments,
                )
            if (signature != lastSignature) {
                refreshUpcomingShift(projection.settings.targetCalendarId, projection.shiftTypesById, today)
            }
            return signature
        }

        private suspend fun refreshUpcomingShift(
            calendarId: CalendarId?,
            typesMap: ImmutableMap<ShiftTypeId, ShiftType>,
            today: LocalDate,
        ) {
            val nextResult = calendarId?.let { id -> shiftStore.getNextUpcomingShift(id, clock.instant(), zoneId) }
            val upcomingUi =
                (nextResult as? StoreResult.Success)?.value?.let { assignment ->
                    HomeUiMapper.toUpcomingUi(assignment, typesMap, today)
                }
            mutableUiState.update { current -> current.copy(upcomingShift = upcomingUi) }
        }

        private fun requestScrollToMonth(month: YearMonth) {
            visibleMonthFlow.value = month
            mutableUiState.update { current ->
                if (current.visibleMonth == month) {
                    current
                } else {
                    current.copy(visibleMonth = month, scrollRequestId = ++scrollRequestSeq)
                }
            }
        }

        private fun jumpToToday() {
            val today = LocalDate.now(clock)
            val todayMonth = YearMonth.from(today)
            visibleMonthFlow.value = todayMonth
            mutableUiState.update { current ->
                val mode = current.entryMode as? HomeEntryMode.Stamp
                current.copy(
                    visibleMonth = todayMonth,
                    scrollRequestId = ++scrollRequestSeq,
                    entryMode = mode?.copy(cursorDate = today) ?: current.entryMode,
                )
            }
        }

        private fun jumpToUpcoming() {
            val upcoming = mutableUiState.value.upcomingShift ?: return
            val targetMonth = YearMonth.from(upcoming.date)
            visibleMonthFlow.value = targetMonth
            mutableUiState.update { current ->
                current.copy(
                    visibleMonth = targetMonth,
                    scrollRequestId = ++scrollRequestSeq,
                    selectedDayDetailDate =
                        if (current.entryMode is HomeEntryMode.View) upcoming.date else current.selectedDayDetailDate,
                )
            }
        }

        private fun onDayTapped(date: LocalDate) {
            when (val mode = mutableUiState.value.entryMode) {
                HomeEntryMode.View -> {
                    mutableUiState.update { current -> current.copy(selectedDayDetailDate = date) }
                }

                is HomeEntryMode.Stamp -> {
                    requestScrollToMonth(YearMonth.from(date))
                    mutableUiState.update { current -> current.copy(entryMode = mode.copy(cursorDate = date)) }
                }

                is HomeEntryMode.MultiSelect -> {
                    val updated =
                        if (date in
                            mode.selectedDates
                        ) {
                            mode.selectedDates - date
                        } else {
                            mode.selectedDates + date
                        }
                    mutableUiState.update { current ->
                        current.copy(
                            entryMode =
                                mode.copy(
                                    selectedDates = updated.toImmutableSet(),
                                    pendingReplaceType = null,
                                    conflictCount = 0,
                                ),
                        )
                    }
                }

                is HomeEntryMode.CopyPreview -> {
                    val updated =
                        if (date in
                            mode.excludedDates
                        ) {
                            mode.excludedDates - date
                        } else {
                            mode.excludedDates + date
                        }
                    mutableUiState.update { current ->
                        current.copy(entryMode = mode.copy(excludedDates = updated.toImmutableSet()))
                    }
                }
            }
        }

        private fun enterMultiSelect(initialDate: LocalDate) {
            val state = mutableUiState.value
            if (state.entryMode !is HomeEntryMode.View || state.isReadOnlyCalendar) return
            mutableUiState.update { current ->
                current.copy(
                    selectedDayDetailDate = null,
                    entryMode = HomeEntryMode.MultiSelect(persistentSetOf(initialDate)),
                )
            }
        }

        private fun handleDetailAction(action: DetailAction) {
            if (action == HomeAction.CloseDayDetail) {
                mutableUiState.update { current -> current.copy(selectedDayDetailDate = null) }
                return
            }
            val state = mutableUiState.value
            if (state.isReadOnlyCalendar) return
            val calendarId = state.targetCalendarId ?: return
            when (action) {
                is HomeAction.AssignDayFromDetail -> {
                    assignDayFromDetail(calendarId, state, action)
                }

                is HomeAction.SaveInstanceEdit -> {
                    val existing = state.assignments[action.date] ?: return
                    val updated =
                        existing.copy(
                            schedule = action.schedule,
                            hasCustomSchedule = true,
                            availability = action.availability,
                            note = action.note?.trim()?.takeIf { text -> text.isNotEmpty() },
                        )
                    val title = HomeUiMapper.resolveTitle(updated, state.shiftTypesById)
                    runSerializedMutation(mapOf(action.date to updated)) {
                        val result = useCases.assignShifts.updateInstance(calendarId, updated, title)
                        result to mapOf(action.date to updated)
                    }
                }

                is HomeAction.ClearDayFromDetail -> {
                    val existing = state.assignments[action.date]
                    if (existing != null) {
                        bulkSession.recordSingleClearUndo(action.date, existing)
                        mutableUiState.update { current ->
                            current.copy(
                                selectedDayDetailDate = null,
                                snackbar = HomeSnackbar(id = ++snackbarSeq, message = "Shift removed", canUndo = true),
                            )
                        }
                        runSerializedMutation(mapOf(action.date to null)) {
                            val result = useCases.assignShifts.clearIds(calendarId, listOf(existing.id))
                            result to mapOf(action.date to null)
                        }
                    } else {
                        mutableUiState.update { current -> current.copy(selectedDayDetailDate = null) }
                    }
                }

                HomeAction.CloseDayDetail -> {
                    Unit
                }
            }
        }

        private fun assignDayFromDetail(
            calendarId: CalendarId,
            state: HomeUiState,
            action: HomeAction.AssignDayFromDetail,
        ) {
            val existing = state.assignments[action.date]
            val optimistic =
                createPendingAssignment(
                    date = action.date,
                    shiftType = action.shiftType,
                    existingId = existing?.id,
                    note = existing?.note,
                )
            bulkSession.recordSingleAssignUndo(action.date, existing)
            mutableUiState.update { current ->
                current.copy(
                    selectedDayDetailDate = null,
                    snackbar =
                        HomeSnackbar(
                            id = ++snackbarSeq,
                            message = "${action.shiftType.name} assigned",
                            canUndo = true,
                        ),
                )
            }
            runSerializedMutation(mapOf(action.date to optimistic)) {
                val result =
                    useCases.assignShifts.assignSingle(
                        calendarId,
                        action.date,
                        action.shiftType,
                        existing?.id,
                        existing?.note,
                    )
                val resolved =
                    if (result is StoreResult.Success) {
                        mapOf(action.date to result.value)
                    } else {
                        emptyMap()
                    }
                result to resolved
            }
        }

        private fun runSerializedMutation(
            changes: Map<LocalDate, ShiftAssignment?>,
            block: suspend () -> Pair<StoreResult<*>, Map<LocalDate, ShiftAssignment?>>,
        ) {
            transientWriteError = null
            val token = optimisticOverlay.applyOptimistic(changes)
            viewModelScope.launch {
                writeMutex.withLock {
                    val (result, resolvedByDate) = block()
                    if (result is StoreResult.Success) {
                        transientWriteError = null
                        optimisticOverlay.markWriteSucceeded(
                            token = token,
                            resolvedByDate = resolvedByDate,
                            latestAuthoritative = latestAuthoritativeAssignments,
                        )
                    } else if (result is StoreResult.Failure) {
                        transientWriteError = HomeUiMapper.errorToBanner(result.error)
                        optimisticOverlay.rollback(token)
                    }
                    handleStoreWriteResult(result)
                }
            }
        }

        private suspend fun handleStoreWriteResult(result: StoreResult<*>) {
            when (result) {
                is StoreResult.Success -> {
                    val current = mutableUiState.value
                    refreshUpcomingShift(current.targetCalendarId, current.shiftTypesById, current.today)
                }

                is StoreResult.Failure -> {
                    val banner = HomeUiMapper.errorToBanner(result.error)
                    transientWriteError = banner
                    mutableUiState.update { current -> current.copy(errorBanner = banner, snackbar = null) }
                }
            }
        }

        private fun showSnackbar(
            message: String,
            canUndo: Boolean,
        ) {
            mutableUiState.update { current ->
                current.copy(snackbar = HomeSnackbar(id = ++snackbarSeq, message = message, canUndo = canUndo))
            }
        }

        private data class PipelineWindowKey(
            val settings: UserSettings,
            val from: LocalDate,
            val to: LocalDate,
            val refreshSeq: Long,
        )

        private companion object {
            const val MONTH_BUFFER = 3L
        }
    }

private typealias UpcomingSignature =
    Triple<CalendarId?, ImmutableMap<ShiftTypeId, ShiftType>, Map<LocalDate, ShiftAssignment>>
