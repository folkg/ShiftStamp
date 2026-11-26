package com.shiftcalendar.data.calendarprovider.codec

import com.google.common.truth.Truth.assertThat
import com.shiftcalendar.core.domain.model.ArgbColor
import com.shiftcalendar.core.domain.model.MinutesOfDay
import com.shiftcalendar.core.domain.model.ShiftAssignment
import com.shiftcalendar.core.domain.model.ShiftAvailability
import com.shiftcalendar.core.domain.model.ShiftId
import com.shiftcalendar.core.domain.model.ShiftSchedule
import com.shiftcalendar.core.domain.model.ShiftTypeId
import com.shiftcalendar.core.domain.model.ShiftTypeSnapshot
import com.shiftcalendar.core.domain.model.ShortCode
import org.junit.Test
import java.time.LocalDate

class ShiftMetadataCodecTest {
    @Test
    fun `round-trips metadata with note containing sentinel delimiter`() {
        val assignment =
            ShiftAssignment(
                id = ShiftId("shift-123"),
                date = LocalDate.of(2026, 11, 20),
                typeId = ShiftTypeId("type-day"),
                schedule = ShiftSchedule.Timed(MinutesOfDay(420), MinutesOfDay(1140)),
                hasCustomSchedule = true,
                availability = ShiftAvailability.BUSY,
                note = "Team briefing\n---\nBring badge",
                typeSnapshot =
                    ShiftTypeSnapshot(
                        id = ShiftTypeId("type-day"),
                        name = "Day Shift",
                        shortCode = ShortCode("DAY"),
                        color = ArgbColor(-14776091),
                        availability = ShiftAvailability.BUSY,
                    ),
            )

        val encoded = ShiftMetadataCodec.encode(assignment)
        val decoded = ShiftMetadataCodec.decode(encoded)

        assertThat(decoded).isNotNull()
        assertThat(decoded?.shiftId).isEqualTo(assignment.id)
        assertThat(decoded?.typeId).isEqualTo(assignment.typeId)
        assertThat(decoded?.hasCustomSchedule).isTrue()
        assertThat(decoded?.availability).isEqualTo(ShiftAvailability.BUSY)
        assertThat(decoded?.note).isEqualTo("Team briefing\n---\nBring badge")
        assertThat(decoded?.typeSnapshot).isEqualTo(assignment.typeSnapshot)
    }

    @Test
    fun `round-trips metadata cleanly when note is null`() {
        val assignment =
            ShiftAssignment(
                id = ShiftId("shift-456"),
                date = LocalDate.of(2026, 11, 21),
                typeId = ShiftTypeId("type-off"),
                schedule = ShiftSchedule.AllDay,
                hasCustomSchedule = false,
                availability = ShiftAvailability.FREE,
                note = null,
                typeSnapshot = null,
            )

        val encoded = ShiftMetadataCodec.encode(assignment)
        assertThat(encoded).doesNotContain("\n---\n")

        val decoded = ShiftMetadataCodec.decode(encoded)
        assertThat(decoded?.shiftId).isEqualTo(assignment.id)
        assertThat(decoded?.note).isNull()
        assertThat(decoded?.typeSnapshot).isNull()
    }

    @Test
    fun `returns null for foreign calendar descriptions and decodes legacy tags without snapshot`() {
        assertThat(ShiftMetadataCodec.decode("Dentist appointment\n---\nSuite 300")).isNull()
        assertThat(ShiftMetadataCodec.decode(null)).isNull()
        assertThat(ShiftMetadataCodec.decode("[shiftcal:v1 {not-valid-json}]")).isNull()

        val legacy =
            """[shiftcal:v1 {"uid":"u1","tid":"t1","cust":false,"avail":"FREE"}]"""
        val decodedLegacy = ShiftMetadataCodec.decode(legacy)
        assertThat(decodedLegacy?.shiftId).isEqualTo(ShiftId("u1"))
        assertThat(decodedLegacy?.typeId).isEqualTo(ShiftTypeId("t1"))
        assertThat(decodedLegacy?.typeSnapshot).isNull()
    }
}
