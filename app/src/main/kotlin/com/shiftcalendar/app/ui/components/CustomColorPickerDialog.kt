package com.shiftcalendar.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shiftcalendar.core.domain.model.ArgbColor
import com.shiftcalendar.core.domain.time.ScheduleCalculator

@Composable
fun CustomColorPickerDialog(
    initialColor: ArgbColor,
    previewCode: String,
    onConfirm: (ArgbColor) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val initialHsv = remember(initialColor) { argbToHsv(initialColor) }
    var hue by remember(initialColor) { mutableFloatStateOf(initialHsv.first) }
    var saturation by remember(initialColor) { mutableFloatStateOf(initialHsv.second) }
    var brightness by remember(initialColor) { mutableFloatStateOf(initialHsv.third) }

    val currentColor = Color.hsv(hue = hue.coerceIn(0f, FULL_HUE_DEGREES), saturation = saturation, value = brightness)
    val currentArgb = ArgbColor(currentColor.toArgb())
    val foregroundColor =
        if (ScheduleCalculator.shouldUseLightForeground(currentArgb)) {
            Color.White
        } else {
            Color(DARK_INK_ARGB)
        }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier.testTag("custom_color_picker_dialog"),
        title = { Text(text = "Pick a color") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(width = PREVIEW_WIDTH_DP.dp, height = PREVIEW_HEIGHT_DP.dp)
                            .clip(RoundedCornerShape(PREVIEW_CORNER_DP.dp))
                            .background(currentColor),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = previewCode,
                        color = foregroundColor,
                        fontWeight = FontWeight.Bold,
                        fontSize = PREVIEW_FONT_SP.sp,
                        maxLines = 1,
                    )
                }
                SaturationValuePanel(
                    hue = hue,
                    saturation = saturation,
                    brightness = brightness,
                    selectedColor = currentColor,
                    onChange = { nextSat, nextVal ->
                        saturation = nextSat
                        brightness = nextVal
                    },
                )
                HueSliderBar(
                    hue = hue,
                    onHueChange = { nextHue -> hue = nextHue },
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(currentArgb) },
                modifier = Modifier.testTag("custom_color_apply_btn"),
            ) {
                Text(text = "Apply")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "Cancel")
            }
        },
    )
}

@Composable
private fun SaturationValuePanel(
    hue: Float,
    saturation: Float,
    brightness: Float,
    selectedColor: Color,
    onChange: (Float, Float) -> Unit,
) {
    val latestOnChange by rememberUpdatedState(onChange)
    val hueColor = Color.hsv(hue = hue.coerceIn(0f, FULL_HUE_DEGREES), saturation = 1f, value = 1f)
    val shape = RoundedCornerShape(SV_CORNER_DP.dp)
    Canvas(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(SV_PANEL_HEIGHT_DP.dp)
                .clip(shape)
                .border(width = 1.dp, color = MaterialTheme.colorScheme.outlineVariant, shape = shape)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        val width = size.width.toFloat().coerceAtLeast(1f)
                        val height = size.height.toFloat().coerceAtLeast(1f)
                        latestOnChange(
                            (down.position.x / width).coerceIn(0f, 1f),
                            1f - (down.position.y / height).coerceIn(0f, 1f),
                        )
                        drag(down.id) { change ->
                            change.consume()
                            latestOnChange(
                                (change.position.x / width).coerceIn(0f, 1f),
                                1f - (change.position.y / height).coerceIn(0f, 1f),
                            )
                        }
                    }
                }.testTag("custom_color_sv_panel"),
    ) {
        drawRect(color = hueColor)
        drawRect(brush = Brush.horizontalGradient(colors = listOf(Color.White, Color.Transparent)))
        drawRect(brush = Brush.verticalGradient(colors = listOf(Color.Transparent, Color.Black)))
        val center =
            Offset(
                x = saturation * size.width,
                y = (1f - brightness) * size.height,
            )
        drawThumb(center = center, fillColor = selectedColor)
    }
}

