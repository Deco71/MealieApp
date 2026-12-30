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
import com.decoapps.mealieapp.mobile.ui.recipe.OrganizerPicker
import com.decoapps.mealieapp.mobile.ui.recipe.RecipeFilter
import com.decoapps.mealieapp.mobile.ui.recipe.loadOptions
import com.decoapps.mealieapp.shared.api.MealieClient
import com.decoapps.mealieapp.shared.api.OrganizerKind
import com.decoapps.mealieapp.shared.api.RecipesApi
import com.decoapps.mealieapp.shared.api.ShoppingListsApi
import com.decoapps.mealieapp.shared.api.model.MealPlanEntry
import com.decoapps.mealieapp.shared.api.model.MealPlanEntryCreate
import com.decoapps.mealieapp.shared.api.model.MealPlanReorderDay
import com.decoapps.mealieapp.shared.api.model.PlanEntryType
import com.decoapps.mealieapp.shared.api.model.RandomMealPlanEntryCreate
import com.decoapps.mealieapp.shared.api.model.RecipeSummary
import com.decoapps.mealieapp.shared.api.model.ShoppingListSummary
import com.decoapps.mealieapp.shared.plan.weekStart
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
        // A planned recipe may be the one deleted or renamed.
        viewModelScope.launch { client.recipes.changes.collect { refresh() } }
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

    fun messageShown() = _state.update { it.copy(message = null) }

    // --- Actions on entries ---

    fun delete(entry: MealPlanEntry) = mutate { client.mealPlans.delete(entry.id) }

    fun changeServings(entry: MealPlanEntry, up: Boolean) {
        val newScale = Servings.step(entry.recipe?.recipeServings ?: 0.0, entry.recipeScale, up) ?: return
        mutate { client.mealPlans.update(entry.id) { it.with("recipeScale" to JsonPrimitive(newScale)) } }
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

    /** To another place in its meal type, to another type, day or week: shown at once, and back where it was if the server refuses. */
    fun place(entry: MealPlanEntry, drop: PlanDrop) {
        val (slot, type, index) = drop
        val moved = entry.copy(date = slot.date, endDate = slot.endDate, entryType = type)
        val bucket = _state.value.entries.filter { it.slot == slot }
        val ordered = reorderedBucket(bucket, moved, index)
        // A plan read before the move would put the meal back.
        loadJob?.cancel()
        _state.update { s ->
            val entries = s.entries.filter { it.slot != slot && it.id != entry.id } + ordered
            s.copy(entries = entries, layout = buildPlanLayout(entries, s.start, s.end))
        }
        launchAction {
            try {
                if (entry.slot != slot || entry.entryType != type) {
                    client.mealPlans.update(entry.id) { it.with(*slot.fields(), "entryType" to type.json()) }
                }
                // Alone in its meal type, there is no order to save.
                if (ordered.count { it.entryType == type } > 1) {
                    client.mealPlans.reorder(listOf(MealPlanReorderDay(slot.date, slot.endDate, ordered.map { it.id })))
                }
            } finally {
                refresh()
            }
        }
    }

    // --- Editor ---

    /** For the day, or the week, the user pointed at. */
    fun openNew(date: LocalDate, wholeWeek: Boolean = false) {
        _state.update { it.copy(editor = EditorState.forNew(date, wholeWeek)) }
        search("")
    }

    /** For a week or for days still to choose, starting from what is on screen. */
    fun openNewAnyTime() {
        _state.update { s ->
            val date = s.today.coerceIn(s.start, s.end)
            // Mealie lets a week begin on any day: join the one already planned.
            val week = s.layout.weeks.firstOrNull { date in it.start..it.end }?.start ?: weekStart(date, firstDayOfWeek())
            s.copy(editor = EditorState.forAnyTime(date, week))
        }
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

    fun search(query: String) {
        editEditor { it.copy(query = query) }
        searchRecipes(debounce = query.isNotEmpty())
    }

    fun setFilter(filter: RecipeFilter) {
        editEditor { it.copy(filter = filter) }
        searchRecipes(debounce = true)
    }

    fun openOrganizers(kind: OrganizerKind) {
        val picker = OrganizerPicker(kind)
        editEditor { it.copy(organizerPicker = picker) }
        viewModelScope.launch {
            val loaded = client.loadOptions(picker)
            editEditor { editor ->
                val open = editor.organizerPicker?.takeIf { it.kind == kind } ?: return@editEditor editor
                editor.copy(organizerPicker = open.copy(options = loaded.options, error = loaded.error))
            }
        }
    }

    fun setOrganizerQuery(query: String) = editEditor { it.copy(organizerPicker = it.organizerPicker?.copy(query = query)) }

    fun closeOrganizers() = editEditor { it.copy(organizerPicker = null) }

    /** With [debounce] waits a little, so typing or ticking does not fire a request each time. */
    private fun searchRecipes(debounce: Boolean) {
        searchJob?.cancel()
        val editor = _state.value.editor ?: return
        editEditor { it.copy(searching = true) }
        searchJob = viewModelScope.launch {
            if (debounce) delay(300)
            try {
                val results = client.recipes.list(
                    perPage = 30,
                    search = editor.query.ifBlank { null },
                    categories = editor.filter.ids(OrganizerKind.CATEGORY),
                    tags = editor.filter.ids(OrganizerKind.TAG),
                    requireAll = editor.filter.requireAll,
                ).items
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
                    editor.startDates.forEach {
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
            ShoppingTarget.All -> s.entries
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
        date = date, endDate = endDateFor(date), entryType = type, recipeId = recipe!!.id,
    )
    EditorMode.NOTE -> MealPlanEntryCreate(
        date = date, endDate = endDateFor(date), entryType = type, title = title.trim(), text = text.trim(),
    )
}

/** Applies the form to Mealie's raw entry JSON, keeping the fields the form does not touch, servings included. */
private fun JsonObject.withEditor(editor: EditorState): JsonObject {
    val date = editor.startDates.first()
    val recipeMode = editor.mode == EditorMode.RECIPE
    return with(
        *PlanSlot(date, editor.endDateFor(date)).fields(),
        "entryType" to editor.type.json(),
        "recipeId" to (if (recipeMode) JsonPrimitive(editor.recipe!!.id) else JsonNull),
        "title" to JsonPrimitive(if (recipeMode) "" else editor.title.trim()),
        "text" to JsonPrimitive(if (recipeMode) "" else editor.text.trim()),
    )
}

private fun PlanEntryType.json() = JsonPrimitive(name.lowercase())

private fun PlanSlot.fields() = arrayOf(
    "date" to JsonPrimitive(date.toString()),
    "endDate" to (endDate?.let { JsonPrimitive(it.toString()) } ?: JsonNull),
)

private fun JsonObject.with(vararg fields: Pair<String, kotlinx.serialization.json.JsonElement>) =
    JsonObject(this + fields)
