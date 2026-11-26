package com.shiftcalendar.data.calendarprovider.color

import android.app.Application
import android.provider.CalendarContract
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.shiftcalendar.core.domain.model.ArgbColor
import com.shiftcalendar.data.calendarprovider.FakeCalendarContentProvider
import com.shiftcalendar.data.calendarprovider.FakeColorRow
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowContentResolver

@RunWith(RobolectricTestRunner::class)
class CalendarColorMatcherTest {
    private lateinit var provider: FakeCalendarContentProvider
    private val matcher = CalendarColorMatcher()

    @Before
    fun setUp() {
        provider = Robolectric.buildContentProvider(FakeCalendarContentProvider::class.java).create().get()
        ShadowContentResolver.registerProviderInternal(CalendarContract.AUTHORITY, provider)
    }

    @Test
    fun `selects exact match and nearest perceptual color key`() {
        val entries =
            listOf(
                ProviderColorEntry("1", 0xFF039BE5.toInt()), // Blue
                ProviderColorEntry("2", 0xFF33B679.toInt()), // Sage Green
                ProviderColorEntry("3", 0xFFD50000.toInt()), // Red
            )

        assertThat(matcher.selectNearestKey(ArgbColor(0xFF039BE5.toInt()), entries)).isEqualTo("1")
        assertThat(matcher.selectNearestKey(ArgbColor(0xFF2E7D32.toInt()), entries)).isEqualTo("2")
        assertThat(matcher.selectNearestKey(ArgbColor(0xFFC62828.toInt()), entries)).isEqualTo("3")
        assertThat(matcher.selectNearestKey(ArgbColor(0xFF000000.toInt()), emptyList())).isNull()
    }

    @Test
    fun `queries CalendarContract Colors for matching account`() {
        provider.colors.addAll(
            listOf(
                FakeColorRow(
                    "user@example.com",
                    "com.google",
                    CalendarContract.Colors.TYPE_EVENT,
                    "9",
                    0xFF3F51B5.toInt(),
                ),
                FakeColorRow(
                    "user@example.com",
                    "com.google",
                    CalendarContract.Colors.TYPE_EVENT,
                    "5",
                    0xFFF6BF26.toInt(),
                ),
            ),
        )
        val app = ApplicationProvider.getApplicationContext<Application>()
        val key =
            matcher.findNearestColorKey(
                contentResolver = app.contentResolver,
                accountName = "user@example.com",
                accountType = "com.google",
                targetColor = ArgbColor(0xFF5E35B1.toInt()),
            )
        assertThat(key).isEqualTo("9")
    }
}
