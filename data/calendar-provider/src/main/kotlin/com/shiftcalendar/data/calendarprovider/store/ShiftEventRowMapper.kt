package com.shiftcalendar.data.calendarprovider.store

import android.content.ContentProviderOperation
import android.content.ContentResolver
import android.content.ContentValues
import android.database.Cursor
import android.provider.CalendarContract
import com.shiftcalendar.core.domain.model.MinutesOfDay
import com.shiftcalendar.core.domain.model.ShiftAssignment
import com.shiftcalendar.core.domain.model.ShiftAvailability
import com.shiftcalendar.core.domain.model.ShiftSchedule
import com.shiftcalendar.core.domain.port.ShiftWriteRequest
import com.shiftcalendar.core.domain.time.ScheduleCalculator
import com.shiftcalendar.data.calendarprovider.codec.ShiftMetadataCodec
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

internal data class TargetCalendarAccount(
    val calendarIdLong: Long,
    val accountName: String,
    val accountType: String,
)

internal data class StoredShiftRow(
    val eventRowId: Long,
    val assignment: ShiftAssignment,
)

internal object ShiftEventRowMapper {
    private const val MAX_BATCH_OPERATIONS = 100
    private const val RANGE_END_BUFFER_DAYS = 2L

    private val CALENDAR_PROJECTION =
        arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.ACCOUNT_NAME,
            CalendarContract.Calendars.ACCOUNT_TYPE,
        )

    private val EVENT_PROJECTION =
        arrayOf(
            CalendarContract.Events._ID,
            CalendarContract.Events.DESCRIPTION,
            CalendarContract.Events.DTSTART,
            CalendarContract.Events.DTEND,
            CalendarContract.Events.ALL_DAY,
            CalendarContract.Events.EVENT_TIMEZONE,
            CalendarContract.Events.AVAILABILITY,
        )

    fun queryCalendarAccount(
        contentResolver: ContentResolver,
        calendarIdLong: Long,
    ): TargetCalendarAccount? =
        contentResolver
            .query(
                CalendarContract.Calendars.CONTENT_URI,
                CALENDAR_PROJECTION,
                "${CalendarContract.Calendars._ID} = ? AND ${CalendarContract.Calendars.DELETED} = 0",
                arrayOf(calendarIdLong.toString()),
                null,
            )?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null
                val nameIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.ACCOUNT_NAME)
                val typeIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.ACCOUNT_TYPE)
                TargetCalendarAccount(
                    calendarIdLong = calendarIdLong,
                    accountName = cursor.getString(nameIdx).orEmpty(),
                    accountType = cursor.getString(typeIdx).orEmpty(),
                )
            }

    fun queryShiftRowsInDateBounds(
        contentResolver: ContentResolver,
        calendarIdLong: Long,
        from: LocalDate,
        to: LocalDate,
        defaultZoneId: ZoneId,
    ): List<StoredShiftRow> {
        val minStart =
            from
                .minusDays(1)
                .atStartOfDay(defaultZoneId)
                .toInstant()
                .toEpochMilli()
        val maxStart =
            to
                .plusDays(RANGE_END_BUFFER_DAYS)
                .atStartOfDay(defaultZoneId)
                .toInstant()
                .toEpochMilli()
        return queryShiftRows(
            contentResolver = contentResolver,
            calendarIdLong = calendarIdLong,
            defaultZoneId = defaultZoneId,
            additionalSelection =
                "${CalendarContract.Events.DTSTART} >= ? AND ${CalendarContract.Events.DTSTART} <= ?",
            additionalArgs = listOf(minStart.toString(), maxStart.toString()),
        )
    }

    fun queryShiftRows(
        contentResolver: ContentResolver,
        calendarIdLong: Long,
        defaultZoneId: ZoneId,
        additionalSelection: String? = null,
        additionalArgs: List<String> = emptyList(),
    ): List<StoredShiftRow> {
        val selection =
            buildString {
                append("${CalendarContract.Events.CALENDAR_ID} = ? AND ${CalendarContract.Events.DELETED} = 0")
                if (!additionalSelection.isNullOrBlank()) {
                    append(" AND (")
                    append(additionalSelection)
                    append(")")
                }
            }
        val selectionArgs = (listOf(calendarIdLong.toString()) + additionalArgs).toTypedArray()
        return contentResolver
            .query(
                CalendarContract.Events.CONTENT_URI,
                EVENT_PROJECTION,
                selection,
                selectionArgs,
                "${CalendarContract.Events.DTSTART} ASC",
            )?.use { cursor ->
                readShiftRowsFromCursor(cursor, defaultZoneId)
            }.orEmpty()
    }

    private fun readShiftRowsFromCursor(
        cursor: Cursor,
        defaultZoneId: ZoneId,
    ): List<StoredShiftRow> {
        val idIdx = cursor.getColumnIndexOrThrow(CalendarContract.Events._ID)
        val descIdx = cursor.getColumnIndexOrThrow(CalendarContract.Events.DESCRIPTION)
        val dtStartIdx = cursor.getColumnIndexOrThrow(CalendarContract.Events.DTSTART)
        val dtEndIdx = cursor.getColumnIndexOrThrow(CalendarContract.Events.DTEND)
        val allDayIdx = cursor.getColumnIndexOrThrow(CalendarContract.Events.ALL_DAY)
        val tzIdx = cursor.getColumnIndexOrThrow(CalendarContract.Events.EVENT_TIMEZONE)
        val availIdx = cursor.getColumnIndex(CalendarContract.Events.AVAILABILITY)

        return buildList {
            while (cursor.moveToNext()) {
                val decoded = ShiftMetadataCodec.decode(cursor.getString(descIdx)) ?: continue
                val dtStart = cursor.getLong(dtStartIdx)
                val dtEnd = cursor.getLong(dtEndIdx)
                val isAllDay = cursor.getInt(allDayIdx) == 1
                val (date, schedule) =
                    if (isAllDay) {
                        Instant.ofEpochMilli(dtStart).atZone(ZoneOffset.UTC).toLocalDate() to ShiftSchedule.AllDay
                    } else {
                        val eventZone = parseZoneOrDefault(cursor.getString(tzIdx), defaultZoneId)
                        val startZdt = Instant.ofEpochMilli(dtStart).atZone(eventZone)
                        val endZdt = Instant.ofEpochMilli(dtEnd).atZone(eventZone)
                        val timed =
                            ShiftSchedule.Timed(
                                start = MinutesOfDay.fromLocalTime(startZdt.toLocalTime()),
                                end = MinutesOfDay.fromLocalTime(endZdt.toLocalTime()),
                            )
                        startZdt.toLocalDate() to timed
                    }
                val availability =
                    if (availIdx >= 0) {
                        when (cursor.getInt(availIdx)) {
                            CalendarContract.Events.AVAILABILITY_BUSY -> ShiftAvailability.BUSY
                            CalendarContract.Events.AVAILABILITY_FREE -> ShiftAvailability.FREE
                            else -> decoded.availability
                        }
                    } else {
                        decoded.availability
                    }
                add(
                    StoredShiftRow(
                        eventRowId = cursor.getLong(idIdx),
                        assignment =
                            ShiftMetadataCodec
                                .toAssignment(decoded, date, schedule)
                                .copy(availability = availability),
                    ),
                )
            }
        }
    }

    fun toContentValues(
        calendarIdLong: Long,
        request: ShiftWriteRequest,
        colorKey: String?,
        zoneId: ZoneId,
    ): ContentValues {
        val assignment = request.assignment
        val interval = ScheduleCalculator.resolveShiftInterval(assignment.date, assignment.schedule, zoneId)
        val availability =
            when (assignment.availability) {
                ShiftAvailability.FREE -> CalendarContract.Events.AVAILABILITY_FREE
                ShiftAvailability.BUSY -> CalendarContract.Events.AVAILABILITY_BUSY
            }
        return ContentValues().apply {
            put(CalendarContract.Events.CALENDAR_ID, calendarIdLong)
            put(CalendarContract.Events.TITLE, request.eventTitle)
            put(CalendarContract.Events.DESCRIPTION, ShiftMetadataCodec.encode(assignment))
            put(CalendarContract.Events.DTSTART, interval.startInstant.toEpochMilli())
            put(CalendarContract.Events.DTEND, interval.endInstant.toEpochMilli())
            put(CalendarContract.Events.ALL_DAY, if (interval.isAllDay) 1 else 0)
            put(CalendarContract.Events.EVENT_TIMEZONE, if (interval.isAllDay) "UTC" else zoneId.id)
            put(CalendarContract.Events.AVAILABILITY, availability)
            if (colorKey != null) {
                put(CalendarContract.Events.EVENT_COLOR_KEY, colorKey)
            }
        }
    }

    fun applyBatched(
        contentResolver: ContentResolver,
        operations: List<ContentProviderOperation>,
    ) {
        if (operations.isEmpty()) return
        operations.chunked(MAX_BATCH_OPERATIONS).forEach { chunk ->
            contentResolver.applyBatch(CalendarContract.AUTHORITY, ArrayList(chunk))
        }
    }

    private fun parseZoneOrDefault(
        rawZone: String?,
        fallback: ZoneId,
    ): ZoneId =
        if (rawZone.isNullOrBlank()) {
            fallback
        } else {
            try {
                ZoneId.of(rawZone)
            } catch (_: DateTimeException) {
                fallback
            }
        }
}
