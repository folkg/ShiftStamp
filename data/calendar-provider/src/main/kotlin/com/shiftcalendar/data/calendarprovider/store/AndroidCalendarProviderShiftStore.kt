package com.shiftcalendar.data.calendarprovider.store

import android.Manifest
import android.content.ContentProviderOperation
import android.content.ContentUris
import android.content.Context
import android.content.OperationApplicationException
import android.content.pm.PackageManager
import android.database.sqlite.SQLiteException
import android.os.RemoteException
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import com.shiftcalendar.core.domain.model.ArgbColor
import com.shiftcalendar.core.domain.model.CalendarId
import com.shiftcalendar.core.domain.model.ShiftAssignment
import com.shiftcalendar.core.domain.model.ShiftId
import com.shiftcalendar.core.domain.model.ShiftTypeId
import com.shiftcalendar.core.domain.model.StoreError
import com.shiftcalendar.core.domain.model.StoreResult
import com.shiftcalendar.core.domain.port.ShiftStore
import com.shiftcalendar.core.domain.port.ShiftWriteRequest
import com.shiftcalendar.core.domain.time.ScheduleCalculator
import com.shiftcalendar.data.calendarprovider.color.CalendarColorMatcher
import com.shiftcalendar.data.calendarprovider.di.IoDispatcher
import com.shiftcalendar.data.calendarprovider.source.observeCalendarChanges
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

