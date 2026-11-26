package com.shiftcalendar.data.local.backup

import com.shiftcalendar.core.domain.model.ArgbColor
import com.shiftcalendar.core.domain.model.MinutesOfDay
import com.shiftcalendar.core.domain.model.ShiftAvailability
import com.shiftcalendar.core.domain.model.ShiftSchedule
import com.shiftcalendar.core.domain.model.ShiftType
import com.shiftcalendar.core.domain.model.ShiftTypeId
import com.shiftcalendar.core.domain.model.ShortCode
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import javax.inject.Inject

@Serializable
internal data class ShiftTypesBackupDto(
    @SerialName("schemaVersion")
    val schemaVersion: Int,
    @SerialName("types")
    val types: List<ShiftTypeBackupDto>,
)

@Serializable
internal data class ShiftTypeBackupDto(
    @SerialName("id")
    val id: String,
    @SerialName("name")
    val name: String,
    @SerialName("shortCode")
    val shortCode: String,
    @SerialName("isAllDay")
    val isAllDay: Boolean,
    @SerialName("startMinute")
    val startMinute: Int? = null,
    @SerialName("endMinute")
    val endMinute: Int? = null,
    @SerialName("colorArgb")
    val colorArgb: Int,
    @SerialName("availability")
    val availability: String = ShiftAvailability.FREE.name,
    @SerialName("sortOrder")
    val sortOrder: Int,
)

internal class ShiftTypesBackupCodec
    @Inject
    constructor(
        private val json: Json,
    ) {
        fun encode(types: List<ShiftType>): String {
            val dto =
                ShiftTypesBackupDto(
                    schemaVersion = CURRENT_SCHEMA_VERSION,
                    types = types.map { shiftType -> toDto(shiftType) },
                )
            return json.encodeToString(dto)
        }

        fun decode(rawJson: String): List<ShiftType> {
            val backup =
                try {
                    json.decodeFromString<ShiftTypesBackupDto>(rawJson)
                } catch (exception: SerializationException) {
                    throw IllegalArgumentException("Invalid shift types backup JSON", exception)
                }
            require(backup.schemaVersion == CURRENT_SCHEMA_VERSION) {
                "Unsupported backup schema version: ${backup.schemaVersion}"
            }
            return backup.types.map { item -> fromDto(item) }
        }

        private fun toDto(type: ShiftType): ShiftTypeBackupDto {
            val (allDay, startMin, endMin) =
                when (val schedule = type.defaultSchedule) {
                    ShiftSchedule.AllDay -> Triple(true, null, null)
                    is ShiftSchedule.Timed -> Triple(false, schedule.start.value, schedule.end.value)
                }
            return ShiftTypeBackupDto(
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

        private fun fromDto(dto: ShiftTypeBackupDto): ShiftType {
            val trimmedId = dto.id.trim()
            val trimmedName = dto.name.trim()
            require(trimmedId.isNotEmpty()) { "Shift type id must not be blank" }
            require(trimmedName.isNotEmpty()) { "Shift type name must not be blank" }
            val schedule =
                if (dto.isAllDay) {
                    ShiftSchedule.AllDay
                } else {
                    val start = requireNotNull(dto.startMinute) { "startMinute is required for timed shifts" }
                    val end = requireNotNull(dto.endMinute) { "endMinute is required for timed shifts" }
                    ShiftSchedule.Timed(MinutesOfDay(start), MinutesOfDay(end))
                }
            val parsedAvailability =
                ShiftAvailability.entries.firstOrNull { entry -> entry.name == dto.availability }
                    ?: throw IllegalArgumentException("Unsupported availability: ${dto.availability}")
            return ShiftType(
                id = ShiftTypeId(trimmedId),
                name = trimmedName,
                shortCode = ShortCode(dto.shortCode),
                defaultSchedule = schedule,
                color = ArgbColor(dto.colorArgb),
                availability = parsedAvailability,
                sortOrder = dto.sortOrder,
            )
        }

        companion object {
            const val CURRENT_SCHEMA_VERSION: Int = 1
        }
    }
