package com.shiftcalendar.app.ui.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kizitonwose.calendar.core.CalendarDay
import com.kizitonwose.calendar.core.DayPosition
import com.shiftcalendar.app.ui.theme.ShiftColorPalette
import com.shiftcalendar.app.ui.theme.ShiftMotion
import com.shiftcalendar.core.domain.model.ArgbColor
import com.shiftcalendar.core.domain.model.ExternalCalendarEvent
import com.shiftcalendar.core.domain.model.ShiftAssignment
import com.shiftcalendar.core.domain.model.ShiftSchedule
import com.shiftcalendar.core.domain.model.ShiftType
import com.shiftcalendar.core.domain.time.ScheduleCalculator
import kotlinx.collections.immutable.ImmutableList
import java.time.LocalDate

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DayCell(
    day: CalendarDay,
    isToday: Boolean,
    isWeekend: Boolean,
    isEndOfWeek: Boolean,
    assignment: ShiftAssignment?,
    shiftType: ShiftType?,
    overlayEvents: ImmutableList<ExternalCalendarEvent>,
    cellModeState: DayCellModeState,
    onTap: (LocalDate) -> Unit,
    onLongPress: ((LocalDate) -> Unit)?,
    modifier: Modifier = Modifier,
    cornerFlags: DayCellCornerFlags = DayCellCornerFlags(),
) {
    val isInMonth = day.position == DayPosition.MonthDate
    val haptics = LocalHapticFeedback.current
    val description = buildCellContentDescription(day.date, assignment, shiftType, overlayEvents.size)
    val hairlineColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = HAIRLINE_ALPHA)
    val baseBackgroundColor =
        when {
            isToday && cellModeState == DayCellModeState.Normal -> {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = TODAY_CELL_BG_ALPHA)
            }

            isWeekend && cellModeState == DayCellModeState.Normal -> {
                MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = WEEKEND_BG_ALPHA)
            }

            else -> {
                Color.Transparent
            }
        }

    Box(
        modifier =
            modifier
                .fillMaxSize()
                .background(baseBackgroundColor)
                .drawBehind {
                    val strokePx = HAIRLINE_WIDTH_DP.dp.toPx()
                    val halfStroke = strokePx / HALF_DIVISOR
                    drawLine(
                        color = hairlineColor,
                        start = Offset(x = 0f, y = size.height - halfStroke),
                        end = Offset(x = size.width, y = size.height - halfStroke),
                        strokeWidth = strokePx,
                    )
                    if (!isEndOfWeek) {
                        drawLine(
                            color = hairlineColor,
                            start = Offset(x = size.width - halfStroke, y = 0f),
                            end = Offset(x = size.width - halfStroke, y = size.height),
                            strokeWidth = strokePx,
                        )
                    }
                }.combinedClickable(
                    onClick = { onTap(day.date) },
                    onLongClick =
                        onLongPress?.let { handler ->
                            {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                handler(day.date)
                            }
                        },
                ).testTag("day_${day.date}")
                .semantics { contentDescription = description },
    ) {
        CellModeOverlayBox(
            cellModeState = cellModeState,
            cornerFlags = cornerFlags,
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(HIGHLIGHT_INSET_DP.dp),
        )
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .alpha(if (isInMonth) 1f else OUT_OF_MONTH_ALPHA)
                    .padding(horizontal = 4.dp, vertical = 4.dp),
        ) {
            DayCellHeader(
                dayNumber = day.date.dayOfMonth,
                isToday = isToday,
                isOvernight = (assignment?.schedule as? ShiftSchedule.Timed)?.crossesMidnight == true,
                hasNote = !assignment?.note.isNullOrBlank(),
                cellModeState = cellModeState,
            )
            Spacer(modifier = Modifier.height(2.dp))
            HeroShiftTile(
                assignment = assignment,
                shiftType = shiftType,
                cellModeState = cellModeState,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .weight(1f),
            )
            OverlayEventsStrip(overlayEvents = overlayEvents)
        }
    }
}

@Composable
private fun CellModeOverlayBox(
    cellModeState: DayCellModeState,
    cornerFlags: DayCellCornerFlags,
    modifier: Modifier = Modifier,
) {
    val (targetFill, targetBorder) = resolveCellOverlayColors(cellModeState)
    val animatedFill by animateColorAsState(
        targetValue = targetFill,
        animationSpec = ShiftMotion.effectColor(),
        label = "cell_mode_fill",
    )
    val animatedBorder by animateColorAsState(
        targetValue = targetBorder,
        animationSpec = ShiftMotion.effectColor(),
        label = "cell_mode_border",
    )
    if (animatedFill == Color.Transparent && animatedBorder == Color.Transparent) {
        return
    }
    val highlightShape = resolveCellHighlightShape(cornerFlags)
    val borderWidth =
        when (cellModeState) {
            is DayCellModeState.CopyProposed -> if (cellModeState.isExcluded) 1.dp else COPY_BORDER_WIDTH_DP.dp
            else -> 2.dp
        }
    Box(
        modifier =
            modifier
                .background(color = animatedFill, shape = highlightShape)
                .border(width = borderWidth, color = animatedBorder, shape = highlightShape),
    )
}

