package com.decoapps.mealieapp.mobile.ui

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.decoapps.mealieapp.mobile.theme.AppTheme
import com.decoapps.mealieapp.mobile.ui.mealplan.MealPlannerScreen
import com.decoapps.mealieapp.mobile.ui.mealplan.MealPlannerViewModel
import com.decoapps.mealieapp.mobile.ui.recipe.RecipeListContent
import com.decoapps.mealieapp.mobile.ui.recipe.RecipeListState
import com.decoapps.mealieapp.mobile.ui.shopping.ShoppingActions
import com.decoapps.mealieapp.mobile.ui.shopping.ShoppingContent
import com.decoapps.mealieapp.mobile.ui.shopping.ShoppingDialog
import com.decoapps.mealieapp.mobile.ui.shopping.ShoppingUiState
import com.decoapps.mealieapp.shared.api.MealieClient
import com.decoapps.mealieapp.shared.api.model.ShoppingListItem
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpStatusCode
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Settings are all about the watch: the menus offer them only to those who have one. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class SettingsEntryTest {

    @get:Rule
    val compose = createComposeRule()

    private fun check(screen: @Composable (onSettings: (() -> Unit)?) -> Unit) {
        var opened = 0
        var hasWatch by mutableStateOf(false)
        compose.setContent { AppTheme { screen(if (hasWatch) ({ opened++ }) else null) } }

        compose.onNodeWithContentDescription("More options").performClick()
        compose.onNodeWithText("Disconnect").assertIsDisplayed()
        compose.onNodeWithText("Settings").assertDoesNotExist()

        // The watch is found while the menu is open.
        hasWatch = true
        compose.onNodeWithText("Settings").performClick()
        assertEquals(1, opened)
    }

    @Test
    fun `meal plan`() {
        val client = MealieClient("https://mealie.test", { "t" }, MockEngine { respondError(HttpStatusCode.NotFound) })
        val viewModel = MealPlannerViewModel(client, LocalDate(2026, 12, 21))
        check { MealPlannerScreen(viewModel, onOpenRecipe = {}, onLogout = {}, onSettings = it) }
    }

    @Test
    fun recipes() = check {
        RecipeListContent(
            state = RecipeListState(), snackbar = SnackbarHostState(), imageUrl = { null }, onQuery = {}, onSort = {},
            onRefresh = {}, onLoadMore = {}, onOpen = {}, onImport = {}, onCreate = {}, onLogout = {}, onSettings = it,
        )
    }

    @Test
    fun `shopping list`() = check { ShoppingContent(ShoppingUiState(), SnackbarHostState(), none, onSettings = it) }

    private val none = object : ShoppingActions {
        override fun select(listId: String) = Unit
        override fun check(item: ShoppingListItem, checked: Boolean) = Unit
        override fun edit(item: ShoppingListItem) = Unit
        override fun delete(item: ShoppingListItem) = Unit
        override fun typeNewItem(text: String) = Unit
        override fun addItem() = Unit
        override fun addWithDetails() = Unit
        override fun refresh() = Unit
        override fun openDialog(dialog: ShoppingDialog) = Unit
        override fun logout() = Unit
    }
}
