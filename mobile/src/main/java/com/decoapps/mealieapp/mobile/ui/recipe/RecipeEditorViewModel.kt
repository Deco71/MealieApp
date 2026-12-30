package com.decoapps.mealieapp.mobile.ui.recipe

import com.decoapps.mealieapp.shared.api.OrganizerKind
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.decoapps.mealieapp.mobile.ui.common.UiMessage
import com.decoapps.mealieapp.mobile.ui.common.toUiMessage
import com.decoapps.mealieapp.shared.api.MealieClient
import com.decoapps.mealieapp.shared.api.refName
import com.decoapps.mealieapp.shared.recipe.RecipeDraft
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject

/** Choosing the unit or the food of the ingredient row [rowKey]. */
data class RefPicker(
    val rowKey: Long,
    val kind: Kind,
    val query: String = "",
    /** Units: all of them, filtered here. Foods: the server's answer to [query]. */
    val options: List<JsonObject>? = null,
    val creating: Boolean = false,
) {
    enum class Kind { UNIT, FOOD }
}

data class RecipeEditorState(
    val slug: String,
    val loading: Boolean = true,
    val loadError: UiMessage? = null,
    val draft: RecipeDraft? = null,
    val saving: Boolean = false,
    val saveError: UiMessage? = null,
    val picker: RefPicker? = null,
    val organizerPicker: OrganizerPicker? = null,
    val confirmDiscard: Boolean = false,
    /** Saved: the slug the recipe has now (it follows the name). */
    val savedSlug: String? = null,
)

class RecipeEditorViewModel(private val client: MealieClient, slug: String) : ViewModel() {

    private val _state = MutableStateFlow(RecipeEditorState(slug))
    val state: StateFlow<RecipeEditorState> = _state

    private var raw: JsonObject? = null
    private var original: RecipeDraft? = null
    private var units: List<JsonObject>? = null
    private var searchJob: Job? = null

    val hasChanges: Boolean get() = _state.value.draft != null && _state.value.draft != original

    init {
        load()
    }

