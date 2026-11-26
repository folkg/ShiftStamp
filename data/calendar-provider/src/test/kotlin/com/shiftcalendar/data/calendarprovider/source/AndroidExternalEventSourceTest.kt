package com.shiftcalendar.data.calendarprovider.source

import android.Manifest
import android.app.Application
import android.provider.CalendarContract
import androidx.test.core.app.ApplicationProvider
import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.shiftcalendar.core.domain.model.CalendarId
import com.shiftcalendar.core.domain.model.StoreError
import com.shiftcalendar.core.domain.model.StoreResult
import com.shiftcalendar.data.calendarprovider.FakeCalendarContentProvider
import com.shiftcalendar.data.calendarprovider.FakeEventRow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowContentResolver
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
class AndroidExternalEventSourceTest {
    private lateinit var app: Application
    private lateinit var provider: FakeCalendarContentProvider
    private val zoneId = ZoneId.of("America/Chicago")

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        provider = Robolectric.buildContentProvider(FakeCalendarContentProvider::class.java).create().get()
        ShadowContentResolver.registerProviderInternal(CalendarContract.AUTHORITY, provider)
        shadowOf(app).grantPermissions(Manifest.permission.READ_CALENDAR)
    }

    @Test
    fun `expands multi-day all-day events across spanned dates and excludes shift-tagged events`() =
        runTest {
            val from = LocalDate.of(2026, 11, 10)
            val to = LocalDate.of(2026, 11, 15)

            // Multi-day all-day conference spanning Nov 11..Nov 13 inclusive (DTEND is Nov 14 UTC midnight)
            provider.events.add(
                FakeEventRow(
                    id = 201L,
                    calendarId = 2L,
                    title = "Conference",
                    description = "Annual summit",
                    dtStart =
                        LocalDate
                            .of(2026, 11, 11)
                            .atStartOfDay(ZoneOffset.UTC)
                            .toInstant()
                            .toEpochMilli(),
                    dtEnd =
                        LocalDate
                            .of(2026, 11, 14)
                            .atStartOfDay(ZoneOffset.UTC)
                            .toInstant()
                            .toEpochMilli(),
                    allDay = 1,
                    eventTimezone = "UTC",
                    availability = CalendarContract.Events.AVAILABILITY_BUSY,
                    eventColorKey = null,
                    displayColor = 0xFF00897B.toInt(),
                ),
            )

            // Shift event on the same calendar -> MUST be excluded from overlay stream
            provider.events.add(
                FakeEventRow(
                    id = 202L,
                    calendarId = 2L,
                    title = "Day",
                    description = """[shiftcal:v1 {"uid":"u1","tid":"t1","cust":false,"avail":"FREE"}]""",
                    dtStart =
                        LocalDate
                            .of(2026, 11, 12)
                            .atStartOfDay(ZoneOffset.UTC)
                            .toInstant()
                            .toEpochMilli(),
                    dtEnd =
                        LocalDate
                            .of(2026, 11, 13)
                            .atStartOfDay(ZoneOffset.UTC)
                            .toInstant()
                            .toEpochMilli(),
                    allDay = 1,
                    eventTimezone = "UTC",
                    availability = CalendarContract.Events.AVAILABILITY_FREE,
                    eventColorKey = null,
                    displayColor = 0xFF1E88E5.toInt(),
                ),
            )

            val source = AndroidExternalEventSource(app, StandardTestDispatcher(testScheduler), zoneId)
            source.observeEvents(setOf(CalendarId("2")), from, to).test {
                val map = (awaitItem() as StoreResult.Success).value
                assertThat(map.keys).containsExactly(
                    LocalDate.of(2026, 11, 11),
                    LocalDate.of(2026, 11, 12),
                    LocalDate.of(2026, 11, 13),
                )
                assertThat(map[LocalDate.of(2026, 11, 12)]?.single()?.title).isEqualTo("Conference")
                cancelAndIgnoreRemainingEvents()
            }

            shadowOf(app).denyPermissions(Manifest.permission.READ_CALENDAR)
            source.observeEvents(setOf(CalendarId("2")), from, to).test {
                assertThat(awaitItem()).isEqualTo(StoreResult.Failure(StoreError.PermissionDenied))
                cancelAndIgnoreRemainingEvents()
            }
        }
}
