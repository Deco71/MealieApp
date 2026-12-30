package com.decoapps.mealieapp.mobile.ui.recipe

import kotlinx.datetime.todayIn
import kotlin.time.toKotlinInstant
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.TimeZoneContext
import kotlin.time.Clock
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
import com.decoapps.mealieapp.mobile.watch.WatchLauncher
import com.decoapps.mealieapp.shared.cooking.CookingProgress
import com.decoapps.mealieapp.shared.cooking.CookingSync
import com.decoapps.mealieapp.shared.cooking.cookingFingerprint
import com.decoapps.mealieapp.shared.recipe.baseServings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.ZoneId

data class RecipeDetailState(
    val slug: String,
    val recipe: Recipe? = null,
    val loading: Boolean = false,
    val loadError: UiMessage? = null,
    /** Multiplies every quantity; 1 = as written. */
    val scale: Double = 1.0,
    /** Ticks while cooking, shared with the watch (not saved to Mealie). */
    val progress: CookingProgress? = null,
    /** A watch with the Mealie app is connected: "Send to watch" is offered. */
    val watchAvailable: Boolean = false,
    val sendingToWatch: Boolean = false,
    /** Shopping lists to choose from: null = picker closed, empty list inside = loading. */
    val shoppingLists: List<ShoppingListSummary>? = null,
    val shoppingOpen: Boolean = false,
    val shoppingAdding: Boolean = false,
    /** The "I cooked it" form, while it is open. */
    val made: MadeForm? = null,
    val confirmDelete: Boolean = false,
    /** The recipe was deleted: the screen goes back. */
    val deleted: Boolean = false,
    val message: UiMessage? = null,
) {
    val checkedIngredients: Set<Int> get() = progress?.checkedIngredients.orEmpty()
    val checkedSteps: Set<Int> get() = progress?.doneSteps.orEmpty()

    /** Servings shown by the scaler, or null when the recipe does not say. */
    val servings: Double? get() = recipe?.baseServings()?.takeIf { it > 0 }?.times(scale)
}

