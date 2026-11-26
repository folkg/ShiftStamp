package com.shiftcalendar.core.domain.usecase

import com.google.common.truth.Truth.assertThat
import com.shiftcalendar.core.domain.fake.FakeShiftStore
import com.shiftcalendar.core.domain.fake.FakeShiftTypeRepository
import com.shiftcalendar.core.domain.model.CalendarId
import com.shiftcalendar.core.domain.model.ShiftAssignment
import com.shiftcalendar.core.domain.model.ShiftId
import com.shiftcalendar.core.domain.model.StoreError
import com.shiftcalendar.core.domain.port.IdGenerator
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.LocalDate

class DeleteShiftTypeUseCaseTest {
    private var seq = 1
    private val starter = StarterShiftTypes.createDefaults(IdGenerator { "t-${seq++}" })
    private val dayType = starter[0]
    private val nightType = starter[1]
    private val calendarId = CalendarId("cal-shifts")

    @Test
    fun `blocks deletion when a past shift references the shift type`() =
        runTest {
            val store = FakeShiftStore()
            store.seed(
                calendarId,
                listOf(
                    ShiftAssignment(
                        id = ShiftId("old-1"),
                        date = LocalDate.of(2020, 1, 5),
                        typeId = dayType.id,
                        schedule = dayType.defaultSchedule,
                        availability = dayType.availability,
                    ),
                ),
            )
            val repo = FakeShiftTypeRepository(starter)
            val useCase = DeleteShiftTypeUseCase(repo, store)

            val result = useCase(calendarId, dayType.id)

            assertThat(result).isEqualTo(DeleteShiftTypeResult.InUse)
            assertThat(repo.getById(dayType.id)).isNotNull()
        }

    @Test
    fun `deletes unused type and propagates store errors without deleting`() =
        runTest {
            val store = FakeShiftStore()
            val repo = FakeShiftTypeRepository(starter)
            val useCase = DeleteShiftTypeUseCase(repo, store)

            store.setForcedError(StoreError.PermissionDenied)
            val failed = useCase(calendarId, nightType.id)
            assertThat(failed).isEqualTo(DeleteShiftTypeResult.Failed(StoreError.PermissionDenied))
            assertThat(repo.getById(nightType.id)).isNotNull()

            store.setForcedError(null)
            val deleted = useCase(calendarId, nightType.id)
            assertThat(deleted).isEqualTo(DeleteShiftTypeResult.Deleted)
            assertThat(repo.getById(nightType.id)).isNull()
        }
}
