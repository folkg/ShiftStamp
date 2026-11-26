package com.shiftcalendar.data.calendarprovider.source

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.database.sqlite.SQLiteException
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import com.shiftcalendar.core.domain.model.ArgbColor
import com.shiftcalendar.core.domain.model.CalendarAccountCategory
import com.shiftcalendar.core.domain.model.CalendarDescriptor
import com.shiftcalendar.core.domain.model.CalendarId
import com.shiftcalendar.core.domain.model.StoreError
import com.shiftcalendar.core.domain.model.StoreResult
import com.shiftcalendar.core.domain.port.CalendarSource
import com.shiftcalendar.data.calendarprovider.di.IoDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.util.TimeZone
import javax.inject.Inject

internal class AndroidCalendarSource
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    ) : CalendarSource {
        override suspend fun listCalendars(): StoreResult<List<CalendarDescriptor>> =
            withContext(ioDispatcher) {
                if (!hasPermission(Manifest.permission.READ_CALENDAR)) {
                    return@withContext StoreResult.Failure(StoreError.PermissionDenied)
                }
                runCalendarOp("Failed to read device calendars") {
                    StoreResult.Success(queryCalendars())
                }
            }

        override suspend fun createLocalCalendar(displayName: String): StoreResult<CalendarDescriptor> =
            withContext(ioDispatcher) {
                if (!hasPermission(Manifest.permission.READ_CALENDAR) ||
                    !hasPermission(Manifest.permission.WRITE_CALENDAR)
                ) {
                    return@withContext StoreResult.Failure(StoreError.PermissionDenied)
                }
                runCalendarOp("Failed to create local calendar") {
                    val cleanName = displayName.trim().ifBlank { DEFAULT_SHIFT_CALENDAR_NAME }
                    val existing =
                        queryCalendars().firstOrNull { cal ->
                            cal.isWritable &&
                                cal.category == CalendarAccountCategory.LOCAL &&
                                cal.displayName.equals(cleanName, ignoreCase = true)
                        }
                    if (existing != null) {
                        StoreResult.Success(existing)
                    } else {
                        insertLocalCalendar(cleanName)
                    }
                }
            }

        private fun insertLocalCalendar(displayName: String): StoreResult<CalendarDescriptor> {
            val syncUri =
                CalendarContract.Calendars.CONTENT_URI
                    .buildUpon()
                    .appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER, "true")
                    .appendQueryParameter(CalendarContract.Calendars.ACCOUNT_NAME, LOCAL_ACCOUNT_NAME)
                    .appendQueryParameter(
                        CalendarContract.Calendars.ACCOUNT_TYPE,
                        CalendarContract.ACCOUNT_TYPE_LOCAL,
                    ).build()
            val values =
                ContentValues().apply {
                    put(CalendarContract.Calendars.ACCOUNT_NAME, LOCAL_ACCOUNT_NAME)
                    put(CalendarContract.Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
                    put(CalendarContract.Calendars.NAME, displayName)
                    put(CalendarContract.Calendars.CALENDAR_DISPLAY_NAME, displayName)
                    put(CalendarContract.Calendars.OWNER_ACCOUNT, LOCAL_ACCOUNT_NAME)
                    put(CalendarContract.Calendars.CALENDAR_COLOR, DEFAULT_LOCAL_CALENDAR_COLOR)
                    put(CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL, CalendarContract.Calendars.CAL_ACCESS_OWNER)
                    put(CalendarContract.Calendars.VISIBLE, 1)
                    put(CalendarContract.Calendars.SYNC_EVENTS, 1)
                    put(CalendarContract.Calendars.CALENDAR_TIME_ZONE, TimeZone.getDefault().id)
                }
            val insertedUri = context.contentResolver.insert(syncUri, values)
            val newId = insertedUri?.let(ContentUris::parseId) ?: -1L
            return if (newId <= 0L) {
                StoreResult.Failure(StoreError.ProviderFailure("Calendar provider returned an invalid calendar URI"))
            } else {
                StoreResult.Success(
                    CalendarDescriptor(
                        id = CalendarId(newId.toString()),
                        displayName = displayName,
                        accountLabel = DEFAULT_ACCOUNT_LABEL,
                        color = ArgbColor(DEFAULT_LOCAL_CALENDAR_COLOR),
                        isWritable = true,
                        category = CalendarAccountCategory.LOCAL,
                    ),
                )
            }
        }

        private fun queryCalendars(): List<CalendarDescriptor> =
            context.contentResolver
                .query(
                    CalendarContract.Calendars.CONTENT_URI,
                    PROJECTION,
                    "${CalendarContract.Calendars.DELETED} = 0",
                    null,
                    SORT_ORDER,
                )?.use(::readCalendarsFromCursor)
                .orEmpty()

        private fun readCalendarsFromCursor(cursor: Cursor): List<CalendarDescriptor> {
            val idIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars._ID)
            val nameIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.CALENDAR_DISPLAY_NAME)
            val accountNameIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.ACCOUNT_NAME)
            val accountTypeIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.ACCOUNT_TYPE)
            val colorIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.CALENDAR_COLOR)
            val accessIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL)
            val syncEventsIdx = cursor.getColumnIndexOrThrow(CalendarContract.Calendars.SYNC_EVENTS)
            return buildList {
                while (cursor.moveToNext()) {
                    val access = cursor.getInt(accessIdx)
                    val displayName = cursor.getString(nameIdx).orEmpty()
                    val accountName = cursor.getString(accountNameIdx).orEmpty()
                    val accountType = cursor.getString(accountTypeIdx).orEmpty()
                    val category = classifyAccountType(accountType)
                    val label =
                        when {
                            category == CalendarAccountCategory.LOCAL &&
                                (accountName.isBlank() || accountName == LOCAL_ACCOUNT_NAME) -> {
                                DEFAULT_ACCOUNT_LABEL
                            }

                            accountName.isBlank() -> {
                                DEFAULT_ACCOUNT_LABEL
                            }

                            else -> {
                                accountName
                            }
                        }
                    add(
                        CalendarDescriptor(
                            id = CalendarId(cursor.getLong(idIdx).toString()),
                            displayName = displayName.ifBlank { DEFAULT_CALENDAR_NAME },
                            accountLabel = label,
                            color = ArgbColor(cursor.getInt(colorIdx)),
                            isWritable = access >= CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR,
                            category = category,
                            isSynced = cursor.getInt(syncEventsIdx) == 1,
                        ),
                    )
                }
            }
        }

        private inline fun <T> runCalendarOp(
            failureMessage: String,
            block: () -> StoreResult<T>,
        ): StoreResult<T> =
            try {
                block()
            } catch (_: SecurityException) {
                StoreResult.Failure(StoreError.PermissionDenied)
            } catch (exception: SQLiteException) {
                StoreResult.Failure(StoreError.ProviderFailure(failureMessage, exception))
            } catch (exception: IllegalArgumentException) {
                StoreResult.Failure(StoreError.ProviderFailure("Invalid calendar query", exception))
            }

        private fun classifyAccountType(accountType: String): CalendarAccountCategory =
            when {
                accountType.isBlank() ||
                    accountType.equals(CalendarContract.ACCOUNT_TYPE_LOCAL, ignoreCase = true) -> {
                    CalendarAccountCategory.LOCAL
                }

                accountType.equals(GOOGLE_ACCOUNT_TYPE, ignoreCase = true) -> {
                    CalendarAccountCategory.GOOGLE
                }

                accountType.contains(OUTLOOK_TOKEN, ignoreCase = true) ||
                    accountType.contains(EXCHANGE_TOKEN, ignoreCase = true) ||
                    accountType.contains(MICROSOFT_TOKEN, ignoreCase = true) -> {
                    CalendarAccountCategory.OUTLOOK
                }

                else -> {
                    CalendarAccountCategory.OTHER
                }
            }

        private fun hasPermission(permission: String): Boolean =
            ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

        private companion object {
            const val DEFAULT_CALENDAR_NAME = "Calendar"
            const val DEFAULT_SHIFT_CALENDAR_NAME = "Shifts"
            const val DEFAULT_ACCOUNT_LABEL = "On this device"
            const val LOCAL_ACCOUNT_NAME = "shiftstamp@local"
            const val DEFAULT_LOCAL_CALENDAR_COLOR = -14776091
            const val GOOGLE_ACCOUNT_TYPE = "com.google"
            const val OUTLOOK_TOKEN = "outlook"
            const val EXCHANGE_TOKEN = "exchange"
            const val MICROSOFT_TOKEN = "microsoft"
            const val SORT_ORDER =
                "${CalendarContract.Calendars.ACCOUNT_NAME} ASC, " +
                    "${CalendarContract.Calendars.CALENDAR_DISPLAY_NAME} ASC"

            val PROJECTION =
                arrayOf(
                    CalendarContract.Calendars._ID,
                    CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
                    CalendarContract.Calendars.ACCOUNT_NAME,
                    CalendarContract.Calendars.ACCOUNT_TYPE,
                    CalendarContract.Calendars.CALENDAR_COLOR,
                    CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL,
                    CalendarContract.Calendars.SYNC_EVENTS,
                )
        }
    }
