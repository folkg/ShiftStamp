package com.shiftcalendar.data.local.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [ShiftTypeEntity::class],
    version = 1,
    exportSchema = true,
)
internal abstract class ShiftDatabase : RoomDatabase() {
    abstract fun shiftTypeDao(): ShiftTypeDao
}
