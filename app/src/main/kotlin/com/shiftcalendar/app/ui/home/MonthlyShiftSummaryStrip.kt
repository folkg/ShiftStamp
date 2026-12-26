package com.shiftcalendar.app.ui.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shiftcalendar.app.ui.theme.ShiftMotion
import com.shiftcalendar.core.domain.model.ArgbColor
import com.shiftcalendar.core.domain.model.ShiftAssignment
import com.shiftcalendar.core.domain.model.ShiftType
import com.shiftcalendar.core.domain.model.ShiftTypeId
import com.shiftcalendar.core.domain.time.ScheduleCalculator
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle

/**
 * Fixed-height monthly summary header strip.
 * Keeps constant height between populated and empty months so horizontal swiping
 * never triggers vertical layout shifts on the calendar grid below.
 */
@Composable
fun MonthlyShiftSummaryStrip(
    counts: ImmutableList<MonthlyShiftCount>,
    modifier: Modifier = Modifier,
    displayedMonth: YearMonth? = null,
) {
    val locale = LocalLocale.current.platformLocale
    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .height((STRIP_HEIGHT_DP * fontScale).dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        AnimatedContent(
            targetState = counts.isNotEmpty(),
            transitionSpec = {
                fadeIn(animationSpec = ShiftMotion.effectEnterFloat()) togetherWith
                    fadeOut(animationSpec = ShiftMotion.effectExitFloat())
            },
            label = "monthly_shift_summary_content",
        ) { hasShifts ->
            if (!hasShifts) {
                val emptyText =
                    if (displayedMonth != null) {
                        "No shifts in ${displayedMonth.month.getDisplayName(TextStyle.FULL, locale)}"
                    } else {
                        "No shifts this month"
                    }
                Text(
                    text = emptyText,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = EMPTY_LABEL_ALPHA),
                    maxLines = 1,
                    modifier =
                        Modifier
                            .padding(horizontal = ROW_H_PADDING_DP.dp)
                            .testTag("monthly_shift_summary_empty"),
                )
            } else {
                LazyRow(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .horizontalEdgeFade()
                            .testTag("monthly_shift_summary"),
                    contentPadding = PaddingValues(horizontal = ROW_H_PADDING_DP.dp),
                    horizontalArrangement = Arrangement.spacedBy(ROW_ITEM_SPACING_DP.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    items(items = counts, key = { item -> item.typeId.value }) { item ->
                        MonthlyShiftCountPill(
                            item = item,
                            modifier =
                                Modifier.animateItem(
                                    fadeInSpec = ShiftMotion.effectEnterFloat(),
                                    fadeOutSpec = ShiftMotion.effectExitFloat(),
                                    placementSpec = ShiftMotion.spatialIntOffset(),
                                ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthlyShiftCountPill(
    item: MonthlyShiftCount,
    modifier: Modifier = Modifier,
) {
    val foregroundColor =
        if (ScheduleCalculator.shouldUseLightForeground(item.color)) {
            Color.White
        } else {
            Color(DARK_COUNT_TEXT_ARGB)
        }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(BADGE_LABEL_SPACING_DP.dp),
        modifier =
            modifier
                .semantics(mergeDescendants = true) {}
                .testTag("month_count_${item.typeId.value}"),
    ) {
        Box(
            modifier =
                Modifier
                    .defaultMinSize(
                        minWidth = COUNT_BADGE_SIZE_DP.dp,
                        minHeight = COUNT_BADGE_SIZE_DP.dp,
                    ).clip(RoundedCornerShape(BADGE_PILL_PERCENT))
                    .background(Color(item.color.value))
                    .padding(horizontal = COUNT_BADGE_H_PADDING_DP.dp),
            contentAlignment = Alignment.Center,
        ) {
            AnimatedContent(
                targetState = item.count,
                transitionSpec = {
                    val isIncrease = targetState > initialState
                    val enter =
                        slideInVertically(animationSpec = ShiftMotion.spatialFastIntOffset()) { height ->
                            if (isIncrease) height else -height
                        } + fadeIn(animationSpec = ShiftMotion.effectEnterFloat())
                    val exit =
                        slideOutVertically(animationSpec = ShiftMotion.spatialFastIntOffset()) { height ->
                            if (isIncrease) -height else height
                        } + fadeOut(animationSpec = ShiftMotion.effectExitFloat())
                    (enter togetherWith exit).using(SizeTransform(clip = true))
                },
                label = "month_count_tick_${item.typeId.value}",
            ) { animatedCount ->
                Text(
                    text = animatedCount.toString(),
                    color = foregroundColor,
                    style =
                        MaterialTheme.typography.labelSmall.copy(
                            fontSize = COUNT_TEXT_SP.sp,
                            lineHeight = COUNT_TEXT_SP.sp,
                            fontWeight = FontWeight.Bold,
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                            lineHeightStyle =
                                LineHeightStyle(
                                    alignment = LineHeightStyle.Alignment.Center,
                                    trim = LineHeightStyle.Trim.Both,
                                ),
                        ),
                    maxLines = 1,
                )
            }
        }
        Text(
            text = item.name,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
        )
    }
}

private fun Modifier.horizontalEdgeFade(): Modifier =
    this
        .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
        .drawWithContent {
            drawContent()
            val fadePx = EDGE_FADE_DP.dp.toPx()
            if (size.width > fadePx * 2f) {
                drawRect(
                    brush =
                        Brush.horizontalGradient(
                            0f to Color.Transparent,
                            (fadePx / size.width) to Color.Black,
                            (1f - fadePx / size.width) to Color.Black,
                            1f to Color.Transparent,
                        ),
                    blendMode = BlendMode.DstIn,
                )
            }
        }

internal fun computeMonthlyShiftCounts(
    month: YearMonth,
    assignments: Map<LocalDate, ShiftAssignment>,
    shiftTypes: List<ShiftType>,
    shiftTypesById: Map<ShiftTypeId, ShiftType>,
): ImmutableList<MonthlyShiftCount> {
    val grouped =
        assignments.entries
            .filter { (date, _) -> YearMonth.from(date) == month }
            .groupBy { (_, assignment) -> assignment.typeId }
    if (grouped.isEmpty()) return persistentListOf()

    val knownIds = HashSet<ShiftTypeId>(shiftTypes.size)
    val orderedKnown =
        shiftTypes.mapNotNull { type ->
            knownIds.add(type.id)
            val count = grouped[type.id]?.size ?: 0
            if (count > 0) MonthlyShiftCount(type.id, type.name, type.color, count) else null
        }
    val unmapped =
        grouped.entries
            .filter { (id, _) -> id !in knownIds }
            .map { (id, entries) ->
                val sample = entries.first().value
                val resolvedType = shiftTypesById[id]
                MonthlyShiftCount(
                    typeId = id,
                    name = resolvedType?.name ?: sample.typeSnapshot?.name ?: FALLBACK_SHIFT_NAME,
                    color = resolvedType?.color ?: sample.typeSnapshot?.color ?: ArgbColor(FALLBACK_COLOR_ARGB),
                    count = entries.size,
                )
            }.sortedBy { item -> item.name }
    return (orderedKnown + unmapped).toImmutableList()
}

private const val STRIP_HEIGHT_DP = 32
private const val EDGE_FADE_DP = 14
private const val EMPTY_LABEL_ALPHA = 0.65f
private const val ROW_H_PADDING_DP = 16
private const val ROW_ITEM_SPACING_DP = 14
private const val BADGE_LABEL_SPACING_DP = 6
private const val COUNT_BADGE_SIZE_DP = 22
private const val COUNT_BADGE_H_PADDING_DP = 5
private const val BADGE_PILL_PERCENT = 50
private const val COUNT_TEXT_SP = 11
private const val DARK_COUNT_TEXT_ARGB = 0xFF111318
private const val FALLBACK_COLOR_ARGB = 0xFF78909C.toInt()
private const val FALLBACK_SHIFT_NAME = "Shift"
