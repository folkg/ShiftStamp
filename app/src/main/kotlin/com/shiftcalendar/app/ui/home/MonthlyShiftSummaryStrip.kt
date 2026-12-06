package com.shiftcalendar.app.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

@Composable
fun MonthlyShiftSummaryStrip(
    counts: ImmutableList<MonthlyShiftCount>,
    modifier: Modifier = Modifier,
) {
    var lastNonEmptyCounts by remember { mutableStateOf(counts) }
    if (counts.isNotEmpty()) {
        lastNonEmptyCounts = counts
    }

    AnimatedVisibility(
        visible = counts.isNotEmpty(),
        modifier = modifier,
        enter =
            expandVertically(
                animationSpec =
                    spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                expandFrom = Alignment.Top,
            ) + fadeIn(animationSpec = tween(STRIP_FADE_IN_MS)),
        exit =
            shrinkVertically(
                animationSpec =
                    spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                shrinkTowards = Alignment.Top,
            ) + fadeOut(animationSpec = tween(STRIP_FADE_OUT_MS)),
        label = "monthly_shift_summary_visibility",
    ) {
        val displayCounts = if (counts.isNotEmpty()) counts else lastNonEmptyCounts
        LazyRow(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 2.dp)
                    .testTag("monthly_shift_summary"),
            contentPadding = PaddingValues(horizontal = ROW_H_PADDING_DP.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(ROW_ITEM_SPACING_DP.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items(items = displayCounts, key = { item -> item.typeId.value }) { item ->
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
                        Modifier
                            .animateItem()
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
                        Text(
                            text = item.count.toString(),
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
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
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
private const val STRIP_FADE_IN_MS = 200
private const val STRIP_FADE_OUT_MS = 140
