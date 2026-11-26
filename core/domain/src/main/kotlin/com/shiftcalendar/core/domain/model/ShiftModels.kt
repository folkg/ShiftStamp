package com.shiftcalendar.core.domain.model

import java.time.LocalDate
import java.time.LocalTime

/** Calendar busy/free availability exported to the underlying calendar provider. */
public enum class ShiftAvailability {
    FREE,
    BUSY,
}

/** Time definition of a shift: either untimed all-day or timed with optional midnight crossing. */
public sealed interface ShiftSchedule {
    /** Untimed all-day shift spanning a single calendar day. */
    public data object AllDay : ShiftSchedule

    /** Timed shift with local start and end times; crosses midnight when [end] <= [start]. */
    public data class Timed(
        public val start: MinutesOfDay,
        public val end: MinutesOfDay,
    ) : ShiftSchedule {
        public val crossesMidnight: Boolean
            get() = end.value <= start.value
    }
}

/** Reusable shift template configured by the user. */
public data class ShiftType(
    public val id: ShiftTypeId,
    public val name: String,
    public val shortCode: ShortCode,
    public val defaultSchedule: ShiftSchedule,
    public val color: ArgbColor,
    public val availability: ShiftAvailability = ShiftAvailability.FREE,
    public val sortOrder: Int,
) {
    /** Builds a portable [ShiftTypeSnapshot] suitable for metadata embedding. */
    public fun toSnapshot(): ShiftTypeSnapshot =
        ShiftTypeSnapshot(
            id = id,
            name = name,
            shortCode = shortCode,
            color = color,
            availability = availability,
        )
}

/**
 * Compact fallback snapshot embedded in synced calendar metadata so a fresh install
 * can reconstruct a [ShiftType] if it does not yet exist in local storage.
 */
public data class ShiftTypeSnapshot(
    public val id: ShiftTypeId,
    public val name: String,
    public val shortCode: ShortCode,
    public val color: ArgbColor,
    public val availability: ShiftAvailability,
)

/**
 * Strictly at most one [ShiftAssignment] exists per [LocalDate].
 * Stores its own concrete schedule so historical shifts remain immutable when a [ShiftType] is edited later.
 */
public data class ShiftAssignment(
    public val id: ShiftId,
    public val date: LocalDate,
    public val typeId: ShiftTypeId,
    public val schedule: ShiftSchedule,
    public val hasCustomSchedule: Boolean = false,
    public val availability: ShiftAvailability,
    public val note: String? = null,
    public val typeSnapshot: ShiftTypeSnapshot? = null,
)

/** High-level account grouping for organizing calendars in pickers. */
public enum class CalendarAccountCategory {
    LOCAL,
    GOOGLE,
    OUTLOOK,
    OTHER,
}

/** Portable calendar fingerprint surviving device restores unlike numeric provider IDs. */
public data class CalendarIdentity(
    public val displayName: String,
    public val accountLabel: String,
    public val category: CalendarAccountCategory,
)

/** Read-only descriptor of an available calendar in the active provider. */
public data class CalendarDescriptor(
    public val id: CalendarId,
    public val displayName: String,
    public val accountLabel: String,
    public val color: ArgbColor,
    public val isWritable: Boolean,
    public val category: CalendarAccountCategory = CalendarAccountCategory.OTHER,
    public val isSynced: Boolean = true,
) {
    /** Stable identity used to re-bind synced calendars across device migrations. */
    public val identity: CalendarIdentity
        get() = CalendarIdentity(displayName = displayName, accountLabel = accountLabel, category = category)
}

/** Read-only non-shift event from an overlay calendar. Never mutated by the app. */
public data class ExternalCalendarEvent(
    public val providerEventId: String,
    public val calendarId: CalendarId,
    public val title: String,
    public val startDate: LocalDate,
    public val endDateInclusive: LocalDate,
    public val startTime: LocalTime?,
    public val endTime: LocalTime?,
    public val isAllDay: Boolean,
    public val calendarColor: ArgbColor,
)

/** Preferred first day of the week for the calendar grid. */
public enum class WeekStartPreference {
    SYSTEM,
    SUNDAY,
    MONDAY,
}

/** Persisted user preferences for calendar wiring and grid presentation. */
public data class UserSettings(
    public val targetCalendarId: CalendarId? = null,
    public val overlayCalendarIds: Set<CalendarId> = emptySet(),
    public val weekStart: WeekStartPreference = WeekStartPreference.SYSTEM,
    public val onboardingCompleted: Boolean = false,
    public val targetCalendarIdentity: CalendarIdentity? = null,
    public val overlayCalendarIdentities: Set<CalendarIdentity> = emptySet(),
)

/** Summary returned by non-destructive JSON import of shift types. */
public data class ImportSummary(
    public val addedCount: Int,
    public val updatedCount: Int,
    public val totalCount: Int,
)

/** Domain-level storage and provider errors. */
public sealed interface StoreError {
    /** Calendar read or write permission is missing or was revoked. */
    public data object PermissionDenied : StoreError

    /** The previously selected target calendar no longer exists on the device. */
    public data object TargetCalendarMissing : StoreError

    /** Unexpected provider failure with an actionable message and optional cause. */
    public data class ProviderFailure(
        public val message: String,
        public val cause: Throwable? = null,
    ) : StoreError
}

/** Result wrapper returned by provider-backed operations. */
public sealed interface StoreResult<out T> {
    /** Operation completed with [value]. */
    public data class Success<T>(
        public val value: T,
    ) : StoreResult<T>

    /** Operation failed with [error]. */
    public data class Failure(
        public val error: StoreError,
    ) : StoreResult<Nothing>
}