@Composable
private fun HueSliderBar(
    hue: Float,
    onHueChange: (Float) -> Unit,
) {
    val latestOnHueChange by rememberUpdatedState(onHueChange)
    val outlineColor = MaterialTheme.colorScheme.outlineVariant
    val thumbFill = Color.hsv(hue = hue.coerceIn(0f, FULL_HUE_DEGREES), saturation = 1f, value = 1f)
    Canvas(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(HUE_BAR_HEIGHT_DP.dp)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        val inset = (size.height / HALF_DIVISOR).coerceAtLeast(1f)
                        val usableWidth = (size.width - inset * DOUBLE_FACTOR).coerceAtLeast(1f)
                        latestOnHueChange(
                            ((down.position.x - inset) / usableWidth).coerceIn(0f, 1f) * FULL_HUE_DEGREES,
                        )
                        drag(down.id) { change ->
                            change.consume()
                            latestOnHueChange(
                                ((change.position.x - inset) / usableWidth).coerceIn(0f, 1f) * FULL_HUE_DEGREES,
                            )
                        }
                    }
                }.testTag("custom_color_hue_bar"),
    ) {
        val cornerRadius = CornerRadius(x = size.height / HALF_DIVISOR, y = size.height / HALF_DIVISOR)
        drawRoundRect(
            brush = Brush.horizontalGradient(colors = HUE_SPECTRUM_STOPS),
            cornerRadius = cornerRadius,
        )
        drawRoundRect(
            color = outlineColor,
            cornerRadius = cornerRadius,
            style = Stroke(width = 1.dp.toPx()),
        )
        val inset = size.height / HALF_DIVISOR
        val usableWidth = (size.width - inset * DOUBLE_FACTOR).coerceAtLeast(1f)
        val center =
            Offset(
                x = inset + (hue.coerceIn(0f, FULL_HUE_DEGREES) / FULL_HUE_DEGREES) * usableWidth,
                y = size.height / HALF_DIVISOR,
            )
        drawThumb(center = center, fillColor = thumbFill)
    }
}

private fun DrawScope.drawThumb(
    center: Offset,
    fillColor: Color,
) {
    val radiusPx = THUMB_RADIUS_DP.dp.toPx()
    drawCircle(
        color = fillColor,
        radius = radiusPx,
        center = center,
    )
    drawCircle(
        color = Color.White,
        radius = radiusPx,
        center = center,
        style = Stroke(width = THUMB_WHITE_STROKE_DP.dp.toPx()),
    )
    drawCircle(
        color = Color.Black.copy(alpha = THUMB_OUTER_ALPHA),
        radius = radiusPx + THUMB_OUTER_OFFSET_DP.dp.toPx(),
        center = center,
        style = Stroke(width = THUMB_OUTER_STROKE_DP.dp.toPx()),
    )
}

internal fun argbToHsv(color: ArgbColor): Triple<Float, Float, Float> {
    val red = ((color.value shr RED_SHIFT) and BYTE_MASK) / CHANNEL_MAX
    val green = ((color.value shr GREEN_SHIFT) and BYTE_MASK) / CHANNEL_MAX
    val blue = (color.value and BYTE_MASK) / CHANNEL_MAX
    val maxChannel = maxOf(red, green, blue)
    val minChannel = minOf(red, green, blue)
    val delta = maxChannel - minChannel

    val rawHue =
        when {
            delta == 0f -> 0f
            maxChannel == red -> HUE_SECTOR_DEGREES * (((green - blue) / delta) % HUE_CYCLE_SECTORS)
            maxChannel == green -> HUE_SECTOR_DEGREES * (((blue - red) / delta) + GREEN_SECTOR_OFFSET)
            else -> HUE_SECTOR_DEGREES * (((red - green) / delta) + BLUE_SECTOR_OFFSET)
        }
    val hue = if (rawHue < 0f) rawHue + FULL_HUE_DEGREES else rawHue
    val saturation = if (maxChannel == 0f) 0f else delta / maxChannel
    return Triple(hue, saturation, maxChannel)
}

private val HUE_SPECTRUM_STOPS =
    listOf(
        Color.Red,
        Color.Yellow,
        Color.Green,
        Color.Cyan,
        Color.Blue,
        Color.Magenta,
        Color.Red,
    )

private const val DARK_INK_ARGB = 0xFF111318
private const val PREVIEW_WIDTH_DP = 112
private const val PREVIEW_HEIGHT_DP = 44
private const val PREVIEW_CORNER_DP = 10
private const val PREVIEW_FONT_SP = 14
private const val SV_CORNER_DP = 12
private const val SV_PANEL_HEIGHT_DP = 180
private const val HUE_BAR_HEIGHT_DP = 32
private const val THUMB_RADIUS_DP = 10
private const val THUMB_WHITE_STROKE_DP = 2.5f
private const val THUMB_OUTER_OFFSET_DP = 1
private const val THUMB_OUTER_STROKE_DP = 1
private const val THUMB_OUTER_ALPHA = 0.35f
private const val HALF_DIVISOR = 2f
private const val DOUBLE_FACTOR = 2f
private const val FULL_HUE_DEGREES = 360f
private const val HUE_SECTOR_DEGREES = 60f
private const val HUE_CYCLE_SECTORS = 6f
private const val GREEN_SECTOR_OFFSET = 2f
private const val BLUE_SECTOR_OFFSET = 4f
private const val RED_SHIFT = 16
private const val GREEN_SHIFT = 8
private const val BYTE_MASK = 0xFF
private const val CHANNEL_MAX = 255f