@Composable
private fun resolveCellOverlayColors(cellModeState: DayCellModeState): Pair<Color, Color> =
    when (cellModeState) {
        DayCellModeState.Normal -> {
            Color.Transparent to Color.Transparent
        }

        DayCellModeState.StampCursor -> {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = CURSOR_BG_ALPHA) to
                MaterialTheme.colorScheme.primary
        }

        DayCellModeState.MultiSelected -> {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = SELECTED_BG_ALPHA) to
                MaterialTheme.colorScheme.primary
        }

        is DayCellModeState.CopyProposed -> {
            val fill =
                if (cellModeState.isExcluded) {
                    Color.Transparent
                } else {
                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = CURSOR_BG_ALPHA)
                }
            val border =
                when {
                    cellModeState.isExcluded -> MaterialTheme.colorScheme.outline.copy(alpha = CELL_OUTLINE_ALPHA)
                    cellModeState.willOverwrite -> MaterialTheme.colorScheme.tertiary
                    else -> MaterialTheme.colorScheme.secondary
                }
            fill to border
        }
    }

private fun resolveCellHighlightShape(cornerFlags: DayCellCornerFlags): RoundedCornerShape =
    RoundedCornerShape(
        topStart = (if (cornerFlags.isTopStart) OUTER_HIGHLIGHT_CORNER_DP else HIGHLIGHT_CORNER_DP).dp,
        topEnd = (if (cornerFlags.isTopEnd) OUTER_HIGHLIGHT_CORNER_DP else HIGHLIGHT_CORNER_DP).dp,
        bottomStart = (if (cornerFlags.isBottomStart) OUTER_HIGHLIGHT_CORNER_DP else HIGHLIGHT_CORNER_DP).dp,
        bottomEnd = (if (cornerFlags.isBottomEnd) OUTER_HIGHLIGHT_CORNER_DP else HIGHLIGHT_CORNER_DP).dp,
    )

@Composable
private fun DayCellHeader(
    dayNumber: Int,
    isToday: Boolean,
    isOvernight: Boolean,
    hasNote: Boolean,
    cellModeState: DayCellModeState,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier =
                if (isToday) {
                    Modifier
                        .size(TODAY_BADGE_DP.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                } else {
                    Modifier.size(TODAY_BADGE_DP.dp)
                },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = dayNumber.toString(),
                style =
                    MaterialTheme.typography.labelSmall.copy(
                        fontSize = DAY_NUMBER_SP.sp,
                        lineHeight = DAY_NUMBER_SP.sp,
                        fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                        lineHeightStyle =
                            LineHeightStyle(
                                alignment = LineHeightStyle.Alignment.Center,
                                trim = LineHeightStyle.Trim.Both,
                            ),
                    ),
                textAlign = TextAlign.Center,
                color =
                    if (isToday) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isOvernight) {
                Icon(
                    imageVector = Icons.Outlined.NightsStay,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(10.dp),
                )
            }
            if (hasNote) {
                Box(
                    modifier =
                        Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                )
            }
            if (cellModeState is DayCellModeState.MultiSelected) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(12.dp),
                )
            }
        }
    }
}

@Composable
private fun HeroShiftTile(
    assignment: ShiftAssignment?,
    shiftType: ShiftType?,
    cellModeState: DayCellModeState,
    modifier: Modifier = Modifier,
) {
    val activePreview =
        (cellModeState as? DayCellModeState.CopyProposed)?.takeUnless { preview -> preview.isExcluded }
    val displayAssignment = activePreview?.proposedAssignment ?: assignment
    val displayType = activePreview?.proposedType ?: shiftType

    var lastRenderedAssignment by remember { mutableStateOf(displayAssignment) }
    var lastRenderedType by remember { mutableStateOf(displayType) }
    if (displayAssignment != null) {
        lastRenderedAssignment = displayAssignment
        lastRenderedType = displayType
    }

    val hasTile = displayAssignment != null
    val tileScale by animateFloatAsState(
        targetValue = if (hasTile) 1f else TILE_HIDDEN_SCALE,
        animationSpec = ShiftMotion.spatialSnappy(),
        label = "hero_tile_scale",
    )
    val targetAlpha = resolveTileTargetAlpha(hasTile = hasTile, isPreview = activePreview != null)
    val tileVisibilityAlpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = if (hasTile) ShiftMotion.effectEnterFloat() else ShiftMotion.effectExitFloat(),
        label = "hero_tile_alpha",
    )

    val renderedAssignment = displayAssignment ?: lastRenderedAssignment
    val renderedType = displayType ?: lastRenderedType
    if (renderedAssignment == null || tileVisibilityAlpha <= TILE_MIN_ALPHA) {
        Spacer(modifier = modifier)
        return
    }

    val visuals = resolveHeroTileVisuals(renderedAssignment, renderedType)
    val animatedBgColor by animateColorAsState(
        targetValue = visuals.backgroundColor,
        animationSpec = ShiftMotion.effectColor(),
        label = "hero_tile_bg",
    )

    Box(
        modifier =
            modifier
                .graphicsLayer {
                    scaleX = tileScale
                    scaleY = tileScale
                    alpha = tileVisibilityAlpha
                }.clip(RoundedCornerShape(TILE_CORNER_DP.dp))
                .background(animatedBgColor)
                .padding(horizontal = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = visuals.shortCodeText,
            color = visuals.foregroundColor,
            fontSize = SHIFT_CODE_SP.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
        )
    }
}

