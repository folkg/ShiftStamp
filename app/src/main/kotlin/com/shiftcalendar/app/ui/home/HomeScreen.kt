package com.shiftcalendar.app.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EditCalendar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kizitonwose.calendar.compose.rememberCalendarState
import com.kizitonwose.calendar.core.OutDateStyle
import com.shiftcalendar.app.ui.components.DismissibleSnackbarHost
import com.shiftcalendar.app.ui.theme.ShiftMotion
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import java.time.LocalDate

@Composable
fun HomeRoute(
    onNavigateToShiftTypes: () -> Unit,
    modifier: Modifier = Modifier,
    onNavigateToSettings: (() -> Unit)? = null,
    onRequestCalendarPermission: (() -> Unit)? = null,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    HomeScreen(
        uiState = uiState,
        onAction = viewModel::onAction,
        onNavigateToShiftTypes = onNavigateToShiftTypes,
        onNavigateToSettings = onNavigateToSettings,
        onRequestCalendarPermission = onRequestCalendarPermission,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    uiState: HomeUiState,
    onAction: (HomeAction) -> Unit,
    onNavigateToShiftTypes: () -> Unit,
    modifier: Modifier = Modifier,
    onNavigateToSettings: (() -> Unit)? = null,
    onRequestCalendarPermission: (() -> Unit)? = null,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val firstDayOfWeek = remember(uiState.weekStart) { resolveFirstDayOfWeek(uiState.weekStart) }
    val initialMonth = remember { uiState.visibleMonth }
    val startMonth = remember(initialMonth) { initialMonth.minusYears(MONTH_RANGE_YEARS) }
    val endMonth = remember(initialMonth) { initialMonth.plusYears(MONTH_RANGE_YEARS) }
    val calendarState =
        rememberCalendarState(
            startMonth = startMonth,
            endMonth = endMonth,
            firstVisibleMonth = initialMonth,
            firstDayOfWeek = firstDayOfWeek,
            outDateStyle = OutDateStyle.EndOfRow,
        )
    val displayedMonth by
        remember(calendarState) {
            derivedStateOf {
                calendarState.layoutInfo.mostVisibleYearMonth() ?: calendarState.firstVisibleMonth.yearMonth
            }
        }

    var activeDetailDate by remember { mutableStateOf<LocalDate?>(uiState.selectedDayDetailDate) }
    if (uiState.selectedDayDetailDate != null) {
        activeDetailDate = uiState.selectedDayDetailDate
    }

    HomeScreenEffects(
        calendarState = calendarState,
        snackbarHostState = snackbarHostState,
        scrollRequestId = uiState.scrollRequestId,
        visibleMonth = uiState.visibleMonth,
        snackbar = uiState.snackbar,
        isDetailSheetMounted = activeDetailDate != null,
        onAction = onAction,
    )

    BackHandler(enabled = uiState.entryMode !is HomeEntryMode.View) {
        onAction(HomeAction.ExitEntryMode)
    }

    Box(modifier = modifier.fillMaxSize()) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            topBar = {
                HomeTopBar(
                    uiState = uiState,
                    onAction = onAction,
                    onNavigateToShiftTypes = onNavigateToShiftTypes,
                    onNavigateToSettings = onNavigateToSettings,
                    displayedMonth = displayedMonth,
                )
            },
            bottomBar = {
                HomeBottomBar(entryMode = uiState.entryMode, uiState = uiState, onAction = onAction)
            },
            snackbarHost = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.End,
                ) {
                    StampFloatingActionButton(
                        uiState = uiState,
                        onClick = { onAction(HomeAction.EnterStampMode) },
                        modifier =
                            Modifier.padding(
                                end = FAB_RESTING_END_MARGIN_DP.dp,
                                bottom = FAB_RESTING_BOTTOM_MARGIN_DP.dp,
                            ),
                    )
                    Box(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .animateContentSize(animationSpec = ShiftMotion.spatialIntSize()),
                    ) {
                        DismissibleSnackbarHost(hostState = snackbarHostState)
                    }
                }
            },
        ) { innerPadding ->
            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
            ) {
                ErrorBannerCard(
                    errorBanner = uiState.errorBanner,
                    onRequestPermission = onRequestCalendarPermission,
                    onOpenSettings = onNavigateToSettings,
                    onRetry = { onAction(HomeAction.RefreshData) },
                )

                AnimatedVisibility(
                    visible = uiState.shiftTypes.isEmpty() && !uiState.isReadOnlyCalendar,
                    enter =
                        expandVertically(
                            animationSpec = ShiftMotion.spatialIntSize(),
                            expandFrom = Alignment.Top,
                        ) + fadeIn(animationSpec = ShiftMotion.effectEnterFloat()),
                    exit =
                        shrinkVertically(
                            animationSpec = ShiftMotion.spatialIntSize(),
                            shrinkTowards = Alignment.Top,
                        ) + fadeOut(animationSpec = ShiftMotion.effectExitFloat()),
                    label = "empty_shift_types_banner_visibility",
                ) {
                    EmptyShiftTypesBanner(onNavigateToShiftTypes = onNavigateToShiftTypes)
                }

                val monthlyCounts =
                    remember(displayedMonth, uiState.assignments, uiState.shiftTypes, uiState.shiftTypesById) {
                        computeMonthlyShiftCounts(
                            month = displayedMonth,
                            assignments = uiState.assignments,
                            shiftTypes = uiState.shiftTypes,
                            shiftTypesById = uiState.shiftTypesById,
                        )
                    }
                MonthlyShiftSummaryStrip(
                    counts = monthlyCounts,
                    displayedMonth = displayedMonth,
                )

                NextUpcomingBanner(
                    upcoming = uiState.upcomingShift,
                    onClick = { onAction(HomeAction.JumpToUpcoming) },
                )

                MonthGrid(
                    data =
                        MonthGridData(
                            visibleMonth = uiState.visibleMonth,
                            today = uiState.today,
                            weekStart = uiState.weekStart,
                            assignments = uiState.assignments,
                            shiftTypesById = uiState.shiftTypesById,
                            overlayEventsByDate = uiState.overlayEventsByDate,
                            entryMode = uiState.entryMode,
                            isReadOnly = uiState.isReadOnlyCalendar,
                        ),
                    calendarState = calendarState,
                    firstDayOfWeek = firstDayOfWeek,
                    onAction = onAction,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .weight(1f),
                )
            }
        }

        val detailDate = activeDetailDate
        if (detailDate != null) {
            key(detailDate) {
                val detailSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                var sheetAssignment by remember { mutableStateOf(uiState.assignments[detailDate]) }
                if (uiState.selectedDayDetailDate == detailDate) {
                    sheetAssignment = uiState.assignments[detailDate]
                }
                LaunchedEffect(uiState.selectedDayDetailDate) {
                    if (uiState.selectedDayDetailDate == null) {
                        if (detailSheetState.isVisible) {
                            detailSheetState.hide()
                        }
                        activeDetailDate = null
                    }
                }
                DayDetailSheet(
                    date = detailDate,
                    assignment = sheetAssignment,
                    shiftType = sheetAssignment?.let { item -> uiState.shiftTypesById[item.typeId] },
                    allShiftTypes = uiState.shiftTypes,
                    overlayEvents = uiState.overlayEventsByDate[detailDate] ?: persistentListOf(),
                    onAction = onAction,
                    sheetState = detailSheetState,
                    isReadOnly = uiState.isReadOnlyCalendar,
                )
            }
        }
    }
}

