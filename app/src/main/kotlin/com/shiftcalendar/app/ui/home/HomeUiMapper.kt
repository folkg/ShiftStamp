package com.shiftcalendar.app.ui.home

import com.shiftcalendar.core.domain.model.ArgbColor
import com.shiftcalendar.core.domain.model.CalendarDescriptor
import com.shiftcalendar.core.domain.model.CalendarId
import com.shiftcalendar.core.domain.model.ExternalCalendarEvent
import com.shiftcalendar.core.domain.model.ShiftAssignment
import com.shiftcalendar.core.domain.model.ShiftType
import com.shiftcalendar.core.domain.model.ShiftTypeId
import com.shiftcalendar.core.domain.model.ShortCode
import com.shiftcalendar.core.domain.model.StoreError
import com.shiftcalendar.core.domain.model.StoreResult
import com.shiftcalendar.core.domain.model.UserSettings
import com.shiftcalendar.core.domain.time.ScheduleCalculator
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap
import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

internal data class PipelineProjection(
    val settings: UserSettings,
    val visibleMonth: YearMonth,
    val shiftTypes: ImmutableList<ShiftType>,
    val shiftTypesById: ImmutableMap<ShiftTypeId, ShiftType>,
    val assignments: ImmutableMap<LocalDate, ShiftAssignment>,
    val overlayEventsByDate: ImmutableMap<LocalDate, ImmutableList<ExternalCalendarEvent>>,
    val errorBanner: HomeErrorBanner,
)

internal object HomeUiMapper {
    private const val FALLBACK_SHIFT_NAME = "Shift"
    private val FALLBACK_COLOR = ArgbColor(0xFF78909C.toInt())

    fun projectPipeline(
        settings: UserSettings,
        types: List<ShiftType>,
        assignmentsResult: StoreResult<Map<LocalDate, ShiftAssignment>>,
        eventsResult: StoreResult<Map<LocalDate, List<ExternalCalendarEvent>>>,
        visibleMonth: YearMonth,
    ): PipelineProjection {
        val typesMap = types.associateBy { type -> type.id }.toImmutableMap()
        val assignmentsMap = (assignmentsResult as? StoreResult.Success)?.value?.toImmutableMap() ?: persistentMapOf()
        val eventsMap = toImmutableEventsMap((eventsResult as? StoreResult.Success)?.value)
        return PipelineProjection(
            settings = settings,
            visibleMonth = visibleMonth,
            shiftTypes = types.toImmutableList(),
            shiftTypesById = typesMap,
            assignments = assignmentsMap,
            overlayEventsByDate = eventsMap,
            errorBanner = resolveErrorBanner(assignmentsResult, eventsResult),
        )
    }

    fun resolveTitle(
        assignment: ShiftAssignment,
        typesMap: ImmutableMap<ShiftTypeId, ShiftType>,
    ): String = typesMap[assignment.typeId]?.name ?: assignment.typeSnapshot?.name ?: FALLBACK_SHIFT_NAME

    fun toUpcomingUi(
        assignment: ShiftAssignment,
        typesMap: ImmutableMap<ShiftTypeId, ShiftType>,
        today: LocalDate,
    ): UpcomingShiftUi {
        val type = typesMap[assignment.typeId]
        val snapshot = assignment.typeSnapshot
        return UpcomingShiftUi(
            date = assignment.date,
            shiftName = type?.name ?: snapshot?.name ?: FALLBACK_SHIFT_NAME,
            shortCode = type?.shortCode ?: snapshot?.shortCode ?: ShortCode("?"),
            color = type?.color ?: snapshot?.color ?: FALLBACK_COLOR,
            schedule = assignment.schedule,
            relativeSummary = formatUpcomingSummary(assignment, today),
        )
    }

    fun resolveOptimisticUpcoming(
        currentUpcoming: UpcomingShiftUi?,
        mergedAssignments: Map<LocalDate, ShiftAssignment>,
        pending: Map<LocalDate, PendingShiftMutation>,
        typesMap: ImmutableMap<ShiftTypeId, ShiftType>,
        clock: Clock,
        zoneId: ZoneId,
    ): UpcomingShiftUi? {
        if (pending.isEmpty()) return currentUpcoming
        val now = clock.instant()
        val today = LocalDate.now(clock)
        val windowCandidate =
            mergedAssignments.values
                .filter { assignment -> ScheduleCalculator.isUpcoming(assignment, now, zoneId) }
                .minByOrNull { assignment -> ScheduleCalculator.effectiveStartInstant(assignment, zoneId) }
                ?.let { assignment -> toUpcomingUi(assignment, typesMap, today) }
        val currentStillValid = currentUpcoming?.takeIf { upcoming -> upcoming.date !in pending }
        return when {
            windowCandidate == null -> currentStillValid
            currentStillValid == null -> windowCandidate
            windowCandidate.date <= currentStillValid.date -> windowCandidate
            else -> currentStillValid
        }
    }

    fun resolveErrorBanner(
        assignmentsResult: StoreResult<*>,
        eventsResult: StoreResult<*>,
    ): HomeErrorBanner =
        when {
            assignmentsResult is StoreResult.Failure -> errorToBanner(assignmentsResult.error)
            eventsResult is StoreResult.Failure -> errorToBanner(eventsResult.error)
            else -> HomeErrorBanner.None
        }

    fun errorToBanner(error: StoreError): HomeErrorBanner =
        when (error) {
            StoreError.PermissionDenied -> HomeErrorBanner.PermissionDenied
            StoreError.TargetCalendarMissing -> HomeErrorBanner.TargetCalendarMissing
            is StoreError.ProviderFailure -> HomeErrorBanner.ProviderFailure(error.message)
        }

    fun toImmutableEventsMap(
        raw: Map<LocalDate, List<ExternalCalendarEvent>>?,
    ): ImmutableMap<LocalDate, ImmutableList<ExternalCalendarEvent>> =
        raw
            .orEmpty()
            .entries
            .associate { entry -> entry.key to entry.value.toImmutableList() }
            .toImmutableMap()

    fun isCalendarReadOnly(
        targetId: CalendarId?,
        result: StoreResult<List<CalendarDescriptor>>,
    ): Boolean =
        (result as? StoreResult.Success)
            ?.value
            ?.firstOrNull { cal -> cal.id == targetId }
            ?.isWritable == false
}
