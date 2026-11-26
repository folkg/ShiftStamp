package com.shiftcalendar.app.ui.shifttypes

import androidx.compose.runtime.Immutable
import com.shiftcalendar.core.domain.model.ArgbColor
import com.shiftcalendar.core.domain.model.ShiftAvailability
import com.shiftcalendar.core.domain.model.ShiftSchedule
import com.shiftcalendar.core.domain.model.ShiftType
import com.shiftcalendar.core.domain.model.ShortCode
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

@Immutable
data class ShiftTypeDraft(
    val name: String,
    val shortCode: ShortCode,
    val schedule: ShiftSchedule,
    val color: ArgbColor,
    val availability: ShiftAvailability,
)

@Immutable
data class ShiftTypesUiState(
    val shiftTypes: ImmutableList<ShiftType> = persistentListOf(),
    val deleteBlockedType: ShiftType? = null,
    val errorMessage: String? = null,
)
