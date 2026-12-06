package com.shiftcalendar.app.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
fun NextUpcomingBanner(
    upcoming: UpcomingShiftUi?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var lastUpcoming by remember { mutableStateOf(upcoming) }
    if (upcoming != null) {
        lastUpcoming = upcoming
    }

    AnimatedVisibility(
        visible = upcoming != null,
        modifier = modifier,
        enter =
            expandVertically(
                animationSpec =
                    spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                expandFrom = Alignment.Top,
            ) + fadeIn(animationSpec = tween(BANNER_FADE_IN_MS)),
        exit =
            shrinkVertically(
                animationSpec =
                    spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                shrinkTowards = Alignment.Top,
            ) + fadeOut(animationSpec = tween(BANNER_FADE_OUT_MS)),
        label = "upcoming_shift_banner_visibility",
    ) {
        val displayUpcoming = upcoming ?: lastUpcoming ?: return@AnimatedVisibility
        val pillShape = RoundedCornerShape(BANNER_PILL_PERCENT)
        Surface(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .clip(pillShape)
                    .clickable(onClick = onClick)
                    .testTag("upcoming_shift_banner"),
            shape = pillShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border =
                BorderStroke(
                    width = BANNER_BORDER_WIDTH_DP.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = BANNER_BORDER_ALPHA),
                ),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        modifier =
                            Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(Color(displayUpcoming.color.value)),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = displayUpcoming.shiftName,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = displayUpcoming.relativeSummary,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

private const val BANNER_PILL_PERCENT = 50
private const val BANNER_BORDER_WIDTH_DP = 0.5f
private const val BANNER_BORDER_ALPHA = 0.6f
private const val BANNER_FADE_IN_MS = 200
private const val BANNER_FADE_OUT_MS = 140
