package com.shiftcalendar.data.calendarprovider.store

import android.Manifest
import android.app.Application
import android.provider.CalendarContract
import androidx.test.core.app.ApplicationProvider
import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.shiftcalendar.core.domain.model.ArgbColor
import com.shiftcalendar.core.domain.model.CalendarId
import com.shiftcalendar.core.domain.model.MinutesOfDay
import com.shiftcalendar.core.domain.model.ShiftAssignment
import com.shiftcalendar.core.domain.model.ShiftAvailability
import com.shiftcalendar.core.domain.model.ShiftId
import com.shiftcalendar.core.domain.model.ShiftSchedule
import com.shiftcalendar.core.domain.model.ShiftTypeId
import com.shiftcalendar.core.domain.model.ShiftTypeSnapshot
import com.shiftcalendar.core.domain.model.ShortCode
import com.shiftcalendar.core.domain.model.StoreError
import com.shiftcalendar.core.domain.model.StoreResult
import com.shiftcalendar.core.domain.port.ShiftWriteRequest
import com.shiftcalendar.data.calendarprovider.FakeCalendarContentProvider
import com.shiftcalendar.data.calendarprovider.FakeCalendarRow
import com.shiftcalendar.data.calendarprovider.FakeColorRow
import com.shiftcalendar.data.calendarprovider.FakeEventRow
import com.shiftcalendar.data.calendarprovider.color.CalendarColorMatcher
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowContentResolver
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
class AndroidCalendarProviderShiftStoreTest {
    private lateinit var app: Application
    private lateinit var provider: FakeCalendarContentProvider
    private val zoneId = ZoneId.of("America/New_York")
    private val calendarId = CalendarId("1")

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        provider = Robolectric.buildContentProvider(FakeCalendarContentProvider::class.java).create().get()
        ShadowContentResolver.registerProviderInternal(CalendarContract.AUTHORITY, provider)
        shadowOf(app).grantPermissions(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
        provider.calendars.add(
            FakeCalendarRow(
                id = 1L,
                displayName = "Shifts",
                accountName = "worker@example.com",
                accountType = "com.google",
                color = 0xFF1E88E5.toInt(),
                accessLevel = CalendarContract.Calendars.CAL_ACCESS_OWNER,
            ),
        )
        provider.colors.add(
            FakeColorRow(
                accountName = "worker@example.com",
                accountType = "com.google",
                colorType = CalendarContract.Colors.TYPE_EVENT,
                colorKey = "7",
                color = 0xFF1E88E5.toInt(),
            ),
        )
    }

