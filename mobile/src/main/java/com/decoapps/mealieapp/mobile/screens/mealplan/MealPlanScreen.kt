package com.decoapps.mealieapp.mobile.screens.mealplan

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.decoapps.mealieapp.mobile.R
import com.decoapps.mealieapp.mobile.theme.AppTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MealPlanScreen() {
    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.meal_plan_title)) }) }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stringResource(R.string.meal_plan_placeholder),
                style = MaterialTheme.typography.bodyLarge
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun MealPlanScreenPreview() {
    AppTheme(dynamicColor = false) { MealPlanScreen() }
}
