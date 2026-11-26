package com.shiftcalendar.core.domain.usecase

import com.google.common.truth.Truth.assertThat
import com.shiftcalendar.core.domain.fake.FakeShiftStore
import com.shiftcalendar.core.domain.fake.FakeShiftTypeRepository
import com.shiftcalendar.core.domain.model.ArgbColor
import com.shiftcalendar.core.domain.model.CalendarId
import com.shiftcalendar.core.domain.model.MinutesOfDay
import com.shiftcalendar.core.domain.model.ShiftAssignment
import com.shiftcalendar.core.domain.model.ShiftAvailability
import com.shiftcalendar.core.domain.model.ShiftId
import com.shiftcalendar.core.domain.model.ShiftSchedule
import com.shiftcalendar.core.domain.model.ShiftType
import com.shiftcalendar.core.domain.model.ShiftTypeId
import com.shiftcalendar.core.domain.model.ShortCode
import com.shiftcalendar.core.domain.model.StoreResult
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.LocalDate

class UpdateShiftTypeUseCaseTest {
    private val calendarId = CalendarId("cal-shifts")
    private val typeId = ShiftTypeId("type-day")
    private val originalSchedule = ShiftSchedule.Timed(MinutesOfDay(7 * 60), MinutesOfDay(19 * 60))
    private val updatedSchedule = ShiftSchedule.Timed(MinutesOfDay(8 * 60), MinutesOfDay(20 * 60))
    private val customSchedule = ShiftSchedule.Timed(MinutesOfDay(10 * 60), MinutesOfDay(18 * 60))

    private val initialType =
        ShiftType(
            id = typeId,
            name = "Day",
            shortCode = ShortCode("DAY"),
            defaultSchedule = originalSchedule,
            color = ArgbColor(0xFF1E88E5.toInt()),
            availability = ShiftAvailability.FREE,
            sortOrder = 0,
        )

    @Test
    fun `updates today and future non-overridden shifts while keeping past and custom schedules intact`() =
        runTest {
            val today = LocalDate.of(2026, 11, 25)
            val pastDate = today.minusDays(3)
            val futureNonCustomDate = today.plusDays(2)
            val futureCustomDate = today.plusDays(4)

            val pastShift =
                ShiftAssignment(
                    id = ShiftId("s-past"),
                    date = pastDate,
                    typeId = typeId,
                    schedule = originalSchedule,
                    hasCustomSchedule = false,
                    availability = ShiftAvailability.FREE,
                    typeSnapshot = initialType.toSnapshot(),
                )
            val todayShift =
                ShiftAssignment(
                    id = ShiftId("s-today"),
                    date = today,
                    typeId = typeId,
                    schedule = originalSchedule,
                    hasCustomSchedule = false,
                    availability = ShiftAvailability.FREE,
                    typeSnapshot = initialType.toSnapshot(),
                )
            val futureNonCustom =
                ShiftAssignment(
                    id = ShiftId("s-future-std"),
                    date = futureNonCustomDate,
                    typeId = typeId,
                    schedule = originalSchedule,
                    hasCustomSchedule = false,
                    availability = ShiftAvailability.FREE,
                    typeSnapshot = initialType.toSnapshot(),
                )
            val futureCustom =
                ShiftAssignment(
                    id = ShiftId("s-future-cust"),
                    date = futureCustomDate,
                    typeId = typeId,
                    schedule = customSchedule,
                    hasCustomSchedule = true,
                    availability = ShiftAvailability.FREE,
                    typeSnapshot = initialType.toSnapshot(),
                )

            val store = FakeShiftStore()
            store.seed(calendarId, listOf(pastShift, todayShift, futureNonCustom, futureCustom))
            val repo = FakeShiftTypeRepository(listOf(initialType))
            val useCase = UpdateShiftTypeUseCase(repo, store)

            val editedType =
                initialType.copy(
                    name = "Day Extended",
                    shortCode = ShortCode("DAYE"),
                    defaultSchedule = updatedSchedule,
                    availability = ShiftAvailability.BUSY,
                    color = ArgbColor(0xFF00897B.toInt()),
                )

            val result = useCase(calendarId, editedType, today)
            assertThat(result).isEqualTo(StoreResult.Success(Unit))
            assertThat(repo.getById(typeId)).isEqualTo(editedType)

            val after = store.snapshot(calendarId)
            // Past shift completely untouched
            assertThat(after[pastDate]).isEqualTo(pastShift)

            // Today & future non-custom updated completely
            assertThat(after[today]?.schedule).isEqualTo(updatedSchedule)
            assertThat(after[today]?.availability).isEqualTo(ShiftAvailability.BUSY)
            assertThat(after[today]?.typeSnapshot).isEqualTo(editedType.toSnapshot())
            assertThat(store.recordedTitleFor(ShiftId("s-today"))).isEqualTo("Day Extended")

            assertThat(after[futureNonCustomDate]?.schedule).isEqualTo(updatedSchedule)
            assertThat(after[futureNonCustomDate]?.availability).isEqualTo(ShiftAvailability.BUSY)

            // Future custom schedule retains custom times while updating availability/snapshot/title
            assertThat(after[futureCustomDate]?.schedule).isEqualTo(customSchedule)
            assertThat(after[futureCustomDate]?.hasCustomSchedule).isTrue()
            assertThat(after[futureCustomDate]?.availability).isEqualTo(ShiftAvailability.BUSY)
            assertThat(after[futureCustomDate]?.typeSnapshot).isEqualTo(editedType.toSnapshot())
            assertThat(store.recordedTitleFor(ShiftId("s-future-cust"))).isEqualTo("Day Extended")
        }
}
