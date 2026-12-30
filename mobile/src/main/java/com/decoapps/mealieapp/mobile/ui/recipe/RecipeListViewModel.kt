package com.decoapps.mealieapp.mobile.ui.recipe

import com.decoapps.mealieapp.shared.api.OrganizerKind
import com.decoapps.mealieapp.shared.api.refId
import com.decoapps.mealieapp.shared.api.toggled
import kotlinx.serialization.json.JsonObject
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.decoapps.mealieapp.mobile.R
import com.decoapps.mealieapp.mobile.ui.common.UiMessage
import com.decoapps.mealieapp.mobile.ui.common.toUiMessage
import com.decoapps.mealieapp.shared.api.MealieClient
import com.decoapps.mealieapp.shared.api.RecipeChange
import com.decoapps.mealieapp.shared.api.RecipesApi
import com.decoapps.mealieapp.shared.api.model.RecipeSummary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Orders offered by the list, as Mealie's web app does. */
enum class RecipeSort(val orderBy: String, val ascending: Boolean) {
    NAME("name", true),
    NEWEST("createdAt", false),
    UPDATED("updatedAt", false),
    RATING("rating", false),
    LAST_MADE("lastMade", false),
}

/** "Import from link" or "Create from scratch" in progress. */
sealed interface AddRecipeDialog {
    data class Import(
        val url: String = "",
        val includeTags: Boolean = false,
        /** Open the editor once imported, to check the recipe. */
        val thenEdit: Boolean = false,
        val working: Boolean = false,
        val error: UiMessage? = null,
    ) : AddRecipeDialog

    data class Create(
        val name: String = "",
        val working: Boolean = false,
        val error: UiMessage? = null,
    ) : AddRecipeDialog
}

/** Which categories, tags and tools the recipes must have. */
data class RecipeFilter(
    val chosen: Map<OrganizerKind, List<JsonObject>> = emptyMap(),
    /** Kinds of which a recipe must have every chosen one; any is enough for the others. */
    val requireAll: Set<OrganizerKind> = emptySet(),
) {
    val count get() = chosen.values.sumOf { it.size }

    fun of(kind: OrganizerKind) = chosen[kind].orEmpty()

    fun ids(kind: OrganizerKind) = of(kind).map { it.refId }

    fun toggled(kind: OrganizerKind, item: JsonObject) = copy(chosen = chosen + (kind to of(kind).toggled(item)))

    fun requiring(kind: OrganizerKind, all: Boolean) = copy(requireAll = if (all) requireAll + kind else requireAll - kind)
}

data class RecipeListState(
    val query: String = "",
    val sort: RecipeSort = RecipeSort.NAME,
    val filter: RecipeFilter = RecipeFilter(),
    val organizerPicker: OrganizerPicker? = null,
    val recipes: List<RecipeSummary> = emptyList(),
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val hasMore: Boolean = false,
    /** The search, order and filter [recipes] answer to; behind the ones above while a new list loads. */
    val shownFor: String = "",
    val loadError: UiMessage? = null,
    val dialog: AddRecipeDialog? = null,
    /** A recipe just added: the screen opens it (and its editor when [openEditor]) once. */
    val opened: String? = null,
    val openEditor: Boolean = false,
    val message: UiMessage? = null,
)

class RecipeListViewModel(private val client: MealieClient) : ViewModel() {

    private val _state = MutableStateFlow(RecipeListState())
    val state: StateFlow<RecipeListState> = _state

    private var loadJob: Job? = null
    private var page = 0

    init {
        refresh()
        viewModelScope.launch { client.recipes.changes.collect(::onChanged) }
    }

    fun refresh() = load(reset = true)

    fun setQuery(query: String) {
        _state.update { it.copy(query = query) }
        load(reset = true, debounce = true)
    }

    fun setSort(sort: RecipeSort) {
        _state.update { it.copy(sort = sort) }
        load(reset = true)
    }

    /** Waits a little: several may be ticked in a row. */
    fun setFilter(filter: RecipeFilter) {
        _state.update { it.copy(filter = filter) }
        load(reset = true, debounce = true)
    }

    fun openOrganizers(kind: OrganizerKind) {
        val picker = OrganizerPicker(kind)
        _state.update { it.copy(organizerPicker = picker) }
        viewModelScope.launch {
            val loaded = client.loadOptions(picker)
            _state.update { s ->
                val open = s.organizerPicker?.takeIf { it.kind == kind } ?: return@update s
                s.copy(organizerPicker = open.copy(options = loaded.options, error = loaded.error))
            }
        }
    }

    fun setOrganizerQuery(query: String) = _state.update { it.copy(organizerPicker = it.organizerPicker?.copy(query = query)) }

    fun closeOrganizers() = _state.update { it.copy(organizerPicker = null) }

    /** Called when the list nears its end. */
    fun loadMore() {
        val s = _state.value
        if (s.hasMore && !s.loading && !s.loadingMore) load(reset = false)
    }