class RecipeDetailViewModel(
    private val client: MealieClient,
    slug: String,
    private val cookingSync: CookingSync = CookingSync.None,
    private val watch: WatchLauncher? = null,
) : ViewModel() {

    private val _state = MutableStateFlow(RecipeDetailState(slug))
    val state: StateFlow<RecipeDetailState> = _state

    private var loadJob: Job? = null
    private var syncJob: Job? = null
    private var syncedRecipeId: String? = null

    init {
        refresh()
        watch?.let { launcher ->
            viewModelScope.launch { _state.update { it.copy(watchAvailable = launcher.isWatchAvailable()) } }
        }
    }

    fun refresh() {
        loadJob?.cancel()
        val slug = _state.value.slug
        _state.update { it.copy(loading = true, loadError = null) }
        loadJob = viewModelScope.launch {
            try {
                val recipe = client.recipes.get(slug)
                _state.update { s ->
                    // The ticks no longer match if the ingredients or steps changed.
                    val fingerprint = recipe.cookingFingerprint()
                    val progress = s.progress?.takeIf { it.recipeId == recipe.id && it.fingerprint == fingerprint }
                    s.copy(recipe = recipe, progress = progress ?: CookingProgress.start(recipe))
                }
                syncWithWatch(recipe)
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

    fun toggleIngredient(index: Int) = changeProgress { it.toggleIngredient(index) }

    fun toggleStep(index: Int) = changeProgress { it.toggleStep(index) }

    fun resetProgress() = changeProgress { it.reset() }

    private fun changeProgress(change: (CookingProgress) -> CookingProgress) {
        val current = _state.value.progress ?: return
        val next = change(current).copy(updatedAt = System.currentTimeMillis())
        _state.update { it.copy(progress = next) }
        viewModelScope.launch { val _ = runCatching { cookingSync.publish(next) } }
    }

    /** Follows the ticks made on the watch for the same recipe (and restores earlier ones). */
    private fun syncWithWatch(recipe: Recipe) {
        if (syncedRecipeId == recipe.id) return
        syncedRecipeId = recipe.id
        syncJob?.cancel()
        syncJob = viewModelScope.launch {
            val _ = runCatching {
                cookingSync.observe(recipe.id).collect { remote ->
                    _state.update { s ->
                        val local = s.progress
                        if (local != null && remote.fingerprint == local.fingerprint && remote.updatedAt > local.updatedAt) {
                            s.copy(progress = remote)
                        } else {
                            s
                        }
                    }
                }
            }
        }
    }

    // --- Watch ---

    /** Opens this recipe on the watch, with the same ticks. */
    fun sendToWatch() {
        val launcher = watch ?: return
        val s = _state.value
        if (s.sendingToWatch) return
        _state.update { it.copy(sendingToWatch = true) }
        viewModelScope.launch {
            try {
                // The watch reads this when it opens the recipe, so it starts where the phone is.
                s.progress?.let { val _ = runCatching { cookingSync.publish(it.copy(updatedAt = System.currentTimeMillis())) } }
                val result = launcher.openRecipe(s.slug)
                message(
                    UiMessage(
                        when (result) {
                            WatchLauncher.Result.OPENED -> R.string.watch_opened
                            WatchLauncher.Result.NO_WATCH -> R.string.watch_not_connected
                            WatchLauncher.Result.APP_MISSING -> R.string.watch_app_missing
                            WatchLauncher.Result.FAILED -> R.string.watch_failed
                        },
                    ),
                )
                if (result != WatchLauncher.Result.OPENED) _state.update { it.copy(watchAvailable = launcher.isWatchAvailable()) }
            } finally {
                _state.update { it.copy(sendingToWatch = false) }
            }
        }
    }

    // --- I cooked it ---

    fun openMade() = _state.update { it.copy(made = MadeForm(Clock.System.todayIn(TimeZoneContext.System.currentTimeZone()))) }

    fun closeMade() = _state.update { it.copy(made = null) }

    fun editMade(change: (MadeForm) -> MadeForm) = _state.update { it.copy(made = it.made?.let(change)) }

    fun setMadePhoto(read: suspend () -> ByteArray) {
        editMade { it.copy(readingPhoto = true, error = null) }
        viewModelScope.launch {
            try {
                val photo = read()
                editMade { it.copy(photo = photo) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                editMade { it.copy(error = UiMessage(R.string.photo_unreadable)) }
            } finally {
                editMade { it.copy(readingPhoto = false) }
            }
        }
    }

    /**
     * Like Mealie's site: a timeline event, the recipe's "last made", then the photo.
     * [subject] makes the event's title from the user's name. If the sheet is closed
     * meanwhile, saving goes on and the outcome is shown as a message.
     */
    fun saveMade(subject: (user: String) -> String) {
        val s = _state.value
        val recipe = s.recipe ?: return
        val form = s.made?.takeIf { !it.saving && !it.readingPhoto } ?: return
        // The end of the day, so that it comes after everything else of that day.
        val at = form.date.toJavaLocalDate().atTime(23, 59, 59).atZone(ZoneId.systemDefault()).toInstant().toKotlinInstant()
        editMade { it.copy(saving = true, error = null) }
        viewModelScope.launch {
            var eventId = form.eventId
            try {
                val event = eventId ?: run {
                    val user = client.users.self()
                    client.recipes.addToTimeline(recipe.id, subject(user.fullName ?: user.username.orEmpty()), form.comment, at)
                }
                eventId = event
                client.recipes.markMade(s.slug, at)
                form.photo?.let { client.recipes.setTimelineImage(event, it) }
                _state.update { it.copy(made = it.made?.takeUnless(MadeForm::saving), message = UiMessage(R.string.made_done)) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val error = e.toUiMessage()
                _state.update { now ->
                    if (now.made?.saving == true) now.copy(made = now.made.copy(saving = false, error = error, eventId = eventId))
                    else now.copy(message = error)
                }
            }
        }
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
