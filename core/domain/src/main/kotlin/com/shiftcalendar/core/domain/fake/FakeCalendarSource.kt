package com.shiftcalendar.core.domain.fake

import com.shiftcalendar.core.domain.model.ArgbColor
import com.shiftcalendar.core.domain.model.CalendarAccountCategory
import com.shiftcalendar.core.domain.model.CalendarDescriptor
import com.shiftcalendar.core.domain.model.CalendarId
import com.shiftcalendar.core.domain.model.StoreError
import com.shiftcalendar.core.domain.model.StoreResult
import com.shiftcalendar.core.domain.port.CalendarSource

/** In-memory [CalendarSource] for tests and fake-backed UI development. */
public class FakeCalendarSource(
    initialCalendars: List<CalendarDescriptor> = emptyList(),
) : CalendarSource {
    private var calendars: List<CalendarDescriptor> = initialCalendars
    private var forcedError: StoreError? = null

    /** Updates available calendars returned by [listCalendars]. */
    public fun setCalendars(calendars: List<CalendarDescriptor>) {
        this.calendars = calendars
    }

    /** Injects a [StoreError] returned on subsequent [listCalendars] calls. */
    public fun setForcedError(error: StoreError?) {
        this.forcedError = error
    }

    override suspend fun listCalendars(): StoreResult<List<CalendarDescriptor>> {
        val error = forcedError
        return if (error != null) {
            StoreResult.Failure(error)
        } else {
            StoreResult.Success(calendars)
        }
    }

    override suspend fun createLocalCalendar(displayName: String): StoreResult<CalendarDescriptor> {
        val error = forcedError
        if (error != null) return StoreResult.Failure(error)
        val existing =
            calendars.firstOrNull { cal ->
                cal.isWritable &&
                    cal.category == CalendarAccountCategory.LOCAL &&
                    cal.displayName.equals(displayName, ignoreCase = true)
            }
        if (existing != null) return StoreResult.Success(existing)
        val created =
            CalendarDescriptor(
                id = CalendarId("local-${calendars.size + 1}"),
                displayName = displayName,
                accountLabel = "On this device",
                color = ArgbColor(DEFAULT_LOCAL_COLOR_ARGB),
                isWritable = true,
                category = CalendarAccountCategory.LOCAL,
            )
        calendars = calendars + created
        return StoreResult.Success(created)
    }

    private companion object {
        const val DEFAULT_LOCAL_COLOR_ARGB: Int = -14776091
    }
}
