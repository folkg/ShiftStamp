package com.shiftcalendar.app.ui.home

import com.shiftcalendar.core.domain.model.ShiftAssignment
import com.shiftcalendar.core.domain.model.ShiftId
import com.shiftcalendar.core.domain.model.ShiftType
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.time.LocalDate

internal data class PendingShiftMutation(
    val token: Long,
    val assignment: ShiftAssignment?,
    val writeCompleted: Boolean = false,
    val staleReconcileCount: Int = 0,
)

internal class HomeOptimisticOverlay {
    private val mutationsFlow = MutableStateFlow<Map<LocalDate, PendingShiftMutation>>(emptyMap())
    val flow: StateFlow<Map<LocalDate, PendingShiftMutation>> = mutationsFlow.asStateFlow()
    private var nextToken = 0L

    fun applyOptimistic(changes: Map<LocalDate, ShiftAssignment?>): Long {
        val token = ++nextToken
        if (changes.isEmpty()) return token
        mutationsFlow.update { current ->
            current.toMutableMap().apply {
                changes.forEach { (date, assignment) ->
                    put(date, PendingShiftMutation(token = token, assignment = assignment, writeCompleted = false))
                }
            }
        }
        return token
    }

    fun markWriteSucceeded(
        token: Long,
        resolvedByDate: Map<LocalDate, ShiftAssignment?> = emptyMap(),
        latestAuthoritative: Map<LocalDate, ShiftAssignment>,
    ) {
        mutationsFlow.update { current ->
            if (current.isEmpty()) return@update current
            var changed = false
            val next = current.toMutableMap()
            current.forEach { (date, entry) ->
                if (entry.token == token) {
                    val resolved = if (date in resolvedByDate) resolvedByDate[date] else entry.assignment
                    if (matchesAuthoritative(resolved, latestAuthoritative[date])) {
                        next.remove(date)
                    } else {
                        next[date] = entry.copy(assignment = resolved, writeCompleted = true)
                    }
                    changed = true
                }
            }
            if (changed) next else current
        }
    }

    fun reconcileWithAuthoritative(authoritative: Map<LocalDate, ShiftAssignment>) {
        mutationsFlow.update { current ->
            if (current.isEmpty()) return@update current
            var changed = false
            val next = current.toMutableMap()
            current.forEach { (date, entry) ->
                if (matchesAuthoritative(entry.assignment, authoritative[date])) {
                    next.remove(date)
                    changed = true
                } else if (entry.writeCompleted) {
                    val attempts = entry.staleReconcileCount + 1
                    if (attempts >= MAX_STALE_RECONCILE_ATTEMPTS) {
                        next.remove(date)
                    } else {
                        next[date] = entry.copy(staleReconcileCount = attempts)
                    }
                    changed = true
                }
            }
            if (changed) next else current
        }
    }

    fun clearCompleted() {
        mutationsFlow.update { current ->
            if (current.isEmpty()) return@update current
            val remaining = current.filterValues { entry -> !entry.writeCompleted }
            if (remaining.size == current.size) current else remaining
        }
    }

    fun rollback(token: Long) {
        mutationsFlow.update { current ->
            if (current.isEmpty()) return@update current
            val filtered = current.filterValues { entry -> entry.token != token }
            if (filtered.size == current.size) current else filtered
        }
    }

    fun mergeOnto(
        authoritative: Map<LocalDate, ShiftAssignment>,
        pending: Map<LocalDate, PendingShiftMutation>,
    ): ImmutableMap<LocalDate, ShiftAssignment> {
        if (pending.isEmpty()) return authoritative.toImmutableMap()
        val merged = authoritative.toMutableMap()
        pending.forEach { (date, entry) ->
            val assignment = entry.assignment
            if (assignment == null) {
                merged.remove(date)
            } else {
                merged[date] = assignment
            }
        }
        return merged.toImmutableMap()
    }

    private fun matchesAuthoritative(
        expected: ShiftAssignment?,
        actual: ShiftAssignment?,
    ): Boolean {
        if (expected == null || actual == null) return expected == actual
        return expected.date == actual.date &&
            expected.typeId == actual.typeId &&
            expected.schedule == actual.schedule &&
            expected.hasCustomSchedule == actual.hasCustomSchedule &&
            expected.availability == actual.availability &&
            expected.note == actual.note
    }

    private companion object {
        const val MAX_STALE_RECONCILE_ATTEMPTS = 4
    }
}

internal fun createPendingAssignment(
    date: LocalDate,
    shiftType: ShiftType,
    existingId: ShiftId? = null,
    note: String? = null,
): ShiftAssignment =
    ShiftAssignment(
        id = existingId ?: ShiftId("pending-$date"),
        date = date,
        typeId = shiftType.id,
        schedule = shiftType.defaultSchedule,
        hasCustomSchedule = false,
        availability = shiftType.availability,
        note = note,
        typeSnapshot = shiftType.toSnapshot(),
    )
