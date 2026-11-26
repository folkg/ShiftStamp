package com.shiftcalendar.core.domain.usecase

import com.shiftcalendar.core.domain.model.CalendarDescriptor
import com.shiftcalendar.core.domain.model.CalendarIdentity
import com.shiftcalendar.core.domain.model.StoreResult
import com.shiftcalendar.core.domain.model.UserSettings
import com.shiftcalendar.core.domain.port.CalendarSource
import com.shiftcalendar.core.domain.port.SettingsRepository
import kotlinx.coroutines.flow.first

/**
 * Re-binds persisted target and overlay calendars by portable [CalendarIdentity]
 * when numeric provider IDs change after an Auto Backup restore onto another device.
 */
public class RestoreCalendarSelectionUseCase(
    private val calendarSource: CalendarSource,
    private val settingsRepository: SettingsRepository,
) {
    /** Attempts to reconcile persisted calendar identities with the current device's calendars. */
    public suspend operator fun invoke() {
        val settings = settingsRepository.observeSettings().first()
        if (!settings.onboardingCompleted) return
        val hasAnyIdentity =
            settings.targetCalendarIdentity != null || settings.overlayCalendarIdentities.isNotEmpty()
        if (!hasAnyIdentity) return

        val calendars = (calendarSource.listCalendars() as? StoreResult.Success)?.value ?: return
        restoreTarget(settings, calendars)
        restoreOverlays(settings, calendars)
    }

    private suspend fun restoreTarget(
        settings: UserSettings,
        calendars: List<CalendarDescriptor>,
    ) {
        val savedIdentity = settings.targetCalendarIdentity ?: return
        val currentMatch = calendars.firstOrNull { cal -> cal.id == settings.targetCalendarId }
        val isStillValid =
            currentMatch != null &&
                currentMatch.isWritable &&
                identityMatches(currentMatch.identity, savedIdentity)
        if (isStillValid) return

        val rebound =
            calendars.firstOrNull { cal ->
                cal.isWritable && identityMatches(cal.identity, savedIdentity)
            } ?: return
        if (rebound.id != settings.targetCalendarId) {
            settingsRepository.setTargetCalendarId(rebound.id)
        }
    }

    private suspend fun restoreOverlays(
        settings: UserSettings,
        calendars: List<CalendarDescriptor>,
    ) {
        if (settings.overlayCalendarIdentities.isEmpty()) return
        val matchingCurrent =
            calendars.count { cal -> cal.id in settings.overlayCalendarIds }
        val needsRebind =
            settings.overlayCalendarIds.isEmpty() ||
                matchingCurrent < settings.overlayCalendarIdentities.size
        if (!needsRebind) return

        val resolvedIds =
            calendars
                .filter { cal ->
                    settings.overlayCalendarIdentities.any { saved -> identityMatches(cal.identity, saved) }
                }.map { cal -> cal.id }
                .toSet()
        if (resolvedIds.isNotEmpty() && resolvedIds != settings.overlayCalendarIds) {
            settingsRepository.setOverlayCalendarIds(resolvedIds)
        }
    }

    private fun identityMatches(
        a: CalendarIdentity,
        b: CalendarIdentity,
    ): Boolean =
        a.category == b.category &&
            a.displayName.equals(b.displayName, ignoreCase = true) &&
            a.accountLabel.equals(b.accountLabel, ignoreCase = true)
}
