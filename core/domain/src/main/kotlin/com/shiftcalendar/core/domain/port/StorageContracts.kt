package com.shiftcalendar.core.domain.port

import com.shiftcalendar.core.domain.model.CalendarDescriptor
import com.shiftcalendar.core.domain.model.CalendarId
import com.shiftcalendar.core.domain.model.CalendarIdentity
import com.shiftcalendar.core.domain.model.ExternalCalendarEvent
import com.shiftcalendar.core.domain.model.ImportSummary
import com.shiftcalendar.core.domain.model.ShiftAssignment
import com.shiftcalendar.core.domain.model.ShiftId
import com.shiftcalendar.core.domain.model.ShiftType
import com.shiftcalendar.core.domain.model.ShiftTypeId
import com.shiftcalendar.core.domain.model.StoreResult
import com.shiftcalendar.core.domain.model.UserSettings
import com.shiftcalendar.core.domain.model.WeekStartPreference
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

/** Payload pairing a [ShiftAssignment] with its display title in the calendar provider. */
public data class ShiftWriteRequest(
    public val assignment: ShiftAssignment,
    public val eventTitle: String,
)

/** Read/write store for shifts on the active target calendar. */
public interface ShiftStore {
    /** Streams the one-shift-per-day map for `[from, to]` inclusive. */
    public fun observeRange(
        calendarId: CalendarId,
        from: LocalDate,
        to: LocalDate,
    ): Flow<StoreResult<Map<LocalDate, ShiftAssignment>>>

    /** Returns all shift assignments starting on or after [fromInclusive]. */
    public suspend fun getAssignmentsFrom(
        calendarId: CalendarId,
        fromInclusive: LocalDate,
    ): StoreResult<List<ShiftAssignment>>

    /** Returns true if any shift assignment (past or future) references [typeId]. */
    public suspend fun hasAnyAssignmentForType(
        calendarId: CalendarId,
        typeId: ShiftTypeId,
    ): StoreResult<Boolean>

    /** Finds the earliest shift assignment starting strictly after [after] in [zoneId]. */
    public suspend fun getNextUpcomingShift(
        calendarId: CalendarId,
        after: Instant,
        zoneId: ZoneId,
    ): StoreResult<ShiftAssignment?>

    /** Creates or atomically replaces the single shift on [assignment]'s date. */
    public suspend fun upsert(
        calendarId: CalendarId,
        assignment: ShiftAssignment,
        eventTitle: String,
    ): StoreResult<Unit>

    /** Batch write creating or replacing all [items] on their target dates. */
    public suspend fun upsertAll(
        calendarId: CalendarId,
        items: List<ShiftWriteRequest>,
    ): StoreResult<Unit>

    /** Removes shifts matching [ids] from [calendarId]. */
    public suspend fun deleteByIds(
        calendarId: CalendarId,
        ids: List<ShiftId>,
    ): StoreResult<Unit>
}

/** Lists available calendars from the active provider. */
public interface CalendarSource {
    /** Queries available calendars and marks writable calendars accordingly. */
    public suspend fun listCalendars(): StoreResult<List<CalendarDescriptor>>

    /** Creates (or returns an existing) writable on-device local calendar for shifts. */
    public suspend fun createLocalCalendar(displayName: String = "Shifts"): StoreResult<CalendarDescriptor>
}

/** Read-only source for non-shift overlay events from other user-selected calendars. */
public interface ExternalEventSource {
    /** Streams read-only overlay events grouped by each [LocalDate] they span in `[from, to]`. */
    public fun observeEvents(
        calendarIds: Set<CalendarId>,
        from: LocalDate,
        to: LocalDate,
    ): Flow<StoreResult<Map<LocalDate, List<ExternalCalendarEvent>>>>
}

/** Local persistence for [ShiftType] definitions and JSON backup. */
public interface ShiftTypeRepository {
    /** Streams all configured shift types ordered by [ShiftType.sortOrder]. */
    public fun observeTypes(): Flow<List<ShiftType>>

    /** Fetches a single shift type by [id], or null if missing. */
    public suspend fun getById(id: ShiftTypeId): ShiftType?

    /** Inserts or updates [type]. */
    public suspend fun upsert(type: ShiftType)

    /** Inserts or updates all [types]. */
    public suspend fun upsertAll(types: List<ShiftType>)

    /** Deletes the shift type identified by [id]. */
    public suspend fun delete(id: ShiftTypeId)

    /** Serializes all shift types to a versioned JSON backup string. */
    public suspend fun exportToJson(): String

    /** Validates and non-destructively merges shift types from a JSON backup string. */
    public suspend fun importFromJson(json: String): ImportSummary
}

/** Local persistence for selected calendars, week start day, and onboarding completion. */
public interface SettingsRepository {
    /** Streams the user's persisted settings. */
    public fun observeSettings(): Flow<UserSettings>

    /** Updates the target read/write shift calendar ID. */
    public suspend fun setTargetCalendarId(calendarId: CalendarId?)

    /** Updates the portable target shift calendar identity for cross-device restores. */
    public suspend fun setTargetCalendarIdentity(identity: CalendarIdentity?)

    /** Replaces the selected read-only overlay calendar IDs. */
    public suspend fun setOverlayCalendarIds(calendarIds: Set<CalendarId>)

    /** Replaces the portable overlay calendar identities for cross-device restores. */
    public suspend fun setOverlayCalendarIdentities(identities: Set<CalendarIdentity>)

    /** Updates the user's week start day preference. */
    public suspend fun setWeekStart(weekStart: WeekStartPreference)

    /** Marks whether first-run onboarding has been completed. */
    public suspend fun setOnboardingCompleted(completed: Boolean)
}

/** Metadata describing the currently bound calendar storage provider. */
public data class StorageProviderInfo(
    public val displayName: String,
)

/** Abstraction over UUID generation for deterministic unit testing. */
public fun interface IdGenerator {
    /** Generates a new unique identifier string. */
    public fun nextId(): String
}

/** Standard random UUID generator implementation. */
public object UuidIdGenerator : IdGenerator {
    override fun nextId(): String = UUID.randomUUID().toString()
}
