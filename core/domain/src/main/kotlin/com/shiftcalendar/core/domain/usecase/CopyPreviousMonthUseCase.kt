package com.shiftcalendar.core.domain.usecase

import com.shiftcalendar.core.domain.model.CalendarId
import com.shiftcalendar.core.domain.model.ShiftAssignment
import com.shiftcalendar.core.domain.model.ShiftId
import com.shiftcalendar.core.domain.model.StoreResult
import com.shiftcalendar.core.domain.port.IdGenerator
import com.shiftcalendar.core.domain.port.ShiftStore
import com.shiftcalendar.core.domain.port.ShiftWriteRequest
import java.time.LocalDate
import java.time.YearMonth

/** Candidate shift mapping from the previous month onto [targetDate]. */
public data class CopyMonthEntry(
    public val targetDate: LocalDate,
    public val sourceAssignment: ShiftAssignment,
    public val existingTarget: ShiftAssignment?,
)

/** Builds interactive copy previews and applies previous-month copies into a target month. */
public class CopyPreviousMonthUseCase(
    private val shiftStore: ShiftStore,
    private val idGenerator: IdGenerator,
) {
    /**
     * Maps [sourceAssignments] by day-of-month into [targetMonth], skipping dates
     * that do not exist in [targetMonth] (for example, Feb 29–31 or Apr 31).
     */
    public fun buildPreview(
        targetMonth: YearMonth,
        sourceAssignments: Map<LocalDate, ShiftAssignment>,
        targetAssignments: Map<LocalDate, ShiftAssignment>,
    ): List<CopyMonthEntry> {
        val maxDay = targetMonth.lengthOfMonth()
        return sourceAssignments.values
            .sortedBy { assignment -> assignment.date }
            .mapNotNull { source ->
                val dayOfMonth = source.date.dayOfMonth
                if (dayOfMonth > maxDay) {
                    null
                } else {
                    val targetDate = targetMonth.atDay(dayOfMonth)
                    CopyMonthEntry(
                        targetDate = targetDate,
                        sourceAssignment = source,
                        existingTarget = targetAssignments[targetDate],
                    )
                }
            }
    }

    /** Writes [entries] into [calendarId], replacing any existing shifts on those dates. */
    public suspend fun applyCopy(
        calendarId: CalendarId,
        entries: List<CopyMonthEntry>,
        resolveEventTitle: (ShiftAssignment) -> String,
    ): StoreResult<Unit> {
        if (entries.isEmpty()) return StoreResult.Success(Unit)
        val requests =
            entries.map { entry ->
                val source = entry.sourceAssignment
                val copied =
                    ShiftAssignment(
                        id = entry.existingTarget?.id ?: ShiftId(idGenerator.nextId()),
                        date = entry.targetDate,
                        typeId = source.typeId,
                        schedule = source.schedule,
                        hasCustomSchedule = source.hasCustomSchedule,
                        availability = source.availability,
                        note = source.note,
                        typeSnapshot = source.typeSnapshot,
                    )
                ShiftWriteRequest(
                    assignment = copied,
                    eventTitle = resolveEventTitle(copied),
                )
            }
        return shiftStore.upsertAll(calendarId, requests)
    }
}