    @Test
    fun `writes UTC all-day, DST overnight timed, Free-Busy, and colorKey accurately`() =
        runTest {
            val store =
                AndroidCalendarProviderShiftStore(
                    app,
                    CalendarColorMatcher(),
                    StandardTestDispatcher(testScheduler),
                    zoneId,
                )
            val allDayDate = LocalDate.of(2026, 7, 10)
            val dstOvernightDate = LocalDate.of(2026, 3, 7)

            val allDayShift =
                ShiftAssignment(
                    id = ShiftId("s-allday"),
                    date = allDayDate,
                    typeId = ShiftTypeId("t-off"),
                    schedule = ShiftSchedule.AllDay,
                    availability = ShiftAvailability.FREE,
                    typeSnapshot =
                        ShiftTypeSnapshot(
                            ShiftTypeId("t-off"),
                            "Off",
                            ShortCode("OFF"),
                            ArgbColor(0xFF1E88E5.toInt()),
                            ShiftAvailability.FREE,
                        ),
                )
            val nightShift =
                ShiftAssignment(
                    id = ShiftId("s-night"),
                    date = dstOvernightDate,
                    typeId = ShiftTypeId("t-night"),
                    schedule = ShiftSchedule.Timed(MinutesOfDay(19 * 60), MinutesOfDay(7 * 60)),
                    availability = ShiftAvailability.BUSY,
                    note = "Charge nurse",
                    typeSnapshot =
                        ShiftTypeSnapshot(
                            ShiftTypeId("t-night"),
                            "Night",
                            ShortCode("N"),
                            ArgbColor(0xFF1E88E5.toInt()),
                            ShiftAvailability.BUSY,
                        ),
                )

            assertThat(
                store.upsertAll(
                    calendarId,
                    listOf(ShiftWriteRequest(allDayShift, "Off"), ShiftWriteRequest(nightShift, "Night")),
                ),
            ).isEqualTo(StoreResult.Success(Unit))

            val rawAllDay = provider.events.first { row -> row.title == "Off" }
            assertThat(rawAllDay.allDay).isEqualTo(1)
            assertThat(rawAllDay.eventTimezone).isEqualTo("UTC")
            assertThat(rawAllDay.dtStart).isEqualTo(allDayDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
            assertThat(
                rawAllDay.dtEnd,
            ).isEqualTo(
                allDayDate
                    .plusDays(1)
                    .atStartOfDay(ZoneOffset.UTC)
                    .toInstant()
                    .toEpochMilli(),
            )
            assertThat(rawAllDay.availability).isEqualTo(CalendarContract.Events.AVAILABILITY_FREE)
            assertThat(rawAllDay.eventColorKey).isEqualTo("7")

            val rawNight = provider.events.first { row -> row.title == "Night" }
            assertThat(rawNight.allDay).isEqualTo(0)
            assertThat(rawNight.eventTimezone).isEqualTo("America/New_York")
            assertThat(
                rawNight.dtStart,
            ).isEqualTo(ZonedDateTime.of(2026, 3, 7, 19, 0, 0, 0, zoneId).toInstant().toEpochMilli())
            assertThat(
                rawNight.dtEnd,
            ).isEqualTo(ZonedDateTime.of(2026, 3, 8, 7, 0, 0, 0, zoneId).toInstant().toEpochMilli())
            assertThat(rawNight.availability).isEqualTo(CalendarContract.Events.AVAILABILITY_BUSY)
            assertThat(rawNight.description).contains("Charge nurse\n---\n[shiftcal:v1 ")
        }

    @Test
    fun `ignores foreign events, enforces one-shift-per-day, and filters deleted rows`() =
        runTest {
            val date = LocalDate.of(2026, 11, 15)
            // Foreign event and soft-deleted shift on the same calendar
            provider.events.add(
                FakeEventRow(
                    id = 10L,
                    calendarId = 1L,
                    title = "Foreign Birthday",
                    description = "Mom's birthday",
                    dtStart = date.atStartOfDay(zoneId).toInstant().toEpochMilli(),
                    dtEnd =
                        date
                            .plusDays(1)
                            .atStartOfDay(zoneId)
                            .toInstant()
                            .toEpochMilli(),
                    allDay = 1,
                    eventTimezone = "UTC",
                    availability = CalendarContract.Events.AVAILABILITY_FREE,
                    eventColorKey = null,
                    displayColor = 0,
                    deleted = 0,
                ),
            )
            provider.events.add(
                FakeEventRow(
                    id = 11L,
                    calendarId = 1L,
                    title = "Deleted Shift",
                    description = """[shiftcal:v1 {"uid":"deleted-1","tid":"t1","cust":false,"avail":"FREE"}]""",
                    dtStart = date.atStartOfDay(zoneId).toInstant().toEpochMilli(),
                    dtEnd =
                        date
                            .plusDays(1)
                            .atStartOfDay(zoneId)
                            .toInstant()
                            .toEpochMilli(),
                    allDay = 1,
                    eventTimezone = "UTC",
                    availability = CalendarContract.Events.AVAILABILITY_FREE,
                    eventColorKey = null,
                    displayColor = 0,
                    deleted = 1,
                ),
            )

            val store =
                AndroidCalendarProviderShiftStore(
                    app,
                    CalendarColorMatcher(),
                    StandardTestDispatcher(testScheduler),
                    zoneId,
                )
            val first =
                ShiftAssignment(
                    id = ShiftId("s1"),
                    date = date,
                    typeId = ShiftTypeId("t-day"),
                    schedule = ShiftSchedule.Timed(MinutesOfDay(420), MinutesOfDay(1140)),
                    availability = ShiftAvailability.FREE,
                )
            store.upsert(calendarId, first, "Day")

            // Replace on the same date with a new ShiftId -> only 1 shift row exists and foreign event untouched
            val replacement = first.copy(id = ShiftId("s2"), typeId = ShiftTypeId("t-night"))
            store.upsert(calendarId, replacement, "Night")

            store.observeRange(calendarId, date.minusDays(1), date.plusDays(1)).test {
                val map = (awaitItem() as StoreResult.Success).value
                assertThat(map.keys).containsExactly(date)
                assertThat(map[date]?.typeId).isEqualTo(ShiftTypeId("t-night"))
                cancelAndIgnoreRemainingEvents()
            }
            assertThat(provider.events.any { row -> row.id == 10L && row.title == "Foreign Birthday" }).isTrue()
            assertThat(provider.events.count { row -> row.calendarId == 1L && row.deleted == 0 }).isEqualTo(2)
        }

    @Test
    fun `chunks applyBatch at 100 operations and surfaces PermissionDenied and TargetCalendarMissing`() =
        runTest {
            val store =
                AndroidCalendarProviderShiftStore(
                    app,
                    CalendarColorMatcher(),
                    StandardTestDispatcher(testScheduler),
                    zoneId,
                )
            val startDate = LocalDate.of(2026, 1, 1)
            val requests =
                (0 until 125).map { offset ->
                    val assignment =
                        ShiftAssignment(
                            id = ShiftId("batch-$offset"),
                            date = startDate.plusDays(offset.toLong()),
                            typeId = ShiftTypeId("t-off"),
                            schedule = ShiftSchedule.AllDay,
                            availability = ShiftAvailability.FREE,
                        )
                    ShiftWriteRequest(assignment, "Off")
                }

            assertThat(store.upsertAll(calendarId, requests)).isEqualTo(StoreResult.Success(Unit))
            assertThat(provider.recordedBatchSizes).containsExactly(100, 25).inOrder()

            assertThat(store.getNextUpcomingShift(CalendarId("999"), Instant.EPOCH, zoneId))
                .isEqualTo(StoreResult.Failure(StoreError.TargetCalendarMissing))

            shadowOf(app).denyPermissions(Manifest.permission.WRITE_CALENDAR)
            assertThat(store.deleteByIds(calendarId, listOf(ShiftId("batch-0"))))
                .isEqualTo(StoreResult.Failure(StoreError.PermissionDenied))
        }
}
