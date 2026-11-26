package com.shiftcalendar.data.calendarprovider

import android.content.ContentProvider
import android.content.ContentProviderOperation
import android.content.ContentProviderResult
import android.content.ContentUris
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.CalendarContract

internal data class FakeCalendarRow(
    val id: Long,
    val displayName: String,
    val accountName: String,
    val accountType: String,
    val color: Int,
    val accessLevel: Int,
    val deleted: Int = 0,
    val syncEvents: Int = 1,
) {
    fun toColumnMap(): Map<String, Any?> =
        mapOf(
            CalendarContract.Calendars._ID to id,
            CalendarContract.Calendars.CALENDAR_DISPLAY_NAME to displayName,
            CalendarContract.Calendars.ACCOUNT_NAME to accountName,
            CalendarContract.Calendars.ACCOUNT_TYPE to accountType,
            CalendarContract.Calendars.CALENDAR_COLOR to color,
            CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL to accessLevel,
            CalendarContract.Calendars.SYNC_EVENTS to syncEvents,
        )
}

internal data class FakeEventRow(
    val id: Long,
    val calendarId: Long,
    val title: String,
    val description: String?,
    val dtStart: Long,
    val dtEnd: Long,
    val allDay: Int,
    val eventTimezone: String,
    val availability: Int,
    val eventColorKey: String?,
    val displayColor: Int,
    val deleted: Int = 0,
) {
    fun toEventColumnMap(): Map<String, Any?> =
        mapOf(
            CalendarContract.Events._ID to id,
            CalendarContract.Events.CALENDAR_ID to calendarId,
            CalendarContract.Events.TITLE to title,
            CalendarContract.Events.DESCRIPTION to description,
            CalendarContract.Events.DTSTART to dtStart,
            CalendarContract.Events.DTEND to dtEnd,
            CalendarContract.Events.ALL_DAY to allDay,
            CalendarContract.Events.EVENT_TIMEZONE to eventTimezone,
            CalendarContract.Events.AVAILABILITY to availability,
            CalendarContract.Events.EVENT_COLOR_KEY to eventColorKey,
        )

    fun toInstanceColumnMap(): Map<String, Any?> =
        mapOf(
            CalendarContract.Instances.EVENT_ID to id,
            CalendarContract.Instances.CALENDAR_ID to calendarId,
            CalendarContract.Instances.TITLE to title,
            CalendarContract.Instances.DESCRIPTION to description,
            CalendarContract.Instances.BEGIN to dtStart,
            CalendarContract.Instances.END to dtEnd,
            CalendarContract.Instances.ALL_DAY to allDay,
            CalendarContract.Instances.DISPLAY_COLOR to displayColor,
            CalendarContract.Instances.CALENDAR_COLOR to displayColor,
        )
}

internal data class FakeColorRow(
    val accountName: String,
    val accountType: String,
    val colorType: Int,
    val colorKey: String,
    val color: Int,
)

internal class FakeCalendarContentProvider : ContentProvider() {
    private var nextCalendarId = 10L
    private var nextEventId = 100L
    val calendars = mutableListOf<FakeCalendarRow>()
    val events = mutableListOf<FakeEventRow>()
    val colors = mutableListOf<FakeColorRow>()
    val recordedBatchSizes = mutableListOf<Int>()

    override fun onCreate(): Boolean = true

