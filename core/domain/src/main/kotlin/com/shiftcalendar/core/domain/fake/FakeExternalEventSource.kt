package com.shiftcalendar.core.domain.fake

import com.shiftcalendar.core.domain.model.CalendarId
import com.shiftcalendar.core.domain.model.ExternalCalendarEvent
import com.shiftcalendar.core.domain.model.StoreError
import com.shiftcalendar.core.domain.model.StoreResult
import com.shiftcalendar.core.domain.port.ExternalEventSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import java.time.LocalDate

/** In-memory [ExternalEventSource] expanding multi-day events onto spanned dates. */
public class FakeExternalEventSource(
    initialEvents: List<ExternalCalendarEvent> = emptyList(),
) : ExternalEventSource {
    private val eventsFlow = MutableStateFlow(initialEvents)
    private val forcedError = MutableStateFlow<StoreError?>(null)

    /** Replaces the available overlay events. */
    public fun setEvents(events: List<ExternalCalendarEvent>) {
        eventsFlow.value = events
    }

    /** Injects a [StoreError] emitted to observers. */
    public fun setForcedError(error: StoreError?) {
        forcedError.value = error
    }

    override fun observeEvents(
        calendarIds: Set<CalendarId>,
        from: LocalDate,
        to: LocalDate,
    ): Flow<StoreResult<Map<LocalDate, List<ExternalCalendarEvent>>>> =
        combine(eventsFlow, forcedError) { events, error ->
            if (error != null) {
                StoreResult.Failure(error)
            } else if (calendarIds.isEmpty()) {
                StoreResult.Success(emptyMap())
            } else {
                val grouped = linkedMapOf<LocalDate, MutableList<ExternalCalendarEvent>>()
                events
                    .filter { event ->
                        event.calendarId in calendarIds &&
                            !event.endDateInclusive.isBefore(from) &&
                            !event.startDate.isAfter(to)
                    }.forEach { event ->
                        var cursor = maxOf(event.startDate, from)
                        val limit = minOf(event.endDateInclusive, to)
                        while (!cursor.isAfter(limit)) {
                            grouped.getOrPut(cursor) { mutableListOf() }.add(event)
                            cursor = cursor.plusDays(1)
                        }
                    }
                StoreResult.Success(grouped.mapValues { entry -> entry.value.toList() })
            }
        }
}
