package com.shiftcalendar.data.local.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
internal interface ShiftTypeDao {
    @Query("SELECT * FROM shift_types ORDER BY sort_order ASC, name ASC")
    fun observeAll(): Flow<List<ShiftTypeEntity>>

    @Query("SELECT * FROM shift_types ORDER BY sort_order ASC, name ASC")
    suspend fun getAllOnce(): List<ShiftTypeEntity>

    @Query("SELECT * FROM shift_types WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ShiftTypeEntity?

    @Upsert
    suspend fun upsert(entity: ShiftTypeEntity)

    @Upsert
    suspend fun upsertAll(entities: List<ShiftTypeEntity>)

    @Query("DELETE FROM shift_types WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT COUNT(*) FROM shift_types")
    suspend fun count(): Int
}
