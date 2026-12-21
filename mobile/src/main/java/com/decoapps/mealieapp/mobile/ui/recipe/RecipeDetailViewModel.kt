package com.decoapps.mealieapp.mobile.ui.recipe

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.decoapps.mealieapp.mobile.R
import com.decoapps.mealieapp.mobile.ui.common.UiMessage
import com.decoapps.mealieapp.mobile.ui.common.toUiMessage
import com.decoapps.mealieapp.shared.api.MealieClient
import com.decoapps.mealieapp.shared.api.RecipesApi
import com.decoapps.mealieapp.shared.api.ShoppingListsApi
import com.decoapps.mealieapp.shared.api.model.Recipe
import com.decoapps.mealieapp.shared.api.model.ShoppingListSummary
import com.decoapps.mealieapp.shared.recipe.baseServings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class RecipeDetailState(
    val slug: String,
    val recipe: Recipe? = null,
    val loading: Boolean = false,
    val loadError: UiMessage? = null,
    /** Multiplies every quantity; 1 = as written. */
    val scale: Double = 1.0,
    /** Ticked while cooking; kept only on this screen. */
    val checkedIngredients: Set<Int> = emptySet(),
    val checkedSteps: Set<Int> = emptySet(),
    /** Shopping lists to choose from: null = picker closed, empty list inside = loading. */
    val shoppingLists: List<ShoppingListSummary>? = null,
    val shoppingOpen: Boolean = false,
    val shoppingAdding: Boolean = false,
    val confirmDelete: Boolean = false,
    /** The recipe was deleted: the screen goes back. */
    val deleted: Boolean = false,
    val message: UiMessage? = null,
) {
    /** Servings shown by the scaler, or null when the recipe does not say. */
    val servings: Double? get() = recipe?.baseServings()?.takeIf { it > 0 }?.times(scale)
}

class RecipeDetailViewModel(private val client: MealieClient, slug: String) : ViewModel() {

    private val _state = MutableStateFlow(RecipeDetailState(slug))
    val state: StateFlow<RecipeDetailState> = _state

    private var loadJob: Job? = null

    init {
        refresh()
    }

    fun refresh() {
        loadJob?.cancel()
        val slug = _state.value.slug
        _state.update { it.copy(loading = true, loadError = null) }
        loadJob = viewModelScope.launch {
            try {
                val recipe = client.recipes.get(slug)
                _state.update { s ->
                    // The ticks no longer match if the ingredients changed.
                    val old = s.recipe
                    val same = old != null && old.recipeIngredient == recipe.recipeIngredient &&
                        old.recipeInstructions == recipe.recipeInstructions
                    s.copy(
                        recipe = recipe,
                        checkedIngredients = if (same) s.checkedIngredients else emptySet(),
                        checkedSteps = if (same) s.checkedSteps else emptySet(),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loadError = e.toUiMessage()) }
            } finally {
                _state.update { it.copy(loading = false) }
            }
        }
    }

    /** After an edit: the slug follows the name, so it may have changed. */
    fun reload(slug: String) {
        _state.update { it.copy(slug = slug) }
        refresh()
    }

    fun imageUrl(recipe: Recipe): String? =
        recipe.image?.let { client.recipes.imageUrl(recipe.id, RecipesApi.ImageSize.ORIGINAL) + "?v=$it" }

    // --- Cooking ---

    /** One serving more or less; by halves when the recipe does not say how many it serves. */
    fun changeServings(up: Boolean) = _state.update { s ->
        val base = s.recipe?.baseServings() ?: 0.0
        val scale = if (base > 0) {
            val servings = (base * s.scale + if (up) 1 else -1).coerceAtLeast(1.0)
            servings / base
        } else {
            (s.scale + if (up) 0.5 else -0.5).coerceAtLeast(0.5)
        }
        s.copy(scale = scale)
    }

    fun resetScale() = _state.update { it.copy(scale = 1.0) }

    fun toggleIngredient(index: Int) = _state.update { it.copy(checkedIngredients = it.checkedIngredients.toggle(index)) }

    fun toggleStep(index: Int) = _state.update { it.copy(checkedSteps = it.checkedSteps.toggle(index)) }

    fun markMade() = action {
        client.recipes.markMade(_state.value.slug)
        message(UiMessage(R.string.cooked_today_done))
    }

    // --- Shopping list ---

    fun openShoppingPicker() {
        _state.update { it.copy(shoppingOpen = true, shoppingLists = null) }
        action {
            val lists = client.shoppingLists.lists().items
            _state.update { it.copy(shoppingLists = lists) }
        }
    }

    fun closeShoppingPicker() = _state.update { it.copy(shoppingOpen = false, shoppingAdding = false) }

    fun addToShoppingList(list: ShoppingListSummary) {
        val s = _state.value
        val recipe = s.recipe ?: return
        _state.update { it.copy(shoppingAdding = true) }
        viewModelScope.launch {
            try {
                client.shoppingLists.addRecipes(list.id, listOf(ShoppingListsApi.RecipeToAdd(recipe.id, s.scale)))
                message(UiMessage(R.string.shopping_added, list.name))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message(e.toUiMessage())
            } finally {
                closeShoppingPicker()
            }
        }
    }

    // --- Delete ---

    fun askDelete(ask: Boolean) = _state.update { it.copy(confirmDelete = ask) }

    fun delete() {
        _state.update { it.copy(confirmDelete = false) }
        action {
            client.recipes.delete(_state.value.slug)
            _state.update { it.copy(deleted = true) }
        }
    }

    fun messageShown() = _state.update { it.copy(message = null) }

    private fun message(message: UiMessage) = _state.update { it.copy(message = message) }

    private fun action(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(shoppingOpen = false) }
                message(e.toUiMessage())
            }
        }
    }
}

private fun Set<Int>.toggle(value: Int) = if (value in this) this - value else this + value
