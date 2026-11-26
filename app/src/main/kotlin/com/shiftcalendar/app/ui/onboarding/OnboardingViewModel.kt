package com.shiftcalendar.app.ui.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.shiftcalendar.app.ui.shifttypes.ShiftTypeDraft
import com.shiftcalendar.core.domain.model.CalendarId
import com.shiftcalendar.core.domain.model.ShiftType
import com.shiftcalendar.core.domain.model.ShiftTypeId
import com.shiftcalendar.core.domain.model.StoreError
import com.shiftcalendar.core.domain.model.StoreResult
import com.shiftcalendar.core.domain.port.CalendarSource
import com.shiftcalendar.core.domain.port.IdGenerator
import com.shiftcalendar.core.domain.port.SettingsRepository
import com.shiftcalendar.core.domain.port.ShiftTypeRepository
import com.shiftcalendar.core.domain.usecase.StarterShiftTypes
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class OnboardingViewModel
    @Inject
    constructor(
        private val calendarSource: CalendarSource,
        private val settingsRepository: SettingsRepository,
        private val shiftTypeRepository: ShiftTypeRepository,
        private val idGenerator: IdGenerator,
    ) : ViewModel() {
        private val mutableUiState =
            MutableStateFlow(
                OnboardingUiState(
                    starterTypes = StarterShiftTypes.createDefaults(idGenerator).toImmutableList(),
                ),
            )
        val uiState: StateFlow<OnboardingUiState> = mutableUiState.asStateFlow()

        init {
            viewModelScope.launch {
                val existing = shiftTypeRepository.observeTypes().first()
                if (existing.isNotEmpty()) {
                    mutableUiState.update { current -> current.copy(starterTypes = existing.toImmutableList()) }
                }
            }
        }

        fun syncPermission(granted: Boolean) {
            val previousGranted = mutableUiState.value.hasCalendarPermission
            mutableUiState.update { current ->
                val nextStep =
                    if (granted && current.step == OnboardingStep.PERMISSION) {
                        OnboardingStep.TARGET_CALENDAR
                    } else {
                        current.step
                    }
                current.copy(hasCalendarPermission = granted, step = nextStep)
            }
            if (granted && (!previousGranted || mutableUiState.value.calendars.isEmpty())) {
                refreshCalendars()
            }
        }

        fun refreshCalendars() {
            mutableUiState.update { current -> current.copy(isLoadingCalendars = true, errorMessage = null) }
            viewModelScope.launch {
                when (val result = calendarSource.listCalendars()) {
                    is StoreResult.Success -> {
                        val all = result.value
                        val writable = all.filter { cal -> cal.isWritable }
                        mutableUiState.update { current ->
                            val preselected =
                                current.selectedTargetCalendarId?.takeIf { id ->
                                    all.any { cal -> cal.id == id }
                                } ?: writable
                                    .firstOrNull { cal ->
                                        cal.displayName.equals(PREFERRED_CALENDAR_NAME, ignoreCase = true)
                                    }?.id
                                    ?: writable.firstOrNull()?.id
                                    ?: all.firstOrNull()?.id
                            current.copy(
                                calendars = all.toImmutableList(),
                                selectedTargetCalendarId = preselected,
                                isLoadingCalendars = false,
                            )
                        }
                    }

                    is StoreResult.Failure -> {
                        val message =
                            when (result.error) {
                                StoreError.PermissionDenied -> "Calendar permission was denied."
                                StoreError.TargetCalendarMissing -> "No calendar selected."
                                is StoreError.ProviderFailure -> (result.error as StoreError.ProviderFailure).message
                            }
                        mutableUiState.update { current ->
                            current.copy(isLoadingCalendars = false, errorMessage = message)
                        }
                    }
                }
            }
        }

        fun selectTargetCalendar(calendarId: CalendarId) {
            mutableUiState.update { current -> current.copy(selectedTargetCalendarId = calendarId) }
        }

        fun createLocalCalendar() {
            mutableUiState.update { current -> current.copy(isCreatingLocalCalendar = true, errorMessage = null) }
            viewModelScope.launch {
                when (val result = calendarSource.createLocalCalendar()) {
                    is StoreResult.Success -> {
                        mutableUiState.update { current ->
                            current.copy(
                                selectedTargetCalendarId = result.value.id,
                                isCreatingLocalCalendar = false,
                            )
                        }
                        refreshCalendars()
                    }

                    is StoreResult.Failure -> {
                        val message =
                            when (result.error) {
                                StoreError.PermissionDenied -> "Calendar permission is required."
                                StoreError.TargetCalendarMissing -> "Unable to access local calendar."
                                is StoreError.ProviderFailure -> (result.error as StoreError.ProviderFailure).message
                            }
                        mutableUiState.update { current ->
                            current.copy(isCreatingLocalCalendar = false, errorMessage = message)
                        }
                    }
                }
            }
        }

        fun toggleOverlayCalendar(calendarId: CalendarId) {
            mutableUiState.update { current ->
                val updated =
                    if (calendarId in current.selectedOverlayCalendarIds) {
                        current.selectedOverlayCalendarIds - calendarId
                    } else {
                        current.selectedOverlayCalendarIds + calendarId
                    }
                current.copy(selectedOverlayCalendarIds = updated.toImmutableSet())
            }
        }

        fun goToStep(step: OnboardingStep) {
            mutableUiState.update { current -> current.copy(step = step) }
        }

        fun addStarterType(draft: ShiftTypeDraft) {
            mutableUiState.update { current ->
                val nextOrder = (current.starterTypes.maxOfOrNull { type -> type.sortOrder } ?: -1) + 1
                val created =
                    ShiftType(
                        id = ShiftTypeId(idGenerator.nextId()),
                        name = draft.name,
                        shortCode = draft.shortCode,
                        defaultSchedule = draft.schedule,
                        color = draft.color,
                        availability = draft.availability,
                        sortOrder = nextOrder,
                    )
                current.copy(starterTypes = (current.starterTypes + created).toImmutableList())
            }
        }

        fun updateStarterType(
            existing: ShiftType,
            draft: ShiftTypeDraft,
        ) {
            mutableUiState.update { current ->
                val updatedList =
                    current.starterTypes.map { type ->
                        if (type.id == existing.id) {
                            type.copy(
                                name = draft.name,
                                shortCode = draft.shortCode,
                                defaultSchedule = draft.schedule,
                                color = draft.color,
                                availability = draft.availability,
                            )
                        } else {
                            type
                        }
                    }
                current.copy(starterTypes = updatedList.toImmutableList())
            }
        }

        fun removeStarterType(typeId: ShiftTypeId) {
            mutableUiState.update { current ->
                current.copy(
                    starterTypes = current.starterTypes.filterNot { type -> type.id == typeId }.toImmutableList(),
                )
            }
        }

        fun finishOnboarding(onCompleted: () -> Unit) {
            val state = mutableUiState.value
            val targetId = state.selectedTargetCalendarId ?: return
            val targetCal = state.calendars.firstOrNull { cal -> cal.id == targetId }
            val overlayIdentities =
                state.calendars
                    .filter { cal -> cal.id in state.selectedOverlayCalendarIds }
                    .map { cal -> cal.identity }
                    .toSet()
            viewModelScope.launch {
                settingsRepository.setTargetCalendarId(targetId)
                settingsRepository.setTargetCalendarIdentity(targetCal?.identity)
                settingsRepository.setOverlayCalendarIds(state.selectedOverlayCalendarIds)
                settingsRepository.setOverlayCalendarIdentities(overlayIdentities)
                val reindexed =
                    state.starterTypes.mapIndexed { idx, type -> type.copy(sortOrder = idx) }
                shiftTypeRepository.upsertAll(reindexed)
                settingsRepository.setOnboardingCompleted(true)
                onCompleted()
            }
        }

        private companion object {
            const val PREFERRED_CALENDAR_NAME = "Shifts"
        }
    }
