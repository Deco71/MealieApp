package com.decoapps.mealieapp.wear

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.wear.compose.material3.AppScaffold
import com.decoapps.mealieapp.wear.theme.AppTheme
import com.decoapps.mealieapp.wear.ui.mealplan.MealPlanScreen
import com.decoapps.mealieapp.wear.ui.mealplan.MealPlanViewModel
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.todayIn
import kotlin.time.Clock

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val client = (application as WearApplication).client
        setContent {
            AppTheme {
                AppScaffold {
                    MealPlanScreen(
                        viewModel {
                            MealPlanViewModel(client) { Clock.System.todayIn(TimeZoneContext.System.currentTimeZone()) }
                        },
                    )
                }
            }
        }
    }
}
