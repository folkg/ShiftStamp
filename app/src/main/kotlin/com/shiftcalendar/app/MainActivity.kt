package com.shiftcalendar.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shiftcalendar.app.navigation.AppRoute
import com.shiftcalendar.app.navigation.ShiftCalendarNavHost
import com.shiftcalendar.app.ui.theme.ShiftCalendarTheme
import com.shiftcalendar.app.ui.theme.ShiftMotion
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val mainViewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ShiftCalendarTheme {
                val startDestination by mainViewModel.startDestination.collectAsStateWithLifecycle()
                Crossfade(
                    targetState = startDestination,
                    animationSpec = ShiftMotion.effectEnterFloat(),
                    label = "app_start_crossfade",
                ) { destination ->
                    when (destination) {
                        AppStartDestination.Loading -> {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        }

                        AppStartDestination.Onboarding -> {
                            ShiftCalendarNavHost(startDestination = AppRoute.Onboarding)
                        }

                        AppStartDestination.Home -> {
                            ShiftCalendarNavHost(startDestination = AppRoute.Home)
                        }
                    }
                }
            }
        }
    }
}
