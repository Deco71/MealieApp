package com.decoapps.mealieapp.mobile

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.decoapps.mealieapp.mobile.screens.mealplan.MealPlanScreen
import com.decoapps.mealieapp.mobile.theme.AppTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AppTheme {
                MealPlanScreen()
            }
        }
    }
}
