package com.shiftcalendar.app.ui.home

import com.shiftcalendar.core.domain.model.ShiftAssignment
import com.shiftcalendar.core.domain.model.ShiftId
import com.shiftcalendar.core.domain.model.ShiftType
import com.shiftcalendar.core.domain.model.StoreResult
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import java.time.LocalDate
import java.time.YearMonth

internal data class BulkUndoEntry(
    val affectedDates: Set<LocalDate>,
    val previousAssignments: Map<LocalDate, ShiftAssignment>,
)

internal class HomeBulkSession(
    private val useCases: HomeUseCases,
    private val mutableUiState: MutableStateFlow<HomeUiState>,
    private val onShowSnackbar: (String, Boolean) -> Unit,
    private val runMutation: (
        changes: Map<LocalDate, ShiftAssignment?>,
        block: suspend () -> Pair<StoreResult<*>, Map<LocalDate, ShiftAssignment?>>,
    ) -> Unit,
) {
    private var lastBulkUndo: BulkUndoEntry? = null

    fun recordSingleAssignUndo(
        date: LocalDate,
        previous: ShiftAssignment?,
    ) {
        val prevMap = if (previous != null) mapOf(date to previous) else emptyMap()
        lastBulkUndo = BulkUndoEntry(setOf(date), prevMap)
    }

    fun recordSingleClearUndo(
        date: LocalDate,
        previous: ShiftAssignment,
    ) {
        lastBulkUndo = BulkUndoEntry(setOf(date), mapOf(date to previous))
    }

    fun recordStampSessionUndo(entry: BulkUndoEntry) {
        lastBulkUndo = entry
        val count = entry.affectedDates.size
        val label = if (count == 1) "Updated 1 shift" else "Updated $count shifts"
        onShowSnackbar(label, true)
    }

    fun handleMultiSelect(action: MultiSelectAction) {
        val state = mutableUiState.value
        if (state.isReadOnlyCalendar) return
        val mode = state.entryMode as? HomeEntryMode.MultiSelect ?: return
        when (action) {
            HomeAction.ClearMultiSelection -> {
                mutableUiState.update { current ->
                    current.copy(
                        entryMode =
                            mode.copy(
                                selectedDates = persistentSetOf(),
                                pendingReplaceType = null,
                                conflictCount = 0,
                            ),
                    )
                }
            }

            is HomeAction.BatchApplyShift -> {
                if (mode.selectedDates.isEmpty()) return
                val conflicts = mode.selectedDates.count { date -> state.assignments.containsKey(date) }
                if (conflicts > 0) {
                    mutableUiState.update { current ->
                        current.copy(
                            entryMode = mode.copy(pendingReplaceType = action.shiftType, conflictCount = conflicts),
                        )
                    }
                } else {
                    executeBatchApply(state, mode.selectedDates, action.shiftType)
                }
            }

            HomeAction.ConfirmBatchReplace -> {
                mode.pendingReplaceType?.let { type -> executeBatchApply(state, mode.selectedDates, type) }
            }

            HomeAction.DismissBatchReplace -> {
                mutableUiState.update { current ->
                    current.copy(entryMode = mode.copy(pendingReplaceType = null, conflictCount = 0))
                }
            }

            HomeAction.ClearSelectedShifts -> {
                executeBatchClear(state, mode.selectedDates)
            }
        }
    }

    fun handleCopy(action: CopyAction) {
        val state = mutableUiState.value
        if (state.isReadOnlyCalendar) return
        when (action) {
            HomeAction.OpenCopyPreviousMonth -> openCopyPreview(state)
            HomeAction.ApplyCopyPreviousMonth -> applyCopyPreview(state)
        }
    }

    fun undoLastBulk() {
        val state = mutableUiState.value
        if (state.isReadOnlyCalendar) return
        val calendarId = state.targetCalendarId ?: return
        val undoEntry = lastBulkUndo ?: return
        lastBulkUndo = null
        mutableUiState.update { current -> current.copy(snackbar = null) }
        val currentOnAffected = state.assignments.filterKeys { date -> date in undoEntry.affectedDates }
        val optimisticChanges =
            undoEntry.affectedDates.associateWith { date -> undoEntry.previousAssignments[date] }
        runMutation(optimisticChanges) {
            val result =
                useCases.assignShifts.restoreSnapshot(
                    calendarId = calendarId,
                    currentAssignmentsByDate = currentOnAffected,
                    previousAssignmentsByDate = undoEntry.previousAssignments,
                    resolveEventTitle = { assignment -> HomeUiMapper.resolveTitle(assignment, state.shiftTypesById) },
                )
            result to optimisticChanges
        }
    }

    private fun executeBatchApply(
        state: HomeUiState,
        dates: Set<LocalDate>,
        shiftType: ShiftType,
    ) {
        val calendarId = state.targetCalendarId ?: return
        val preOperation = dates.mapNotNull { date -> state.assignments[date]?.let { date to it } }.toMap()
        lastBulkUndo = BulkUndoEntry(affectedDates = dates, previousAssignments = preOperation)
        mutableUiState.update { current -> current.copy(entryMode = HomeEntryMode.View) }
        val optimisticChanges =
            dates.associateWith { date ->
                createPendingAssignment(date = date, shiftType = shiftType, existingId = state.assignments[date]?.id)
            }
        runMutation(optimisticChanges) {
            val result = useCases.assignShifts.assignBatch(calendarId, dates, shiftType, state.assignments)
            if (result is StoreResult.Success) onShowSnackbar("Applied ${shiftType.name} to ${dates.size} days", true)
            result to optimisticChanges
        }
    }

    private fun executeBatchClear(
        state: HomeUiState,
        dates: Set<LocalDate>,
    ) {
        val calendarId = state.targetCalendarId ?: return
        val existing = dates.mapNotNull { date -> state.assignments[date]?.let { date to it } }.toMap()
        mutableUiState.update { current -> current.copy(entryMode = HomeEntryMode.View) }
        if (existing.isEmpty()) return
        lastBulkUndo = BulkUndoEntry(affectedDates = existing.keys, previousAssignments = existing)
        val optimisticChanges = existing.keys.associateWith { null }
        runMutation(optimisticChanges) {
            val ids = existing.values.map { assignment -> assignment.id }
            val result = useCases.assignShifts.clearIds(calendarId, ids)
            if (result is StoreResult.Success) onShowSnackbar("Removed ${ids.size} shifts", true)
            result to optimisticChanges
        }
    }

    private fun openCopyPreview(state: HomeUiState) {
        val targetMonth = state.visibleMonth
        val prevMonth = targetMonth.minusMonths(1)
        val entries =
            useCases.copyPreviousMonth.buildPreview(
                targetMonth = targetMonth,
                sourceAssignments = state.assignments.filterKeys { date -> YearMonth.from(date) == prevMonth },
                targetAssignments = state.assignments.filterKeys { date -> YearMonth.from(date) == targetMonth },
            )
        if (entries.isEmpty()) {
            onShowSnackbar("No shifts found in ${formatMonthYear(prevMonth)}", false)
        } else {
            mutableUiState.update { current ->
                current.copy(
                    selectedDayDetailDate = null,
                    entryMode = HomeEntryMode.CopyPreview(targetMonth, entries.toImmutableList(), persistentSetOf()),
                )
            }
        }
    }

    private fun applyCopyPreview(state: HomeUiState) {
        val mode = state.entryMode as? HomeEntryMode.CopyPreview ?: return
        val calendarId = state.targetCalendarId ?: return
        val toApply = mode.entries.filter { entry -> entry.targetDate !in mode.excludedDates }
        mutableUiState.update { current -> current.copy(entryMode = HomeEntryMode.View) }
        if (toApply.isEmpty()) return
        lastBulkUndo =
            BulkUndoEntry(
                affectedDates = toApply.map { entry -> entry.targetDate }.toSet(),
                previousAssignments =
                    toApply
                        .mapNotNull { entry ->
                            entry.existingTarget?.let { entry.targetDate to it }
                        }.toMap(),
            )
        val optimisticChanges =
            toApply.associate { entry ->
                val reusedId = entry.existingTarget?.id ?: ShiftId("pending-copy-${entry.targetDate}")
                entry.targetDate to
                    entry.sourceAssignment.copy(
                        id = reusedId,
                        date = entry.targetDate,
                        hasCustomSchedule = false,
                        note = null,
                    )
            }
        runMutation(optimisticChanges) {
            val result =
                useCases.copyPreviousMonth.applyCopy(calendarId, toApply) { assignment ->
                    HomeUiMapper.resolveTitle(assignment, state.shiftTypesById)
                }
            if (result is StoreResult.Success) onShowSnackbar("Copied ${toApply.size} shifts", true)
            result to optimisticChanges
        }
    }
}