private data class HeroTileVisuals(
    val shortCodeText: String,
    val backgroundColor: Color,
    val foregroundColor: Color,
)

private fun resolveTileTargetAlpha(
    hasTile: Boolean,
    isPreview: Boolean,
): Float =
    when {
        !hasTile -> 0f
        isPreview -> PREVIEW_TILE_ALPHA
        else -> 1f
    }

@Composable
private fun resolveHeroTileVisuals(
    assignment: ShiftAssignment,
    shiftType: ShiftType?,
): HeroTileVisuals {
    val argbColor: ArgbColor? = shiftType?.color ?: assignment.typeSnapshot?.color
    val shortCodeText = shiftType?.shortCode?.value ?: assignment.typeSnapshot?.shortCode?.value ?: "?"
    return remember(argbColor, shortCodeText) {
        val bg = if (argbColor != null) Color(argbColor.value) else ShiftColorPalette.FallbackTileBackground
        val fg =
            if (argbColor == null || ScheduleCalculator.shouldUseLightForeground(argbColor)) {
                Color.White
            } else {
                Color(DARK_TILE_INK_ARGB)
            }
        HeroTileVisuals(shortCodeText = shortCodeText, backgroundColor = bg, foregroundColor = fg)
    }
}

@Composable
private fun OverlayEventsStrip(overlayEvents: ImmutableList<ExternalCalendarEvent>) {
    if (overlayEvents.isEmpty()) {
        Spacer(modifier = Modifier.height(OVERLAY_EMPTY_HEIGHT_DP.dp))
        return
    }
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(top = 2.dp),
        verticalArrangement = Arrangement.spacedBy(1.dp),
    ) {
        OverlayEventRow(event = overlayEvents[0])
        if (overlayEvents.size == 2) {
            OverlayEventRow(event = overlayEvents[1])
        } else if (overlayEvents.size > 2) {
            Text(
                text = "+${overlayEvents.size - 1} more",
                fontSize = OVERLAY_TEXT_SP.sp,
                lineHeight = OVERLAY_LINE_HEIGHT_SP.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun OverlayEventRow(event: ExternalCalendarEvent) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(OVERLAY_ROW_HEIGHT_DP.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier =
                Modifier
                    .width(2.dp)
                    .fillMaxHeight()
                    .background(Color(event.calendarColor.value)),
        )
        Spacer(modifier = Modifier.width(3.dp))
        Text(
            text = event.title,
            fontSize = OVERLAY_TEXT_SP.sp,
            lineHeight = OVERLAY_LINE_HEIGHT_SP.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun buildCellContentDescription(
    date: LocalDate,
    assignment: ShiftAssignment?,
    shiftType: ShiftType?,
    overlayCount: Int,
): String {
    val shiftLabel = shiftType?.name ?: assignment?.typeSnapshot?.name ?: "No shift"
    return if (overlayCount > 0) {
        "$date, $shiftLabel, $overlayCount events"
    } else {
        "$date, $shiftLabel"
    }
}

private const val HIGHLIGHT_CORNER_DP = 8
private const val OUTER_HIGHLIGHT_CORNER_DP = 14
private const val HIGHLIGHT_INSET_DP = 2
private const val TILE_CORNER_DP = 9
private const val HAIRLINE_WIDTH_DP = 0.5f
private const val COPY_BORDER_WIDTH_DP = 1.5f
private const val HALF_DIVISOR = 2f
private const val HAIRLINE_ALPHA = 0.65f
private const val TODAY_CELL_BG_ALPHA = 0.22f
private const val WEEKEND_BG_ALPHA = 0.55f
private const val TODAY_BADGE_DP = 22
private const val DAY_NUMBER_SP = 11
private const val SHIFT_CODE_SP = 12
private const val OVERLAY_TEXT_SP = 9
private const val OVERLAY_LINE_HEIGHT_SP = 10
private const val OVERLAY_ROW_HEIGHT_DP = 11
private const val OVERLAY_EMPTY_HEIGHT_DP = 12
private const val OUT_OF_MONTH_ALPHA = 0.35f
private const val CELL_OUTLINE_ALPHA = 0.25f
private const val CURSOR_BG_ALPHA = 0.22f
private const val SELECTED_BG_ALPHA = 0.30f
private const val PREVIEW_TILE_ALPHA = 0.8f
private const val TILE_HIDDEN_SCALE = 0.90f
private const val TILE_MIN_ALPHA = 0.01f
private const val DARK_TILE_INK_ARGB = 0xFF111318
