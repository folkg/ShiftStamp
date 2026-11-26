package com.shiftcalendar.data.calendarprovider.source

import android.database.ContentObserver
import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class CalendarContentObserverTest {
    @Test
    fun `emits initial signal without crashing when register throws SecurityException`() =
        runTest {
            var unregisterCalls = 0
            observeCalendarChanges(
                debounceMs = 150L,
                register = { throw SecurityException("Permission Denial") },
                unregister = { unregisterCalls++ },
            ).test {
                assertThat(awaitItem()).isEqualTo(Unit)
                cancelAndIgnoreRemainingEvents()
            }
            assertThat(unregisterCalls).isEqualTo(0)
        }

    @Test
    fun `emits change signal after debounce and unregisters observer on cancel`() =
        runTest {
            var capturedObserver: ContentObserver? = null
            var unregisterCalls = 0
            observeCalendarChanges(
                debounceMs = 150L,
                register = { observer -> capturedObserver = observer },
                unregister = { unregisterCalls++ },
            ).test {
                assertThat(awaitItem()).isEqualTo(Unit)
                capturedObserver?.onChange(false)
                testScheduler.advanceTimeBy(150L)
                testScheduler.runCurrent()
                assertThat(awaitItem()).isEqualTo(Unit)
                cancelAndIgnoreRemainingEvents()
            }
            assertThat(unregisterCalls).isEqualTo(1)
        }
}
