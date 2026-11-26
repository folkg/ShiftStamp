package com.shiftcalendar.data.local.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.shiftcalendar.core.domain.model.ArgbColor
import com.shiftcalendar.core.domain.model.ImportSummary
import com.shiftcalendar.core.domain.model.MinutesOfDay
import com.shiftcalendar.core.domain.model.ShiftAvailability
import com.shiftcalendar.core.domain.model.ShiftSchedule
import com.shiftcalendar.core.domain.model.ShiftType
import com.shiftcalendar.core.domain.model.ShiftTypeId
import com.shiftcalendar.core.domain.model.ShortCode
import com.shiftcalendar.data.local.backup.ShiftTypesBackupCodec
import com.shiftcalendar.data.local.db.ShiftDatabase
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RoomShiftTypeRepositoryTest {
    private lateinit var database: ShiftDatabase
    private lateinit var repository: RoomShiftTypeRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database =
            Room
                .inMemoryDatabaseBuilder(context, ShiftDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        val json =
            Json {
                ignoreUnknownKeys = true
                prettyPrint = true
                encodeDefaults = true
            }
        repository = RoomShiftTypeRepository(database.shiftTypeDao(), ShiftTypesBackupCodec(json))
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `crud and sortOrder ordering work reactively`() =
        runTest {
            val night =
                ShiftType(
                    id = ShiftTypeId("t-night"),
                    name = "Night",
                    shortCode = ShortCode("N"),
                    defaultSchedule = ShiftSchedule.Timed(MinutesOfDay(19 * 60), MinutesOfDay(7 * 60)),
                    color = ArgbColor(0xFF5E35B1.toInt()),
                    availability = ShiftAvailability.BUSY,
                    sortOrder = 1,
                )
            val off =
                ShiftType(
                    id = ShiftTypeId("t-off"),
                    name = "Off",
                    shortCode = ShortCode("OFF"),
                    defaultSchedule = ShiftSchedule.AllDay,
                    color = ArgbColor(0xFF2E7D32.toInt()),
                    availability = ShiftAvailability.FREE,
                    sortOrder = 0,
                )

            repository.observeTypes().test {
                assertThat(awaitItem()).isEmpty()
                repository.upsertAll(listOf(night, off))
                assertThat(awaitItem()).containsExactly(off, night).inOrder()

                repository.delete(off.id)
                assertThat(awaitItem()).containsExactly(night)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `exportToJson and importFromJson perform non-destructive merge and round-trip`() =
        runTest {
            val day =
                ShiftType(
                    id = ShiftTypeId("t-day"),
                    name = "Day",
                    shortCode = ShortCode("DAY"),
                    defaultSchedule = ShiftSchedule.Timed(MinutesOfDay(420), MinutesOfDay(1140)),
                    color = ArgbColor(0xFF1E88E5.toInt()),
                    availability = ShiftAvailability.FREE,
                    sortOrder = 0,
                )
            val off =
                ShiftType(
                    id = ShiftTypeId("t-off"),
                    name = "Off",
                    shortCode = ShortCode("OFF"),
                    defaultSchedule = ShiftSchedule.AllDay,
                    color = ArgbColor(0xFF2E7D32.toInt()),
                    availability = ShiftAvailability.FREE,
                    sortOrder = 1,
                )
            repository.upsertAll(listOf(day, off))
            val exported = repository.exportToJson()

            // Remove 'off' and add local-only 'call', plus mutate 'day'
            repository.delete(off.id)
            val localOnly =
                ShiftType(
                    id = ShiftTypeId("t-call"),
                    name = "On Call",
                    shortCode = ShortCode("CALL"),
                    defaultSchedule = ShiftSchedule.AllDay,
                    color = ArgbColor(0xFFEF6C00.toInt()),
                    availability = ShiftAvailability.BUSY,
                    sortOrder = 5,
                )
            repository.upsert(localOnly)
            repository.upsert(day.copy(name = "Day Old"))

            val summary = repository.importFromJson(exported)

            assertThat(summary).isEqualTo(ImportSummary(addedCount = 1, updatedCount = 1, totalCount = 3))
            assertThat(repository.getById(day.id)?.name).isEqualTo("Day")
            assertThat(repository.getById(off.id)).isEqualTo(off)
            assertThat(repository.getById(localOnly.id)).isEqualTo(localOnly)
        }

    @Test
    fun `importFromJson rejects malformed json and unsupported schemaVersion`() {
        runTest {
            assertThrows(IllegalArgumentException::class.java) {
                kotlinx.coroutines.runBlocking { repository.importFromJson("{not-json") }
            }
            assertThrows(IllegalArgumentException::class.java) {
                kotlinx.coroutines.runBlocking {
                    repository.importFromJson("""{"schemaVersion":99,"types":[]}""")
                }
            }
        }
    }
}
