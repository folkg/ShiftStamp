package com.shiftcalendar.app.ui.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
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
import androidx.compose.foundation.layout.padding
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
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.shiftcalendar.app.ui.theme.ShiftMotion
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
    ViewModeTopBar(
        displayedMonth = displayedMonth,
        today = uiState.today,
        isReadOnlyCalendar = uiState.isReadOnlyCalendar,
        showOverflowMenu = uiState.entryMode == HomeEntryMode.View,
        onAction = onAction,
        onNavigateToShiftTypes = onNavigateToShiftTypes,
        onNavigateToSettings = onNavigateToSettings,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ViewModeTopBar(
    displayedMonth: YearMonth,
    today: LocalDate,
    isReadOnlyCalendar: Boolean,
    showOverflowMenu: Boolean,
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
                        .clip(RoundedCornerShape(TITLE_RIPPLE_CORNER_DP.dp))
                        .clickable { onAction(HomeAction.JumpToToday) }
                        .padding(horizontal = TITLE_H_PADDING_DP.dp, vertical = TITLE_V_PADDING_DP.dp)
                        .testTag("month_title"),
            ) {
                AnimatedContent(
                    targetState = displayedMonth,
                    transitionSpec = {
                        val isForward = targetState.isAfter(initialState)
                        val enter =
                            slideInHorizontally(
                                animationSpec = ShiftMotion.spatialIntOffset(),
                                initialOffsetX = { width ->
                                    if (isForward) width / SLIDE_OFFSET_DIVISOR else -width / SLIDE_OFFSET_DIVISOR
                                },
                            ) + fadeIn(animationSpec = ShiftMotion.effectEnterFloat(delayMillis = TITLE_FADE_DELAY_MS))
                        val exit =
                            slideOutHorizontally(
                                animationSpec = ShiftMotion.spatialIntOffset(),
                                targetOffsetX = { width ->
                                    if (isForward) -width / SLIDE_OFFSET_DIVISOR else width / SLIDE_OFFSET_DIVISOR
                                },
                            ) + fadeOut(animationSpec = ShiftMotion.effectExitFloat())
                        (enter togetherWith exit).using(
                            SizeTransform(clip = true) { _, _ -> ShiftMotion.spatialIntSize() },
                        )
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
                    fadeIn(animationSpec = ShiftMotion.effectEnterFloat()) +
                        scaleIn(
                            animationSpec = ShiftMotion.spatialFast(),
                            initialScale = TODAY_BTN_SCALE,
                        ),
                exit =
                    fadeOut(animationSpec = ShiftMotion.effectExitFloat()) +
                        scaleOut(
                            animationSpec = ShiftMotion.spatialFast(),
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
            AnimatedVisibility(
                visible = showOverflowMenu,
                enter = fadeIn(animationSpec = ShiftMotion.effectEnterFloat()),
                exit = fadeOut(animationSpec = ShiftMotion.effectExitFloat()),
                label = "overflow_btn_anim",
            ) {
                Box {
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
                                leadingIcon = {
                                    Icon(imageVector = Icons.Outlined.ContentCopy, contentDescription = null)
                                },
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
                                leadingIcon = {
                                    Icon(imageVector = Icons.Outlined.Settings, contentDescription = null)
                                },
                                onClick = {
                                    menuExpanded = false
                                    onNavigateToSettings()
                                },
                                modifier = Modifier.testTag("menu_settings"),
                            )
                        }
                    }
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

private const val TODAY_BTN_SCALE = 0.8f
private const val SLIDE_OFFSET_DIVISOR = 4
private const val TITLE_FADE_DELAY_MS = 45
private const val TITLE_RIPPLE_CORNER_DP = 8
private const val TITLE_H_PADDING_DP = 4
private const val TITLE_V_PADDING_DP = 2
private const val TODAY_RING_SPAN_DP = 10
private const val TODAY_RING_WIDTH_DP = 2
private const val TODAY_RING_HEIGHT_DP = 2
private const val TODAY_BODY_SIZE_DP = 20
private const val TODAY_BODY_HEIGHT_DP = 18
private const val TODAY_BORDER_DP = 1.75f
private const val TODAY_CORNER_DP = 3
private const val TODAY_HEADER_STRIP_DP = 3
private const val TODAY_DAY_SP = 10
