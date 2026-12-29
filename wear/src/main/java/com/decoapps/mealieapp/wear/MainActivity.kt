package com.decoapps.mealieapp.wear

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import com.decoapps.mealieapp.shared.cooking.CookingProtocol
import com.decoapps.mealieapp.wear.theme.AppTheme
import com.decoapps.mealieapp.wear.ui.home.HomePage
import com.decoapps.mealieapp.wear.ui.home.HomePageStore
import com.decoapps.mealieapp.wear.ui.home.HomeScreen
import com.decoapps.mealieapp.wear.ui.mealplan.MealPlanScreen
import com.decoapps.mealieapp.wear.ui.mealplan.MealPlanViewModel
import com.decoapps.mealieapp.wear.ui.recipe.RecipeScreen
import com.decoapps.mealieapp.wear.ui.recipe.RecipeViewModel
import com.decoapps.mealieapp.wear.ui.shopping.ShoppingListPicker
import com.decoapps.mealieapp.wear.ui.shopping.ShoppingScreen
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.todayIn
import kotlin.time.Clock

class MainActivity : ComponentActivity() {

    /** A recipe the phone sent (mealieapp://recipe/{slug}), waiting to be opened. */
    private val sentRecipe = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) sentRecipe.value = intent.recipeSlug()
        val app = application as WearApplication
        val client = app.client
        val homePages = HomePageStore(this)
        setContent {
            AppTheme {
                AppScaffold {
                    val nav = rememberSwipeDismissableNavController()
                    val sent by sentRecipe.collectAsStateWithLifecycle()
                    LaunchedEffect(sent) {
                        val slug = sent ?: return@LaunchedEffect
                        sentRecipe.value = null
                        // The home stays underneath, so swiping back returns to it.
                        nav.navigate(recipeRoute(slug)) { popUpTo(HOME) }
                    }
                    // Swipe right goes back to the home, where the app starts.
                    SwipeDismissableNavHost(nav, startDestination = HOME) {
                        composable(HOME) {
                            HomeScreen(
                                startPage = remember { homePages.page },
                                onPageShown = { homePages.page = it },
                                onExit = { moveTaskToBack(true) },
                            ) { page, isCurrent ->
                                when (page) {
                                    HomePage.MEAL_PLAN -> MealPlanScreen(
                                        viewModel {
                                            MealPlanViewModel(client) { Clock.System.todayIn(TimeZoneContext.System.currentTimeZone()) }
                                        },
                                        onOpenRecipe = { slug -> nav.navigate(recipeRoute(slug)) },
                                    )
                                    HomePage.SHOPPING -> ShoppingScreen(app.shopping, isCurrent, onPickList = { nav.navigate(LISTS) })
                                }
                            }
                        }
                        composable(LISTS) {
                            val shopping by app.shopping.state.collectAsStateWithLifecycle()
                            ShoppingListPicker(shopping) { listId ->
                                app.shopping.select(listId)
                                nav.popBackStack(LISTS, inclusive = true)
                            }
                        }
                        composable("$RECIPE/{$SLUG}") { entry ->
                            val slug = entry.arguments?.getString(SLUG).orEmpty()
                            RecipeScreen(
                                viewModel = viewModel { RecipeViewModel(client, slug, app.cookingSync) },
                                settings = remember { app.watchSettings.observe() },
                                // Names the recipe, so a second call can never close the screen below it too.
                                onBack = { nav.popBackStack("$RECIPE/{$SLUG}", inclusive = true) },
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        (application as WearApplication).updateDirectAccess()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.recipeSlug()?.let { sentRecipe.value = it }
    }

    private fun Intent.recipeSlug(): String? {
        val uri = data ?: return null
        if (uri.scheme != CookingProtocol.SCHEME || uri.host != CookingProtocol.HOST_RECIPE) return null
        return uri.pathSegments.firstOrNull()?.takeIf { it.isNotBlank() }
    }

    private companion object {
        const val HOME = "home"
        const val LISTS = "lists"
        const val RECIPE = "recipe"
        const val SLUG = "slug"

        fun recipeRoute(slug: String) = "$RECIPE/${Uri.encode(slug)}"
    }
}
