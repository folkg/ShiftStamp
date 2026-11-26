package com.shiftcalendar.data.calendarprovider.di

import com.shiftcalendar.core.domain.port.CalendarSource
import com.shiftcalendar.core.domain.port.ExternalEventSource
import com.shiftcalendar.core.domain.port.ShiftStore
import com.shiftcalendar.core.domain.port.StorageProviderInfo
import com.shiftcalendar.data.calendarprovider.source.AndroidCalendarSource
import com.shiftcalendar.data.calendarprovider.source.AndroidExternalEventSource
import com.shiftcalendar.data.calendarprovider.store.AndroidCalendarProviderShiftStore
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import javax.inject.Qualifier
import javax.inject.Singleton

@Retention(AnnotationRetention.BINARY)
@Qualifier
internal annotation class IoDispatcher

/** Hilt bindings wiring Android's native Calendar Provider backend to domain ports. */
@Module
@InstallIn(SingletonComponent::class)
public abstract class CalendarProviderModule {
    @Binds
    @Singleton
    internal abstract fun bindCalendarSource(impl: AndroidCalendarSource): CalendarSource

    @Binds
    @Singleton
    internal abstract fun bindExternalEventSource(impl: AndroidExternalEventSource): ExternalEventSource

    @Binds
    @Singleton
    internal abstract fun bindShiftStore(impl: AndroidCalendarProviderShiftStore): ShiftStore

    public companion object {
        @Provides
        @IoDispatcher
        internal fun provideIoDispatcher(): CoroutineDispatcher = Dispatchers.IO

        @Provides
        @Singleton
        internal fun provideStorageProviderInfo(): StorageProviderInfo =
            StorageProviderInfo(displayName = "Android Calendar Provider")
    }
}
