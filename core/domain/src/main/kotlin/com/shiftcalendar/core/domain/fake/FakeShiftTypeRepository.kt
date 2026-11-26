package com.shiftcalendar.core.domain.fake

import com.shiftcalendar.core.domain.model.ImportSummary
import com.shiftcalendar.core.domain.model.ShiftType
import com.shiftcalendar.core.domain.model.ShiftTypeId
import com.shiftcalendar.core.domain.port.ShiftTypeRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** In-memory [ShiftTypeRepository] for unit tests. */
public class FakeShiftTypeRepository(
    initialTypes: List<ShiftType> = emptyList(),
) : ShiftTypeRepository {
    private val mutex = Mutex()
    private val typesFlow = MutableStateFlow(initialTypes.associateBy { shiftType -> shiftType.id })

    override fun observeTypes(): Flow<List<ShiftType>> =
        typesFlow.map { map ->
            map.values.sortedBy { shiftType -> shiftType.sortOrder }
        }

    override suspend fun getById(id: ShiftTypeId): ShiftType? = typesFlow.value[id]

    override suspend fun upsert(type: ShiftType) {
        mutex.withLock {
            typesFlow.value = typesFlow.value + (type.id to type)
        }
    }

    override suspend fun upsertAll(types: List<ShiftType>) {
        mutex.withLock {
            val updated = typesFlow.value.toMutableMap()
            for (shiftType in types) {
                updated[shiftType.id] = shiftType
            }
            typesFlow.value = updated.toMap()
        }
    }

    override suspend fun delete(id: ShiftTypeId) {
        mutex.withLock {
            typesFlow.value = typesFlow.value - id
        }
    }

    override suspend fun exportToJson(): String = "[]"

    override suspend fun importFromJson(json: String): ImportSummary {
        val count = typesFlow.value.size
        return ImportSummary(addedCount = 0, updatedCount = 0, totalCount = count)
    }
}
