package com.shiftcalendar.app.ui.home

import androidx.compose.runtime.Immutable
import com.shiftcalendar.core.domain.model.ArgbColor
import com.shiftcalendar.core.domain.model.CalendarId
import com.shiftcalendar.core.domain.model.ExternalCalendarEvent
import com.shiftcalendar.core.domain.model.ShiftAssignment
import com.shiftcalendar.core.domain.model.ShiftAvailability
import com.shiftcalendar.core.domain.model.ShiftSchedule
import com.shiftcalendar.core.domain.model.ShiftType
import com.shiftcalendar.core.domain.model.ShiftTypeId
import com.shiftcalendar.core.domain.model.ShortCode
import com.shiftcalendar.core.domain.model.WeekStartPreference
import com.shiftcalendar.core.domain.usecase.CopyMonthEntry
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import java.time.LocalDate
import java.time.YearMonth

@Immutable
sealed interface HomeEntryMode {
    @Immutable
    data object View : HomeEntryMode

    @Immutable
    data class Stamp(
        val cursorDate: LocalDate,
        val canUndo: Boolean,
    ) : HomeEntryMode

    @Immutable
    data class MultiSelect(
        val selectedDates: ImmutableSet<LocalDate>,
        val pendingReplaceType: ShiftType? = null,
        val conflictCount: Int = 0,
    ) : HomeEntryMode

    @Immutable
    data class CopyPreview(
        val targetMonth: YearMonth,
        val entries: ImmutableList<CopyMonthEntry>,
        val excludedDates: ImmutableSet<LocalDate>,
    ) : HomeEntryMode
}

@Immutable
data class DayCellCornerFlags(
    val isTopStart: Boolean = false,
    val isTopEnd: Boolean = false,
    val isBottomStart: Boolean = false,
    val isBottomEnd: Boolean = false,
)

@Immutable
sealed interface DayCellModeState {
    @Immutable
    data object Normal : DayCellModeState

    @Immutable
    data object StampCursor : DayCellModeState

    @Immutable
    data object MultiSelected : DayCellModeState

    @Immutable
    data class CopyProposed(
        val proposedAssignment: ShiftAssignment,
        val proposedType: ShiftType?,
        val isExcluded: Boolean,
        val willOverwrite: Boolean,
    ) : DayCellModeState
}

@Immutable
data class MonthGridData(
    val visibleMonth: YearMonth,
    val today: LocalDate,
    val weekStart: WeekStartPreference,
    val assignments: ImmutableMap<LocalDate, ShiftAssignment>,
    val shiftTypesById: ImmutableMap<ShiftTypeId, ShiftType>,
    val overlayEventsByDate: ImmutableMap<LocalDate, ImmutableList<ExternalCalendarEvent>>,
    val entryMode: HomeEntryMode,
    val isReadOnly: Boolean = false,
)

@Immutable
data class MonthlyShiftCount(
    val typeId: ShiftTypeId,
    val name: String,
    val color: ArgbColor,
    val count: Int,
)

@Immutable
data class UpcomingShiftUi(
    val date: LocalDate,
    val shiftName: String,
    val shortCode: ShortCode,
    val color: ArgbColor,
    val schedule: ShiftSchedule,
    val relativeSummary: String,
)

@Immutable
sealed interface HomeErrorBanner {
    @Immutable
    data object None : HomeErrorBanner

    @Immutable
    data object PermissionDenied : HomeErrorBanner

    @Immutable
    data object TargetCalendarMissing : HomeErrorBanner

    @Immutable
    data class ProviderFailure(
        val message: String,
    ) : HomeErrorBanner
}

@Immutable
data class HomeSnackbar(
    val id: Long,
    val message: String,
    val canUndo: Boolean,
)

@Immutable
data class HomeUiState(
    val visibleMonth: YearMonth = YearMonth.now(),
    val scrollRequestId: Long = 0L,
    val today: LocalDate = LocalDate.now(),
    val weekStart: WeekStartPreference = WeekStartPreference.SYSTEM,
    val targetCalendarId: CalendarId? = null,
    val isReadOnlyCalendar: Boolean = false,
    val shiftTypes: ImmutableList<ShiftType> = persistentListOf(),
    val shiftTypesById: ImmutableMap<ShiftTypeId, ShiftType> = persistentMapOf(),
    val assignments: ImmutableMap<LocalDate, ShiftAssignment> = persistentMapOf(),
    val overlayEventsByDate: ImmutableMap<LocalDate, ImmutableList<ExternalCalendarEvent>> = persistentMapOf(),
    val upcomingShift: UpcomingShiftUi? = null,
    val entryMode: HomeEntryMode = HomeEntryMode.View,
    val selectedDayDetailDate: LocalDate? = null,
    val errorBanner: HomeErrorBanner = HomeErrorBanner.None,
    val snackbar: HomeSnackbar? = null,
    val isInitialDataLoaded: Boolean = true,
)

sealed interface StampAction : HomeAction

sealed interface MultiSelectAction : HomeAction

sealed interface DetailAction : HomeAction

sealed interface CopyAction : HomeAction

sealed interface HomeAction {
    data class VisibleMonthChanged(
        val month: YearMonth,
    ) : HomeAction

    data object JumpToToday : HomeAction

    data object JumpToUpcoming : HomeAction

    data class DayTapped(
        val date: LocalDate,
    ) : HomeAction

    data class DayLongPressed(
        val date: LocalDate,
    ) : HomeAction

    data object EnterStampMode : StampAction

    data object ExitEntryMode : HomeAction

    data class StampShift(
        val shiftType: ShiftType,
    ) : StampAction

    data object StampBack : StampAction

    data object StampSkip : StampAction

    data object StampClearAndNext : StampAction

    data object StampUndo : StampAction

    data object ClearMultiSelection : MultiSelectAction

    data class BatchApplyShift(
        val shiftType: ShiftType,
    ) : MultiSelectAction

    data object ConfirmBatchReplace : MultiSelectAction

    data object DismissBatchReplace : MultiSelectAction

    data object ClearSelectedShifts : MultiSelectAction

    data object CloseDayDetail : DetailAction

    data class AssignDayFromDetail(
        val date: LocalDate,
        val shiftType: ShiftType,
    ) : DetailAction

    data class SaveInstanceEdit(
        val date: LocalDate,
        val schedule: ShiftSchedule,
        val availability: ShiftAvailability,
        val note: String?,
    ) : DetailAction

    data class ClearDayFromDetail(
        val date: LocalDate,
    ) : DetailAction

    data object OpenCopyPreviousMonth : CopyAction

    data object ApplyCopyPreviousMonth : CopyAction

    data object UndoSnackbar : HomeAction

    data object DismissSnackbar : HomeAction

    data object RefreshData : HomeAction
}
