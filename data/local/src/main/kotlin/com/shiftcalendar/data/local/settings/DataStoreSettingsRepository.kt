package com.shiftcalendar.data.local.settings

import androidx.datastore.core.DataStore
import androidx.datastore.core.IOException
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.shiftcalendar.core.domain.model.CalendarAccountCategory
import com.shiftcalendar.core.domain.model.CalendarId
import com.shiftcalendar.core.domain.model.CalendarIdentity
import com.shiftcalendar.core.domain.model.UserSettings
import com.shiftcalendar.core.domain.model.WeekStartPreference
import com.shiftcalendar.core.domain.port.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import javax.inject.Inject

@Serializable
internal data class CalendarIdentityDto(
    val displayName: String,
    val accountLabel: String,
    val category: String,
)

internal class DataStoreSettingsRepository
    @Inject
    constructor(
        private val dataStore: DataStore<Preferences>,
    ) : SettingsRepository {
        override fun observeSettings(): Flow<UserSettings> =
            dataStore.data
                .catch { throwable ->
                    if (throwable is IOException) {
                        emit(emptyPreferences())
                    } else {
                        throw throwable
                    }
                }.map(::mapPreferencesToSettings)

        private fun mapPreferencesToSettings(prefs: Preferences): UserSettings {
            val target = prefs[KEY_TARGET_CALENDAR_ID]?.let(::CalendarId)
            val overlays = prefs[KEY_OVERLAY_CALENDAR_IDS].orEmpty().map(::CalendarId).toSet()
            val weekStartName = prefs[KEY_WEEK_START]
            val weekStart =
                WeekStartPreference.entries.firstOrNull { entry -> entry.name == weekStartName }
                    ?: WeekStartPreference.SYSTEM
            val onboarded = prefs[KEY_ONBOARDING_COMPLETED] ?: false
            val targetIdentity = prefs[KEY_TARGET_CALENDAR_IDENTITY]?.let(::decodeIdentity)
            val overlayIdentities =
                prefs[KEY_OVERLAY_CALENDAR_IDENTITIES]
                    .orEmpty()
                    .mapNotNull(::decodeIdentity)
                    .toSet()
            return UserSettings(
                targetCalendarId = target,
                overlayCalendarIds = overlays,
                weekStart = weekStart,
                onboardingCompleted = onboarded,
                targetCalendarIdentity = targetIdentity,
                overlayCalendarIdentities = overlayIdentities,
            )
        }

        override suspend fun setTargetCalendarId(calendarId: CalendarId?) {
            dataStore.edit { prefs ->
                if (calendarId == null) {
                    prefs.remove(KEY_TARGET_CALENDAR_ID)
                } else {
                    prefs[KEY_TARGET_CALENDAR_ID] = calendarId.value
                }
            }
        }

        override suspend fun setTargetCalendarIdentity(identity: CalendarIdentity?) {
            dataStore.edit { prefs ->
                if (identity == null) {
                    prefs.remove(KEY_TARGET_CALENDAR_IDENTITY)
                } else {
                    prefs[KEY_TARGET_CALENDAR_IDENTITY] = encodeIdentity(identity)
                }
            }
        }

        override suspend fun setOverlayCalendarIds(calendarIds: Set<CalendarId>) {
            dataStore.edit { prefs ->
                prefs[KEY_OVERLAY_CALENDAR_IDS] = calendarIds.map { id -> id.value }.toSet()
            }
        }

        override suspend fun setOverlayCalendarIdentities(identities: Set<CalendarIdentity>) {
            dataStore.edit { prefs ->
                prefs[KEY_OVERLAY_CALENDAR_IDENTITIES] = identities.map(::encodeIdentity).toSet()
            }
        }

        override suspend fun setWeekStart(weekStart: WeekStartPreference) {
            dataStore.edit { prefs ->
                prefs[KEY_WEEK_START] = weekStart.name
            }
        }

        override suspend fun setOnboardingCompleted(completed: Boolean) {
            dataStore.edit { prefs ->
                prefs[KEY_ONBOARDING_COMPLETED] = completed
            }
        }

        private fun encodeIdentity(identity: CalendarIdentity): String =
            json.encodeToString(
                CalendarIdentityDto(
                    displayName = identity.displayName,
                    accountLabel = identity.accountLabel,
                    category = identity.category.name,
                ),
            )

        private fun decodeIdentity(raw: String): CalendarIdentity? =
            try {
                val dto = json.decodeFromString<CalendarIdentityDto>(raw)
                val cat =
                    CalendarAccountCategory.entries.firstOrNull { entry -> entry.name == dto.category }
                        ?: CalendarAccountCategory.OTHER
                CalendarIdentity(
                    displayName = dto.displayName,
                    accountLabel = dto.accountLabel,
                    category = cat,
                )
            } catch (_: SerializationException) {
                null
            }

        private companion object {
            val json = Json { ignoreUnknownKeys = true }
            val KEY_TARGET_CALENDAR_ID = stringPreferencesKey("target_calendar_id")
            val KEY_TARGET_CALENDAR_IDENTITY = stringPreferencesKey("target_calendar_identity")
            val KEY_OVERLAY_CALENDAR_IDS = stringSetPreferencesKey("overlay_calendar_ids")
            val KEY_OVERLAY_CALENDAR_IDENTITIES = stringSetPreferencesKey("overlay_calendar_identities")
            val KEY_WEEK_START = stringPreferencesKey("week_start")
            val KEY_ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        }
    }
