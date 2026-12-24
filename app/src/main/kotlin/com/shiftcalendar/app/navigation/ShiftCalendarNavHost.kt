package com.shiftcalendar.app.navigation

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.shiftcalendar.app.ui.home.HomeAction
import com.shiftcalendar.app.ui.home.HomeRoute
import com.shiftcalendar.app.ui.home.HomeViewModel
import com.shiftcalendar.app.ui.onboarding.OnboardingRoute
import com.shiftcalendar.app.ui.settings.SettingsRoute
import com.shiftcalendar.app.ui.shifttypes.ShiftTypesRoute
import com.shiftcalendar.app.ui.theme.ShiftMotion

@Composable
fun ShiftCalendarNavHost(
    startDestination: AppRoute,
    modifier: Modifier = Modifier,
) {
    val navController = rememberNavController()
    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = modifier,
        enterTransition = {
            slideInHorizontally(
                animationSpec = ShiftMotion.navSlideOffset(),
                initialOffsetX = { fullWidth -> fullWidth / NAV_SLIDE_DIVISOR },
            ) + fadeIn(animationSpec = ShiftMotion.navEnterFade())
        },
        exitTransition = {
            slideOutHorizontally(
                animationSpec = ShiftMotion.navSlideOffset(),
                targetOffsetX = { fullWidth -> -fullWidth / NAV_SLIDE_DIVISOR },
            ) + fadeOut(animationSpec = ShiftMotion.navExitFade())
        },
        popEnterTransition = {
            slideInHorizontally(
                animationSpec = ShiftMotion.navSlideOffset(),
                initialOffsetX = { fullWidth -> -fullWidth / NAV_SLIDE_DIVISOR },
            ) + fadeIn(animationSpec = ShiftMotion.navEnterFade())
        },
        popExitTransition = {
            slideOutHorizontally(
                animationSpec = ShiftMotion.navSlideOffset(),
                targetOffsetX = { fullWidth -> fullWidth / NAV_SLIDE_DIVISOR },
            ) + fadeOut(animationSpec = ShiftMotion.navExitFade())
        },
    ) {
        composable<AppRoute.Onboarding> {
            OnboardingRoute(
                onComplete = {
                    navController.navigate(AppRoute.Home) {
                        popUpTo<AppRoute.Onboarding> { inclusive = true }
                    }
                },
            )
        }
        composable<AppRoute.Home> {
            val homeViewModel: HomeViewModel = hiltViewModel()
            val context = LocalContext.current
            val permissionLauncher =
                rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions(),
                ) { results ->
                    val granted =
                        results[Manifest.permission.READ_CALENDAR] == true &&
                            results[Manifest.permission.WRITE_CALENDAR] == true
                    if (granted) {
                        homeViewModel.onAction(HomeAction.RefreshData)
                    } else {
                        val settingsIntent =
                            Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", context.packageName, null),
                            )
                        context.startActivity(settingsIntent)
                    }
                }
            LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                homeViewModel.onAction(HomeAction.RefreshData)
            }
            HomeRoute(
                onNavigateToShiftTypes = { navController.navigate(AppRoute.ShiftTypes) },
                onNavigateToSettings = { navController.navigate(AppRoute.Settings) },
                onRequestCalendarPermission = {
                    permissionLauncher.launch(
                        arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR),
                    )
                },
                viewModel = homeViewModel,
            )
        }
        composable<AppRoute.ShiftTypes> {
            ShiftTypesRoute(
                onBack = { navController.popBackStack() },
            )
        }
        composable<AppRoute.Settings> {
            SettingsRoute(
                onBack = { navController.popBackStack() },
            )
        }
    }
}

private const val NAV_SLIDE_DIVISOR = 6
