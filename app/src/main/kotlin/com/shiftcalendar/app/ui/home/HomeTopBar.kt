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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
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
    when (val mode = uiState.entryMode) {
        HomeEntryMode.View -> {
            ViewModeTopBar(
                displayedMonth = displayedMonth,
                todayMonth = YearMonth.from(uiState.today),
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
            )
        }

        is HomeEntryMode.MultiSelect -> {
            TopAppBar(
                modifier = modifier,
                title = {
                    Text(
                        text = "${mode.selectedDates.size} selected",
                        modifier = Modifier.testTag("multi_select_count"),
                    )
                },
                actions = {
                    if (mode.selectedDates.isNotEmpty()) {
                        TextButton(onClick = { onAction(HomeAction.ClearMultiSelection) }) {
                            Text(text = "Clear selection")
                        }
                    }
                    TextButton(
                        onClick = { onAction(HomeAction.ExitEntryMode) },
                        modifier = Modifier.testTag("multi_select_done_btn"),
                    ) {
                        Text(text = "Done")
                    }
                },
            )
        }

        is HomeEntryMode.CopyPreview -> {
            TopAppBar(
                modifier = modifier,
                title = { Text(text = "Copy previous month") },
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
    todayMonth: YearMonth,
    onAction: (HomeAction) -> Unit,
    onNavigateToShiftTypes: () -> Unit,
    onNavigateToSettings: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    TopAppBar(
        modifier = modifier,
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
                    Icon(imageVector = Icons.Outlined.Today, contentDescription = "Today")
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
                DropdownMenuItem(
                    text = { Text(text = "Shift Types") },
                    onClick = {
                        menuExpanded = false
                        onNavigateToShiftTypes()
                    },
                    modifier = Modifier.testTag("menu_shift_types"),
                )
                DropdownMenuItem(
                    text = { Text(text = "Copy previous month") },
                    onClick = {
                        menuExpanded = false
                        onAction(HomeAction.OpenCopyPreviousMonth)
                    },
                    modifier = Modifier.testTag("menu_copy_month"),
                )
                if (onNavigateToSettings != null) {
                    DropdownMenuItem(
                        text = { Text(text = "Settings") },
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

private const val TITLE_ANIM_DURATION_MS = 200
private const val EXIT_ANIM_DURATION_MS = 140
private const val TODAY_BTN_ANIM_MS = 180
private const val TODAY_BTN_SCALE = 0.85f
private const val SLIDE_OFFSET_DIVISOR = 3
