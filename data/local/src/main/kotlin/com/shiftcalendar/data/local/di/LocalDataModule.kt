package com.shiftcalendar.data.local.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import com.shiftcalendar.core.domain.port.SettingsRepository
import com.shiftcalendar.core.domain.port.ShiftTypeRepository
import com.shiftcalendar.data.local.db.ShiftDatabase
import com.shiftcalendar.data.local.db.ShiftTypeDao
import com.shiftcalendar.data.local.repository.RoomShiftTypeRepository
import com.shiftcalendar.data.local.settings.DataStoreSettingsRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import javax.inject.Singleton

/** Hilt bindings for local Room and DataStore persistence. */
@Module
@InstallIn(SingletonComponent::class)
public abstract class LocalDataModule {
    @Binds
    @Singleton
    internal abstract fun bindShiftTypeRepository(impl: RoomShiftTypeRepository): ShiftTypeRepository

    @Binds
    @Singleton
    internal abstract fun bindSettingsRepository(impl: DataStoreSettingsRepository): SettingsRepository

    public companion object {
        private const val DATABASE_NAME = "shift_calendar.db"
        private const val SETTINGS_DATASTORE_NAME = "shift_calendar_settings"

        @Provides
        @Singleton
        internal fun provideShiftDatabase(
            @ApplicationContext context: Context,
        ): ShiftDatabase =
            Room
                .databaseBuilder(
                    context,
                    ShiftDatabase::class.java,
                    DATABASE_NAME,
                ).build()

        @Provides
        internal fun provideShiftTypeDao(database: ShiftDatabase): ShiftTypeDao = database.shiftTypeDao()

        @Provides
        @Singleton
        internal fun provideSettingsDataStore(
            @ApplicationContext context: Context,
        ): DataStore<Preferences> =
            PreferenceDataStoreFactory.create(
                produceFile = { context.preferencesDataStoreFile(SETTINGS_DATASTORE_NAME) },
            )

        @Provides
        @Singleton
        internal fun provideLocalJson(): Json =
            Json {
                ignoreUnknownKeys = true
                prettyPrint = true
                encodeDefaults = true
            }
    }
}
