package com.decoapps.mealieapp.wear.ui.recipe

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.decoapps.mealieapp.shared.api.MealieClient
import com.decoapps.mealieapp.shared.api.model.Recipe
import com.decoapps.mealieapp.shared.cooking.CookingPages
import com.decoapps.mealieapp.shared.cooking.CookingProgress
import com.decoapps.mealieapp.shared.cooking.CookingSync
import com.decoapps.mealieapp.shared.markdown.mealieImagePath
import com.decoapps.mealieapp.wear.ui.mealplan.watchMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * A recipe on the watch, as pages: ingredients, one page per step, "done".
 * Swiping forward marks the page left as done, swiping back undoes it. The
 * ticks are shared with the phone (Data Layer), never written to Mealie.
 */
data class WatchRecipeState(
    val recipe: Recipe? = null,
    val loading: Boolean = false,
    @StringRes val error: Int? = null,
    val progress: CookingProgress? = null,
    /** The page the pager should show; changes when the phone moves the progress. */
    val page: Int = 0,
    /** Grows on every [page] request, so the same page can be asked twice. */
    val pageRequest: Int = 0,
) {
    val checkedIngredients: Set<Int> get() = progress?.checkedIngredients.orEmpty()
}

class RecipeViewModel(
    private val client: MealieClient,
    private val slug: String,
    private val cookingSync: CookingSync = CookingSync.None,
) : ViewModel() {

    private val _state = MutableStateFlow(WatchRecipeState())
    val state: StateFlow<WatchRecipeState> = _state.asStateFlow()

    private var loadJob: Job? = null
    private var syncJob: Job? = null

    /** The page the pager last settled on. */
    private var shownPage = 0

    /** A page this view model asked for: reaching it is not the user's swipe. */
    private var requestedPage: Int? = null

    init {
        refresh()
    }

    fun refresh() {
        loadJob?.cancel()
        _state.update { it.copy(loading = true, error = null) }
        loadJob = viewModelScope.launch {
            try {
                // Parsed off the main thread, to keep the screen smooth.
                val recipe = withContext(Dispatchers.Default) { client.recipes.get(slug) }
                val progress = CookingProgress.start(recipe)
                val keep = _state.value.progress?.takeIf { it.recipeId == progress.recipeId && it.fingerprint == progress.fingerprint }
                _state.update { it.copy(recipe = recipe, progress = keep ?: progress, loading = false) }
                if (keep == null) follow(recipe)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(error = e.watchMessage(), loading = false) }
            }
            // Not in a finally: a load replaced by a newer one ends late, and must leave the flag alone.
        }
    }

    /** An image written in a recipe text, through the phone; null for images outside Mealie (not relayed). */
    fun markdownImageUrl(url: String): String? =
        mealieImagePath(url)?.takeIf { it.startsWith("/api/") }?.let { client.baseUrl + it }

    fun imageUrl(recipe: Recipe): String? =
        recipe.image?.let { client.recipes.imageUrl(recipe.id) + "?v=$it" }

    private val stepCount get() = _state.value.recipe?.recipeInstructions?.size ?: 0

    /** The pager settled on [page], after a swipe or a request. */
    fun onPageShown(page: Int) {
        if (page == shownPage) return
        val from = shownPage
        shownPage = page
        if (page == requestedPage) {
            requestedPage = null
            return
        }
        requestedPage = null
        changeProgress { CookingPages.moved(it, from, page) }
    }

    fun toggleIngredient(index: Int) = changeProgress { it.toggleIngredient(index) }

    /** Clears every tick and goes back to the ingredients. */
    fun restart() {
        changeProgress { it.reset() }
        showPage(0)
    }

    private fun changeProgress(change: (CookingProgress) -> CookingProgress) {
        val current = _state.value.progress ?: return
        val next = change(current).copy(updatedAt = System.currentTimeMillis())
        _state.update { it.copy(progress = next) }
        viewModelScope.launch { val _ = runCatching { cookingSync.publish(next) } }
    }

    private fun showPage(page: Int) {
        if (page != shownPage) requestedPage = page
        _state.update { it.copy(page = page, pageRequest = it.pageRequest + 1) }
    }

    /** Takes the phone's ticks for this recipe, and earlier ones when it opens. */
    private fun follow(recipe: Recipe) {
        syncJob?.cancel()
        syncJob = viewModelScope.launch {
            val _ = runCatching {
                cookingSync.observe(recipe.id).collect { remote -> applyRemote(remote) }
            }
        }
    }

    internal fun applyRemote(remote: CookingProgress) {
        val local = _state.value.progress ?: return
        if (remote.fingerprint != local.fingerprint || remote.updatedAt <= local.updatedAt) return
        val before = CookingPages.pageOf(local, stepCount)
        val after = CookingPages.pageOf(remote, stepCount)
        _state.update { it.copy(progress = remote) }
        // Only a change in steps moves the pages; ticking an ingredient does not.
        if (after != before || (local.updatedAt == 0L && after != shownPage)) showPage(after)
    }
}
