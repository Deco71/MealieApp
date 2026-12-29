package com.decoapps.mealieapp.mobile.ui.mealplan

import com.decoapps.mealieapp.shared.plan.PlanLayout
import com.decoapps.mealieapp.shared.plan.Servings
import com.decoapps.mealieapp.shared.plan.buildPlanLayout
import com.decoapps.mealieapp.shared.plan.reorderedBucket
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.decoapps.mealieapp.mobile.R
import com.decoapps.mealieapp.mobile.ui.common.UiMessage
import com.decoapps.mealieapp.mobile.ui.common.toUiMessage
import com.decoapps.mealieapp.shared.api.MealieClient
import com.decoapps.mealieapp.shared.api.RecipesApi
import com.decoapps.mealieapp.shared.api.ShoppingListsApi
import com.decoapps.mealieapp.shared.api.model.MealPlanEntry
import com.decoapps.mealieapp.shared.api.model.MealPlanEntryCreate
import com.decoapps.mealieapp.shared.api.model.MealPlanReorderDay
import com.decoapps.mealieapp.shared.api.model.PlanEntryType
import com.decoapps.mealieapp.shared.api.model.RandomMealPlanEntryCreate
import com.decoapps.mealieapp.shared.api.model.RecipeSummary
import com.decoapps.mealieapp.shared.api.model.ShoppingListSummary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Which meals to send to a shopping list. */
sealed interface ShoppingTarget {
    data class Day(val date: LocalDate) : ShoppingTarget
    data class Week(val start: LocalDate) : ShoppingTarget
    data object All : ShoppingTarget
}

data class ShoppingPickerState(
    val target: ShoppingTarget,
    val lists: List<ShoppingListSummary>? = null,
    val adding: Boolean = false,
)

data class MealPlannerState(
    val start: LocalDate,
    val end: LocalDate,
    val today: LocalDate,
    /** Mealie's "Weeks" toggle: show the meals planned for a whole week. */
    val showWeeks: Boolean = true,
    val editMode: Boolean = false,
    val loading: Boolean = false,
    val entries: List<MealPlanEntry> = emptyList(),
    val layout: PlanLayout = PlanLayout(emptyList(), emptyList()),
    val loadError: UiMessage? = null,
    val editor: EditorState? = null,
    val shoppingPicker: ShoppingPickerState? = null,
    /** One-shot message for the snackbar. */
    val message: UiMessage? = null,
)

