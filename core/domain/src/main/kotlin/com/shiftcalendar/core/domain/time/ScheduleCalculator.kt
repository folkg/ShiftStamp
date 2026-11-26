package com.shiftcalendar.core.domain.time

import com.shiftcalendar.core.domain.model.ArgbColor
import com.shiftcalendar.core.domain.model.ShiftAssignment
import com.shiftcalendar.core.domain.model.ShiftSchedule
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlin.math.pow

/** Concrete UTC instants and all-day flag derived from a shift's date, schedule, and time zone. */
public data class ResolvedInterval(
    public val startInstant: Instant,
    public val endInstant: Instant,
    public val isAllDay: Boolean,
)

/** Pure time and WCAG contrast calculations for shifts. */
public object ScheduleCalculator {
    private const val BYTE_MASK = 0xFF
    private const val SHIFT_RED = 16
    private const val SHIFT_GREEN = 8
    private const val MAX_CHANNEL = 255.0
    private const val SRGB_THRESHOLD = 0.04045
    private const val SRGB_LOW_DIVISOR = 12.92
    private const val SRGB_OFFSET = 0.055
    private const val SRGB_SCALE = 1.055
    private const val SRGB_EXPONENT = 2.4
    private const val LUMINANCE_RED_WEIGHT = 0.2126
    private const val LUMINANCE_GREEN_WEIGHT = 0.7152
    private const val LUMINANCE_BLUE_WEIGHT = 0.0722
    private const val WCAG_LIGHT_FOREGROUND_THRESHOLD = 0.179128784747792

    /**
     * Resolves provider-ready start and end instants for a shift on [date].
     * All-day shifts follow Android's UTC midnight-to-midnight rule; timed shifts
     * resolve in [zoneId] so wall-clock times stay accurate across DST transitions.
     */
    public fun resolveShiftInterval(
        date: LocalDate,
        schedule: ShiftSchedule,
        zoneId: ZoneId,
    ): ResolvedInterval =
        when (schedule) {
            ShiftSchedule.AllDay -> {
                val startInstant = date.atStartOfDay(ZoneOffset.UTC).toInstant()
                val endInstant = date.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant()
                ResolvedInterval(
                    startInstant = startInstant,
                    endInstant = endInstant,
                    isAllDay = true,
                )
            }

            is ShiftSchedule.Timed -> {
                val startInstant =
                    ZonedDateTime.of(date, schedule.start.toLocalTime(), zoneId).toInstant()
                val endDate = if (schedule.crossesMidnight) date.plusDays(1) else date
                val endInstant =
                    ZonedDateTime.of(endDate, schedule.end.toLocalTime(), zoneId).toInstant()
                ResolvedInterval(
                    startInstant = startInstant,
                    endInstant = endInstant,
                    isAllDay = false,
                )
            }
        }

    /** Returns the local start instant used for ordering upcoming shifts in [zoneId]. */
    public fun effectiveStartInstant(
        assignment: ShiftAssignment,
        zoneId: ZoneId,
    ): Instant =
        when (val schedule = assignment.schedule) {
            ShiftSchedule.AllDay -> {
                assignment.date.atStartOfDay(zoneId).toInstant()
            }

            is ShiftSchedule.Timed -> {
                ZonedDateTime.of(assignment.date, schedule.start.toLocalTime(), zoneId).toInstant()
            }
        }

    /** Returns true when [assignment] starts strictly after [after] in [zoneId]. */
    public fun isUpcoming(
        assignment: ShiftAssignment,
        after: Instant,
        zoneId: ZoneId,
    ): Boolean = effectiveStartInstant(assignment, zoneId).isAfter(after)

    /** Computes WCAG 2.1 relative luminance in `0.0..1.0` for [color]. */
    public fun computeRelativeLuminance(color: ArgbColor): Double {
        val red = linearizeChannel((color.value ushr SHIFT_RED) and BYTE_MASK)
        val green = linearizeChannel((color.value ushr SHIFT_GREEN) and BYTE_MASK)
        val blue = linearizeChannel(color.value and BYTE_MASK)
        return LUMINANCE_RED_WEIGHT * red +
            LUMINANCE_GREEN_WEIGHT * green +
            LUMINANCE_BLUE_WEIGHT * blue
    }

    /** Returns true when white foreground text yields higher WCAG contrast than black on [color]. */
    public fun shouldUseLightForeground(color: ArgbColor): Boolean =
        computeRelativeLuminance(color) <= WCAG_LIGHT_FOREGROUND_THRESHOLD

    private fun linearizeChannel(channel: Int): Double {
        val normalized = channel / MAX_CHANNEL
        return if (normalized <= SRGB_THRESHOLD) {
            normalized / SRGB_LOW_DIVISOR
        } else {
            ((normalized + SRGB_OFFSET) / SRGB_SCALE).pow(SRGB_EXPONENT)
        }
    }
}
