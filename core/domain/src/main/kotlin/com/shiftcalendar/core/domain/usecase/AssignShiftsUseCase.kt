package com.shiftcalendar.core.domain.usecase

import com.shiftcalendar.core.domain.model.CalendarId
import com.shiftcalendar.core.domain.model.ShiftAssignment
import com.shiftcalendar.core.domain.model.ShiftId
import com.shiftcalendar.core.domain.model.ShiftType
import com.shiftcalendar.core.domain.model.StoreResult
import com.shiftcalendar.core.domain.port.IdGenerator
import com.shiftcalendar.core.domain.port.ShiftStore
import com.shiftcalendar.core.domain.port.ShiftWriteRequest
import java.time.LocalDate

/** Coordinates single-day, batch, instance-override, clear, and undo shift operations. */
public class AssignShiftsUseCase(
    private val shiftStore: ShiftStore,
    private val idGenerator: IdGenerator,
) {
    /** Assigns [shiftType] to [date], replacing any existing shift on that date atomically. */
    public suspend fun assignSingle(
        calendarId: CalendarId,
        date: LocalDate,
        shiftType: ShiftType,
        existingShiftId: ShiftId? = null,
        note: String? = null,
    ): StoreResult<ShiftAssignment> {
        val assignment =
            ShiftAssignment(
                id = existingShiftId ?: ShiftId(idGenerator.nextId()),
                date = date,
                typeId = shiftType.id,
                schedule = shiftType.defaultSchedule,
                hasCustomSchedule = false,
                availability = shiftType.availability,
                note = note,
                typeSnapshot = shiftType.toSnapshot(),
            )
        return when (val result = shiftStore.upsert(calendarId, assignment, shiftType.name)) {
            is StoreResult.Success -> StoreResult.Success(assignment)
            is StoreResult.Failure -> result
        }
    }

    /** Batch-assigns [shiftType] across all [dates] in a single store operation. */
    public suspend fun assignBatch(
        calendarId: CalendarId,
        dates: Set<LocalDate>,
        shiftType: ShiftType,
        existingByDate: Map<LocalDate, ShiftAssignment>,
    ): StoreResult<Unit> {
        if (dates.isEmpty()) return StoreResult.Success(Unit)
        val requests =
            dates.sorted().map { targetDate ->
                val existing = existingByDate[targetDate]
                val assignment =
                    ShiftAssignment(
                        id = existing?.id ?: ShiftId(idGenerator.nextId()),
                        date = targetDate,
                        typeId = shiftType.id,
                        schedule = shiftType.defaultSchedule,
                        hasCustomSchedule = false,
                        availability = shiftType.availability,
                        note = null,
                        typeSnapshot = shiftType.toSnapshot(),
                    )
                ShiftWriteRequest(assignment = assignment, eventTitle = shiftType.name)
            }
        return shiftStore.upsertAll(calendarId, requests)
    }

    /** Updates an individual shift instance (times, all-day toggle, note, or availability). */
    public suspend fun updateInstance(
        calendarId: CalendarId,
        assignment: ShiftAssignment,
        eventTitle: String,
    ): StoreResult<Unit> = shiftStore.upsert(calendarId, assignment, eventTitle)

    /** Removes shifts matching [ids] from [calendarId]. */
    public suspend fun clearIds(
        calendarId: CalendarId,
        ids: List<ShiftId>,
    ): StoreResult<Unit> {
        if (ids.isEmpty()) return StoreResult.Success(Unit)
        return shiftStore.deleteByIds(calendarId, ids)
    }

    /** Restores exact pre-operation state across [currentAssignmentsByDate] and [previousAssignmentsByDate]. */
    public suspend fun restoreSnapshot(
        calendarId: CalendarId,
        currentAssignmentsByDate: Map<LocalDate, ShiftAssignment>,
        previousAssignmentsByDate: Map<LocalDate, ShiftAssignment>,
        resolveEventTitle: (ShiftAssignment) -> String,
    ): StoreResult<Unit> {
        val idsToDelete =
            currentAssignmentsByDate.entries.mapNotNull { (date, current) ->
                val previous = previousAssignmentsByDate[date]
                if (previous == null || previous.id != current.id) {
                    current.id
                } else {
                    null
                }
            }
        if (idsToDelete.isNotEmpty()) {
            val deleteResult = shiftStore.deleteByIds(calendarId, idsToDelete)
            if (deleteResult is StoreResult.Failure) return deleteResult
        }
        val requests =
            previousAssignmentsByDate.values.sortedBy { entry -> entry.date }.map { previous ->
                ShiftWriteRequest(
                    assignment = previous,
                    eventTitle = resolveEventTitle(previous),
                )
            }
        if (requests.isNotEmpty()) {
            return shiftStore.upsertAll(calendarId, requests)
        }
        return StoreResult.Success(Unit)
    }
}