class MealPlannerViewModel(
    private val client: MealieClient,
    today: LocalDate,
) : ViewModel() {

    private val _state = MutableStateFlow(
        MealPlannerState(start = today, end = today + DatePeriod(days = 6), today = today)
    )
    val state: StateFlow<MealPlannerState> = _state

    private var loadJob: Job? = null
    private var searchJob: Job? = null

    init {
        refresh()
    }

    // --- Range and display ---

    fun refresh() {
        loadJob?.cancel()
        val (start, end) = _state.value.let { it.start to it.end }
        _state.update { it.copy(loading = true, loadError = null) }
        loadJob = viewModelScope.launch {
            try {
                val entries = client.mealPlans.listAll(start, end)
                _state.update { it.copy(entries = entries, layout = buildPlanLayout(entries, start, end)) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loadError = e.toUiMessage()) }
            } finally {
                _state.update { it.copy(loading = false) }
            }
        }
    }

    /** Moves the range by its own length (a week by default). */
    fun shiftRange(forward: Boolean) {
        val s = _state.value
        val length = DatePeriod(days = s.start.daysUntil(s.end) + 1)
        setRange(
            if (forward) s.start + length else s.start - length,
            if (forward) s.end + length else s.end - length,
        )
    }

    fun setRange(start: LocalDate, end: LocalDate) {
        _state.update { it.copy(start = start, end = maxOf(start, end)) }
        refresh()
    }

    fun setShowWeeks(show: Boolean) = _state.update { it.copy(showWeeks = show) }

    fun toggleEditMode() = _state.update { it.copy(editMode = !it.editMode) }

    fun messageShown() = _state.update { it.copy(message = null) }

    // --- Actions on entries ---

    fun delete(entry: MealPlanEntry) = mutate { client.mealPlans.delete(entry.id) }

    fun changeServings(entry: MealPlanEntry, up: Boolean) {
        val newScale = Servings.step(entry.recipe?.recipeServings ?: 0.0, entry.recipeScale, up) ?: return
        mutate { client.mealPlans.update(entry.id) { it.with("recipeScale" to JsonPrimitive(newScale)) } }
    }

    fun markCookedToday(entry: MealPlanEntry) {
        val recipe = entry.recipe ?: return
        launchAction {
            client.recipes.markMade(recipe.slug)
            message(UiMessage(R.string.cooked_today_done, recipe.name))
        }
    }

    /** Mealie's random meal for a day (or a week, with [endDate]). */
    fun addRandom(date: LocalDate, endDate: LocalDate?, type: PlanEntryType) = mutate {
        client.mealPlans.random(RandomMealPlanEntryCreate(date, endDate, type))
    }

    /** The dice on an entry: a new random recipe of the same type, then the old entry goes. */
    fun replaceWithRandom(entry: MealPlanEntry) = mutate {
        client.mealPlans.random(RandomMealPlanEntryCreate(entry.date, entry.endDate, entry.entryType))
        client.mealPlans.delete(entry.id)
    }

    fun move(entry: MealPlanEntry, up: Boolean) {
        val bucket = _state.value.entries.filter { it.date == entry.date && it.endDate == entry.endDate }
        val ordered = reorderedBucket(bucket, entry, up) ?: return
        mutate {
            client.mealPlans.reorder(listOf(MealPlanReorderDay(entry.date, entry.endDate, ordered.map { it.id })))
        }
    }

    fun canMove(entry: MealPlanEntry, up: Boolean): Boolean {
        val bucket = _state.value.entries.filter { it.date == entry.date && it.endDate == entry.endDate }
        return reorderedBucket(bucket, entry, up) != null
    }

    /** To another day, or week: shown at once, and back where it was if the server refuses. */
    fun moveTo(entry: MealPlanEntry, slot: PlanSlot) {
        if (entry.slot == slot) return
        // A plan read before the move would put the meal back.
        loadJob?.cancel()
        _state.update { s ->
            val entries = s.entries.map { if (it.id == entry.id) it.copy(date = slot.date, endDate = slot.endDate) else it }
            s.copy(entries = entries, layout = buildPlanLayout(entries, s.start, s.end))
        }
        launchAction {
            try {
                client.mealPlans.update(entry.id) { it.with(*slot.fields()) }
            } finally {
                refresh()
            }
        }
    }

    // --- Editor ---

    fun openNew(date: LocalDate, type: PlanEntryType = PlanEntryType.DINNER, wholeWeek: Boolean = false) {
        _state.update { it.copy(editor = EditorState.forNew(date, type, wholeWeek)) }
        search("")
    }

    fun openEdit(entry: MealPlanEntry) {
        _state.update { it.copy(editor = EditorState.forEdit(entry)) }
        search("")
    }

    fun closeEditor() {
        searchJob?.cancel()
        _state.update { it.copy(editor = null) }
    }

    fun editEditor(change: (EditorState) -> EditorState) =
        _state.update { s -> s.copy(editor = s.editor?.let(change)) }

    /** Recipe search with a short debounce, so typing does not fire a request per letter. */
    fun search(query: String) {
        editEditor { it.copy(query = query, searching = true) }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            if (query.isNotEmpty()) delay(300)
            try {
                val results = client.recipes.list(perPage = 30, search = query.ifBlank { null }).items
                editEditor { it.copy(results = results, searching = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                editEditor { it.copy(searching = false) }
                message(e.toUiMessage())
            }
        }
    }

    fun saveEditor() {
        val editor = _state.value.editor ?: return
        if (!editor.canSave) return
        editEditor { it.copy(saving = true) }
        viewModelScope.launch {
            val saved = mutableListOf<LocalDate>()
            try {
                if (editor.isNew) {
                    editor.dates.forEach {
                        client.mealPlans.create(editor.toCreate(it))
                        saved += it
                    }
                } else {
                    client.mealPlans.update(editor.entryId!!) { json -> json.withEditor(editor) }
                }
                closeEditor()
                refresh()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Trying again must not add the saved days twice. Not removed one by one while
                // saving: the form needs at least one day.
                editEditor { it.copy(saving = false, dates = it.dates - saved.toSet()) }
                message(e.toUiMessage())
                if (saved.isNotEmpty()) refresh()
            }
        }
    }

    // --- Shopping list ---

    fun openShoppingPicker(target: ShoppingTarget) {
        _state.update { it.copy(shoppingPicker = ShoppingPickerState(target)) }
        launchAction {
            val lists = try {
                client.shoppingLists.lists().items
            } catch (e: Exception) {
                // Without lists the dialog would show "loading" for ever; the message says why it closed.
                closeShoppingPicker()
                throw e
            }
            _state.update { s -> s.copy(shoppingPicker = s.shoppingPicker?.copy(lists = lists)) }
        }
    }

    fun closeShoppingPicker() = _state.update { it.copy(shoppingPicker = null) }

    fun addToShoppingList(list: ShoppingListSummary) {
        val picker = _state.value.shoppingPicker ?: return
        val recipes = entriesFor(picker.target).mapNotNull { entry ->
            entry.recipe?.let { ShoppingListsApi.RecipeToAdd(it.id, entry.recipeScale) }
        }
        if (recipes.isEmpty()) {
            closeShoppingPicker()
            message(UiMessage(R.string.shopping_no_recipes))
            return
        }
        _state.update { s -> s.copy(shoppingPicker = s.shoppingPicker?.copy(adding = true)) }
        launchAction {
            try {
                client.shoppingLists.addRecipes(list.id, recipes)
                message(UiMessage(R.string.shopping_added, list.name))
            } finally {
                closeShoppingPicker()
            }
        }
    }

    private fun entriesFor(target: ShoppingTarget): List<MealPlanEntry> {
        val s = _state.value
        return when (target) {
            is ShoppingTarget.Day -> s.entries.filter { it.endDate == null && it.date == target.date }
            is ShoppingTarget.Week -> s.entries.filter { it.endDate != null && it.date == target.start }
            ShoppingTarget.All -> s.entries.filter { it.endDate == null || s.showWeeks }
        }
    }

    fun imageUrl(recipe: RecipeSummary): String? =
        recipe.image?.let { client.recipes.imageUrl(recipe.id, RecipesApi.ImageSize.MEDIUM) + "?v=$it" }

    // --- Helpers ---

    /** Runs a change on the server, then reloads the plan. */
    private fun mutate(block: suspend () -> Unit) = launchAction {
        block()
        refresh()
    }

    private fun launchAction(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message(e.toUiMessage())
            }
        }
    }

    private fun message(message: UiMessage) = _state.update { it.copy(message = message) }
}

