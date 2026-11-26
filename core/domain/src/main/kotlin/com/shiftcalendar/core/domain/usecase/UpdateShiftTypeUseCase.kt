package com.shiftcalendar.core.domain.usecase

import com.shiftcalendar.core.domain.model.CalendarId
import com.shiftcalendar.core.domain.model.ShiftType
import com.shiftcalendar.core.domain.model.StoreResult
import com.shiftcalendar.core.domain.port.ShiftStore
import com.shiftcalendar.core.domain.port.ShiftTypeRepository
import com.shiftcalendar.core.domain.port.ShiftWriteRequest
import java.time.LocalDate

/**
 * Persists an edited [ShiftType] locally and propagates changes only to
 * today and future assignments. Historical shifts remain immutable, and
 * future instances with custom schedules retain their custom times.
 */
public class UpdateShiftTypeUseCase(
    private val shiftTypeRepository: ShiftTypeRepository,
    private val shiftStore: ShiftStore,
) {
    /** Saves [updatedType] and updates eligible future assignments on [calendarId]. */
    public suspend operator fun invoke(
        calendarId: CalendarId?,
        updatedType: ShiftType,
        today: LocalDate,
    ): StoreResult<Unit> {
        shiftTypeRepository.upsert(updatedType)
        if (calendarId == null) return StoreResult.Success(Unit)

        return when (val result = shiftStore.getAssignmentsFrom(calendarId, today)) {
            is StoreResult.Failure -> {
                result
            }

            is StoreResult.Success -> {
                val updates = buildFutureUpdates(result.value, updatedType, today)
                if (updates.isEmpty()) {
                    StoreResult.Success(Unit)
                } else {
                    shiftStore.upsertAll(calendarId, updates)
                }
            }
        }
    }

    private fun buildFutureUpdates(
        assignments: List<com.shiftcalendar.core.domain.model.ShiftAssignment>,
        updatedType: ShiftType,
        today: LocalDate,
    ): List<ShiftWriteRequest> =
        assignments
            .filter { assignment ->
                !assignment.date.isBefore(today) && assignment.typeId == updatedType.id
            }.map { assignment ->
                val updatedAssignment =
                    assignment.copy(
                        schedule =
                            if (assignment.hasCustomSchedule) {
                                assignment.schedule
                            } else {
                                updatedType.defaultSchedule
                            },
                        availability = updatedType.availability,
                        typeSnapshot = updatedType.toSnapshot(),
                    )
                ShiftWriteRequest(
                    assignment = updatedAssignment,
                    eventTitle = updatedType.name,
                )
            }
}
