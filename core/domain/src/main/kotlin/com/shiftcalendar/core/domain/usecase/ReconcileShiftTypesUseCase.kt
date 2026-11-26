package com.shiftcalendar.core.domain.usecase

import com.shiftcalendar.core.domain.model.ShiftAssignment
import com.shiftcalendar.core.domain.model.ShiftType
import com.shiftcalendar.core.domain.model.ShiftTypeId
import com.shiftcalendar.core.domain.port.ShiftTypeRepository
import kotlinx.coroutines.flow.first

/**
 * Automatically reconstructs missing local [ShiftType] definitions from
 * [ShiftAssignment.typeSnapshot] embedded in synced calendar metadata.
 */
public class ReconcileShiftTypesUseCase(
    private val shiftTypeRepository: ShiftTypeRepository,
) {
    /** Reconstructs any missing shift types referenced by [assignments] that carry a snapshot. */
    public suspend operator fun invoke(assignments: Collection<ShiftAssignment>): List<ShiftType> {
        if (assignments.isEmpty()) return emptyList()
        val existingTypes = shiftTypeRepository.observeTypes().first()
        val existingIds = existingTypes.map { shiftType -> shiftType.id }.toSet()
        var nextSortOrder = (existingTypes.maxOfOrNull { shiftType -> shiftType.sortOrder } ?: -1) + 1

        val missingByTypeId = linkedMapOf<ShiftTypeId, ShiftType>()
        for (assignment in assignments) {
            val snapshot = assignment.typeSnapshot ?: continue
            if (assignment.typeId !in existingIds && assignment.typeId !in missingByTypeId) {
                missingByTypeId[assignment.typeId] =
                    ShiftType(
                        id = snapshot.id,
                        name = snapshot.name,
                        shortCode = snapshot.shortCode,
                        defaultSchedule = assignment.schedule,
                        color = snapshot.color,
                        availability = snapshot.availability,
                        sortOrder = nextSortOrder++,
                    )
            }
        }

        val reconstructed = missingByTypeId.values.toList()
        if (reconstructed.isNotEmpty()) {
            shiftTypeRepository.upsertAll(reconstructed)
        }
        return reconstructed
    }
}
