package com.shiftcalendar.data.calendarprovider.codec

import com.shiftcalendar.core.domain.model.ArgbColor
import com.shiftcalendar.core.domain.model.ShiftAssignment
import com.shiftcalendar.core.domain.model.ShiftAvailability
import com.shiftcalendar.core.domain.model.ShiftId
import com.shiftcalendar.core.domain.model.ShiftSchedule
import com.shiftcalendar.core.domain.model.ShiftTypeId
import com.shiftcalendar.core.domain.model.ShiftTypeSnapshot
import com.shiftcalendar.core.domain.model.ShortCode
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.time.LocalDate

@Serializable
internal data class ShiftMetadataPayload(
    @SerialName("uid")
    val uid: String,
    @SerialName("tid")
    val tid: String,
    @SerialName("code")
    val code: String? = null,
    @SerialName("name")
    val name: String? = null,
    @SerialName("color")
    val color: Int? = null,
    @SerialName("cust")
    val cust: Boolean = false,
    @SerialName("avail")
    val avail: String = ShiftAvailability.FREE.name,
)

internal data class DecodedShiftMetadata(
    val shiftId: ShiftId,
    val typeId: ShiftTypeId,
    val hasCustomSchedule: Boolean,
    val availability: ShiftAvailability,
    val note: String?,
    val typeSnapshot: ShiftTypeSnapshot?,
)

internal object ShiftMetadataCodec {
    private const val TAG_PREFIX = "[shiftcal:v1 "
    private const val TAG_SUFFIX = "]"
    private const val SENTINEL_LINE = "---"

    private val json =
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

    fun encode(assignment: ShiftAssignment): String {
        val snapshot = assignment.typeSnapshot
        val payload =
            ShiftMetadataPayload(
                uid = assignment.id.value,
                tid = assignment.typeId.value,
                code = snapshot?.shortCode?.value,
                name = snapshot?.name,
                color = snapshot?.color?.value,
                cust = assignment.hasCustomSchedule,
                avail = assignment.availability.name,
            )
        val tag = "$TAG_PREFIX${json.encodeToString(payload)}$TAG_SUFFIX"
        val cleanNote = assignment.note?.trimEnd()?.takeIf { text -> text.isNotBlank() }
        return if (cleanNote == null) {
            tag
        } else {
            "$cleanNote\n$SENTINEL_LINE\n$tag"
        }
    }

    fun decode(description: String?): DecodedShiftMetadata? {
        val (prefix, rawJson) = extractTagParts(description) ?: return null
        val payload = parsePayload(rawJson) ?: return null
        val uid = payload.uid.trim()
        val tid = payload.tid.trim()
        if (uid.isEmpty() || tid.isEmpty()) return null

        val availability = parseAvailability(payload.avail)
        return DecodedShiftMetadata(
            shiftId = ShiftId(uid),
            typeId = ShiftTypeId(tid),
            hasCustomSchedule = payload.cust,
            availability = availability,
            note = extractNote(prefix),
            typeSnapshot = buildSnapshotOrNull(tid = tid, payload = payload, availability = availability),
        )
    }

    fun hasShiftTag(description: String?): Boolean = decode(description) != null

    fun toAssignment(
        decoded: DecodedShiftMetadata,
        date: LocalDate,
        schedule: ShiftSchedule,
    ): ShiftAssignment =
        ShiftAssignment(
            id = decoded.shiftId,
            date = date,
            typeId = decoded.typeId,
            schedule = schedule,
            hasCustomSchedule = decoded.hasCustomSchedule,
            availability = decoded.availability,
            note = decoded.note,
            typeSnapshot = decoded.typeSnapshot,
        )

    private fun extractTagParts(description: String?): Pair<String, String>? {
        if (description.isNullOrBlank()) return null
        val trimmedEnd = description.trimEnd()
        val tagStart = trimmedEnd.lastIndexOf(TAG_PREFIX)
        val jsonStart = tagStart + TAG_PREFIX.length
        val jsonEnd = trimmedEnd.length - TAG_SUFFIX.length
        return if (!trimmedEnd.endsWith(TAG_SUFFIX) || tagStart < 0 || jsonEnd <= jsonStart) {
            null
        } else {
            trimmedEnd.substring(0, tagStart) to trimmedEnd.substring(jsonStart, jsonEnd)
        }
    }

    private fun parsePayload(rawJson: String): ShiftMetadataPayload? =
        try {
            json.decodeFromString<ShiftMetadataPayload>(rawJson)
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }

    private fun extractNote(prefixBeforeTag: String): String? {
        val withoutTrailingNewline = prefixBeforeTag.trimEnd('\r', '\n')
        val clean =
            if (withoutTrailingNewline.endsWith(SENTINEL_LINE)) {
                val beforeSentinel = withoutTrailingNewline.dropLast(SENTINEL_LINE.length)
                if (beforeSentinel.isEmpty() || beforeSentinel.endsWith('\n')) {
                    beforeSentinel.trimEnd('\r', '\n')
                } else {
                    withoutTrailingNewline
                }
            } else {
                withoutTrailingNewline
            }
        return clean.takeIf { text -> text.isNotBlank() }
    }

    private fun parseAvailability(raw: String): ShiftAvailability =
        ShiftAvailability.entries.firstOrNull { entry -> entry.name == raw } ?: ShiftAvailability.FREE

    private fun buildSnapshotOrNull(
        tid: String,
        payload: ShiftMetadataPayload,
        availability: ShiftAvailability,
    ): ShiftTypeSnapshot? {
        val codeRaw = payload.code?.trim() ?: return null
        val nameRaw = payload.name?.trim() ?: return null
        val colorRaw = payload.color ?: return null
        if (nameRaw.isEmpty()) return null
        val shortCode =
            try {
                ShortCode(codeRaw)
            } catch (_: IllegalArgumentException) {
                return null
            }
        return ShiftTypeSnapshot(
            id = ShiftTypeId(tid),
            name = nameRaw,
            shortCode = shortCode,
            color = ArgbColor(colorRaw),
            availability = availability,
        )
    }
}
