package com.decoapps.mealieapp.mobile

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import com.decoapps.mealieapp.mobile.theme.AppTheme
import com.decoapps.mealieapp.mobile.ui.MealieRoot
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as MealieApplication).container
        if (savedInstanceState == null) lifecycleScope.launch { container.settingsStore.sendToWatch() }
        setContent {
            AppTheme {
                // Behind every screen, so nothing else shows through while they fade into each other.
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    MealieRoot(container)
                }
            }
        }
    }
}
