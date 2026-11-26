package com.shiftcalendar.app.navigation

import kotlinx.serialization.Serializable

/** Type-safe navigation destinations across the app. */
sealed interface AppRoute {
    @Serializable
    data object Onboarding : AppRoute

    @Serializable
    data object Home : AppRoute

    @Serializable
    data object ShiftTypes : AppRoute

    @Serializable
    data object Settings : AppRoute
}
