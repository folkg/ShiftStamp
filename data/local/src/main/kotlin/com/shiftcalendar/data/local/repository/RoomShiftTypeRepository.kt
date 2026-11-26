package com.shiftcalendar.data.local.repository

import com.shiftcalendar.core.domain.model.ImportSummary
import com.shiftcalendar.core.domain.model.ShiftType
import com.shiftcalendar.core.domain.model.ShiftTypeId
import com.shiftcalendar.core.domain.port.ShiftTypeRepository
import com.shiftcalendar.data.local.backup.ShiftTypesBackupCodec
import com.shiftcalendar.data.local.db.ShiftTypeDao
import com.shiftcalendar.data.local.db.ShiftTypeEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

internal class RoomShiftTypeRepository
    @Inject
    constructor(
        private val dao: ShiftTypeDao,
        private val backupCodec: ShiftTypesBackupCodec,
    ) : ShiftTypeRepository {
        override fun observeTypes(): Flow<List<ShiftType>> =
            dao.observeAll().map { entities ->
                entities.map { entity -> entity.toDomain() }
            }

        override suspend fun getById(id: ShiftTypeId): ShiftType? = dao.getById(id.value)?.toDomain()

        override suspend fun upsert(type: ShiftType) {
            dao.upsert(ShiftTypeEntity.fromDomain(type))
        }

        override suspend fun upsertAll(types: List<ShiftType>) {
            if (types.isEmpty()) return
            dao.upsertAll(types.map { shiftType -> ShiftTypeEntity.fromDomain(shiftType) })
        }

        override suspend fun delete(id: ShiftTypeId) {
            dao.deleteById(id.value)
        }

        override suspend fun exportToJson(): String {
            val allTypes = dao.getAllOnce().map { entity -> entity.toDomain() }
            return backupCodec.encode(allTypes)
        }

        override suspend fun importFromJson(json: String): ImportSummary {
            val imported = backupCodec.decode(json)
            val existingIds = dao.getAllOnce().map { entity -> entity.id }.toSet()
            var addedCount = 0
            var updatedCount = 0
            val distinctById = linkedMapOf<ShiftTypeId, ShiftType>()
            for (shiftType in imported) {
                distinctById[shiftType.id] = shiftType
            }
            for (shiftType in distinctById.values) {
                if (shiftType.id.value in existingIds) {
                    updatedCount++
                } else {
                    addedCount++
                }
            }
            dao.upsertAll(distinctById.values.map { shiftType -> ShiftTypeEntity.fromDomain(shiftType) })
            val totalCount = dao.count()
            return ImportSummary(
                addedCount = addedCount,
                updatedCount = updatedCount,
                totalCount = totalCount,
            )
        }
    }
