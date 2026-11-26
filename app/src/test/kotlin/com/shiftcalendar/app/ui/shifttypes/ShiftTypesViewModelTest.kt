package com.shiftcalendar.app.ui.shifttypes

import com.google.common.truth.Truth.assertThat
import com.shiftcalendar.core.domain.fake.FakeSettingsRepository
import com.shiftcalendar.core.domain.fake.FakeShiftStore
import com.shiftcalendar.core.domain.fake.FakeShiftTypeRepository
import com.shiftcalendar.core.domain.model.CalendarId
import com.shiftcalendar.core.domain.model.MinutesOfDay
import com.shiftcalendar.core.domain.model.ShiftAssignment
import com.shiftcalendar.core.domain.model.ShiftAvailability
import com.shiftcalendar.core.domain.model.ShiftId
import com.shiftcalendar.core.domain.model.ShiftSchedule
import com.shiftcalendar.core.domain.model.UserSettings
import com.shiftcalendar.core.domain.port.IdGenerator
import com.shiftcalendar.core.domain.usecase.DeleteShiftTypeUseCase
import com.shiftcalendar.core.domain.usecase.StarterShiftTypes
import com.shiftcalendar.core.domain.usecase.UpdateShiftTypeUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class ShiftTypesViewModelTest {
    private val testDispatcher = StandardTestDispatcher()
    private val zoneId = ZoneId.of("America/Chicago")
    private val clock = Clock.fixed(Instant.parse("2026-11-25T12:00:00Z"), zoneId)
    private val calendarId = CalendarId("cal-shifts")
    private var seq = 1
    private val starterTypes = StarterShiftTypes.createDefaults(IdGenerator { "type-${seq++}" })

    private lateinit var store: FakeShiftStore
    private lateinit var repo: FakeShiftTypeRepository
    private lateinit var viewModel: ShiftTypesViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        store = FakeShiftStore()
        repo = FakeShiftTypeRepository(starterTypes)
        val settingsRepo = FakeSettingsRepository(UserSettings(targetCalendarId = calendarId))
        viewModel =
            ShiftTypesViewModel(
                shiftTypeRepository = repo,
                settingsRepository = settingsRepo,
                updateShiftTypeUseCase = UpdateShiftTypeUseCase(repo, store),
                deleteShiftTypeUseCase = DeleteShiftTypeUseCase(repo, store),
                idGenerator = IdGenerator { "new-type-${seq++}" },
                clock = clock,
            )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `delete is blocked when type is assigned and allowed when unused`() =
        runTest {
            val dayType = starterTypes[0]
            val offType = starterTypes[2]
            store.seed(
                calendarId,
                listOf(
                    ShiftAssignment(
                        id = ShiftId("s-1"),
                        date = LocalDate.of(2026, 11, 20),
                        typeId = dayType.id,
                        schedule = dayType.defaultSchedule,
                        availability = ShiftAvailability.FREE,
                    ),
                ),
            )
            advanceUntilIdle()

            viewModel.requestDelete(dayType)
            advanceUntilIdle()
            assertThat(viewModel.uiState.value.deleteBlockedType).isEqualTo(dayType)
            assertThat(repo.getById(dayType.id)).isNotNull()

            viewModel.dismissDeleteBlocked()
            viewModel.requestDelete(offType)
            advanceUntilIdle()
            assertThat(repo.getById(offType.id)).isNull()
        }

    @Test
    fun `updating shift type updates today and future non-custom shifts only`() =
        runTest {
            val dayType = starterTypes[0]
            val pastDate = LocalDate.of(2026, 11, 10)
            val futureDate = LocalDate.of(2026, 11, 28)
            store.seed(
                calendarId,
                listOf(
                    ShiftAssignment(
                        id = ShiftId("past"),
                        date = pastDate,
                        typeId = dayType.id,
                        schedule = dayType.defaultSchedule,
                        availability = ShiftAvailability.FREE,
                    ),
                    ShiftAssignment(
                        id = ShiftId("future"),
                        date = futureDate,
                        typeId = dayType.id,
                        schedule = dayType.defaultSchedule,
                        availability = ShiftAvailability.FREE,
                    ),
                ),
            )
            advanceUntilIdle()

            val newSchedule = ShiftSchedule.Timed(MinutesOfDay(8 * 60), MinutesOfDay(16 * 60))
            viewModel.updateType(
                dayType,
                ShiftTypeDraft(
                    name = "Early Day",
                    shortCode = dayType.shortCode,
                    schedule = newSchedule,
                    color = dayType.color,
                    availability = ShiftAvailability.BUSY,
                ),
            )
            advanceUntilIdle()

            val after = store.snapshot(calendarId)
            assertThat(after[pastDate]?.schedule).isEqualTo(dayType.defaultSchedule)
            assertThat(after[futureDate]?.schedule).isEqualTo(newSchedule)
            assertThat(after[futureDate]?.availability).isEqualTo(ShiftAvailability.BUSY)
        }
}
