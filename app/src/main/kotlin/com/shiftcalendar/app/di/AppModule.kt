package com.shiftcalendar.app.di

import com.shiftcalendar.core.domain.port.CalendarSource
import com.shiftcalendar.core.domain.port.IdGenerator
import com.shiftcalendar.core.domain.port.SettingsRepository
import com.shiftcalendar.core.domain.port.ShiftStore
import com.shiftcalendar.core.domain.port.ShiftTypeRepository
import com.shiftcalendar.core.domain.port.UuidIdGenerator
import com.shiftcalendar.core.domain.usecase.AssignShiftsUseCase
import com.shiftcalendar.core.domain.usecase.CopyPreviousMonthUseCase
import com.shiftcalendar.core.domain.usecase.DeleteShiftTypeUseCase
import com.shiftcalendar.core.domain.usecase.ReconcileShiftTypesUseCase
import com.shiftcalendar.core.domain.usecase.RestoreCalendarSelectionUseCase
import com.shiftcalendar.core.domain.usecase.UpdateShiftTypeUseCase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import java.time.Clock
import java.time.ZoneId
import javax.inject.Qualifier
import javax.inject.Singleton

@Retention(AnnotationRetention.BINARY)
@Qualifier
annotation class AppIoDispatcher

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides
    @Singleton
    fun provideIdGenerator(): IdGenerator = UuidIdGenerator

    @Provides
    @Singleton
    fun provideClock(): Clock = Clock.systemDefaultZone()

    @Provides
    fun provideZoneId(): ZoneId = ZoneId.systemDefault()

    @Provides
    @AppIoDispatcher
    fun provideAppIoDispatcher(): CoroutineDispatcher = Dispatchers.IO

    @Provides
    fun provideAssignShiftsUseCase(
        shiftStore: ShiftStore,
        idGenerator: IdGenerator,
    ): AssignShiftsUseCase = AssignShiftsUseCase(shiftStore = shiftStore, idGenerator = idGenerator)

    @Provides
    fun provideUpdateShiftTypeUseCase(
        shiftTypeRepository: ShiftTypeRepository,
        shiftStore: ShiftStore,
    ): UpdateShiftTypeUseCase =
        UpdateShiftTypeUseCase(
            shiftTypeRepository = shiftTypeRepository,
            shiftStore = shiftStore,
        )

    @Provides
    fun provideDeleteShiftTypeUseCase(
        shiftTypeRepository: ShiftTypeRepository,
        shiftStore: ShiftStore,
    ): DeleteShiftTypeUseCase =
        DeleteShiftTypeUseCase(
            shiftTypeRepository = shiftTypeRepository,
            shiftStore = shiftStore,
        )

    @Provides
    fun provideCopyPreviousMonthUseCase(
        shiftStore: ShiftStore,
        idGenerator: IdGenerator,
    ): CopyPreviousMonthUseCase = CopyPreviousMonthUseCase(shiftStore = shiftStore, idGenerator = idGenerator)

    @Provides
    fun provideReconcileShiftTypesUseCase(shiftTypeRepository: ShiftTypeRepository): ReconcileShiftTypesUseCase =
        ReconcileShiftTypesUseCase(shiftTypeRepository = shiftTypeRepository)

    @Provides
    fun provideRestoreCalendarSelectionUseCase(
        calendarSource: CalendarSource,
        settingsRepository: SettingsRepository,
    ): RestoreCalendarSelectionUseCase =
        RestoreCalendarSelectionUseCase(
            calendarSource = calendarSource,
            settingsRepository = settingsRepository,
        )
}
