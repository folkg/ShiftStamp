package com.shiftcalendar.app.ui.home

import com.shiftcalendar.core.domain.model.ShiftAssignment
import com.shiftcalendar.core.domain.model.ShiftType
import com.shiftcalendar.core.domain.model.StoreResult
import com.shiftcalendar.core.domain.usecase.AssignShiftsUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import java.time.LocalDate
import java.time.YearMonth

internal class StampUndoEntry(
    val date: LocalDate,
    val previous: ShiftAssignment?,
    var appliedAssignment: ShiftAssignment? = null,
)

internal class HomeStampSession(
    private val assignShiftsUseCase: AssignShiftsUseCase,
    private val mutableUiState: MutableStateFlow<HomeUiState>,
    private val onScrollToMonth: (YearMonth) -> Unit,
    private val runMutation: (
        changes: Map<LocalDate, ShiftAssignment?>,
        block: suspend () -> Pair<StoreResult<*>, Map<LocalDate, ShiftAssignment?>>,
    ) -> Unit,
) {
    private val undoStack = mutableListOf<StampUndoEntry>()

    fun exitMode(): BulkUndoEntry? {
        val entry =
            if (mutableUiState.value.entryMode is HomeEntryMode.Stamp) {
                consumeBulkUndo()
            } else {
                undoStack.clear()
                null
            }
        mutableUiState.update { current -> current.copy(entryMode = HomeEntryMode.View) }
        return entry
    }

    private fun consumeBulkUndo(): BulkUndoEntry? {
        if (undoStack.isEmpty()) return null
        val earliestPreviousByDate = linkedMapOf<LocalDate, ShiftAssignment?>()
        undoStack.forEach { entry ->
            if (!earliestPreviousByDate.containsKey(entry.date)) {
                earliestPreviousByDate[entry.date] = entry.previous
            }
        }
        undoStack.clear()
        val affectedDates = earliestPreviousByDate.keys.toSet()
        val previousAssignments =
            earliestPreviousByDate.mapNotNull { (date, prev) -> prev?.let { date to it } }.toMap()
        return BulkUndoEntry(affectedDates = affectedDates, previousAssignments = previousAssignments)
    }

    fun handle(action: StampAction) {
        val state = mutableUiState.value
        if (state.isReadOnlyCalendar) return
        when (action) {
            HomeAction.EnterStampMode -> {
                val cursor =
                    if (YearMonth.from(state.today) == state.visibleMonth) state.today else state.visibleMonth.atDay(1)
                undoStack.clear()
                mutableUiState.update { current ->
                    current.copy(selectedDayDetailDate = null, entryMode = HomeEntryMode.Stamp(cursor, canUndo = false))
                }
            }

            is HomeAction.StampShift -> {
                applyStamp(state, action.shiftType)
            }

            HomeAction.StampClearAndNext -> {
                clearStamp(state)
            }

            HomeAction.StampBack -> {
                (state.entryMode as? HomeEntryMode.Stamp)?.let { mode -> moveCursorTo(mode.cursorDate.minusDays(1)) }
            }

            HomeAction.StampSkip -> {
                (state.entryMode as? HomeEntryMode.Stamp)?.let { mode -> moveCursorTo(mode.cursorDate.plusDays(1)) }
            }

            HomeAction.StampUndo -> {
                undoStamp(state)
            }
        }
    }

    private fun applyStamp(
        state: HomeUiState,
        shiftType: ShiftType,
    ) {
        val mode = state.entryMode as? HomeEntryMode.Stamp ?: return
        val calendarId = state.targetCalendarId ?: return
        val date = mode.cursorDate
        val previous = state.assignments[date]
        val optimistic = createPendingAssignment(date = date, shiftType = shiftType, existingId = previous?.id)
        val entry = StampUndoEntry(date = date, previous = previous, appliedAssignment = optimistic)
        undoStack.add(entry)
        moveCursorTo(date.plusDays(1))
        runMutation(mapOf(date to optimistic)) {
            val result = assignShiftsUseCase.assignSingle(calendarId, date, shiftType, previous?.id)
            if (result is StoreResult.Success) {
                entry.appliedAssignment = result.value
                result to mapOf(date to result.value)
            } else {
                result to emptyMap()
            }
        }
    }

    private fun clearStamp(state: HomeUiState) {
        val mode = state.entryMode as? HomeEntryMode.Stamp ?: return
        val calendarId = state.targetCalendarId ?: return
        val date = mode.cursorDate
        val previous = state.assignments[date] ?: return
        undoStack.add(StampUndoEntry(date = date, previous = previous, appliedAssignment = null))
        moveCursorTo(date.plusDays(1))
        runMutation(mapOf(date to null)) {
            val result = assignShiftsUseCase.clearIds(calendarId, listOf(previous.id))
            result to mapOf(date to null)
        }
    }

    private fun undoStamp(state: HomeUiState) {
        val calendarId = state.targetCalendarId ?: return
        if (undoStack.isEmpty()) return
        val entry = undoStack.removeAt(undoStack.lastIndex)
        val fallbackCurrent = state.assignments[entry.date]
        moveCursorTo(entry.date)
        runMutation(mapOf(entry.date to entry.previous)) {
            val currentOnDate = entry.appliedAssignment ?: fallbackCurrent
            val result =
                assignShiftsUseCase.restoreSnapshot(
                    calendarId = calendarId,
                    currentAssignmentsByDate = currentOnDate?.let { mapOf(entry.date to it) }.orEmpty(),
                    previousAssignmentsByDate = entry.previous?.let { mapOf(entry.date to it) }.orEmpty(),
                    resolveEventTitle = { assignment -> HomeUiMapper.resolveTitle(assignment, state.shiftTypesById) },
                )
            result to mapOf(entry.date to entry.previous)
        }
    }

    private fun moveCursorTo(nextDate: LocalDate) {
        val nextMonth = YearMonth.from(nextDate)
        onScrollToMonth(nextMonth)
        mutableUiState.update { current ->
            val currentMode = current.entryMode as? HomeEntryMode.Stamp ?: return@update current
            current.copy(entryMode = currentMode.copy(cursorDate = nextDate, canUndo = undoStack.isNotEmpty()))
        }
    }
}