    fun load() {
        _state.update { it.copy(loading = true, loadError = null) }
        viewModelScope.launch {
            try {
                val json = client.recipes.getJson(_state.value.slug)
                val draft = RecipeDraft.from(json)
                raw = json
                original = draft
                _state.update { it.copy(draft = draft) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loadError = e.toUiMessage()) }
            } finally {
                _state.update { it.copy(loading = false) }
            }
        }
    }

    fun edit(change: (RecipeDraft) -> RecipeDraft) =
        _state.update { s -> s.copy(draft = s.draft?.let(change), saveError = null) }

    fun save() {
        val s = _state.value
        val draft = s.draft ?: return
        val json = raw ?: return
        if (!draft.isNameValid || s.saving) return
        _state.update { it.copy(saving = true, saveError = null) }
        viewModelScope.launch {
            try {
                val saved = client.recipes.put(s.slug, draft.applyTo(json))
                original = draft
                _state.update { it.copy(savedSlug = saved.slug) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(saveError = e.toUiMessage()) }
            } finally {
                _state.update { it.copy(saving = false) }
            }
        }
    }

    fun askDiscard(ask: Boolean) = _state.update { it.copy(confirmDiscard = ask) }

    // --- Categories, tags and tools ---

    fun openOrganizers(kind: OrganizerKind) {
        val picker = OrganizerPicker(kind)
        _state.update { it.copy(organizerPicker = picker) }
        viewModelScope.launch {
            val loaded = client.loadOptions(picker)
            editOrganizers(kind) { it.copy(options = loaded.options, error = loaded.error) }
        }
    }

    fun setOrganizerQuery(query: String) = _state.update { it.copy(organizerPicker = it.organizerPicker?.copy(query = query)) }

    fun closeOrganizers() = _state.update { it.copy(organizerPicker = null) }

    /** Adds the typed name to Mealie, and to the recipe. */
    fun createOrganizer() {
        val picker = _state.value.organizerPicker ?: return
        val name = picker.query.trim()
        if (name.isEmpty() || picker.creating) return
        editOrganizers(picker.kind) { it.copy(creating = true, error = null) }
        viewModelScope.launch {
            try {
                val created = client.organizers.create(picker.kind, name)
                edit { it.toggled(picker.kind, created) }
                editOrganizers(picker.kind) { it.copy(options = listOf(created) + it.options.orEmpty(), query = "", creating = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                editOrganizers(picker.kind) { it.copy(creating = false, error = e.toUiMessage()) }
            }
        }
    }

    /** Unless it was closed, or another kind opened, meanwhile. */
    private fun editOrganizers(kind: OrganizerKind, change: (OrganizerPicker) -> OrganizerPicker) = _state.update { s ->
        if (s.organizerPicker?.kind == kind) s.copy(organizerPicker = change(s.organizerPicker)) else s
    }

    // --- Unit and food pickers ---

    fun openPicker(rowKey: Long, kind: RefPicker.Kind) {
        _state.update { it.copy(picker = RefPicker(rowKey, kind)) }
        when (kind) {
            RefPicker.Kind.UNIT -> loadUnits()
            RefPicker.Kind.FOOD -> searchFoods("")
        }
    }

    fun closePicker() {
        searchJob?.cancel()
        _state.update { it.copy(picker = null) }
    }

    fun setPickerQuery(query: String) {
        val picker = _state.value.picker ?: return
        _state.update { it.copy(picker = picker.copy(query = query)) }
        if (picker.kind == RefPicker.Kind.FOOD) searchFoods(query, debounce = true)
    }

    /** [value] null = no unit / no food. */
    fun pick(value: JsonObject?) {
        val picker = _state.value.picker ?: return
        setRef(picker, value)
        closePicker()
    }

    /** Adds the typed name to Mealie as a new unit or food, then uses it. */
    fun createAndPick() {
        val picker = _state.value.picker ?: return
        val name = picker.query.trim()
        if (name.isEmpty() || picker.creating) return
        _state.update { it.copy(picker = picker.copy(creating = true)) }
        viewModelScope.launch {
            try {
                val created = when (picker.kind) {
                    RefPicker.Kind.UNIT -> client.ingredients.createUnit(name).also { unit ->
                        // Null when loading failed: the next picker then loads them all, this one included.
                        units = units?.plus(unit)
                    }
                    RefPicker.Kind.FOOD -> client.ingredients.createFood(name)
                }
                setRef(picker, created)
                closePicker()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(picker = it.picker?.copy(creating = false), saveError = e.toUiMessage()) }
            }
        }
    }

    private fun setRef(picker: RefPicker, value: JsonObject?) = edit { draft ->
        draft.copy(
            ingredients = draft.ingredients.map { row ->
                if (row.key != picker.rowKey) row
                else if (picker.kind == RefPicker.Kind.UNIT) row.copy(unit = value)
                else row.copy(food = value)
            },
        )
    }

    private fun loadUnits() {
        units?.let { all -> _state.update { it.copy(picker = it.picker?.copy(options = all)) }; return }
        viewModelScope.launch {
            try {
                val all = client.ingredients.units().sortedBy { it.refName.lowercase() }
                units = all
                _state.update { it.copy(picker = it.picker?.copy(options = all)) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(picker = it.picker?.copy(options = emptyList()), saveError = e.toUiMessage()) }
            }
        }
    }

    private fun searchFoods(query: String, debounce: Boolean = false) {
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            try {
                if (debounce) delay(300)
                val foods = client.ingredients.foods(query)
                _state.update { s -> s.copy(picker = s.picker?.takeIf { it.query == query }?.copy(options = foods) ?: s.picker) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(picker = it.picker?.copy(options = emptyList()), saveError = e.toUiMessage()) }
            }
        }
    }
}