@Composable
private fun HomeScreenEffects(
    calendarState: com.kizitonwose.calendar.compose.CalendarState,
    snackbarHostState: SnackbarHostState,
    scrollRequestId: Long,
    visibleMonth: java.time.YearMonth,
    snackbar: HomeSnackbar?,
    isDetailSheetMounted: Boolean,
    onAction: (HomeAction) -> Unit,
) {
    val currentOnAction by rememberUpdatedState(onAction)

    LaunchedEffect(scrollRequestId) {
        if (scrollRequestId > 0L) {
            calendarState.animateScrollToMonth(visibleMonth)
        }
    }

    LaunchedEffect(calendarState) {
        snapshotFlow {
            calendarState.isScrollInProgress to
                (calendarState.layoutInfo.mostVisibleYearMonth() ?: calendarState.firstVisibleMonth.yearMonth)
        }.filter { (scrolling, _) -> !scrolling }
            .map { (_, month) -> month }
            .distinctUntilChanged()
            .collect { month -> currentOnAction(HomeAction.VisibleMonthChanged(month)) }
    }

    LaunchedEffect(snackbar?.id, isDetailSheetMounted) {
        val currentSnackbar = snackbar ?: return@LaunchedEffect
        if (isDetailSheetMounted) return@LaunchedEffect
        val result =
            snackbarHostState.showSnackbar(
                message = currentSnackbar.message,
                actionLabel = if (currentSnackbar.canUndo) "Undo" else null,
                duration = SnackbarDuration.Short,
            )
        if (result == SnackbarResult.ActionPerformed) {
            currentOnAction(HomeAction.UndoSnackbar)
        } else {
            currentOnAction(HomeAction.DismissSnackbar)
        }
    }
}

