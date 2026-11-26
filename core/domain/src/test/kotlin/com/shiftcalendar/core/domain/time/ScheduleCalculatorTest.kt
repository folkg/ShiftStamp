package com.shiftcalendar.core.domain.time

import com.google.common.truth.Truth.assertThat
import com.shiftcalendar.core.domain.model.ArgbColor
import com.shiftcalendar.core.domain.model.MinutesOfDay
import com.shiftcalendar.core.domain.model.ShiftSchedule
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime

class ScheduleCalculatorTest {
    @Test
    fun `all-day shift uses UTC midnight to next UTC midnight`() {
        val date = LocalDate.of(2026, 7, 15)
        val nyZone = ZoneId.of("America/New_York")

        val interval = ScheduleCalculator.resolveShiftInterval(date, ShiftSchedule.AllDay, nyZone)

        assertThat(interval.isAllDay).isTrue()
        assertThat(interval.startInstant)
            .isEqualTo(LocalDate.of(2026, 7, 15).atStartOfDay(ZoneOffset.UTC).toInstant())
        assertThat(interval.endInstant)
            .isEqualTo(LocalDate.of(2026, 7, 16).atStartOfDay(ZoneOffset.UTC).toInstant())
    }

    @Test
    fun `overnight shift crosses midnight cleanly on normal day`() {
        val date = LocalDate.of(2026, 6, 10)
        val zone = ZoneId.of("America/New_York")
        val schedule = ShiftSchedule.Timed(MinutesOfDay(19 * 60), MinutesOfDay(7 * 60))

        val interval = ScheduleCalculator.resolveShiftInterval(date, schedule, zone)

        assertThat(interval.isAllDay).isFalse()
        assertThat(interval.startInstant)
            .isEqualTo(ZonedDateTime.of(2026, 6, 10, 19, 0, 0, 0, zone).toInstant())
        assertThat(interval.endInstant)
            .isEqualTo(ZonedDateTime.of(2026, 6, 11, 7, 0, 0, 0, zone).toInstant())
        assertThat(Duration.between(interval.startInstant, interval.endInstant).toHours()).isEqualTo(12)
    }

    @Test
    fun `overnight shift preserves wall-clock end time across spring-forward DST`() {
        // 2026-03-08 02:00 springs forward to 03:00 in America/New_York
        val date = LocalDate.of(2026, 3, 7)
        val zone = ZoneId.of("America/New_York")
        val schedule = ShiftSchedule.Timed(MinutesOfDay(19 * 60), MinutesOfDay(7 * 60))

        val interval = ScheduleCalculator.resolveShiftInterval(date, schedule, zone)

        assertThat(interval.startInstant.atZone(zone).hour).isEqualTo(19)
        assertThat(interval.endInstant.atZone(zone).toLocalDate()).isEqualTo(LocalDate.of(2026, 3, 8))
        assertThat(interval.endInstant.atZone(zone).hour).isEqualTo(7)
        assertThat(Duration.between(interval.startInstant, interval.endInstant).toHours()).isEqualTo(11)
    }

    @Test
    fun `overnight shift preserves wall-clock end time across fall-back DST`() {
        // 2026-11-01 02:00 falls back to 01:00 in America/New_York
        val date = LocalDate.of(2026, 10, 31)
        val zone = ZoneId.of("America/New_York")
        val schedule = ShiftSchedule.Timed(MinutesOfDay(19 * 60), MinutesOfDay(7 * 60))

        val interval = ScheduleCalculator.resolveShiftInterval(date, schedule, zone)

        assertThat(interval.startInstant.atZone(zone).hour).isEqualTo(19)
        assertThat(interval.endInstant.atZone(zone).toLocalDate()).isEqualTo(LocalDate.of(2026, 11, 1))
        assertThat(interval.endInstant.atZone(zone).hour).isEqualTo(7)
        assertThat(Duration.between(interval.startInstant, interval.endInstant).toHours()).isEqualTo(13)
    }

    @Test
    fun `WCAG foreground contrast picks light text for dark colors and dark text for light colors`() {
        val deepIndigo = ArgbColor(0xFF1A237E.toInt())
        val brightYellow = ArgbColor(0xFFFFEB3B.toInt())
        val pureWhite = ArgbColor(0xFFFFFFFF.toInt())
        val pureBlack = ArgbColor(0xFF000000.toInt())

        assertThat(ScheduleCalculator.shouldUseLightForeground(deepIndigo)).isTrue()
        assertThat(ScheduleCalculator.shouldUseLightForeground(pureBlack)).isTrue()
        assertThat(ScheduleCalculator.shouldUseLightForeground(brightYellow)).isFalse()
        assertThat(ScheduleCalculator.shouldUseLightForeground(pureWhite)).isFalse()
    }
}
