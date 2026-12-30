package com.decoapps.mealieapp.mobile.ui

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.decoapps.mealieapp.mobile.R
import com.decoapps.mealieapp.mobile.data.AppContainer
import com.decoapps.mealieapp.mobile.ui.common.LocalServerUrl
import com.decoapps.mealieapp.mobile.ui.mealplan.MealPlannerScreen
import com.decoapps.mealieapp.mobile.ui.mealplan.MealPlannerViewModel
import com.decoapps.mealieapp.mobile.ui.profile.AboutDialog
import com.decoapps.mealieapp.mobile.ui.profile.AccountMenu
import com.decoapps.mealieapp.mobile.ui.profile.ProfileScreen
import com.decoapps.mealieapp.mobile.ui.profile.ProfileViewModel
import com.decoapps.mealieapp.mobile.ui.recipe.RecipeDetailScreen
import com.decoapps.mealieapp.mobile.ui.recipe.RecipeDetailViewModel
import com.decoapps.mealieapp.mobile.ui.recipe.RecipeEditorScreen
import com.decoapps.mealieapp.mobile.ui.recipe.RecipeEditorViewModel
import com.decoapps.mealieapp.mobile.ui.recipe.RecipeListScreen
import com.decoapps.mealieapp.mobile.ui.recipe.RecipeListViewModel
import com.decoapps.mealieapp.mobile.ui.settings.SettingsScreen
import com.decoapps.mealieapp.mobile.ui.shopping.ShoppingScreen
import com.decoapps.mealieapp.mobile.ui.shopping.ShoppingViewModel
import com.decoapps.mealieapp.shared.api.MealieClient
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable
import kotlin.reflect.KClass

@Serializable data object PlanRoute

@Serializable data object RecipesRoute

@Serializable data class RecipeRoute(val slug: String)

@Serializable data class RecipeEditRoute(val slug: String)

@Serializable data object ShoppingRoute

@Serializable data object SettingsRoute

@Serializable data object ProfileRoute

/** Key under which the editor hands the saved recipe's slug back to the detail screen. */
private const val SAVED_SLUG = "savedSlug"

/** The app once connected: meal plan, recipes and shopping list, with a bar to switch between them. */
@Composable
fun MainNavigation(client: MealieClient, container: AppContainer, today: LocalDate, onLogout: () -> Unit) {
    val nav = rememberNavController()
    val bottomBar = @Composable { MainBar(nav) }
    val openRecipe = { slug: String -> nav.navigate(RecipeRoute(slug)) }
    // All the settings are about the watch: without one there is nothing to set.
    val hasWatch by container.watchLauncher.hasWatch.collectAsStateWithLifecycle(false)
    val openSettings = if (hasWatch) ({ nav.navigate(SettingsRoute) }) else null

    val account = remember(client) { container.account(client) }
    val user by account.user.collectAsStateWithLifecycle()
    // Not being able to read it now only means no picture; it is tried again when the app comes back.
    LifecycleResumeEffect(account) {
        val reading = lifecycleScope.launch { val _ = runCatching { account.refresh() } }
        onPauseOrDispose { reading.cancel() }
    }
    var aboutOpen by rememberSaveable { mutableStateOf(false) }
    val accountMenu = @Composable {
        AccountMenu(
            user = user,
            imageUrl = user?.let(account::imageUrl),
            onProfile = { nav.navigate(ProfileRoute) },
            onSettings = openSettings,
            onAbout = { aboutOpen = true },
            onLogout = onLogout,
        )
    }
    if (aboutOpen) AboutDialog(client.baseUrl, { client.app.about().version }, onDismiss = { aboutOpen = false })

    CompositionLocalProvider(LocalServerUrl provides client.baseUrl) {
        NavHost(
            nav,
            startDestination = PlanRoute,
            // Screens change at once: by default the old one fades out for 0.7 s, visible through the new one.
            enterTransition = { EnterTransition.None },
            exitTransition = { ExitTransition.None },
            popEnterTransition = { EnterTransition.None },
            popExitTransition = { ExitTransition.None },
        ) {
            composable<PlanRoute> {
                MealPlannerScreen(
                    viewModel = viewModel { MealPlannerViewModel(client, today) },
                    onOpenRecipe = openRecipe,
                    accountMenu = accountMenu,
                    bottomBar = bottomBar,
                )
            }
            composable<RecipesRoute> {
                RecipeListScreen(
                    viewModel = viewModel { RecipeListViewModel(client) },
                    onOpenRecipe = { slug, edit ->
                        nav.navigate(RecipeRoute(slug))
                        if (edit) nav.navigate(RecipeEditRoute(slug))
                    },
                    accountMenu = accountMenu,
                    bottomBar = bottomBar,
                )
            }
            composable<RecipeRoute> { entry ->
                val route = entry.toRoute<RecipeRoute>()
                val viewModel = viewModel { RecipeDetailViewModel(client, route.slug, container.cookingSync, container.watchLauncher) }
                val saved by entry.savedStateHandle.getStateFlow<String?>(SAVED_SLUG, null).collectAsStateWithLifecycle()
                LaunchedEffect(saved) {
                    saved?.let {
                        entry.savedStateHandle[SAVED_SLUG] = null
                        viewModel.reload(it)
                    }
                }
                RecipeDetailScreen(
                    viewModel = viewModel,
                    onBack = { nav.popBackStack() },
                    onEdit = { slug -> nav.navigate(RecipeEditRoute(slug)) },
                )
            }
            composable<ShoppingRoute> {
                ShoppingScreen(
                    viewModel = viewModel { ShoppingViewModel(client, container.shopping(client)) },
                    accountMenu = accountMenu,
                    bottomBar = bottomBar,
                )
            }
            composable<SettingsRoute> {
                SettingsScreen(container.settingsStore, client.baseUrl, onBack = { nav.popBackStack() })
            }
            composable<ProfileRoute> {
                ProfileScreen(viewModel { ProfileViewModel(account) }, onBack = { nav.popBackStack() })
            }
            composable<RecipeEditRoute> { entry ->
                val route = entry.toRoute<RecipeEditRoute>()
                RecipeEditorScreen(
                    viewModel = viewModel { RecipeEditorViewModel(client, route.slug) },
                    onClose = { nav.popBackStack() },
                    onSaved = { slug ->
                        nav.previousBackStackEntry?.savedStateHandle?.set(SAVED_SLUG, slug)
                        nav.popBackStack()
                    },
                )
            }
        }
    }
}

private data class Tab(val route: Any, val type: KClass<*>, val icon: ImageVector, val label: Int)

private val tabs = listOf(
    Tab(PlanRoute, PlanRoute::class, Icons.Outlined.CalendarMonth, R.string.meal_plan_title),
    Tab(RecipesRoute, RecipesRoute::class, Icons.AutoMirrored.Outlined.MenuBook, R.string.recipes_title),
    Tab(ShoppingRoute, ShoppingRoute::class, Icons.Outlined.ShoppingCart, R.string.shopping_title),
)

@Composable
private fun MainBar(nav: NavHostController) {
    val current by nav.currentBackStackEntryAsState()
    NavigationBar {
        tabs.forEach { tab ->
            val selected = current?.destination?.hierarchy?.any { it.hasRoute(tab.type) } == true
            NavigationBarItem(
                selected = selected,
                onClick = {
                    nav.navigate(tab.route) {
                        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                icon = { Icon(tab.icon, null) },
                label = { Text(stringResource(tab.label)) },
            )
        }
    }
}