    override fun applyBatch(operations: ArrayList<ContentProviderOperation>): Array<ContentProviderResult> {
        recordedBatchSizes.add(operations.size)
        return super.applyBatch(operations)
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor {
        val segments = uri.pathSegments
        return when {
            segments.firstOrNull() == "calendars" -> {
                queryCalendars(projection, selection, selectionArgs)
            }

            segments.firstOrNull() == "events" -> {
                queryEvents(projection, selection, selectionArgs)
            }

            segments.firstOrNull() == "colors" -> {
                queryColors(projection, selectionArgs)
            }

            segments.size >= 4 && segments[0] == "instances" && segments[1] == "when" -> {
                queryInstances(projection, segments[2].toLong(), segments[3].toLong(), selectionArgs)
            }

            else -> {
                MatrixCursor(projection ?: emptyArray())
            }
        }
    }

    override fun insert(
        uri: Uri,
        values: ContentValues?,
    ): Uri {
        val v = requireNotNull(values)
        if (uri.pathSegments.firstOrNull() == "calendars") {
            val calId = nextCalendarId++
            calendars.add(
                FakeCalendarRow(
                    id = calId,
                    displayName = v.getAsString(CalendarContract.Calendars.CALENDAR_DISPLAY_NAME).orEmpty(),
                    accountName = v.getAsString(CalendarContract.Calendars.ACCOUNT_NAME).orEmpty(),
                    accountType = v.getAsString(CalendarContract.Calendars.ACCOUNT_TYPE).orEmpty(),
                    color = v.getAsInteger(CalendarContract.Calendars.CALENDAR_COLOR) ?: 0xFF1E88E5.toInt(),
                    accessLevel =
                        v.getAsInteger(CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL)
                            ?: CalendarContract.Calendars.CAL_ACCESS_OWNER,
                ),
            )
            return ContentUris.withAppendedId(CalendarContract.Calendars.CONTENT_URI, calId)
        }
        val id = nextEventId++
        events.add(
            FakeEventRow(
                id = id,
                calendarId = v.getAsLong(CalendarContract.Events.CALENDAR_ID),
                title = v.getAsString(CalendarContract.Events.TITLE).orEmpty(),
                description = v.getAsString(CalendarContract.Events.DESCRIPTION),
                dtStart = v.getAsLong(CalendarContract.Events.DTSTART),
                dtEnd = v.getAsLong(CalendarContract.Events.DTEND),
                allDay = v.getAsInteger(CalendarContract.Events.ALL_DAY) ?: 0,
                eventTimezone = v.getAsString(CalendarContract.Events.EVENT_TIMEZONE) ?: "UTC",
                availability =
                    v.getAsInteger(CalendarContract.Events.AVAILABILITY)
                        ?: CalendarContract.Events.AVAILABILITY_FREE,
                eventColorKey = v.getAsString(CalendarContract.Events.EVENT_COLOR_KEY),
                displayColor = v.getAsInteger(CalendarContract.Events.DISPLAY_COLOR) ?: 0xFF1E88E5.toInt(),
                deleted = 0,
            ),
        )
        return ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, id)
    }

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int {
        val eventId = uri.lastPathSegment?.toLongOrNull() ?: return 0
        val idx = events.indexOfFirst { row -> row.id == eventId }
        if (idx < 0 || values == null) return 0
        val existing = events[idx]
        events[idx] =
            existing.copy(
                calendarId = values.getAsLong(CalendarContract.Events.CALENDAR_ID) ?: existing.calendarId,
                title = values.getAsString(CalendarContract.Events.TITLE) ?: existing.title,
                description =
                    if (values.containsKey(CalendarContract.Events.DESCRIPTION)) {
                        values.getAsString(CalendarContract.Events.DESCRIPTION)
                    } else {
                        existing.description
                    },
                dtStart = values.getAsLong(CalendarContract.Events.DTSTART) ?: existing.dtStart,
                dtEnd = values.getAsLong(CalendarContract.Events.DTEND) ?: existing.dtEnd,
                allDay = values.getAsInteger(CalendarContract.Events.ALL_DAY) ?: existing.allDay,
                eventTimezone = values.getAsString(CalendarContract.Events.EVENT_TIMEZONE) ?: existing.eventTimezone,
                availability = values.getAsInteger(CalendarContract.Events.AVAILABILITY) ?: existing.availability,
                eventColorKey =
                    if (values.containsKey(CalendarContract.Events.EVENT_COLOR_KEY)) {
                        values.getAsString(CalendarContract.Events.EVENT_COLOR_KEY)
                    } else {
                        existing.eventColorKey
                    },
            )
        return 1
    }

