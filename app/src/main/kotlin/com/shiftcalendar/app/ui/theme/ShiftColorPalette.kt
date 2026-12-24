package com.shiftcalendar.app.ui.theme

import androidx.compose.ui.graphics.Color
import com.shiftcalendar.core.domain.model.ArgbColor
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

object ShiftColorPalette {
    val presets: ImmutableList<ArgbColor> =
        persistentListOf(
            ArgbColor(0xFF1976D2.toInt()), // Cobalt Blue (WCAG AA with white text)
            ArgbColor(0xFF5E35B1.toInt()), // Deep Indigo
            ArgbColor(0xFF2E7D32.toInt()), // Forest Green
            ArgbColor(0xFF00897B.toInt()), // Teal
            ArgbColor(0xFFEF6C00.toInt()), // Amber Orange
            ArgbColor(0xFFD81B60.toInt()), // Berry Rose
            ArgbColor(0xFFC62828.toInt()), // Crimson
            ArgbColor(0xFF6D4C41.toInt()), // Espresso
            ArgbColor(0xFF546E7A.toInt()), // Slate
            ArgbColor(0xFFFDD835.toInt()), // Sun Yellow (dark text)
            ArgbColor(0xFF80DEEA.toInt()), // Sky Cyan (dark text)
            ArgbColor(0xFFC5E1A5.toInt()), // Soft Sage (dark text)
        )

    val FallbackTileBackground: Color = Color(0xFF78909C)
}
