package com.shiftcalendar.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.shiftcalendar.core.domain.port.SettingsRepository
import com.shiftcalendar.core.domain.usecase.RestoreCalendarSelectionUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface AppStartDestination {
    data object Loading : AppStartDestination

    data object Onboarding : AppStartDestination

    data object Home : AppStartDestination
}

@HiltViewModel
class MainViewModel
    @Inject
    constructor(
        settingsRepository: SettingsRepository,
        restoreCalendarSelection: RestoreCalendarSelectionUseCase,
    ) : ViewModel() {
        init {
            viewModelScope.launch {
                restoreCalendarSelection()
            }
        }

        val startDestination: StateFlow<AppStartDestination> =
            settingsRepository
                .observeSettings()
                .map { settings ->
                    if (settings.onboardingCompleted && settings.targetCalendarId != null) {
                        AppStartDestination.Home
                    } else {
                        AppStartDestination.Onboarding
                    }
                }.stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                    initialValue = AppStartDestination.Loading,
                )

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
