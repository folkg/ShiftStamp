package com.shiftcalendar.core.domain.usecase

import com.shiftcalendar.core.domain.model.CalendarId
import com.shiftcalendar.core.domain.model.ShiftTypeId
import com.shiftcalendar.core.domain.model.StoreError
import com.shiftcalendar.core.domain.model.StoreResult
import com.shiftcalendar.core.domain.port.ShiftStore
import com.shiftcalendar.core.domain.port.ShiftTypeRepository

/** Outcome of attempting to delete a shift type. */
public sealed interface DeleteShiftTypeResult {
    /** The type was unused and deleted locally. */
    public data object Deleted : DeleteShiftTypeResult

    /** Deletion was blocked because at least one shift assignment references this type. */
    public data object InUse : DeleteShiftTypeResult

    /** Store verification failed before deletion could safely proceed. */
    public data class Failed(
        public val error: StoreError,
    ) : DeleteShiftTypeResult
}

/** Deletes a shift type only if no stored shift assignment references it. */
public class DeleteShiftTypeUseCase(
    private val shiftTypeRepository: ShiftTypeRepository,
    private val shiftStore: ShiftStore,
) {
    /** Checks [calendarId] for references to [typeId] before deleting from [shiftTypeRepository]. */
    public suspend operator fun invoke(
        calendarId: CalendarId?,
        typeId: ShiftTypeId,
    ): DeleteShiftTypeResult {
        if (calendarId != null) {
            when (val checkResult = shiftStore.hasAnyAssignmentForType(calendarId, typeId)) {
                is StoreResult.Failure -> {
                    return DeleteShiftTypeResult.Failed(checkResult.error)
                }

                is StoreResult.Success -> {
                    if (checkResult.value) return DeleteShiftTypeResult.InUse
                }
            }
        }
        shiftTypeRepository.delete(typeId)
        return DeleteShiftTypeResult.Deleted
    }
}
