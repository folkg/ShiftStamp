package com.shiftcalendar.core.domain.usecase

import com.shiftcalendar.core.domain.model.ArgbColor
import com.shiftcalendar.core.domain.model.MinutesOfDay
import com.shiftcalendar.core.domain.model.ShiftAvailability
import com.shiftcalendar.core.domain.model.ShiftSchedule
import com.shiftcalendar.core.domain.model.ShiftType
import com.shiftcalendar.core.domain.model.ShiftTypeId
import com.shiftcalendar.core.domain.model.ShortCode
import com.shiftcalendar.core.domain.port.IdGenerator

/** Factory for default starter shift types offered during onboarding. */
public object StarterShiftTypes {
    private const val DAY_START_MINUTES = 7 * 60
    private const val DAY_END_MINUTES = 19 * 60
    private const val NIGHT_START_MINUTES = 19 * 60
    private const val NIGHT_END_MINUTES = 7 * 60
    private const val DAY_COLOR = 0xFF1E88E5.toInt()
    private const val NIGHT_COLOR = 0xFF5E35B1.toInt()
    private const val OFF_COLOR = 0xFF2E7D32.toInt()

    /** Creates the standard Day, Night, and Off starter shift templates. */
    public fun createDefaults(idGenerator: IdGenerator): List<ShiftType> =
        listOf(
            ShiftType(
                id = ShiftTypeId(idGenerator.nextId()),
                name = "Day",
                shortCode = ShortCode("DAY"),
                defaultSchedule =
                    ShiftSchedule.Timed(
                        start = MinutesOfDay(DAY_START_MINUTES),
                        end = MinutesOfDay(DAY_END_MINUTES),
                    ),
                color = ArgbColor(DAY_COLOR),
                availability = ShiftAvailability.FREE,
                sortOrder = 0,
            ),
            ShiftType(
                id = ShiftTypeId(idGenerator.nextId()),
                name = "Night",
                shortCode = ShortCode("N"),
                defaultSchedule =
                    ShiftSchedule.Timed(
                        start = MinutesOfDay(NIGHT_START_MINUTES),
                        end = MinutesOfDay(NIGHT_END_MINUTES),
                    ),
                color = ArgbColor(NIGHT_COLOR),
                availability = ShiftAvailability.FREE,
                sortOrder = 1,
            ),
            ShiftType(
                id = ShiftTypeId(idGenerator.nextId()),
                name = "Off",
                shortCode = ShortCode("OFF"),
                defaultSchedule = ShiftSchedule.AllDay,
                color = ArgbColor(OFF_COLOR),
                availability = ShiftAvailability.FREE,
                sortOrder = 2,
            ),
        )
}