    override fun delete(
        uri: Uri,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int {
        val eventId = uri.lastPathSegment?.toLongOrNull() ?: return 0
        return if (events.removeAll { row -> row.id == eventId }) 1 else 0
    }

    override fun getType(uri: Uri): String? = null

    private fun queryCalendars(
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Cursor {
        val cols =
            projection
                ?: arrayOf(
                    CalendarContract.Calendars._ID,
                    CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
                    CalendarContract.Calendars.ACCOUNT_NAME,
                    CalendarContract.Calendars.ACCOUNT_TYPE,
                    CalendarContract.Calendars.CALENDAR_COLOR,
                    CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL,
                )
        val filterDeleted = selection?.contains("deleted = 0", ignoreCase = true) == true
        val filterId =
            if (selection?.contains("_id = ?") == true && !selectionArgs.isNullOrEmpty()) {
                selectionArgs[0].toLongOrNull()
            } else {
                null
            }
        return MatrixCursor(cols).apply {
            calendars
                .filter { row -> (!filterDeleted || row.deleted == 0) && (filterId == null || row.id == filterId) }
                .forEach { row ->
                    val map = row.toColumnMap()
                    addRow(cols.map { col -> map[col] })
                }
        }
    }

    private fun queryEvents(
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Cursor {
        val cols = projection ?: arrayOf(CalendarContract.Events._ID)
        val args = selectionArgs.orEmpty()
        val calId = args.firstOrNull()?.toLongOrNull()
        val filterDeleted = selection?.contains("deleted = 0", ignoreCase = true) == true
        val minStart =
            if (selection?.contains("dtstart >= ?") == true && args.size >= 2) args[1].toLongOrNull() else null
        val maxStart =
            if (selection?.contains("dtstart <= ?") == true && args.size >= 3) args[2].toLongOrNull() else null
        val minEnd =
            if (selection?.contains("dtend >= ?") == true && args.size >= 2) args[1].toLongOrNull() else null

        return MatrixCursor(cols).apply {
            events
                .filter { row -> matchesEventFilter(row, calId, filterDeleted, minStart, maxStart, minEnd) }
                .sortedBy { row -> row.dtStart }
                .forEach { row ->
                    val map = row.toEventColumnMap()
                    addRow(cols.map { col -> map[col] })
                }
        }
    }

    private fun matchesEventFilter(
        row: FakeEventRow,
        calId: Long?,
        filterDeleted: Boolean,
        minStart: Long?,
        maxStart: Long?,
        minEnd: Long?,
    ): Boolean {
        val calOk = calId == null || row.calendarId == calId
        val deletedOk = !filterDeleted || row.deleted == 0
        val startMinOk = minStart == null || row.dtStart >= minStart
        val startMaxOk = maxStart == null || row.dtStart <= maxStart
        val endMinOk = minEnd == null || row.dtEnd >= minEnd
        return calOk && deletedOk && startMinOk && startMaxOk && endMinOk
    }

    private fun queryColors(
        projection: Array<out String>?,
        selectionArgs: Array<out String>?,
    ): Cursor {
        val cols = projection ?: arrayOf(CalendarContract.Colors.COLOR_KEY, CalendarContract.Colors.COLOR)
        val type = selectionArgs?.getOrNull(0)?.toIntOrNull()
        val accountName = selectionArgs?.getOrNull(1)
        val accountType = selectionArgs?.getOrNull(2)
        return MatrixCursor(cols).apply {
            colors
                .filter { row ->
                    (type == null || row.colorType == type) &&
                        (accountName == null || row.accountName == accountName) &&
                        (accountType == null || row.accountType == accountType)
                }.forEach { row ->
                    addRow(
                        cols.map { col ->
                            if (col == CalendarContract.Colors.COLOR_KEY) row.colorKey else row.color
                        },
                    )
                }
        }
    }

    private fun queryInstances(
        projection: Array<out String>?,
        begin: Long,
        end: Long,
        selectionArgs: Array<out String>?,
    ): Cursor {
        val cols = projection ?: arrayOf(CalendarContract.Instances.EVENT_ID)
        val calIds = selectionArgs.orEmpty().mapNotNull { arg -> arg.toLongOrNull() }.toSet()
        return MatrixCursor(cols).apply {
            events
                .filter { row ->
                    row.deleted == 0 &&
                        (calIds.isEmpty() || row.calendarId in calIds) &&
                        row.dtEnd >= begin &&
                        row.dtStart <= end
                }.sortedBy { row -> row.dtStart }
                .forEach { row ->
                    val map = row.toInstanceColumnMap()
                    addRow(cols.map { col -> map[col] })
                }
        }
    }
}
