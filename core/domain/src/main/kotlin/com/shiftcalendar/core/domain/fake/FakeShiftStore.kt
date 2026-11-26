package com.shiftcalendar.core.domain.fake

import com.shiftcalendar.core.domain.model.CalendarId
import com.shiftcalendar.core.domain.model.ShiftAssignment
import com.shiftcalendar.core.domain.model.ShiftId
import com.shiftcalendar.core.domain.model.ShiftTypeId
import com.shiftcalendar.core.domain.model.StoreError
import com.shiftcalendar.core.domain.model.StoreResult
import com.shiftcalendar.core.domain.port.ShiftStore
import com.shiftcalendar.core.domain.port.ShiftWriteRequest
import com.shiftcalendar.core.domain.time.ScheduleCalculator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Thread-safe in-memory [ShiftStore] enforcing one-shift-per-day and reactive range queries. */
public class FakeShiftStore : ShiftStore {
    private val mutex = Mutex()
    private val storeState = MutableStateFlow<Map<CalendarId, Map<LocalDate, ShiftAssignment>>>(emptyMap())
    private val missingCalendars = MutableStateFlow<Set<CalendarId>>(emptySet())
    private val forcedError = MutableStateFlow<StoreError?>(null)
    private val recordedTitles = mutableMapOf<ShiftId, String>()

    /** Injects a [StoreError] returned by all reads and writes until cleared with `null`. */
    public fun setForcedError(error: StoreError?) {
        forcedError.value = error
    }

    /** Marks [calendarId] as missing so reads and writes return [StoreError.TargetCalendarMissing]. */
    public fun setCalendarMissing(
        calendarId: CalendarId,
        missing: Boolean,
    ) {
        missingCalendars.value =
            if (missing) {
                missingCalendars.value + calendarId
            } else {
                missingCalendars.value - calendarId
            }
    }

    /** Replaces all stored shifts for [calendarId] in tests. */
    public suspend fun seed(
        calendarId: CalendarId,
        assignments: List<ShiftAssignment>,
        titles: Map<ShiftId, String> = emptyMap(),
    ) {
        mutex.withLock {
            val byDate = linkedMapOf<LocalDate, ShiftAssignment>()
            for (assignment in assignments) {
                byDate[assignment.date] = assignment
            }
            storeState.value = storeState.value + (calendarId to byDate)
            recordedTitles.putAll(titles)
        }
    }

    /** Returns the raw recorded event title for [shiftId], useful in assertions. */
    public fun recordedTitleFor(shiftId: ShiftId): String? = recordedTitles[shiftId]

    /** Returns an immutable snapshot of all assignments currently stored for [calendarId]. */
    public fun snapshot(calendarId: CalendarId): Map<LocalDate, ShiftAssignment> =
        storeState.value[calendarId].orEmpty()

    override fun observeRange(
        calendarId: CalendarId,
        from: LocalDate,
        to: LocalDate,
    ): Flow<StoreResult<Map<LocalDate, ShiftAssignment>>> =
        combine(storeState, missingCalendars, forcedError) { state, missing, error ->
            when {
                error != null -> {
                    StoreResult.Failure(error)
                }

                calendarId in missing -> {
                    StoreResult.Failure(StoreError.TargetCalendarMissing)
                }

                else -> {
                    val filtered =
                        state[calendarId]
                            .orEmpty()
                            .filterKeys { date -> !date.isBefore(from) && !date.isAfter(to) }
                    StoreResult.Success(filtered)
                }
            }
        }

    override suspend fun getAssignmentsFrom(
        calendarId: CalendarId,
        fromInclusive: LocalDate,
    ): StoreResult<List<ShiftAssignment>> =
        mutex.withLock {
            checkCalendarError(calendarId)?.let { error -> return@withLock StoreResult.Failure(error) }
            val result =
                storeState.value[calendarId]
                    .orEmpty()
                    .values
                    .filter { assignment -> !assignment.date.isBefore(fromInclusive) }
                    .sortedBy { assignment -> assignment.date }
            StoreResult.Success(result)
        }

    override suspend fun hasAnyAssignmentForType(
        calendarId: CalendarId,
        typeId: ShiftTypeId,
    ): StoreResult<Boolean> =
        mutex.withLock {
            checkCalendarError(calendarId)?.let { error -> return@withLock StoreResult.Failure(error) }
            val inUse =
                storeState.value[calendarId]
                    .orEmpty()
                    .values
                    .any { assignment -> assignment.typeId == typeId }
            StoreResult.Success(inUse)
        }

    override suspend fun getNextUpcomingShift(
        calendarId: CalendarId,
        after: Instant,
        zoneId: ZoneId,
    ): StoreResult<ShiftAssignment?> =
        mutex.withLock {
            checkCalendarError(calendarId)?.let { error -> return@withLock StoreResult.Failure(error) }
            val next =
                storeState.value[calendarId]
                    .orEmpty()
                    .values
                    .filter { assignment -> ScheduleCalculator.isUpcoming(assignment, after, zoneId) }
                    .minByOrNull { assignment -> ScheduleCalculator.effectiveStartInstant(assignment, zoneId) }
            StoreResult.Success(next)
        }

    override suspend fun upsert(
        calendarId: CalendarId,
        assignment: ShiftAssignment,
        eventTitle: String,
    ): StoreResult<Unit> =
        upsertAll(
            calendarId = calendarId,
            items = listOf(ShiftWriteRequest(assignment = assignment, eventTitle = eventTitle)),
        )

    override suspend fun upsertAll(
        calendarId: CalendarId,
        items: List<ShiftWriteRequest>,
    ): StoreResult<Unit> =
        mutex.withLock {
            checkCalendarError(calendarId)?.let { error -> return@withLock StoreResult.Failure(error) }
            val current = storeState.value[calendarId].orEmpty().toMutableMap()
            for (item in items) {
                val assignment = item.assignment
                val existingByIdDate =
                    current.entries.firstOrNull { entry -> entry.value.id == assignment.id }?.key
                if (existingByIdDate != null && existingByIdDate != assignment.date) {
                    current.remove(existingByIdDate)
                }
                current[assignment.date] = assignment
                recordedTitles[assignment.id] = item.eventTitle
            }
            storeState.value = storeState.value + (calendarId to current.toMap())
            StoreResult.Success(Unit)
        }

    override suspend fun deleteByIds(
        calendarId: CalendarId,
        ids: List<ShiftId>,
    ): StoreResult<Unit> =
        mutex.withLock {
            checkCalendarError(calendarId)?.let { error -> return@withLock StoreResult.Failure(error) }
            val idSet = ids.toSet()
            val updated =
                storeState.value[calendarId]
                    .orEmpty()
                    .filterValues { assignment -> assignment.id !in idSet }
            for (id in ids) {
                recordedTitles.remove(id)
            }
            storeState.value = storeState.value + (calendarId to updated)
            StoreResult.Success(Unit)
        }

    private fun checkCalendarError(calendarId: CalendarId): StoreError? =
        forcedError.value ?: if (calendarId in missingCalendars.value) StoreError.TargetCalendarMissing else null
}
