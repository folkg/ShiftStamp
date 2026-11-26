package com.shiftcalendar.data.local.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.shiftcalendar.core.domain.model.ArgbColor
import com.shiftcalendar.core.domain.model.MinutesOfDay
import com.shiftcalendar.core.domain.model.ShiftAvailability
import com.shiftcalendar.core.domain.model.ShiftSchedule
import com.shiftcalendar.core.domain.model.ShiftType
import com.shiftcalendar.core.domain.model.ShiftTypeId
import com.shiftcalendar.core.domain.model.ShortCode

@Entity(tableName = "shift_types")
internal data class ShiftTypeEntity(
    @PrimaryKey
    val id: String,
    val name: String,
    @ColumnInfo(name = "short_code")
    val shortCode: String,
    @ColumnInfo(name = "is_all_day")
    val isAllDay: Boolean,
    @ColumnInfo(name = "start_minute")
    val startMinute: Int?,
    @ColumnInfo(name = "end_minute")
    val endMinute: Int?,
    @ColumnInfo(name = "color_argb")
    val colorArgb: Int,
    val availability: String,
    @ColumnInfo(name = "sort_order")
    val sortOrder: Int,
) {
    fun toDomain(): ShiftType {
        val schedule =
            if (isAllDay) {
                ShiftSchedule.AllDay
            } else {
                ShiftSchedule.Timed(
                    start = MinutesOfDay(requireNotNull(startMinute) { "startMinute missing for $id" }),
                    end = MinutesOfDay(requireNotNull(endMinute) { "endMinute missing for $id" }),
                )
            }
        val parsedAvailability =
            ShiftAvailability.entries.firstOrNull { entry -> entry.name == availability }
                ?: ShiftAvailability.FREE
        return ShiftType(
            id = ShiftTypeId(id),
            name = name,
            shortCode = ShortCode(shortCode),
            defaultSchedule = schedule,
            color = ArgbColor(colorArgb),
            availability = parsedAvailability,
            sortOrder = sortOrder,
        )
    }

    companion object {
        fun fromDomain(type: ShiftType): ShiftTypeEntity {
            val (allDay, startMin, endMin) =
                when (val schedule = type.defaultSchedule) {
                    ShiftSchedule.AllDay -> Triple(true, null, null)
                    is ShiftSchedule.Timed -> Triple(false, schedule.start.value, schedule.end.value)
                }
            return ShiftTypeEntity(
                id = type.id.value,
                name = type.name,
                shortCode = type.shortCode.value,
                isAllDay = allDay,
                startMinute = startMin,
                endMinute = endMin,
                colorArgb = type.color.value,
                availability = type.availability.name,
                sortOrder = type.sortOrder,
            )
        }
    }
}
