package com.shiftcalendar.app.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EditCalendar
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kizitonwose.calendar.compose.rememberCalendarState
import com.kizitonwose.calendar.core.OutDateStyle
import com.shiftcalendar.app.ui.components.DismissibleSnackbarHost
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map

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
    var snackbarHeightPx by remember { mutableIntStateOf(0) }
    val isSnackbarVisible = snackbarHostState.currentSnackbarData != null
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

    HomeScreenEffects(
        calendarState = calendarState,
        snackbarHostState = snackbarHostState,
        scrollRequestId = uiState.scrollRequestId,
        visibleMonth = uiState.visibleMonth,
        snackbar = uiState.snackbar,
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

                if (uiState.shiftTypes.isEmpty() && !uiState.isReadOnlyCalendar) {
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
                MonthlyShiftSummaryStrip(counts = monthlyCounts)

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

        StampFloatingActionButton(
            uiState = uiState,
            isSnackbarVisible = isSnackbarVisible,
            snackbarHeightPx = snackbarHeightPx,
            onClick = { onAction(HomeAction.EnterStampMode) },
            modifier =
                Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = FAB_RESTING_END_MARGIN_DP.dp, bottom = FAB_RESTING_BOTTOM_MARGIN_DP.dp),
        )

        DismissibleSnackbarHost(
            hostState = snackbarHostState,
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 4.dp)
                    .onSizeChanged { size ->
                        if (size.height > 0) {
                            snackbarHeightPx = size.height
                        }
                    },
        )

        val detailDate = uiState.selectedDayDetailDate
        if (detailDate != null) {
            val assignment = uiState.assignments[detailDate]
            DayDetailSheet(
                date = detailDate,
                assignment = assignment,
                shiftType = assignment?.let { item -> uiState.shiftTypesById[item.typeId] },
                allShiftTypes = uiState.shiftTypes,
                overlayEvents = uiState.overlayEventsByDate[detailDate] ?: persistentListOf(),
                onAction = onAction,
                isReadOnly = uiState.isReadOnlyCalendar,
            )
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

    LaunchedEffect(snackbar?.id) {
        val currentSnackbar = snackbar ?: return@LaunchedEffect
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
    isSnackbarVisible: Boolean,
    snackbarHeightPx: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val visible =
        uiState.entryMode == HomeEntryMode.View &&
            uiState.shiftTypes.isNotEmpty() &&
            !uiState.isReadOnlyCalendar
    val density = LocalDensity.current
    val targetLift =
        if (isSnackbarVisible) {
            val snackbarHeightDp =
                if (snackbarHeightPx > 0) {
                    with(density) { snackbarHeightPx.toDp() }
                } else {
                    DEFAULT_SNACKBAR_HEIGHT_DP.dp
                }
            (snackbarHeightDp - FAB_RESTING_BOTTOM_MARGIN_DP.dp).coerceAtLeast(0.dp)
        } else {
            0.dp
        }
    val fabLift by
        animateDpAsState(
            targetValue = targetLift,
            animationSpec =
                spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            label = "stamp_fab_snackbar_lift",
        )
    AnimatedVisibility(
        visible = visible,
        modifier = modifier.offset { IntOffset(x = 0, y = -fabLift.roundToPx()) },
        enter =
            fadeIn(animationSpec = tween(FAB_ENTER_ANIM_MS)) +
                scaleIn(
                    animationSpec = tween(FAB_ENTER_ANIM_MS),
                    initialScale = FAB_ANIM_SCALE,
                ),
        exit =
            fadeOut(animationSpec = tween(FAB_EXIT_ANIM_MS)) +
                scaleOut(
                    animationSpec = tween(FAB_EXIT_ANIM_MS),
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
    if (entryMode != HomeEntryMode.View) {
        lastActiveMode = entryMode
    }

    AnimatedVisibility(
        visible = entryMode != HomeEntryMode.View,
        enter =
            slideInVertically(
                animationSpec =
                    spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                initialOffsetY = { fullHeight -> fullHeight },
            ) + fadeIn(animationSpec = tween(BOTTOM_BAR_FADE_IN_MS)),
        exit =
            slideOutVertically(
                animationSpec = tween(BOTTOM_BAR_EXIT_MS),
                targetOffsetY = { fullHeight -> fullHeight },
            ) + fadeOut(animationSpec = tween(BOTTOM_BAR_EXIT_MS)),
        label = "home_bottom_bar_visibility",
    ) {
        when (val activeMode = if (entryMode != HomeEntryMode.View) entryMode else lastActiveMode) {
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
                    hasRemovableShifts = activeMode.selectedDates.any { date -> uiState.assignments.containsKey(date) },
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
}

@Composable
private fun ErrorBannerCard(
    errorBanner: HomeErrorBanner,
    onRequestPermission: (() -> Unit)?,
    onOpenSettings: (() -> Unit)?,
    onRetry: () -> Unit,
) {
    when (errorBanner) {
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
                message = errorBanner.message,
                actionLabel = "Retry",
                onActionClick = onRetry,
                tag = "error_provider_banner",
            )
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
private const val FAB_ENTER_ANIM_MS = 180
private const val FAB_EXIT_ANIM_MS = 120
private const val FAB_ANIM_SCALE = 0.85f
private const val FAB_RESTING_END_MARGIN_DP = 16
private const val FAB_RESTING_BOTTOM_MARGIN_DP = 16
private const val DEFAULT_SNACKBAR_HEIGHT_DP = 72
private const val BOTTOM_BAR_FADE_IN_MS = 160
private const val BOTTOM_BAR_EXIT_MS = 150
