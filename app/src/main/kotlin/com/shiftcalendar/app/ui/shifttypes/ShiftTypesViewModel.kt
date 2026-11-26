package com.shiftcalendar.app.ui.shifttypes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.shiftcalendar.core.domain.model.CalendarId
import com.shiftcalendar.core.domain.model.ShiftType
import com.shiftcalendar.core.domain.model.ShiftTypeId
import com.shiftcalendar.core.domain.model.StoreError
import com.shiftcalendar.core.domain.model.StoreResult
import com.shiftcalendar.core.domain.port.IdGenerator
import com.shiftcalendar.core.domain.port.SettingsRepository
import com.shiftcalendar.core.domain.port.ShiftTypeRepository
import com.shiftcalendar.core.domain.usecase.DeleteShiftTypeResult
import com.shiftcalendar.core.domain.usecase.DeleteShiftTypeUseCase
import com.shiftcalendar.core.domain.usecase.UpdateShiftTypeUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

@HiltViewModel
class ShiftTypesViewModel
    @Inject
    constructor(
        private val shiftTypeRepository: ShiftTypeRepository,
        private val settingsRepository: SettingsRepository,
        private val updateShiftTypeUseCase: UpdateShiftTypeUseCase,
        private val deleteShiftTypeUseCase: DeleteShiftTypeUseCase,
        private val idGenerator: IdGenerator,
        private val clock: Clock,
    ) : ViewModel() {
        private var targetCalendarId: CalendarId? = null
        private val mutableUiState = MutableStateFlow(ShiftTypesUiState())
        val uiState: StateFlow<ShiftTypesUiState> = mutableUiState.asStateFlow()

        init {
            combine(
                shiftTypeRepository.observeTypes(),
                settingsRepository.observeSettings(),
            ) { types, settings ->
                types to settings.targetCalendarId
            }.onEach { (types, calendarId) ->
                targetCalendarId = calendarId
                mutableUiState.update { current ->
                    current.copy(shiftTypes = types.toImmutableList())
                }
            }.launchIn(viewModelScope)
        }

        fun createType(draft: ShiftTypeDraft) {
            val nextSortOrder =
                (mutableUiState.value.shiftTypes.maxOfOrNull { type -> type.sortOrder } ?: -1) + 1
            val created =
                ShiftType(
                    id = ShiftTypeId(idGenerator.nextId()),
                    name = draft.name,
                    shortCode = draft.shortCode,
                    defaultSchedule = draft.schedule,
                    color = draft.color,
                    availability = draft.availability,
                    sortOrder = nextSortOrder,
                )
            viewModelScope.launch {
                shiftTypeRepository.upsert(created)
            }
        }

        fun updateType(
            existing: ShiftType,
            draft: ShiftTypeDraft,
        ) {
            val updated =
                existing.copy(
                    name = draft.name,
                    shortCode = draft.shortCode,
                    defaultSchedule = draft.schedule,
                    color = draft.color,
                    availability = draft.availability,
                )
            val today = LocalDate.now(clock)
            viewModelScope.launch {
                val result = updateShiftTypeUseCase(targetCalendarId, updated, today)
                if (result is StoreResult.Failure) {
                    mutableUiState.update { current ->
                        current.copy(errorMessage = formatStoreError(result.error))
                    }
                }
            }
        }

        fun moveType(
            index: Int,
            delta: Int,
        ) {
            val list = mutableUiState.value.shiftTypes.toMutableList()
            val targetIndex = index + delta
            if (index !in list.indices || targetIndex !in list.indices) return
            val moved = list.removeAt(index)
            list.add(targetIndex, moved)
            val reindexed =
                list.mapIndexed { newOrder, type ->
                    type.copy(sortOrder = newOrder)
                }
            viewModelScope.launch {
                shiftTypeRepository.upsertAll(reindexed)
            }
        }

        fun requestDelete(shiftType: ShiftType) {
            viewModelScope.launch {
                when (val result = deleteShiftTypeUseCase(targetCalendarId, shiftType.id)) {
                    DeleteShiftTypeResult.Deleted -> {
                        Unit
                    }

                    DeleteShiftTypeResult.InUse -> {
                        mutableUiState.update { current -> current.copy(deleteBlockedType = shiftType) }
                    }

                    is DeleteShiftTypeResult.Failed -> {
                        mutableUiState.update { current ->
                            current.copy(errorMessage = formatStoreError(result.error))
                        }
                    }
                }
            }
        }

        fun dismissDeleteBlocked() {
            mutableUiState.update { current -> current.copy(deleteBlockedType = null) }
        }

        fun dismissError() {
            mutableUiState.update { current -> current.copy(errorMessage = null) }
        }

        private fun formatStoreError(error: StoreError): String =
            when (error) {
                StoreError.PermissionDenied -> "Calendar permission is required to update future shifts."
                StoreError.TargetCalendarMissing -> "Target calendar is missing; local type updated only."
                is StoreError.ProviderFailure -> error.message
            }
    }
