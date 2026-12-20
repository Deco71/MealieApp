package com.decoapps.mealieapp.wear

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.decoapps.mealieapp.wear.screens.home.MealPlanList
import com.decoapps.mealieapp.wear.theme.AppTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            AppTheme {
                MealPlanList()
            }
        }
    }
}
