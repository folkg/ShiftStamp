package com.shiftcalendar.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.shiftcalendar.app.di.AppIoDispatcher
import com.shiftcalendar.core.domain.model.CalendarDescriptor
import com.shiftcalendar.core.domain.model.CalendarId
import com.shiftcalendar.core.domain.model.StoreError
import com.shiftcalendar.core.domain.model.StoreResult
import com.shiftcalendar.core.domain.model.WeekStartPreference
import com.shiftcalendar.core.domain.port.CalendarSource
import com.shiftcalendar.core.domain.port.SettingsRepository
import com.shiftcalendar.core.domain.port.ShiftTypeRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel
    @Inject
    constructor(
        private val settingsRepository: SettingsRepository,
        private val calendarSource: CalendarSource,
        private val shiftTypeRepository: ShiftTypeRepository,
        @param:AppIoDispatcher private val ioDispatcher: CoroutineDispatcher,
    ) : ViewModel() {
        private var messageSeq = 0L
        private val mutableUiState = MutableStateFlow(SettingsUiState())
        val uiState: StateFlow<SettingsUiState> = mutableUiState.asStateFlow()

        init {
            settingsRepository
                .observeSettings()
                .onEach { settings ->
                    mutableUiState.update { current ->
                        current.copy(
                            targetCalendarId = settings.targetCalendarId,
                            overlayCalendarIds = settings.overlayCalendarIds.toImmutableSet(),
                            weekStart = settings.weekStart,
                            targetCalendarSummary =
                                formatTargetSummary(
                                    settings.targetCalendarId,
                                    current.availableCalendars,
                                ),
                            isTargetCalendarReadOnly =
                                isTargetReadOnly(
                                    settings.targetCalendarId,
                                    current.availableCalendars,
                                ),
                            overlaySummary =
                                formatOverlaySummary(
                                    settings.overlayCalendarIds,
                                    current.availableCalendars,
                                ),
                        )
                    }
                }.launchIn(viewModelScope)
            refreshCalendars()
        }

        fun refreshCalendars() {
            mutableUiState.update { current -> current.copy(isLoadingCalendars = true) }
            viewModelScope.launch {
                when (val result = calendarSource.listCalendars()) {
                    is StoreResult.Success -> {
                        val list = result.value.toImmutableList()
                        mutableUiState.update { current ->
                            current.copy(
                                availableCalendars = list,
                                isLoadingCalendars = false,
                                targetCalendarSummary = formatTargetSummary(current.targetCalendarId, list),
                                isTargetCalendarReadOnly = isTargetReadOnly(current.targetCalendarId, list),
                                overlaySummary = formatOverlaySummary(current.overlayCalendarIds, list),
                            )
                        }
                    }

                    is StoreResult.Failure -> {
                        mutableUiState.update { current -> current.copy(isLoadingCalendars = false) }
                        if (result.error == StoreError.PermissionDenied) {
                            emitStatus("Grant Calendar permission to list device calendars.")
                        }
                    }
                }
            }
        }

        fun selectTargetCalendar(calendarId: CalendarId) {
            val match = mutableUiState.value.availableCalendars.firstOrNull { cal -> cal.id == calendarId }
            viewModelScope.launch {
                settingsRepository.setTargetCalendarId(calendarId)
                match?.let { cal -> settingsRepository.setTargetCalendarIdentity(cal.identity) }
            }
        }

        fun createLocalCalendar() {
            mutableUiState.update { current -> current.copy(isCreatingLocalCalendar = true) }
            viewModelScope.launch {
                when (val result = calendarSource.createLocalCalendar()) {
                    is StoreResult.Success -> {
                        settingsRepository.setTargetCalendarId(result.value.id)
                        settingsRepository.setTargetCalendarIdentity(result.value.identity)
                        mutableUiState.update { current -> current.copy(isCreatingLocalCalendar = false) }
                        refreshCalendars()
                        emitStatus("Local 'Shifts' calendar ready.")
                    }

                    is StoreResult.Failure -> {
                        mutableUiState.update { current -> current.copy(isCreatingLocalCalendar = false) }
                        val msg =
                            if (result.error == StoreError.PermissionDenied) {
                                "Grant Calendar permission to create a local calendar."
                            } else {
                                "Could not create local calendar."
                            }
                        emitStatus(msg)
                    }
                }
            }
        }

        fun toggleOverlayCalendar(calendarId: CalendarId) {
            val state = mutableUiState.value
            val currentOverlays = state.overlayCalendarIds
            val updated =
                if (calendarId in currentOverlays) {
                    currentOverlays - calendarId
                } else {
                    currentOverlays + calendarId
                }
            val identities =
                state.availableCalendars
                    .filter { cal -> cal.id in updated }
                    .map { cal -> cal.identity }
                    .toSet()
            viewModelScope.launch {
                settingsRepository.setOverlayCalendarIds(updated)
                if (identities.isNotEmpty() || updated.isEmpty()) {
                    settingsRepository.setOverlayCalendarIdentities(identities)
                }
            }
        }

        fun setWeekStart(preference: WeekStartPreference) {
            viewModelScope.launch {
                settingsRepository.setWeekStart(preference)
            }
        }

        fun exportShiftTypes(openOutputStream: () -> OutputStream?) {
            viewModelScope.launch {
                try {
                    val json = shiftTypeRepository.exportToJson()
                    withContext(ioDispatcher) {
                        val stream = openOutputStream() ?: throw IOException("Unable to open destination file")
                        stream.bufferedWriter(Charsets.UTF_8).use { writer ->
                            writer.write(json)
                        }
                    }
                    emitStatus("Shift types backup saved.")
                } catch (_: IOException) {
                    emitStatus("Failed to save backup file.")
                } catch (_: SecurityException) {
                    emitStatus("Permission denied writing backup file.")
                }
            }
        }

        fun importShiftTypes(openInputStream: () -> InputStream?) {
            viewModelScope.launch {
                try {
                    val json =
                        withContext(ioDispatcher) {
                            val stream = openInputStream() ?: throw IOException("Unable to open backup file")
                            stream.bufferedReader(Charsets.UTF_8).use { reader -> reader.readText() }
                        }
                    val summary = shiftTypeRepository.importFromJson(json)
                    emitStatus(
                        "Restored ${summary.addedCount} added, ${summary.updatedCount} updated " +
                            "(${summary.totalCount} total).",
                    )
                } catch (exception: IllegalArgumentException) {
                    emitStatus(exception.message ?: "Invalid shift types backup file.")
                } catch (_: IOException) {
                    emitStatus("Failed to read backup file.")
                } catch (_: SecurityException) {
                    emitStatus("Permission denied reading backup file.")
                }
            }
        }

        fun dismissStatus() {
            mutableUiState.update { current -> current.copy(statusMessage = null) }
        }

        private fun emitStatus(text: String) {
            mutableUiState.update { current ->
                current.copy(statusMessage = SettingsStatusMessage(id = ++messageSeq, text = text))
            }
        }

        private fun formatTargetSummary(
            targetId: CalendarId?,
            calendars: List<CalendarDescriptor>,
        ): String {
            if (targetId == null) return "Not selected"
            val match = calendars.firstOrNull { cal -> cal.id == targetId }
            return if (match != null) "${match.displayName} (${match.accountLabel})" else "Calendar #${targetId.value}"
        }

        private fun isTargetReadOnly(
            targetId: CalendarId?,
            calendars: List<CalendarDescriptor>,
        ): Boolean = targetId != null && calendars.firstOrNull { cal -> cal.id == targetId }?.isWritable == false

        private fun formatOverlaySummary(
            overlayIds: Set<CalendarId>,
            calendars: List<CalendarDescriptor>,
        ): String {
            if (overlayIds.isEmpty()) return "None"
            val names =
                calendars
                    .filter { cal -> cal.id in overlayIds }
                    .map { cal -> cal.displayName }
            return if (names.isEmpty()) "${overlayIds.size} selected" else names.joinToString(", ")
        }
    }
