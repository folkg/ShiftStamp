package com.shiftcalendar.app.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kizitonwose.calendar.compose.CalendarLayoutInfo
import com.kizitonwose.calendar.compose.CalendarState
import com.kizitonwose.calendar.compose.ContentHeightMode
import com.kizitonwose.calendar.compose.HorizontalCalendar
import com.kizitonwose.calendar.core.CalendarDay
import com.kizitonwose.calendar.core.DayPosition
import com.kizitonwose.calendar.core.daysOfWeek
import com.shiftcalendar.core.domain.model.ShiftType
import com.shiftcalendar.core.domain.model.ShiftTypeId
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle

@Composable
fun MonthGrid(
    data: MonthGridData,
    calendarState: CalendarState,
    firstDayOfWeek: DayOfWeek,
    onAction: (HomeAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val daysOfWeekList = remember(firstDayOfWeek) { daysOfWeek(firstDayOfWeek).toImmutableList() }

    val copyEntriesByDate =
        remember(data.entryMode) {
            (data.entryMode as? HomeEntryMode.CopyPreview)
                ?.entries
                ?.associateBy { entry -> entry.targetDate }
                .orEmpty()
        }

    val lastDayOfWeek = daysOfWeekList.last()

    Column(modifier = modifier) {
        WeekdayHeaderRow(daysOfWeek = daysOfWeekList)
        Surface(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(start = 10.dp, end = 10.dp, bottom = 8.dp),
            shape = RoundedCornerShape(GRID_CARD_CORNER_DP.dp),
            color = MaterialTheme.colorScheme.surface,
            border =
                BorderStroke(
                    width = GRID_CARD_BORDER_WIDTH_DP.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = GRID_CARD_BORDER_ALPHA),
                ),
        ) {
            HorizontalCalendar(
                state = calendarState,
                modifier = Modifier.fillMaxSize(),
                contentHeightMode = ContentHeightMode.Fill,
                dayContent = { day ->
                    val assignment = data.assignments[day.date]
                    val shiftType = assignment?.let { item -> data.shiftTypesById[item.typeId] }
                    val events = data.overlayEventsByDate[day.date] ?: persistentListOf()
                    val isWeekend =
                        day.date.dayOfWeek == DayOfWeek.SATURDAY || day.date.dayOfWeek == DayOfWeek.SUNDAY
                    val isEndOfWeek = day.date.dayOfWeek == lastDayOfWeek
                    val modeState =
                        resolveCellModeState(
                            date = day.date,
                            entryMode = data.entryMode,
                            copyEntry = copyEntriesByDate[day.date],
                            shiftTypesById = data.shiftTypesById,
                        )
                    val cornerFlags = resolveCellCornerFlags(day = day, firstDayOfWeek = firstDayOfWeek)
                    DayCell(
                        day = day,
                        isToday = day.date == data.today,
                        isWeekend = isWeekend,
                        isEndOfWeek = isEndOfWeek,
                        assignment = assignment,
                        shiftType = shiftType,
                        overlayEvents = events,
                        cellModeState = modeState,
                        cornerFlags = cornerFlags,
                        onTap = { date -> onAction(HomeAction.DayTapped(date)) },
                        onLongPress =
                            if (data.isReadOnly) {
                                null
                            } else {
                                { date ->
                                    onAction(HomeAction.DayLongPressed(date))
                                }
                            },
                    )
                },
            )
        }
    }
}

internal fun CalendarLayoutInfo.mostVisibleYearMonth(): YearMonth? {
    val visible = visibleMonthsInfo
    if (visible.isEmpty()) return null
    val viewStart = viewportStartOffset
    val viewEnd = viewportEndOffset
    return visible
        .maxByOrNull { item ->
            val start = maxOf(item.offset, viewStart)
            val end = minOf(item.offset + item.size, viewEnd)
            (end - start).coerceAtLeast(0)
        }?.month
        ?.yearMonth
}

@Composable
private fun WeekdayHeaderRow(daysOfWeek: ImmutableList<DayOfWeek>) {
    val locale = LocalLocale.current.platformLocale
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        daysOfWeek.forEach { dayOfWeek ->
            Text(
                text = dayOfWeek.getDisplayName(TextStyle.SHORT, locale),
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun resolveCellModeState(
    date: LocalDate,
    entryMode: HomeEntryMode,
    copyEntry: com.shiftcalendar.core.domain.usecase.CopyMonthEntry?,
    shiftTypesById: ImmutableMap<ShiftTypeId, ShiftType>,
): DayCellModeState =
    when (entryMode) {
        HomeEntryMode.View -> {
            DayCellModeState.Normal
        }

        is HomeEntryMode.Stamp -> {
            if (entryMode.cursorDate == date) DayCellModeState.StampCursor else DayCellModeState.Normal
        }

        is HomeEntryMode.MultiSelect -> {
            if (date in entryMode.selectedDates) DayCellModeState.MultiSelected else DayCellModeState.Normal
        }

        is HomeEntryMode.CopyPreview -> {
            if (copyEntry == null) {
                DayCellModeState.Normal
            } else {
                DayCellModeState.CopyProposed(
                    proposedAssignment = copyEntry.sourceAssignment,
                    proposedType = shiftTypesById[copyEntry.sourceAssignment.typeId],
                    isExcluded = date in entryMode.excludedDates,
                    willOverwrite = copyEntry.existingTarget != null,
                )
            }
        }
    }

internal fun resolveCellCornerFlags(
    day: CalendarDay,
    firstDayOfWeek: DayOfWeek,
): DayCellCornerFlags {
    val offsetInWeek = (day.date.dayOfWeek.value - firstDayOfWeek.value + DAYS_PER_WEEK) % DAYS_PER_WEEK
    val isFirstCol = offsetInWeek == 0
    val isLastCol = offsetInWeek == LAST_WEEK_COL_INDEX
    val isFirstRow =
        when (day.position) {
            DayPosition.InDate -> true
            DayPosition.OutDate -> false
            DayPosition.MonthDate -> day.date.dayOfMonth - offsetInWeek <= 1
        }
    val isLastRow =
        when (day.position) {
            DayPosition.InDate -> {
                false
            }

            DayPosition.OutDate -> {
                true
            }

            DayPosition.MonthDate -> {
                day.date.dayOfMonth + (LAST_WEEK_COL_INDEX - offsetInWeek) >= day.date.lengthOfMonth()
            }
        }
    return DayCellCornerFlags(
        isTopStart = isFirstRow && isFirstCol,
        isTopEnd = isFirstRow && isLastCol,
        isBottomStart = isLastRow && isFirstCol,
        isBottomEnd = isLastRow && isLastCol,
    )
}

private const val GRID_CARD_CORNER_DP = 16
private const val GRID_CARD_BORDER_WIDTH_DP = 0.5f
private const val GRID_CARD_BORDER_ALPHA = 0.8f
private const val DAYS_PER_WEEK = 7
private const val LAST_WEEK_COL_INDEX = 6