@Composable
private fun StampFloatingActionButton(
    uiState: HomeUiState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val visible =
        uiState.isInitialDataLoaded &&
            uiState.entryMode == HomeEntryMode.View &&
            uiState.shiftTypes.isNotEmpty() &&
            !uiState.isReadOnlyCalendar
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter =
            fadeIn(animationSpec = ShiftMotion.effectEnterFloat(delayMillis = FAB_ENTER_DELAY_MS)) +
                scaleIn(
                    animationSpec = ShiftMotion.spatialFast(),
                    initialScale = FAB_ANIM_SCALE,
                ),
        exit =
            fadeOut(animationSpec = ShiftMotion.effectExitFloat()) +
                scaleOut(
                    animationSpec = ShiftMotion.spatialFast(),
                    targetScale = FAB_ANIM_SCALE,
                ),
        label = "stamp_fab_visibility",
    ) {
        ExtendedFloatingActionButton(
            onClick = onClick,
            icon = { Icon(imageVector = Icons.Filled.EditCalendar, contentDescription = null) },
            text = { Text(text = "Stamp") },
            modifier = Modifier.testTag("enter_stamp_btn"),
        )
    }
}

@Composable
private fun HomeBottomBar(
    entryMode: HomeEntryMode,
    uiState: HomeUiState,
    onAction: (HomeAction) -> Unit,
) {
    var lastActiveMode by remember { mutableStateOf<HomeEntryMode?>(null) }
    val isModeActive = entryMode != HomeEntryMode.View
    if (isModeActive) {
        lastActiveMode = entryMode
    }

    val barSurfaceColor by animateColorAsState(
        targetValue =
            if (isModeActive) {
                MaterialTheme.colorScheme.surfaceColorAtElevation(BOTTOM_BAR_TONAL_ELEVATION_DP.dp)
            } else {
                Color.Transparent
            },
        animationSpec = ShiftMotion.effectColor(),
        label = "home_bottom_bar_bg",
    )
    val barShadowElevation by animateDpAsState(
        targetValue = if (isModeActive) BOTTOM_BAR_SHADOW_ELEVATION_DP.dp else 0.dp,
        animationSpec = ShiftMotion.spatialDp(),
        label = "home_bottom_bar_shadow",
    )

    // Keep the navigation-bar inset spacer permanently inside bottomBar so Scaffold's
    // bottom inset smoothly interpolates between [navBarInset] and [barHeight + navBarInset]
    // and never dips below the gesture bar on exit.
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = barSurfaceColor,
        shadowElevation = barShadowElevation,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            AnimatedVisibility(
                visible = isModeActive,
                enter =
                    expandVertically(
                        animationSpec = ShiftMotion.spatialIntSize(),
                        expandFrom = Alignment.Top,
                    ) + fadeIn(animationSpec = ShiftMotion.effectEnterFloat()),
                exit =
                    shrinkVertically(
                        animationSpec = ShiftMotion.spatialIntSize(),
                        shrinkTowards = Alignment.Top,
                    ) + fadeOut(animationSpec = ShiftMotion.effectExitFloat()),
                label = "home_bottom_bar_visibility",
            ) {
                when (val activeMode = if (isModeActive) entryMode else lastActiveMode) {
                    is HomeEntryMode.Stamp -> {
                        StampModeBar(
                            mode = activeMode,
                            shiftTypes = uiState.shiftTypes,
                            hasShiftOnCursor = uiState.assignments.containsKey(activeMode.cursorDate),
                            onAction = onAction,
                        )
                    }

                    is HomeEntryMode.MultiSelect -> {
                        MultiSelectBar(
                            mode = activeMode,
                            shiftTypes = uiState.shiftTypes,
                            hasRemovableShifts =
                                activeMode.selectedDates.any { date -> uiState.assignments.containsKey(date) },
                            onAction = onAction,
                        )
                    }

                    is HomeEntryMode.CopyPreview -> {
                        CopyPreviousMonthBar(
                            mode = activeMode,
                            onAction = onAction,
                        )
                    }

                    HomeEntryMode.View,
                    null,
                    -> {
                        Unit
                    }
                }
            }
            Spacer(modifier = Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
        }
    }
}

