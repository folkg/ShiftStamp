package com.shiftcalendar.app.ui.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.shiftcalendar.app.ui.theme.ShiftMotion

/**
 * Fixed-height upcoming shift status pill.
 * Reserves a consistent slot height so assigning or removing the first/last upcoming shift
 * never causes vertical layout jumps on the calendar grid below.
 */
@Composable
fun NextUpcomingBanner(
    upcoming: UpcomingShiftUi?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pillShape = RoundedCornerShape(BANNER_PILL_PERCENT)
    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .height((BANNER_SLOT_HEIGHT_DP * fontScale).dp)
                .padding(horizontal = 12.dp, vertical = 4.dp),
    ) {
        AnimatedContent(
            targetState = upcoming,
            transitionSpec = {
                fadeIn(animationSpec = ShiftMotion.effectEnterFloat()) togetherWith
                    fadeOut(animationSpec = ShiftMotion.effectExitFloat())
            },
            label = "upcoming_shift_banner_content",
        ) { currentUpcoming ->
            if (currentUpcoming == null) {
                Surface(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .testTag("upcoming_shift_empty"),
                    shape = pillShape,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border =
                        BorderStroke(
                            width = BANNER_BORDER_WIDTH_DP.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = EMPTY_BORDER_ALPHA),
                        ),
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "No upcoming shifts",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = EMPTY_TEXT_ALPHA),
                            maxLines = 1,
                        )
                    }
                }
            } else {
                Surface(
                    modifier =
                        Modifier
                            .fillMaxSize()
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
                        modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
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
                                        .background(Color(currentUpcoming.color.value)),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = currentUpcoming.shiftName,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = currentUpcoming.relativeSummary,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(CHEVRON_SIZE_DP.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

private const val BANNER_SLOT_HEIGHT_DP = 44
private const val CHEVRON_SIZE_DP = 16
private const val BANNER_PILL_PERCENT = 50
private const val BANNER_BORDER_WIDTH_DP = 0.5f
private const val BANNER_BORDER_ALPHA = 0.6f
private const val EMPTY_BORDER_ALPHA = 0.35f
private const val EMPTY_TEXT_ALPHA = 0.65f