private fun EditorState.endDateFor(date: LocalDate) = if (wholeWeek) date + DatePeriod(days = 6) else null

private fun EditorState.toCreate(date: LocalDate) = when (mode) {
    EditorMode.RECIPE -> MealPlanEntryCreate(
        date = date, endDate = endDateFor(date), entryType = type, recipeId = recipe!!.id, recipeScale = scale,
    )
    EditorMode.NOTE -> MealPlanEntryCreate(
        date = date, endDate = endDateFor(date), entryType = type, title = title.trim(), text = text.trim(),
    )
}

/** Applies the form to Mealie's raw entry JSON, keeping the fields the form does not touch. */
private fun JsonObject.withEditor(editor: EditorState): JsonObject {
    val date = editor.dates.first()
    val recipeMode = editor.mode == EditorMode.RECIPE
    return with(
        *PlanSlot(date, editor.endDateFor(date)).fields(),
        "entryType" to JsonPrimitive(editor.type.name.lowercase()),
        "recipeId" to (if (recipeMode) JsonPrimitive(editor.recipe!!.id) else JsonNull),
        "recipeScale" to JsonPrimitive(if (recipeMode) editor.scale else 1.0),
        "title" to JsonPrimitive(if (recipeMode) "" else editor.title.trim()),
        "text" to JsonPrimitive(if (recipeMode) "" else editor.text.trim()),
    )
}

private fun PlanSlot.fields() = arrayOf(
    "date" to JsonPrimitive(date.toString()),
    "endDate" to (endDate?.let { JsonPrimitive(it.toString()) } ?: JsonNull),
)

private fun JsonObject.with(vararg fields: Pair<String, kotlinx.serialization.json.JsonElement>) =
    JsonObject(this + fields)
