package com.shiftcalendar.core.domain.usecase

import com.google.common.truth.Truth.assertThat
import com.shiftcalendar.core.domain.fake.FakeShiftTypeRepository
import com.shiftcalendar.core.domain.model.ArgbColor
import com.shiftcalendar.core.domain.model.MinutesOfDay
import com.shiftcalendar.core.domain.model.ShiftAssignment
import com.shiftcalendar.core.domain.model.ShiftAvailability
import com.shiftcalendar.core.domain.model.ShiftId
import com.shiftcalendar.core.domain.model.ShiftSchedule
import com.shiftcalendar.core.domain.model.ShiftTypeId
import com.shiftcalendar.core.domain.model.ShiftTypeSnapshot
import com.shiftcalendar.core.domain.model.ShortCode
import com.shiftcalendar.core.domain.port.IdGenerator
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.LocalDate

class ReconcileShiftTypesUseCaseTest {
    @Test
    fun `reconstructs missing shift types with snapshots and skips legacy entries without snapshots`() =
        runTest {
            var seq = 1
            val existingStarter = StarterShiftTypes.createDefaults(IdGenerator { "starter-${seq++}" })
            val repo = FakeShiftTypeRepository(existingStarter)
            val useCase = ReconcileShiftTypesUseCase(repo)

            val swingTypeId = ShiftTypeId("remote-swing")
            val swingSnapshot =
                ShiftTypeSnapshot(
                    id = swingTypeId,
                    name = "Swing Shift",
                    shortCode = ShortCode("SWG"),
                    color = ArgbColor(0xFFFB8C00.toInt()),
                    availability = ShiftAvailability.BUSY,
                )
            val swingSchedule = ShiftSchedule.Timed(MinutesOfDay(15 * 60), MinutesOfDay(23 * 60))

            val assignments =
                listOf(
                    // Already known locally
                    ShiftAssignment(
                        id = ShiftId("a1"),
                        date = LocalDate.of(2026, 11, 20),
                        typeId = existingStarter[0].id,
                        schedule = existingStarter[0].defaultSchedule,
                        availability = ShiftAvailability.FREE,
                        typeSnapshot = existingStarter[0].toSnapshot(),
                    ),
                    // Unknown type WITH snapshot -> must be reconstructed
                    ShiftAssignment(
                        id = ShiftId("a2"),
                        date = LocalDate.of(2026, 11, 21),
                        typeId = swingTypeId,
                        schedule = swingSchedule,
                        availability = ShiftAvailability.BUSY,
                        typeSnapshot = swingSnapshot,
                    ),
                    // Duplicate occurrence of same missing type -> reconstructed only once
                    ShiftAssignment(
                        id = ShiftId("a3"),
                        date = LocalDate.of(2026, 11, 22),
                        typeId = swingTypeId,
                        schedule = swingSchedule,
                        availability = ShiftAvailability.BUSY,
                        typeSnapshot = swingSnapshot,
                    ),
                    // Legacy corrupted shift WITHOUT snapshot -> ignored safely
                    ShiftAssignment(
                        id = ShiftId("a4"),
                        date = LocalDate.of(2026, 11, 23),
                        typeId = ShiftTypeId("unknown-no-snapshot"),
                        schedule = ShiftSchedule.AllDay,
                        availability = ShiftAvailability.FREE,
                        typeSnapshot = null,
                    ),
                )

            val reconstructed = useCase(assignments)

            assertThat(reconstructed).hasSize(1)
            val swing = reconstructed.first()
            assertThat(swing.id).isEqualTo(swingTypeId)
            assertThat(swing.name).isEqualTo("Swing Shift")
            assertThat(swing.shortCode).isEqualTo(ShortCode("SWG"))
            assertThat(swing.defaultSchedule).isEqualTo(swingSchedule)
            assertThat(swing.availability).isEqualTo(ShiftAvailability.BUSY)
            assertThat(swing.sortOrder).isEqualTo(3)

            val storedTypes = repo.observeTypes().first()
            assertThat(storedTypes).hasSize(4)
            assertThat(repo.getById(ShiftTypeId("unknown-no-snapshot"))).isNull()
        }
}
