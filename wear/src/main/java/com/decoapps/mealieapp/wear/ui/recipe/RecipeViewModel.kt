package com.decoapps.mealieapp.wear.ui.recipe

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.decoapps.mealieapp.shared.api.MealieClient
import com.decoapps.mealieapp.shared.api.model.Recipe
import com.decoapps.mealieapp.wear.ui.mealplan.watchMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * A recipe on the watch: read only. Ticks on ingredients and steps help while
 * cooking and stay on the watch; nothing is written to Mealie.
 */
data class WatchRecipeState(
    val recipe: Recipe? = null,
    val loading: Boolean = false,
    @StringRes val error: Int? = null,
    val checkedIngredients: Set<Int> = emptySet(),
    val doneSteps: Set<Int> = emptySet(),
)

class RecipeViewModel(private val client: MealieClient, private val slug: String) : ViewModel() {

    private val _state = MutableStateFlow(WatchRecipeState())
    val state: StateFlow<WatchRecipeState> = _state.asStateFlow()

    private var loadJob: Job? = null

    init {
        refresh()
    }

    fun refresh() {
        loadJob?.cancel()
        _state.update { it.copy(loading = true, error = null) }
        loadJob = viewModelScope.launch {
            try {
                val recipe = client.recipes.get(slug)
                _state.update { it.copy(recipe = recipe) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(error = e.watchMessage()) }
            } finally {
                _state.update { it.copy(loading = false) }
            }
        }
    }

    fun imageUrl(recipe: Recipe): String? =
        recipe.image?.let { client.recipes.imageUrl(recipe.id) + "?v=$it" }

    fun toggleIngredient(index: Int) = _state.update { it.copy(checkedIngredients = it.checkedIngredients.toggle(index)) }

    fun toggleStep(index: Int) = _state.update { it.copy(doneSteps = it.doneSteps.toggle(index)) }
}

private fun Set<Int>.toggle(value: Int) = if (value in this) this - value else this + value