@Composable
private fun ErrorBannerCard(
    errorBanner: HomeErrorBanner,
    onRequestPermission: (() -> Unit)?,
    onOpenSettings: (() -> Unit)?,
    onRetry: () -> Unit,
) {
    var lastBanner by remember { mutableStateOf<HomeErrorBanner>(HomeErrorBanner.None) }
    if (errorBanner != HomeErrorBanner.None) {
        lastBanner = errorBanner
    }

    AnimatedVisibility(
        visible = errorBanner != HomeErrorBanner.None,
        enter =
            expandVertically(
                animationSpec = ShiftMotion.spatialIntSize(),
                expandFrom = Alignment.Top,
            ) + fadeIn(animationSpec = ShiftMotion.effectEnterFloat()),
        exit =
            shrinkVertically(
                animationSpec = ShiftMotion.spatialIntSize(),
                shrinkTowards = Alignment.Top,
            ) + fadeOut(animationSpec = ShiftMotion.effectExitFloat()),
        label = "error_banner_visibility",
    ) {
        when (val displayed = if (errorBanner != HomeErrorBanner.None) errorBanner else lastBanner) {
            HomeErrorBanner.None -> {
                Unit
            }

            HomeErrorBanner.PermissionDenied -> {
                BannerSurface(
                    message = "Calendar access was revoked. Grant permission to view and save shifts.",
                    actionLabel = if (onRequestPermission != null) "Grant" else "Retry",
                    onActionClick = onRequestPermission ?: onRetry,
                    tag = "error_permission_banner",
                )
            }

            HomeErrorBanner.TargetCalendarMissing -> {
                BannerSurface(
                    message = "Your selected shift calendar was removed externally. Pick another calendar.",
                    actionLabel = if (onOpenSettings != null) "Choose calendar" else "Retry",
                    onActionClick = onOpenSettings ?: onRetry,
                    tag = "error_missing_calendar_banner",
                )
            }

            is HomeErrorBanner.ProviderFailure -> {
                BannerSurface(
                    message = displayed.message,
                    actionLabel = "Retry",
                    onActionClick = onRetry,
                    tag = "error_provider_banner",
                )
            }
        }
    }
}

@Composable
private fun EmptyShiftTypesBanner(onNavigateToShiftTypes: () -> Unit) {
    BannerSurface(
        message = "No shift types yet. Create your first shift type to start entering shifts.",
        actionLabel = "Add type",
        onActionClick = onNavigateToShiftTypes,
        tag = "empty_shift_types_banner",
    )
}

@Composable
private fun BannerSurface(
    message: String,
    actionLabel: String,
    onActionClick: () -> Unit,
    tag: String,
) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .testTag(tag),
        shape = MaterialTheme.shapes.medium,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onActionClick) {
                Text(text = actionLabel)
            }
        }
    }
}

private const val MONTH_RANGE_YEARS = 5L
private const val FAB_ANIM_SCALE = 0.88f
private const val FAB_ENTER_DELAY_MS = 60
private const val FAB_RESTING_END_MARGIN_DP = 16
private const val FAB_RESTING_BOTTOM_MARGIN_DP = 16
private const val BOTTOM_BAR_TONAL_ELEVATION_DP = 4
private const val BOTTOM_BAR_SHADOW_ELEVATION_DP = 6
