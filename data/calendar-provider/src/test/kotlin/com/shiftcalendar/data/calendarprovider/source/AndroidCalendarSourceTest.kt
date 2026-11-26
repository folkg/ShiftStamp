package com.shiftcalendar.data.calendarprovider.source

import android.Manifest
import android.app.Application
import android.provider.CalendarContract
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.shiftcalendar.core.domain.model.CalendarAccountCategory
import com.shiftcalendar.core.domain.model.CalendarId
import com.shiftcalendar.core.domain.model.StoreError
import com.shiftcalendar.core.domain.model.StoreResult
import com.shiftcalendar.data.calendarprovider.FakeCalendarContentProvider
import com.shiftcalendar.data.calendarprovider.FakeCalendarRow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowContentResolver

@RunWith(RobolectricTestRunner::class)
class AndroidCalendarSourceTest {
    private lateinit var app: Application
    private lateinit var provider: FakeCalendarContentProvider

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        provider = Robolectric.buildContentProvider(FakeCalendarContentProvider::class.java).create().get()
        ShadowContentResolver.registerProviderInternal(CalendarContract.AUTHORITY, provider)
    }

    @Test
    fun `returns PermissionDenied when READ_CALENDAR is missing`() =
        runTest {
            val source = AndroidCalendarSource(app, StandardTestDispatcher(testScheduler))
            shadowOf(app).denyPermissions(Manifest.permission.READ_CALENDAR)

            val result = source.listCalendars()
            assertThat(result).isEqualTo(StoreResult.Failure(StoreError.PermissionDenied))
        }

    @Test
    fun `lists non-deleted calendars and marks contributor or higher as writable`() =
        runTest {
            shadowOf(app).grantPermissions(Manifest.permission.READ_CALENDAR)
            provider.calendars.addAll(
                listOf(
                    FakeCalendarRow(
                        1L,
                        "Shifts",
                        "user@gmail.com",
                        "com.google",
                        0xFF1E88E5.toInt(),
                        CalendarContract.Calendars.CAL_ACCESS_OWNER,
                    ),
                    FakeCalendarRow(
                        2L,
                        "Team",
                        "user@gmail.com",
                        "com.google",
                        0xFF00897B.toInt(),
                        CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR,
                    ),
                    FakeCalendarRow(
                        3L,
                        "Holidays",
                        "user@gmail.com",
                        "com.google",
                        0xFF8E24AA.toInt(),
                        CalendarContract.Calendars.CAL_ACCESS_READ,
                        syncEvents = 0,
                    ),
                    FakeCalendarRow(
                        4L,
                        "Deleted",
                        "user@gmail.com",
                        "com.google",
                        0xFF000000.toInt(),
                        CalendarContract.Calendars.CAL_ACCESS_OWNER,
                        deleted = 1,
                    ),
                ),
            )
            val source = AndroidCalendarSource(app, StandardTestDispatcher(testScheduler))
            val result = source.listCalendars() as StoreResult.Success

            assertThat(result.value).hasSize(3)
            val byId = result.value.associateBy { cal -> cal.id }
            assertThat(byId[CalendarId("1")]?.isWritable).isTrue()
            assertThat(byId[CalendarId("1")]?.isSynced).isTrue()
            assertThat(byId[CalendarId("2")]?.isWritable).isTrue()
            assertThat(byId[CalendarId("3")]?.isWritable).isFalse()
            assertThat(byId[CalendarId("3")]?.isSynced).isFalse()
            assertThat(byId[CalendarId("4")]).isNull()
        }

    @Test
    fun `classifies calendar categories and creates idempotent local calendar`() =
        runTest {
            shadowOf(app).grantPermissions(
                Manifest.permission.READ_CALENDAR,
                Manifest.permission.WRITE_CALENDAR,
            )
            provider.calendars.addAll(
                listOf(
                    FakeCalendarRow(
                        1L,
                        "Work Google",
                        "user@gmail.com",
                        "com.google",
                        0xFF1E88E5.toInt(),
                        CalendarContract.Calendars.CAL_ACCESS_OWNER,
                    ),
                    FakeCalendarRow(
                        2L,
                        "Work Outlook",
                        "user@company.com",
                        "com.microsoft.office.outlook.USER_ACCOUNT",
                        0xFF00897B.toInt(),
                        CalendarContract.Calendars.CAL_ACCESS_OWNER,
                    ),
                    FakeCalendarRow(
                        3L,
                        "CalDAV",
                        "me@fastmail.com",
                        "bitfire.at.davdroid",
                        0xFF8E24AA.toInt(),
                        CalendarContract.Calendars.CAL_ACCESS_OWNER,
                    ),
                ),
            )
            val source = AndroidCalendarSource(app, StandardTestDispatcher(testScheduler))
            val listed = (source.listCalendars() as StoreResult.Success).value.associateBy { cal -> cal.id }
            assertThat(listed[CalendarId("1")]?.category).isEqualTo(CalendarAccountCategory.GOOGLE)
            assertThat(listed[CalendarId("2")]?.category).isEqualTo(CalendarAccountCategory.OUTLOOK)
            assertThat(listed[CalendarId("3")]?.category).isEqualTo(CalendarAccountCategory.OTHER)

            val created = source.createLocalCalendar("Shifts") as StoreResult.Success
            assertThat(created.value.displayName).isEqualTo("Shifts")
            assertThat(created.value.category).isEqualTo(CalendarAccountCategory.LOCAL)
            assertThat(created.value.isWritable).isTrue()

            val second = source.createLocalCalendar("Shifts") as StoreResult.Success
            assertThat(second.value.id).isEqualTo(created.value.id)
            assertThat(provider.calendars.count { cal -> cal.displayName == "Shifts" }).isEqualTo(1)
        }
}