internal class AndroidCalendarProviderShiftStore
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val colorMatcher: CalendarColorMatcher,
        @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
        private val zoneId: ZoneId,
    ) : ShiftStore {
        private val localMutations = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

        override fun observeRange(
            calendarId: CalendarId,
            from: LocalDate,
            to: LocalDate,
        ): Flow<StoreResult<Map<LocalDate, ShiftAssignment>>> =
            merge(
                context.contentResolver
                    .observeCalendarChanges(CalendarContract.Events.CONTENT_URI, OBSERVER_DEBOUNCE_MS),
                localMutations,
            ).map { queryRange(calendarId, from, to) }
                .flowOn(ioDispatcher)

        override suspend fun getAssignmentsFrom(
            calendarId: CalendarId,
            fromInclusive: LocalDate,
        ): StoreResult<List<ShiftAssignment>> =
            runRead(calendarId) { account ->
                val minMillis =
                    fromInclusive
                        .minusDays(1)
                        .atStartOfDay(zoneId)
                        .toInstant()
                        .toEpochMilli()
                val rows =
                    ShiftEventRowMapper.queryShiftRows(
                        contentResolver = context.contentResolver,
                        calendarIdLong = account.calendarIdLong,
                        defaultZoneId = zoneId,
                        additionalSelection = "${CalendarContract.Events.DTEND} >= ?",
                        additionalArgs = listOf(minMillis.toString()),
                    )
                rows
                    .map { row -> row.assignment }
                    .filter { assignment -> !assignment.date.isBefore(fromInclusive) }
                    .sortedBy { assignment -> assignment.date }
            }

        override suspend fun hasAnyAssignmentForType(
            calendarId: CalendarId,
            typeId: ShiftTypeId,
        ): StoreResult<Boolean> =
            runRead(calendarId) { account ->
                val rows =
                    ShiftEventRowMapper.queryShiftRows(
                        contentResolver = context.contentResolver,
                        calendarIdLong = account.calendarIdLong,
                        defaultZoneId = zoneId,
                    )
                rows.any { row -> row.assignment.typeId == typeId }
            }

        override suspend fun getNextUpcomingShift(
            calendarId: CalendarId,
            after: Instant,
            zoneId: ZoneId,
        ): StoreResult<ShiftAssignment?> =
            runRead(calendarId) { account ->
                val minMillis = after.minusSeconds(ONE_DAY_SECONDS).toEpochMilli()
                val rows =
                    ShiftEventRowMapper.queryShiftRows(
                        contentResolver = context.contentResolver,
                        calendarIdLong = account.calendarIdLong,
                        defaultZoneId = zoneId,
                        additionalSelection = "${CalendarContract.Events.DTEND} >= ?",
                        additionalArgs = listOf(minMillis.toString()),
                    )
                rows
                    .map { row -> row.assignment }
                    .filter { assignment -> ScheduleCalculator.isUpcoming(assignment, after, zoneId) }
                    .minByOrNull { assignment -> ScheduleCalculator.effectiveStartInstant(assignment, zoneId) }
            }

        override suspend fun upsert(
            calendarId: CalendarId,
            assignment: ShiftAssignment,
            eventTitle: String,
        ): StoreResult<Unit> = upsertAll(calendarId, listOf(ShiftWriteRequest(assignment, eventTitle)))

        override suspend fun upsertAll(
            calendarId: CalendarId,
            items: List<ShiftWriteRequest>,
        ): StoreResult<Unit> =
            withContext(ioDispatcher) {
                if (items.isEmpty()) return@withContext StoreResult.Success(Unit)
                if (!hasReadWritePermissions()) return@withContext StoreResult.Failure(StoreError.PermissionDenied)
                val calendarLong =
                    calendarId.value.toLongOrNull()
                        ?: return@withContext StoreResult.Failure(StoreError.TargetCalendarMissing)

                executeProviderMutation {
                    val account =
                        ShiftEventRowMapper.queryCalendarAccount(context.contentResolver, calendarLong)
                            ?: return@executeProviderMutation StoreResult.Failure(StoreError.TargetCalendarMissing)
                    val ops = buildUpsertOperations(account, items)
                    ShiftEventRowMapper.applyBatched(context.contentResolver, ops)
                    localMutations.tryEmit(Unit)
                    StoreResult.Success(Unit)
                }
            }

        override suspend fun deleteByIds(
            calendarId: CalendarId,
            ids: List<ShiftId>,
        ): StoreResult<Unit> =
            withContext(ioDispatcher) {
                if (ids.isEmpty()) return@withContext StoreResult.Success(Unit)
                if (!hasReadWritePermissions()) return@withContext StoreResult.Failure(StoreError.PermissionDenied)
                val calendarLong =
                    calendarId.value.toLongOrNull()
                        ?: return@withContext StoreResult.Failure(StoreError.TargetCalendarMissing)

                executeProviderMutation {
                    ShiftEventRowMapper.queryCalendarAccount(context.contentResolver, calendarLong)
                        ?: return@executeProviderMutation StoreResult.Failure(StoreError.TargetCalendarMissing)
                    val idSet = ids.toSet()
                    val existing = ShiftEventRowMapper.queryShiftRows(context.contentResolver, calendarLong, zoneId)
                    val ops =
                        existing
                            .filter { row -> row.assignment.id in idSet }
                            .map { row ->
                                val eventUri =
                                    ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, row.eventRowId)
                                ContentProviderOperation.newDelete(eventUri).build()
                            }
                    ShiftEventRowMapper.applyBatched(context.contentResolver, ops)
                    if (ops.isNotEmpty()) {
                        localMutations.tryEmit(Unit)
                    }
                    StoreResult.Success(Unit)
                }
            }

        private fun queryRange(
            calendarId: CalendarId,
            from: LocalDate,
            to: LocalDate,
        ): StoreResult<Map<LocalDate, ShiftAssignment>> {
            if (!hasReadPermission()) return StoreResult.Failure(StoreError.PermissionDenied)
            val calendarLong =
                calendarId.value.toLongOrNull() ?: return StoreResult.Failure(StoreError.TargetCalendarMissing)
            return executeProviderRead {
                ShiftEventRowMapper.queryCalendarAccount(context.contentResolver, calendarLong)
                    ?: return@executeProviderRead StoreResult.Failure(StoreError.TargetCalendarMissing)
                val rows =
                    ShiftEventRowMapper.queryShiftRowsInDateBounds(
                        contentResolver = context.contentResolver,
                        calendarIdLong = calendarLong,
                        from = from,
                        to = to,
                        defaultZoneId = zoneId,
                    )
                val map = linkedMapOf<LocalDate, ShiftAssignment>()
                rows
                    .map { row -> row.assignment }
                    .filter { assignment -> !assignment.date.isBefore(from) && !assignment.date.isAfter(to) }
                    .forEach { assignment -> map[assignment.date] = assignment }
                StoreResult.Success(map.toMap())
            }
        }

        private fun buildUpsertOperations(
            account: TargetCalendarAccount,
            items: List<ShiftWriteRequest>,
        ): List<ContentProviderOperation> {
            val deduplicated = items.associateBy { request -> request.assignment.date }.values
            val existingRows =
                ShiftEventRowMapper.queryShiftRowsInDateBounds(
                    contentResolver = context.contentResolver,
                    calendarIdLong = account.calendarIdLong,
                    from = deduplicated.minOf { request -> request.assignment.date },
                    to = deduplicated.maxOf { request -> request.assignment.date },
                    defaultZoneId = zoneId,
                )
            val byShiftId = existingRows.associateBy { row -> row.assignment.id }
            val byDate = existingRows.groupBy { row -> row.assignment.date }
            val colorKeyCache = mutableMapOf<ArgbColor, String?>()

            return buildList {
                for (item in deduplicated) {
                    val assignment = item.assignment
                    val colorKey =
                        assignment.typeSnapshot?.color?.let { argb ->
                            colorKeyCache.getOrPut(argb) {
                                colorMatcher.findNearestColorKey(
                                    context.contentResolver,
                                    account.accountName,
                                    account.accountType,
                                    argb,
                                )
                            }
                        }
                    val matchingById = byShiftId[assignment.id]
                    val sameDateRows = byDate[assignment.date].orEmpty()
                    val rowToUpdate = matchingById ?: sameDateRows.firstOrNull()

                    sameDateRows
                        .filter { row -> row.eventRowId != rowToUpdate?.eventRowId }
                        .forEach { extra ->
                            val deleteUri =
                                ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, extra.eventRowId)
                            add(ContentProviderOperation.newDelete(deleteUri).build())
                        }

                    val values =
                        ShiftEventRowMapper.toContentValues(account.calendarIdLong, item, colorKey, zoneId)
                    if (rowToUpdate != null) {
                        val updateUri =
                            ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, rowToUpdate.eventRowId)
                        add(ContentProviderOperation.newUpdate(updateUri).withValues(values).build())
                    } else {
                        add(
                            ContentProviderOperation
                                .newInsert(
                                    CalendarContract.Events.CONTENT_URI,
                                ).withValues(values)
                                .build(),
                        )
                    }
                }
            }
        }

        private suspend fun <T> runRead(
            calendarId: CalendarId,
            block: (TargetCalendarAccount) -> T,
        ): StoreResult<T> =
            withContext(ioDispatcher) {
                if (!hasReadPermission()) return@withContext StoreResult.Failure(StoreError.PermissionDenied)
                val calendarLong =
                    calendarId.value.toLongOrNull()
                        ?: return@withContext StoreResult.Failure(StoreError.TargetCalendarMissing)
                executeProviderRead {
                    val account =
                        ShiftEventRowMapper.queryCalendarAccount(context.contentResolver, calendarLong)
                            ?: return@executeProviderRead StoreResult.Failure(StoreError.TargetCalendarMissing)
                    StoreResult.Success(block(account))
                }
            }

        private inline fun <T> executeProviderRead(block: () -> StoreResult<T>): StoreResult<T> =
            try {
                block()
            } catch (_: SecurityException) {
                StoreResult.Failure(StoreError.PermissionDenied)
            } catch (exception: SQLiteException) {
                StoreResult.Failure(StoreError.ProviderFailure("Calendar query failed", exception))
            } catch (exception: IllegalArgumentException) {
                StoreResult.Failure(StoreError.ProviderFailure("Invalid calendar query", exception))
            }

        private inline fun executeProviderMutation(block: () -> StoreResult<Unit>): StoreResult<Unit> =
            try {
                block()
            } catch (_: SecurityException) {
                StoreResult.Failure(StoreError.PermissionDenied)
            } catch (exception: OperationApplicationException) {
                StoreResult.Failure(StoreError.ProviderFailure("Failed to apply calendar batch", exception))
            } catch (exception: RemoteException) {
                StoreResult.Failure(StoreError.ProviderFailure("Calendar provider IPC failure", exception))
            } catch (exception: SQLiteException) {
                StoreResult.Failure(StoreError.ProviderFailure("Calendar write failed", exception))
            } catch (exception: IllegalArgumentException) {
                StoreResult.Failure(StoreError.ProviderFailure("Invalid calendar write payload", exception))
            }

        private fun hasReadPermission(): Boolean =
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) ==
                PackageManager.PERMISSION_GRANTED

        private fun hasReadWritePermissions(): Boolean =
            hasReadPermission() &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALENDAR) ==
                PackageManager.PERMISSION_GRANTED

        private companion object {
            const val OBSERVER_DEBOUNCE_MS = 150L
            const val ONE_DAY_SECONDS = 86_400L
        }
    }
