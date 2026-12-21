package com.decoapps.mealieapp.wear

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import com.decoapps.mealieapp.wear.theme.AppTheme
import com.decoapps.mealieapp.wear.ui.mealplan.MealPlanScreen
import com.decoapps.mealieapp.wear.ui.mealplan.MealPlanViewModel
import com.decoapps.mealieapp.wear.ui.recipe.RecipeScreen
import com.decoapps.mealieapp.wear.ui.recipe.RecipeViewModel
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
                    val nav = rememberSwipeDismissableNavController()
                    // Swipe right goes back from a recipe to the plan.
                    SwipeDismissableNavHost(nav, startDestination = PLAN) {
                        composable(PLAN) {
                            MealPlanScreen(
                                viewModel {
                                    MealPlanViewModel(client) { Clock.System.todayIn(TimeZoneContext.System.currentTimeZone()) }
                                },
                                onOpenRecipe = { slug -> nav.navigate("$RECIPE/${Uri.encode(slug)}") },
                            )
                        }
                        composable("$RECIPE/{$SLUG}") { entry ->
                            val slug = entry.arguments?.getString(SLUG).orEmpty()
                            RecipeScreen(viewModel { RecipeViewModel(client, slug) })
                        }
                    }
                }
            }
        }
    }

    private companion object {
        const val PLAN = "plan"
        const val RECIPE = "recipe"
        const val SLUG = "slug"
    }
}
