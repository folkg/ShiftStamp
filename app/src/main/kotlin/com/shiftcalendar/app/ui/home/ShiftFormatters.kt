package com.shiftcalendar.app.ui.home

import com.kizitonwose.calendar.core.firstDayOfWeekFromLocale
import com.shiftcalendar.core.domain.model.ExternalCalendarEvent
import com.shiftcalendar.core.domain.model.ShiftAssignment
import com.shiftcalendar.core.domain.model.ShiftSchedule
import com.shiftcalendar.core.domain.model.WeekStartPreference
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private val MONTH_YEAR_BASE: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ROOT)
private val TIME_SHORT_BASE: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
private val SHORT_DATE_BASE: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.ROOT)
private const val HOURS_PER_DAY = 24
private const val MINUTES_PER_HOUR = 60

fun formatMonthYear(month: YearMonth): String = month.format(MONTH_YEAR_BASE.withLocale(Locale.getDefault()))

fun formatCompactSchedule(schedule: ShiftSchedule): String =
    when (schedule) {
        ShiftSchedule.AllDay -> {
            "All day"
        }

        is ShiftSchedule.Timed -> {
            val startHour = schedule.start.value / MINUTES_PER_HOUR
            val startMin = schedule.start.value % MINUTES_PER_HOUR
            val endHour = schedule.end.value / MINUTES_PER_HOUR
            val endMin = schedule.end.value % MINUTES_PER_HOUR
            if (startMin == 0 && endMin == 0) {
                "%02d-%02d".format(startHour, endHour)
            } else {
                "${schedule.start.formatted24h()}-${schedule.end.formatted24h()}"
            }
        }
    }

fun formatDetailedSchedule(schedule: ShiftSchedule): String =
    when (schedule) {
        ShiftSchedule.AllDay -> {
            "All day"
        }

        is ShiftSchedule.Timed -> {
            val base = "${schedule.start.formatted24h()}–${schedule.end.formatted24h()}"
            if (schedule.crossesMidnight) "$base (+1 day)" else base
        }
    }

fun formatUpcomingSummary(
    assignment: ShiftAssignment,
    today: LocalDate,
): String {
    val daysAway = ChronoUnit.DAYS.between(today, assignment.date)
    val dayLabel =
        when (daysAway) {
            0L -> "Today"
            1L -> "Tomorrow"
            in 2L..DAYS_IN_WEEK -> "In $daysAway days"
            else -> assignment.date.format(SHORT_DATE_BASE.withLocale(Locale.getDefault()))
        }
    return "$dayLabel · ${formatDetailedSchedule(assignment.schedule)}"
}

fun formatOverlayEventTime(event: ExternalCalendarEvent): String {
    val formatter = TIME_SHORT_BASE.withLocale(Locale.getDefault())
    return if (event.isAllDay || event.startTime == null) {
        "All day"
    } else if (event.endTime != null) {
        "${event.startTime?.format(formatter)}–${event.endTime?.format(formatter)}"
    } else {
        event.startTime?.format(formatter).orEmpty()
    }
}

fun formatDateHeader(date: LocalDate): String = date.format(SHORT_DATE_BASE.withLocale(Locale.getDefault()))

fun resolveFirstDayOfWeek(preference: WeekStartPreference): DayOfWeek =
    when (preference) {
        WeekStartPreference.SYSTEM -> firstDayOfWeekFromLocale()
        WeekStartPreference.SUNDAY -> DayOfWeek.SUNDAY
        WeekStartPreference.MONDAY -> DayOfWeek.MONDAY
    }

private const val DAYS_IN_WEEK = 7L

@Suppress("unused")
private const val HOURS_LIMIT = HOURS_PER_DAY
