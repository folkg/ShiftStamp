package com.shiftcalendar.core.domain.model

import java.time.LocalTime

/** Stable UUID wrapper identifying a single shift assignment instance. */
@JvmInline
public value class ShiftId(
    public val value: String,
)

/** Stable UUID wrapper identifying a reusable shift type definition. */
@JvmInline
public value class ShiftTypeId(
    public val value: String,
)

/** Opaque provider-specific identifier for a device calendar. */
@JvmInline
public value class CalendarId(
    public val value: String,
)

/** Packed 32-bit ARGB color (`0xAARRGGBB`). */
@JvmInline
public value class ArgbColor(
    public val value: Int,
)

/** Minutes elapsed since midnight (`0..1439`). */
@JvmInline
public value class MinutesOfDay(
    public val value: Int,
) {
    init {
        require(value in 0..MAX_MINUTE_OF_DAY) {
            "MinutesOfDay must be 0..$MAX_MINUTE_OF_DAY, got $value"
        }
    }

    /** Converts this minute offset into a [LocalTime]. */
    public fun toLocalTime(): LocalTime = LocalTime.of(value / MINUTES_PER_HOUR, value % MINUTES_PER_HOUR)

    /** Formats this minute offset as `HH:mm`. */
    public fun formatted24h(): String {
        val hour = value / MINUTES_PER_HOUR
        val minute = value % MINUTES_PER_HOUR
        return "%02d:%02d".format(hour, minute)
    }

    public companion object {
        private const val MINUTES_PER_HOUR = 60
        private const val MAX_MINUTE_OF_DAY = 1439

        /** Creates a [MinutesOfDay] from a [LocalTime]. */
        public fun fromLocalTime(time: LocalTime): MinutesOfDay =
            MinutesOfDay(time.hour * MINUTES_PER_HOUR + time.minute)
    }
}

/** Compact grid label for a shift type (`1..6` trimmed characters). */
@JvmInline
public value class ShortCode(
    public val value: String,
) {
    init {
        val trimmed = value.trim()
        require(trimmed.isNotEmpty() && trimmed.length <= MAX_LENGTH) {
            "ShortCode must be 1..$MAX_LENGTH characters"
        }
    }

    public companion object {
        public const val MAX_LENGTH: Int = 6
    }
}