    private fun load(reset: Boolean, debounce: Boolean = false) {
        if (reset) loadJob?.cancel()
        val s = _state.value
        _state.update { if (reset) it.copy(loading = true, loadingMore = false, loadError = null) else it.copy(loadingMore = true) }
        loadJob = viewModelScope.launch {
            try {
                if (debounce) delay(300)
                val next = if (reset) 1 else page + 1
                val result = read(s, page = next, perPage = PAGE_SIZE)
                page = next
                _state.update {
                    it.copy(
                        recipes = if (reset) result.items else (it.recipes + result.items).distinctBy { r -> r.id },
                        hasMore = result.hasNext,
                        shownFor = s.request(),
                        // Together with the recipes: the screen asks for more as soon as it sees them.
                        loading = false,
                        loadingMore = false,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update {
                    val idle = it.copy(loading = false, loadingMore = false)
                    if (reset) idle.copy(loadError = e.toUiMessage()) else idle.copy(message = e.toUiMessage())
                }
            }
            // Not in a finally: a load cancelled by a newer one must leave its flags alone.
        }
    }

    /** The list stays open below the recipe: without this it would offer a deleted one, or an old address. */
    private fun onChanged(change: RecipeChange) {
        _state.update { s ->
            s.copy(
                recipes = when (change) {
                    is RecipeChange.Deleted -> s.recipes.filter { it.slug != change.slug }
                    is RecipeChange.Saved -> s.recipes.map {
                        if (it.slug == change.slug) it.copy(slug = change.recipe.slug, name = change.recipe.name) else it
                    }
                },
            )
        }
        if (_state.value.loading || page == 0) load(reset = true) else reloadShown()
    }

    /**
     * Asks again for all the pages on screen, as one, so the list keeps its place. Needed after
     * a deletion too: the server's pages move up by one, and the next one would skip a recipe.
     */
    private fun reloadShown() {
        loadJob?.cancel()
        val s = _state.value
        // Also keeps loadMore away until the pages are right again.
        _state.update { it.copy(loadingMore = true) }
        loadJob = viewModelScope.launch {
            try {
                val result = read(s, page = 1, perPage = page * PAGE_SIZE)
                _state.update { it.copy(recipes = result.items, hasMore = result.hasNext, loadingMore = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loadingMore = false, message = e.toUiMessage()) }
            }
        }
    }

    private suspend fun read(s: RecipeListState, page: Int, perPage: Int) = client.recipes.list(
        page = page,
        perPage = perPage,
        search = s.query.takeIf { it.isNotBlank() },
        categories = s.filter.ids(OrganizerKind.CATEGORY),
        tags = s.filter.ids(OrganizerKind.TAG),
        tools = s.filter.ids(OrganizerKind.TOOL),
        requireAll = s.filter.requireAll,
        orderBy = s.sort.orderBy,
        ascending = s.sort.ascending,
    )

    /** What the list asks for, as text: two different requests never read the same. */
    private fun RecipeListState.request() =
        "${sort.name}/${OrganizerKind.entries.map(filter::ids)}/${filter.requireAll}/${query.trim()}"

    fun imageUrl(recipe: RecipeSummary): String? =
        recipe.image?.let { client.recipes.imageUrl(recipe.id, RecipesApi.ImageSize.MEDIUM) + "?v=$it" }

    // --- Adding recipes ---

    fun openImport() = _state.update { it.copy(dialog = AddRecipeDialog.Import()) }

    fun openCreate() = _state.update { it.copy(dialog = AddRecipeDialog.Create()) }

    fun closeDialog() = _state.update { s -> if (s.dialog.isWorking()) s else s.copy(dialog = null) }

    fun editDialog(change: (AddRecipeDialog) -> AddRecipeDialog) =
        _state.update { s -> s.copy(dialog = s.dialog?.let(change)) }

    /** Mealie downloads and parses the page itself; this only sends the address. */
    fun import() {
        val dialog = _state.value.dialog as? AddRecipeDialog.Import ?: return
        if (!isWebAddress(dialog.url)) {
            _state.update { it.copy(dialog = dialog.copy(error = UiMessage(R.string.import_invalid_url))) }
            return
        }
        _state.update { it.copy(dialog = dialog.copy(working = true, error = null)) }
        viewModelScope.launch {
            try {
                val slug = client.recipes.importFromUrl(dialog.url, includeTags = dialog.includeTags, includeCategories = dialog.includeTags)
                _state.update { it.copy(dialog = null, opened = slug, openEditor = dialog.thenEdit, message = UiMessage(R.string.import_done)) }
                refresh()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(dialog = dialog.copy(working = false, error = e.toImportMessage())) }
            }
        }
    }

    fun create() {
        val dialog = _state.value.dialog as? AddRecipeDialog.Create ?: return
        if (dialog.name.isBlank()) return
        _state.update { it.copy(dialog = dialog.copy(working = true, error = null)) }
        viewModelScope.launch {
            try {
                val slug = client.recipes.create(dialog.name.trim())
                _state.update { it.copy(dialog = null, opened = slug, openEditor = true) }
                refresh()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(dialog = dialog.copy(working = false, error = e.toUiMessage())) }
            }
        }
    }

    fun openedHandled() = _state.update { it.copy(opened = null, openEditor = false) }

    fun messageShown() = _state.update { it.copy(message = null) }

    private companion object {
        const val PAGE_SIZE = 30
    }
}

private fun AddRecipeDialog?.isWorking() = when (this) {
    is AddRecipeDialog.Import -> working
    is AddRecipeDialog.Create -> working
    null -> false
}

fun isWebAddress(text: String): Boolean {
    val t = text.trim()
    return (t.startsWith("http://") || t.startsWith("https://")) && t.length > 10 && ' ' !in t
}

/** Mealie answers 400 when it finds no recipe on the page. */
private fun Throwable.toImportMessage(): UiMessage {
    val api = this as? com.decoapps.mealieapp.shared.api.MealieApiException
    return if (api != null && api.status in 400..499 && api !is com.decoapps.mealieapp.shared.api.MealieUnauthorizedException) {
        UiMessage(R.string.import_failed, api.message)
    } else {
        toUiMessage()
    }
}
