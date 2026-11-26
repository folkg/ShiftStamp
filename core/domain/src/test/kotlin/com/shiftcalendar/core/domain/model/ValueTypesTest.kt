package com.shiftcalendar.core.domain.model

import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.LocalTime

class ValueTypesTest {
    @Test
    fun `MinutesOfDay accepts boundaries and converts to LocalTime`() {
        val midnight = MinutesOfDay(0)
        val lastMinute = MinutesOfDay(1439)
        assertThat(midnight.toLocalTime()).isEqualTo(LocalTime.of(0, 0))
        assertThat(midnight.formatted24h()).isEqualTo("00:00")
        assertThat(lastMinute.toLocalTime()).isEqualTo(LocalTime.of(23, 59))
        assertThat(lastMinute.formatted24h()).isEqualTo("23:59")
        assertThat(MinutesOfDay.fromLocalTime(LocalTime.of(19, 30))).isEqualTo(MinutesOfDay(1170))
    }

    @Test
    fun `MinutesOfDay rejects out-of-range values`() {
        assertThrows(IllegalArgumentException::class.java) { MinutesOfDay(-1) }
        assertThrows(IllegalArgumentException::class.java) { MinutesOfDay(1440) }
    }

    @Test
    fun `ShortCode enforces 1 to 6 trimmed characters`() {
        assertThat(ShortCode("DAY").value).isEqualTo("DAY")
        assertThat(ShortCode("123456").value).isEqualTo("123456")
        assertThat(ShortCode("  N  ").value).isEqualTo("  N  ")
        assertThrows(IllegalArgumentException::class.java) { ShortCode("") }
        assertThrows(IllegalArgumentException::class.java) { ShortCode("   ") }
        assertThrows(IllegalArgumentException::class.java) { ShortCode("TOOLONG") }
    }

    @Test
    fun `ShiftSchedule crossesMidnight handles same-day, overnight, and equal times`() {
        val day = ShiftSchedule.Timed(MinutesOfDay(420), MinutesOfDay(1140))
        val night = ShiftSchedule.Timed(MinutesOfDay(1140), MinutesOfDay(420))
        val full24 = ShiftSchedule.Timed(MinutesOfDay(420), MinutesOfDay(420))

        assertThat(day.crossesMidnight).isFalse()
        assertThat(night.crossesMidnight).isTrue()
        assertThat(full24.crossesMidnight).isTrue()
    }
}
