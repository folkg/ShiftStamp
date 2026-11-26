package com.shiftcalendar.core.domain.usecase

import com.google.common.truth.Truth.assertThat
import com.shiftcalendar.core.domain.fake.FakeShiftStore
import com.shiftcalendar.core.domain.model.CalendarId
import com.shiftcalendar.core.domain.model.ShiftAssignment
import com.shiftcalendar.core.domain.model.ShiftId
import com.shiftcalendar.core.domain.model.StoreResult
import com.shiftcalendar.core.domain.port.IdGenerator
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class CopyPreviousMonthUseCaseTest {
    private var seq = 1
    private val idGen = IdGenerator { "copy-${seq++}" }
    private val starter = StarterShiftTypes.createDefaults(IdGenerator { "type-${seq++}" })
    private val dayType = starter[0]
    private val nightType = starter[1]
    private val calendarId = CalendarId("cal-shifts")

    @Test
    fun `buildPreview skips nonexistent dates in target month and flags existing targets`() {
        val store = FakeShiftStore()
        val useCase = CopyPreviousMonthUseCase(store, idGen)

        val jan15 =
            ShiftAssignment(
                id = ShiftId("src-15"),
                date = LocalDate.of(2026, 1, 15),
                typeId = dayType.id,
                schedule = dayType.defaultSchedule,
                availability = dayType.availability,
                typeSnapshot = dayType.toSnapshot(),
            )
        val jan29 = jan15.copy(id = ShiftId("src-29"), date = LocalDate.of(2026, 1, 29))
        val jan31 = jan15.copy(id = ShiftId("src-31"), date = LocalDate.of(2026, 1, 31))

        val feb15Existing =
            ShiftAssignment(
                id = ShiftId("existing-feb-15"),
                date = LocalDate.of(2026, 2, 15),
                typeId = nightType.id,
                schedule = nightType.defaultSchedule,
                availability = nightType.availability,
                typeSnapshot = nightType.toSnapshot(),
            )

        // 2026 is non-leap: Feb has 28 days, so 29 and 31 must be skipped
        val nonLeapPreview =
            useCase.buildPreview(
                targetMonth = YearMonth.of(2026, 2),
                sourceAssignments = mapOf(jan15.date to jan15, jan29.date to jan29, jan31.date to jan31),
                targetAssignments = mapOf(feb15Existing.date to feb15Existing),
            )
        assertThat(nonLeapPreview).hasSize(1)
        assertThat(nonLeapPreview.first().targetDate).isEqualTo(LocalDate.of(2026, 2, 15))
        assertThat(nonLeapPreview.first().existingTarget).isEqualTo(feb15Existing)

        // 2024 is leap year: Feb has 29 days, so 29 is preserved and 31 is skipped
        val jan29Leap = jan29.copy(date = LocalDate.of(2024, 1, 29))
        val jan31Leap = jan31.copy(date = LocalDate.of(2024, 1, 31))
        val leapPreview =
            useCase.buildPreview(
                targetMonth = YearMonth.of(2024, 2),
                sourceAssignments = mapOf(jan29Leap.date to jan29Leap, jan31Leap.date to jan31Leap),
                targetAssignments = emptyMap(),
            )
        assertThat(leapPreview.map { entry -> entry.targetDate })
            .containsExactly(LocalDate.of(2024, 2, 29))
    }

    @Test
    fun `applyCopy writes selected entries and reuses existing target IDs`() =
        runTest {
            val store = FakeShiftStore()
            val useCase = CopyPreviousMonthUseCase(store, idGen)

            val existingFeb10 =
                ShiftAssignment(
                    id = ShiftId("feb-10-id"),
                    date = LocalDate.of(2026, 2, 10),
                    typeId = nightType.id,
                    schedule = nightType.defaultSchedule,
                    availability = nightType.availability,
                    typeSnapshot = nightType.toSnapshot(),
                )
            store.seed(calendarId, listOf(existingFeb10))

            val src10 =
                ShiftAssignment(
                    id = ShiftId("jan-10-id"),
                    date = LocalDate.of(2026, 1, 10),
                    typeId = dayType.id,
                    schedule = dayType.defaultSchedule,
                    availability = dayType.availability,
                    note = "Morning handover",
                    typeSnapshot = dayType.toSnapshot(),
                )
            val src12 = src10.copy(id = ShiftId("jan-12-id"), date = LocalDate.of(2026, 1, 12), note = null)

            val preview =
                useCase.buildPreview(
                    targetMonth = YearMonth.of(2026, 2),
                    sourceAssignments = mapOf(src10.date to src10, src12.date to src12),
                    targetAssignments = mapOf(existingFeb10.date to existingFeb10),
                )

            val result = useCase.applyCopy(calendarId, preview) { dayType.name }
            assertThat(result).isEqualTo(StoreResult.Success(Unit))

            val snapshot = store.snapshot(calendarId)
            assertThat(snapshot).hasSize(2)
            assertThat(snapshot[LocalDate.of(2026, 2, 10)]?.id).isEqualTo(ShiftId("feb-10-id"))
            assertThat(snapshot[LocalDate.of(2026, 2, 10)]?.typeId).isEqualTo(dayType.id)
            assertThat(snapshot[LocalDate.of(2026, 2, 10)]?.note).isEqualTo("Morning handover")
            assertThat(snapshot[LocalDate.of(2026, 2, 12)]?.typeId).isEqualTo(dayType.id)
        }
}
