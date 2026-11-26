package com.shiftcalendar.app.ui.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.YearMonth

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeTopBar(
    uiState: HomeUiState,
    onAction: (HomeAction) -> Unit,
    onNavigateToShiftTypes: () -> Unit,
    onNavigateToSettings: (() -> Unit)?,
    modifier: Modifier = Modifier,
    displayedMonth: YearMonth = uiState.visibleMonth,
) {
    val topBarColors =
        TopAppBarDefaults.topAppBarColors(
            containerColor = Color.Transparent,
            scrolledContainerColor = Color.Transparent,
        )
    when (uiState.entryMode) {
        HomeEntryMode.View -> {
            ViewModeTopBar(
                displayedMonth = displayedMonth,
                today = uiState.today,
                isReadOnlyCalendar = uiState.isReadOnlyCalendar,
                onAction = onAction,
                onNavigateToShiftTypes = onNavigateToShiftTypes,
                onNavigateToSettings = onNavigateToSettings,
                modifier = modifier,
            )
        }

        is HomeEntryMode.Stamp -> {
            TopAppBar(
                modifier = modifier,
                title = { Text(text = "Stamp Mode") },
                colors = topBarColors,
            )
        }

        is HomeEntryMode.MultiSelect -> {
            TopAppBar(
                modifier = modifier,
                title = { Text(text = "Select Days") },
                colors = topBarColors,
            )
        }

        is HomeEntryMode.CopyPreview -> {
            TopAppBar(
                modifier = modifier,
                title = { Text(text = "Copy previous month") },
                colors = topBarColors,
                actions = {
                    TextButton(onClick = { onAction(HomeAction.ExitEntryMode) }) {
                        Text(text = "Cancel")
                    }
                },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ViewModeTopBar(
    displayedMonth: YearMonth,
    today: LocalDate,
    isReadOnlyCalendar: Boolean,
    onAction: (HomeAction) -> Unit,
    onNavigateToShiftTypes: () -> Unit,
    onNavigateToSettings: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val todayMonth = YearMonth.from(today)

    TopAppBar(
        modifier = modifier,
        colors =
            TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent,
                scrolledContainerColor = Color.Transparent,
            ),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier =
                    Modifier
                        .clickable { onAction(HomeAction.JumpToToday) }
                        .testTag("month_title"),
            ) {
                AnimatedContent(
                    targetState = displayedMonth,
                    transitionSpec = {
                        val isForward = targetState.isAfter(initialState)
                        val enter =
                            slideInVertically(
                                animationSpec = tween(TITLE_ANIM_DURATION_MS),
                                initialOffsetY = { height ->
                                    if (isForward) height / SLIDE_OFFSET_DIVISOR else -height / SLIDE_OFFSET_DIVISOR
                                },
                            ) + fadeIn(animationSpec = tween(TITLE_ANIM_DURATION_MS))
                        val exit =
                            slideOutVertically(
                                animationSpec = tween(EXIT_ANIM_DURATION_MS),
                                targetOffsetY = { height ->
                                    if (isForward) -height / SLIDE_OFFSET_DIVISOR else height / SLIDE_OFFSET_DIVISOR
                                },
                            ) + fadeOut(animationSpec = tween(EXIT_ANIM_DURATION_MS))
                        (enter togetherWith exit).using(SizeTransform(clip = false))
                    },
                    label = "month_title_anim",
                ) { month ->
                    Text(
                        text = formatMonthYear(month),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }
        },
        actions = {
            AnimatedVisibility(
                visible = displayedMonth != todayMonth,
                enter =
                    fadeIn(animationSpec = tween(TODAY_BTN_ANIM_MS)) +
                        scaleIn(
                            animationSpec = tween(TODAY_BTN_ANIM_MS),
                            initialScale = TODAY_BTN_SCALE,
                        ),
                exit =
                    fadeOut(animationSpec = tween(EXIT_ANIM_DURATION_MS)) +
                        scaleOut(
                            animationSpec = tween(EXIT_ANIM_DURATION_MS),
                            targetScale = TODAY_BTN_SCALE,
                        ),
                label = "today_btn_anim",
            ) {
                IconButton(
                    onClick = { onAction(HomeAction.JumpToToday) },
                    modifier = Modifier.testTag("today_btn"),
                ) {
                    DynamicTodayIcon(dayOfMonth = today.dayOfMonth)
                }
            }
            IconButton(
                onClick = { menuExpanded = true },
                modifier = Modifier.testTag("home_overflow_btn"),
            ) {
                Icon(imageVector = Icons.Filled.MoreVert, contentDescription = "More options")
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
            ) {
                if (!isReadOnlyCalendar) {
                    DropdownMenuItem(
                        text = { Text(text = "Shift Types") },
                        leadingIcon = { Icon(imageVector = Icons.Outlined.Style, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onNavigateToShiftTypes()
                        },
                        modifier = Modifier.testTag("menu_shift_types"),
                    )
                    DropdownMenuItem(
                        text = { Text(text = "Copy previous month") },
                        leadingIcon = { Icon(imageVector = Icons.Outlined.ContentCopy, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onAction(HomeAction.OpenCopyPreviousMonth)
                        },
                        modifier = Modifier.testTag("menu_copy_month"),
                    )
                }
                if (onNavigateToSettings != null) {
                    DropdownMenuItem(
                        text = { Text(text = "Settings") },
                        leadingIcon = { Icon(imageVector = Icons.Outlined.Settings, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onNavigateToSettings()
                        },
                        modifier = Modifier.testTag("menu_settings"),
                    )
                }
            }
        },
    )
}

@Composable
private fun DynamicTodayIcon(dayOfMonth: Int) {
    val tint = LocalContentColor.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.semantics { contentDescription = "Today" },
    ) {
        Row(
            modifier = Modifier.width(TODAY_RING_SPAN_DP.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                modifier =
                    Modifier
                        .size(width = TODAY_RING_WIDTH_DP.dp, height = TODAY_RING_HEIGHT_DP.dp)
                        .background(tint, RoundedCornerShape(1.dp)),
            )
            Box(
                modifier =
                    Modifier
                        .size(width = TODAY_RING_WIDTH_DP.dp, height = TODAY_RING_HEIGHT_DP.dp)
                        .background(tint, RoundedCornerShape(1.dp)),
            )
        }
        Column(
            modifier =
                Modifier
                    .size(width = TODAY_BODY_SIZE_DP.dp, height = TODAY_BODY_HEIGHT_DP.dp)
                    .border(
                        width = TODAY_BORDER_DP.dp,
                        color = tint,
                        shape = RoundedCornerShape(TODAY_CORNER_DP.dp),
                    ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(TODAY_HEADER_STRIP_DP.dp)
                        .background(tint),
            )
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = dayOfMonth.toString(),
                    style =
                        MaterialTheme.typography.labelSmall.copy(
                            fontSize = TODAY_DAY_SP.sp,
                            lineHeight = TODAY_DAY_SP.sp,
                            fontWeight = FontWeight.Bold,
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                            lineHeightStyle =
                                LineHeightStyle(
                                    alignment = LineHeightStyle.Alignment.Center,
                                    trim = LineHeightStyle.Trim.Both,
                                ),
                        ),
                    color = tint,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }
        }
    }
}

private const val TITLE_ANIM_DURATION_MS = 200
private const val EXIT_ANIM_DURATION_MS = 140
private const val TODAY_BTN_ANIM_MS = 180
private const val TODAY_BTN_SCALE = 0.85f
private const val SLIDE_OFFSET_DIVISOR = 3
private const val TODAY_RING_SPAN_DP = 10
private const val TODAY_RING_WIDTH_DP = 2
private const val TODAY_RING_HEIGHT_DP = 2
private const val TODAY_BODY_SIZE_DP = 20
private const val TODAY_BODY_HEIGHT_DP = 18
private const val TODAY_BORDER_DP = 1.75f
private const val TODAY_CORNER_DP = 3
private const val TODAY_HEADER_STRIP_DP = 3
private const val TODAY_DAY_SP = 10
