package com.shiftcalendar.data.calendarprovider.source

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.database.sqlite.SQLiteException
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import com.shiftcalendar.core.domain.model.ArgbColor
import com.shiftcalendar.core.domain.model.CalendarId
import com.shiftcalendar.core.domain.model.ExternalCalendarEvent
import com.shiftcalendar.core.domain.model.StoreError
import com.shiftcalendar.core.domain.model.StoreResult
import com.shiftcalendar.core.domain.port.ExternalEventSource
import com.shiftcalendar.data.calendarprovider.codec.ShiftMetadataCodec
import com.shiftcalendar.data.calendarprovider.di.IoDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import javax.inject.Inject

private data class RawInstanceRow(
    val providerEventId: String,
    val calendarId: CalendarId,
    val title: String,
    val beginMillis: Long,
    val endMillis: Long,
    val isAllDay: Boolean,
    val displayColor: ArgbColor,
)

internal class AndroidExternalEventSource
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
        private val zoneId: ZoneId,
    ) : ExternalEventSource {
        override fun observeEvents(
            calendarIds: Set<CalendarId>,
            from: LocalDate,
            to: LocalDate,
        ): Flow<StoreResult<Map<LocalDate, List<ExternalCalendarEvent>>>> =
            context.contentResolver
                .observeCalendarChanges(CalendarContract.CONTENT_URI, OBSERVER_DEBOUNCE_MS)
                .map { queryOverlayEvents(calendarIds, from, to) }
                .flowOn(ioDispatcher)

        private fun queryOverlayEvents(
            calendarIds: Set<CalendarId>,
            from: LocalDate,
            to: LocalDate,
        ): StoreResult<Map<LocalDate, List<ExternalCalendarEvent>>> {
            if (
                ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                return StoreResult.Failure(StoreError.PermissionDenied)
            }
            val numericIds = calendarIds.mapNotNull { id -> id.value.toLongOrNull() }
            if (numericIds.isEmpty()) return StoreResult.Success(emptyMap())

            val queryStart =
                from
                    .minusDays(1)
                    .atStartOfDay(zoneId)
                    .toInstant()
                    .toEpochMilli()
            val queryEnd =
                to
                    .plusDays(QUERY_END_BUFFER_DAYS)
                    .atStartOfDay(zoneId)
                    .toInstant()
                    .toEpochMilli()
            val builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
            ContentUris.appendId(builder, queryStart)
            ContentUris.appendId(builder, queryEnd)

            val placeholders = numericIds.joinToString(",") { "?" }
            val selection = "${CalendarContract.Instances.CALENDAR_ID} IN ($placeholders)"
            val selectionArgs = numericIds.map { id -> id.toString() }.toTypedArray()

            return try {
                val grouped = linkedMapOf<LocalDate, MutableList<ExternalCalendarEvent>>()
                context.contentResolver
                    .query(
                        builder.build(),
                        INSTANCE_PROJECTION,
                        selection,
                        selectionArgs,
                        "${CalendarContract.Instances.BEGIN} ASC",
                    )?.use { cursor ->
                        collectInstancesIntoMap(cursor, from, to, grouped)
                    }
                StoreResult.Success(grouped.mapValues { entry -> entry.value.toList() })
            } catch (_: SecurityException) {
                StoreResult.Failure(StoreError.PermissionDenied)
            } catch (exception: SQLiteException) {
                StoreResult.Failure(StoreError.ProviderFailure("Failed to read overlay events", exception))
            } catch (exception: IllegalArgumentException) {
                StoreResult.Failure(StoreError.ProviderFailure("Invalid overlay query", exception))
            }
        }

        private fun collectInstancesIntoMap(
            cursor: Cursor,
            from: LocalDate,
            to: LocalDate,
            grouped: MutableMap<LocalDate, MutableList<ExternalCalendarEvent>>,
        ) {
            val eventIdIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.EVENT_ID)
            val calIdIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.CALENDAR_ID)
            val titleIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.TITLE)
            val descIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.DESCRIPTION)
            val beginIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.BEGIN)
            val endIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.END)
            val allDayIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.ALL_DAY)
            val colorIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.DISPLAY_COLOR)
            val calColorIdx = cursor.getColumnIndexOrThrow(CalendarContract.Instances.CALENDAR_COLOR)

            while (cursor.moveToNext()) {
                if (ShiftMetadataCodec.hasShiftTag(cursor.getString(descIdx))) continue
                val rawDisplayColor = cursor.getInt(colorIdx)
                val resolvedColor =
                    if (rawDisplayColor != 0) {
                        rawDisplayColor
                    } else {
                        cursor.getInt(calColorIdx).takeIf { value -> value != 0 } ?: DEFAULT_EVENT_COLOR
                    }
                val row =
                    RawInstanceRow(
                        providerEventId = cursor.getLong(eventIdIdx).toString(),
                        calendarId = CalendarId(cursor.getLong(calIdIdx).toString()),
                        title = cursor.getString(titleIdx).orEmpty().ifBlank { DEFAULT_EVENT_TITLE },
                        beginMillis = cursor.getLong(beginIdx),
                        endMillis = cursor.getLong(endIdx),
                        isAllDay = cursor.getInt(allDayIdx) == 1,
                        displayColor = ArgbColor(resolvedColor),
                    )
                val event = mapRowToEvent(row)
                if (!event.endDateInclusive.isBefore(from) && !event.startDate.isAfter(to)) {
                    addEventSpanningDates(event, from, to, grouped)
                }
            }
        }

        private fun addEventSpanningDates(
            event: ExternalCalendarEvent,
            from: LocalDate,
            to: LocalDate,
            grouped: MutableMap<LocalDate, MutableList<ExternalCalendarEvent>>,
        ) {
            var dayCursor = maxOf(event.startDate, from)
            val endLimit = minOf(event.endDateInclusive, to)
            while (!dayCursor.isAfter(endLimit)) {
                grouped.getOrPut(dayCursor) { mutableListOf() }.add(event)
                dayCursor = dayCursor.plusDays(1)
            }
        }

        private fun mapRowToEvent(row: RawInstanceRow): ExternalCalendarEvent =
            if (row.isAllDay) {
                val startDate = Instant.ofEpochMilli(row.beginMillis).atZone(ZoneOffset.UTC).toLocalDate()
                val endDateExclusive = Instant.ofEpochMilli(row.endMillis).atZone(ZoneOffset.UTC).toLocalDate()
                val endInclusive =
                    if (endDateExclusive.isAfter(startDate)) endDateExclusive.minusDays(1) else startDate
                ExternalCalendarEvent(
                    providerEventId = row.providerEventId,
                    calendarId = row.calendarId,
                    title = row.title,
                    startDate = startDate,
                    endDateInclusive = endInclusive,
                    startTime = null,
                    endTime = null,
                    isAllDay = true,
                    calendarColor = row.displayColor,
                )
            } else {
                val startZdt = Instant.ofEpochMilli(row.beginMillis).atZone(zoneId)
                val endZdt = Instant.ofEpochMilli(row.endMillis).atZone(zoneId)
                val startDate = startZdt.toLocalDate()
                val rawEndDate = endZdt.toLocalDate()
                val endInclusive =
                    if (endZdt.toLocalTime() == LocalTime.MIDNIGHT && rawEndDate.isAfter(startDate)) {
                        rawEndDate.minusDays(1)
                    } else {
                        maxOf(startDate, rawEndDate)
                    }
                ExternalCalendarEvent(
                    providerEventId = row.providerEventId,
                    calendarId = row.calendarId,
                    title = row.title,
                    startDate = startDate,
                    endDateInclusive = endInclusive,
                    startTime = startZdt.toLocalTime(),
                    endTime = endZdt.toLocalTime(),
                    isAllDay = false,
                    calendarColor = row.displayColor,
                )
            }

        private companion object {
            const val OBSERVER_DEBOUNCE_MS = 150L
            const val QUERY_END_BUFFER_DAYS = 2L
            const val DEFAULT_EVENT_TITLE = "(No title)"
            const val DEFAULT_EVENT_COLOR = 0xFF78909C.toInt()

            val INSTANCE_PROJECTION =
                arrayOf(
                    CalendarContract.Instances.EVENT_ID,
                    CalendarContract.Instances.CALENDAR_ID,
                    CalendarContract.Instances.TITLE,
                    CalendarContract.Instances.DESCRIPTION,
                    CalendarContract.Instances.BEGIN,
                    CalendarContract.Instances.END,
                    CalendarContract.Instances.ALL_DAY,
                    CalendarContract.Instances.DISPLAY_COLOR,
                    CalendarContract.Instances.CALENDAR_COLOR,
                )
        }
    }
