package com.shiftcalendar.core.domain.usecase

import com.google.common.truth.Truth.assertThat
import com.shiftcalendar.core.domain.fake.FakeShiftStore
import com.shiftcalendar.core.domain.model.CalendarId
import com.shiftcalendar.core.domain.model.ShiftAvailability
import com.shiftcalendar.core.domain.model.ShiftId
import com.shiftcalendar.core.domain.model.ShiftSchedule
import com.shiftcalendar.core.domain.model.StoreResult
import com.shiftcalendar.core.domain.port.IdGenerator
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.LocalDate

class AssignShiftsUseCaseTest {
    private var nextSeq = 1
    private val idGen = IdGenerator { "shift-${nextSeq++}" }
    private val store = FakeShiftStore()
    private val useCase = AssignShiftsUseCase(store, idGen)
    private val calendarId = CalendarId("cal-shifts")
    private val starterTypes = StarterShiftTypes.createDefaults(IdGenerator { "type-${nextSeq++}" })
    private val dayType = starterTypes[0]
    private val nightType = starterTypes[1]

    @Test
    fun `assignSingle enforces one shift per day and preserves existing shift id on replace`() =
        runTest {
            val date = LocalDate.of(2026, 11, 10)
            val first = useCase.assignSingle(calendarId, date, dayType) as StoreResult.Success
            val originalId = first.value.id

            val replaced =
                useCase.assignSingle(
                    calendarId = calendarId,
                    date = date,
                    shiftType = nightType,
                    existingShiftId = originalId,
                ) as StoreResult.Success

            val snapshot = store.snapshot(calendarId)
            assertThat(snapshot).hasSize(1)
            assertThat(snapshot[date]?.id).isEqualTo(originalId)
            assertThat(snapshot[date]?.typeId).isEqualTo(nightType.id)
            assertThat(replaced.value.schedule).isEqualTo(nightType.defaultSchedule)
            assertThat(replaced.value.hasCustomSchedule).isFalse()
            assertThat(store.recordedTitleFor(originalId)).isEqualTo("Night")
        }

    @Test
    fun `assignBatch and restoreSnapshot revert to exact pre-operation state`() =
        runTest {
            val d1 = LocalDate.of(2026, 11, 1)
            val d2 = LocalDate.of(2026, 11, 5)
            val d3 = LocalDate.of(2026, 12, 2)

            // Pre-existing shift on d2 only
            useCase.assignSingle(calendarId, d2, dayType)
            val preOperation = store.snapshot(calendarId)
            val originalD2Id = preOperation[d2]?.id

            // Batch apply nightType across d1, d2, d3
            val batchResult =
                useCase.assignBatch(
                    calendarId = calendarId,
                    dates = setOf(d1, d2, d3),
                    shiftType = nightType,
                    existingByDate = preOperation,
                )
            assertThat(batchResult).isEqualTo(StoreResult.Success(Unit))
            assertThat(store.snapshot(calendarId).keys).containsExactly(d1, d2, d3)
            assertThat(store.snapshot(calendarId)[d2]?.typeId).isEqualTo(nightType.id)

            // Restore exact pre-operation state
            val afterBatch = store.snapshot(calendarId)
            val restoreResult =
                useCase.restoreSnapshot(
                    calendarId = calendarId,
                    currentAssignmentsByDate = afterBatch.filterKeys { date -> date in setOf(d1, d2, d3) },
                    previousAssignmentsByDate = preOperation.filterKeys { date -> date in setOf(d1, d2, d3) },
                    resolveEventTitle = { assignment ->
                        if (assignment.typeId == dayType.id) dayType.name else nightType.name
                    },
                )
            assertThat(restoreResult).isEqualTo(StoreResult.Success(Unit))
            val restored = store.snapshot(calendarId)
            assertThat(restored.keys).containsExactly(d2)
            assertThat(restored[d2]?.id).isEqualTo(originalD2Id)
            assertThat(restored[d2]?.typeId).isEqualTo(dayType.id)
        }

    @Test
    fun `updateInstance records custom schedule and availability`() =
        runTest {
            val date = LocalDate.of(2026, 11, 12)
            val initial = (useCase.assignSingle(calendarId, date, dayType) as StoreResult.Success).value
            val modified =
                initial.copy(
                    schedule = ShiftSchedule.AllDay,
                    hasCustomSchedule = true,
                    availability = ShiftAvailability.BUSY,
                    note = "Cover clinic",
                )

            val result = useCase.updateInstance(calendarId, modified, dayType.name)

            assertThat(result).isEqualTo(StoreResult.Success(Unit))
            val saved = store.snapshot(calendarId)[date]
            assertThat(saved?.hasCustomSchedule).isTrue()
            assertThat(saved?.schedule).isEqualTo(ShiftSchedule.AllDay)
            assertThat(saved?.availability).isEqualTo(ShiftAvailability.BUSY)
            assertThat(saved?.note).isEqualTo("Cover clinic")
            assertThat(saved?.id).isEqualTo(ShiftId(initial.id.value))
        }
}
