package com.decoapps.mealieapp.mobile.ui.recipe

import com.decoapps.mealieapp.mobile.ui.common.panelRowColors
import com.decoapps.mealieapp.shared.api.OrganizerKind
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.decoapps.mealieapp.mobile.R
import com.decoapps.mealieapp.mobile.ui.common.ErrorMessage
import com.decoapps.mealieapp.shared.api.refName
import com.decoapps.mealieapp.shared.recipe.RecipeDraft
import com.decoapps.mealieapp.shared.recipe.RecipeDraft.IngredientRow
import com.decoapps.mealieapp.shared.recipe.RecipeDraft.NoteRow
import com.decoapps.mealieapp.shared.recipe.RecipeDraft.StepRow
import com.decoapps.mealieapp.shared.recipe.RecipeDraft.TimeField
import kotlinx.serialization.json.JsonObject

@Composable
fun RecipeEditorScreen(
    viewModel: RecipeEditorViewModel,
    onClose: () -> Unit,
    onSaved: (slug: String) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(state.savedSlug) { state.savedSlug?.let(onSaved) }
    val close = { if (viewModel.hasChanges) viewModel.askDiscard(true) else onClose() }
    BackHandler(onBack = close)

    RecipeEditorContent(
        state = state,
        onEdit = viewModel::edit,
        onPick = viewModel::openPicker,
        onOrganizers = viewModel::openOrganizers,
        onSave = viewModel::save,
        onClose = close,
        onRetry = viewModel::load,
    )

    state.picker?.let { picker ->
        RefPickerDialog(
            picker = picker,
            onQuery = viewModel::setPickerQuery,
            onPick = viewModel::pick,
            onCreate = viewModel::createAndPick,
            onDismiss = viewModel::closePicker,
        )
    }
    state.organizerPicker?.let { picker ->
        OrganizerDialog(
            picker = picker,
            chosen = state.draft?.organizersOf(picker.kind).orEmpty(),
            onQuery = viewModel::setOrganizerQuery,
            onToggle = { item -> viewModel.edit { it.toggled(picker.kind, item) } },
            onCreate = viewModel::createOrganizer,
            onDismiss = viewModel::closeOrganizers,
        )
    }
    if (state.confirmDiscard) {
        AlertDialog(
            onDismissRequest = { viewModel.askDiscard(false) },
            title = { Text(stringResource(R.string.discard_title)) },
            text = { Text(stringResource(R.string.discard_text)) },
            confirmButton = {
                TextButton(onClick = { viewModel.askDiscard(false); onClose() }) { Text(stringResource(R.string.discard)) }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.askDiscard(false) }) { Text(stringResource(R.string.keep_editing)) }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecipeEditorContent(
    state: RecipeEditorState,
    onEdit: ((RecipeDraft) -> RecipeDraft) -> Unit,
    onPick: (rowKey: Long, RefPicker.Kind) -> Unit,
    onSave: () -> Unit,
    onClose: () -> Unit,
    onRetry: () -> Unit,
    onOrganizers: (OrganizerKind) -> Unit = {},
) {
    val draft = state.draft
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.edit_recipe)) },
                navigationIcon = {
                    IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, stringResource(R.string.close)) }
                },
                actions = {
                    if (state.saving) {
                        CircularProgressIndicator(Modifier.padding(end = 16.dp).size(24.dp), strokeWidth = 2.dp)
                    } else {
                        TextButton(onClick = onSave, enabled = draft?.isNameValid == true) {
                            Icon(Icons.Outlined.Check, null, Modifier.size(18.dp))
                            Text(stringResource(R.string.save), Modifier.padding(start = 6.dp))
                        }
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 48.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize().padding(padding).imePadding(),
        ) {
            if (state.loading) item(key = "loading") { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            state.loadError?.let { error ->
                item(key = "load-error") {
                    Column { ErrorMessage(error); TextButton(onClick = onRetry) { Text(stringResource(R.string.retry)) } }
                }
            }
            state.saveError?.let { error -> item(key = "save-error") { ErrorMessage(error) } }
            if (draft != null) editor(draft, onEdit, onPick, onOrganizers)
        }
    }
}

private fun LazyListScope.editor(
    draft: RecipeDraft,
    onEdit: ((RecipeDraft) -> RecipeDraft) -> Unit,
    onPick: (Long, RefPicker.Kind) -> Unit,
    onOrganizers: (OrganizerKind) -> Unit,
) {
    item(key = "basics") {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(
                value = draft.name,
                onValueChange = { v -> onEdit { it.copy(name = v) } },
                label = { Text(stringResource(R.string.recipe_name)) },
                isError = !draft.isNameValid,
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = draft.description,
                onValueChange = { v -> onEdit { it.copy(description = v) } },
                label = { Text(stringResource(R.string.description)) },
                minLines = 2,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField(draft.servings, R.string.servings_field, Modifier.weight(1f)) { v -> onEdit { it.copy(servings = v) } }
                NumberField(draft.yieldQuantity, R.string.yield_quantity, Modifier.weight(1f)) { v -> onEdit { it.copy(yieldQuantity = v) } }
            }
            OutlinedTextField(
                value = draft.yieldText,
                onValueChange = { v -> onEdit { it.copy(yieldText = v) } },
                label = { Text(stringResource(R.string.yield_text)) },
                placeholder = { Text(stringResource(R.string.yield_text_hint)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
    item(key = "organizers") {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OrganizerKind.entries.forEach { kind ->
                OrganizerField(kind, draft.organizersOf(kind), onRemove = { item -> onEdit { it.toggled(kind, item) } }, onChoose = { onOrganizers(kind) })
            }
        }
    }
    item(key = "times") {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            EditorTitle(R.string.times)
            TimeRow(R.string.time_total, draft.totalTime) { t -> onEdit { it.copy(totalTime = t) } }
            TimeRow(R.string.time_prep, draft.prepTime) { t -> onEdit { it.copy(prepTime = t) } }
            TimeRow(R.string.time_cook, draft.performTime) { t -> onEdit { it.copy(performTime = t) } }
        }
    }

    // Ingredients
    item(key = "ingredients-title") { EditorTitle(R.string.ingredients) }
    itemsIndexed(draft.ingredients, key = { _, row -> "ing-${row.key}" }) { index, row ->
        val change: (IngredientRow) -> Unit = { new -> onEdit { d -> d.copy(ingredients = d.ingredients.replaced(index, new)) } }
        val menu: @Composable () -> Unit = {
            RowMenu(
                index, draft.ingredients.size,
                onMove = { up -> onEdit { d -> d.copy(ingredients = d.ingredients.moved(index, up)) } },
                onDelete = { onEdit { d -> d.copy(ingredients = d.ingredients.removedAt(index)) } },
            )
        }
        if (row.isSection) SectionRow(row.title, { change(row.copy(title = it)) }, menu)
        else IngredientEditor(row, change, onPick, menu)
    }
    item(key = "ingredients-add") {
        AddButtons(
            onAdd = { onEdit { it.copy(ingredients = it.ingredients + IngredientRow()) } },
            addLabel = R.string.add_ingredient,
            onSection = { onEdit { it.copy(ingredients = it.ingredients + IngredientRow(isSection = true)) } },
        )
    }

    // Steps
    item(key = "steps-title") { EditorTitle(R.string.instructions) }
    val numbers = draft.steps.runningNumbers()
    itemsIndexed(draft.steps, key = { _, row -> "step-${row.key}" }) { index, row ->
        val change: (StepRow) -> Unit = { new -> onEdit { d -> d.copy(steps = d.steps.replaced(index, new)) } }
        val menu: @Composable () -> Unit = {
            RowMenu(
                index, draft.steps.size,
                onMove = { up -> onEdit { d -> d.copy(steps = d.steps.moved(index, up)) } },
                onDelete = { onEdit { d -> d.copy(steps = d.steps.removedAt(index)) } },
            )
        }
        if (row.isSection) SectionRow(row.title, { change(row.copy(title = it)) }, menu)
        else EditorCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.step_number, numbers[index]),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                menu()
            }
            OutlinedTextField(
                value = row.text,
                onValueChange = { change(row.copy(text = it)) },
                minLines = 3,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
    item(key = "steps-add") {
        AddButtons(
            onAdd = { onEdit { it.copy(steps = it.steps + StepRow()) } },
            addLabel = R.string.add_step,
            onSection = { onEdit { it.copy(steps = it.steps + StepRow(isSection = true)) } },
        )
    }

    // Notes
    item(key = "notes-title") { EditorTitle(R.string.notes) }
    itemsIndexed(draft.notes, key = { _, row -> "note-${row.key}" }) { index, row ->
        val change: (NoteRow) -> Unit = { new -> onEdit { d -> d.copy(notes = d.notes.replaced(index, new)) } }
        EditorCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = row.title,
                    onValueChange = { change(row.copy(title = it)) },
                    label = { Text(stringResource(R.string.note_title)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                RowMenu(
                    index, draft.notes.size,
                    onMove = { up -> onEdit { d -> d.copy(notes = d.notes.moved(index, up)) } },
                    onDelete = { onEdit { d -> d.copy(notes = d.notes.removedAt(index)) } },
                )
            }
            OutlinedTextField(
                value = row.text,
                onValueChange = { change(row.copy(text = it)) },
                label = { Text(stringResource(R.string.note_text)) },
                minLines = 2,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
    item(key = "notes-add") {
        OutlinedButton(onClick = { onEdit { it.copy(notes = it.notes + NoteRow()) } }) {
            Icon(Icons.Outlined.Add, null, Modifier.size(18.dp))
            Text(stringResource(R.string.add_note), Modifier.padding(start = 6.dp))
        }
    }
}

@Composable
private fun IngredientEditor(
    row: IngredientRow,
    onChange: (IngredientRow) -> Unit,
    onPick: (Long, RefPicker.Kind) -> Unit,
    menu: @Composable () -> Unit,
) {
    EditorCard {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = row.quantity,
                onValueChange = { onChange(row.copy(quantity = it)) },
                label = { Text(stringResource(R.string.quantity)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                modifier = Modifier.width(96.dp),
            )
            RefButton(row.unit, R.string.unit, Modifier.weight(1f)) { onPick(row.key, RefPicker.Kind.UNIT) }
            menu()
        }
        RefButton(row.food, R.string.food, Modifier.fillMaxWidth()) { onPick(row.key, RefPicker.Kind.FOOD) }
        OutlinedTextField(
            value = row.note,
            onValueChange = { onChange(row.copy(note = it)) },
            label = { Text(stringResource(R.string.ingredient_note)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** A unit or food: its name, or the field's label when there is none. */
@Composable
private fun RefButton(value: JsonObject?, label: Int, modifier: Modifier, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = modifier.heightIn(min = 52.dp), shape = MaterialTheme.shapes.extraSmall) {
        val name = value?.refName
        Text(
            name ?: stringResource(label),
            color = if (name == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Icon(Icons.Outlined.KeyboardArrowDown, null, Modifier.size(18.dp))
    }
}

@Composable
private fun SectionRow(title: String, onChange: (String) -> Unit, menu: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = title,
            onValueChange = onChange,
            label = { Text(stringResource(R.string.section_title)) },
            leadingIcon = { Icon(Icons.Outlined.ViewAgenda, null) },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
            modifier = Modifier.weight(1f),
        )
        menu()
    }
}

@Composable
private fun RowMenu(index: Int, size: Int, onMove: (up: Boolean) -> Unit, onDelete: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Outlined.MoreVert, stringResource(R.string.more_options)) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (index > 0) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.move_up)) },
                    leadingIcon = { Icon(Icons.Outlined.KeyboardArrowUp, null) },
                    onClick = { open = false; onMove(true) },
                )
            }
            if (index < size - 1) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.move_down)) },
                    leadingIcon = { Icon(Icons.Outlined.KeyboardArrowDown, null) },
                    onClick = { open = false; onMove(false) },
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.delete)) },
                leadingIcon = { Icon(Icons.Outlined.Delete, null) },
                onClick = { open = false; onDelete() },
            )
        }
    }
}

@Composable
private fun AddButtons(onAdd: () -> Unit, addLabel: Int, onSection: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = onAdd) {
            Icon(Icons.Outlined.Add, null, Modifier.size(18.dp))
            Text(stringResource(addLabel), Modifier.padding(start = 6.dp))
        }
        TextButton(onClick = onSection) {
            Icon(Icons.Outlined.ViewAgenda, null, Modifier.size(18.dp))
            Text(stringResource(R.string.add_section), Modifier.padding(start = 6.dp))
        }
    }
}

@Composable
private fun EditorCard(content: @Composable () -> Unit) {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            content()
        }
    }
}

@Composable
private fun EditorTitle(text: Int) {
    Text(
        stringResource(text),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 12.dp),
    )
}

@Composable
private fun NumberField(value: String, label: Int, modifier: Modifier, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(stringResource(label)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier,
    )
}

@Composable
private fun TimeRow(label: Int, time: TimeField, onChange: (TimeField) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(label), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        val digits: (String) -> String = { it.filter(Char::isDigit).take(3) }
        OutlinedTextField(
            value = time.hours,
            onValueChange = { onChange(time.copy(hours = digits(it))) },
            suffix = { Text(stringResource(R.string.hours_short)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.width(92.dp),
        )
        OutlinedTextField(
            value = time.minutes,
            onValueChange = { onChange(time.copy(minutes = digits(it))) },
            suffix = { Text(stringResource(R.string.minutes_short)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.width(100.dp),
        )
    }
}

@Composable
fun RefPickerDialog(
    picker: RefPicker,
    onQuery: (String) -> Unit,
    onPick: (JsonObject?) -> Unit,
    onCreate: () -> Unit,
    onDismiss: () -> Unit,
) {
    val isUnit = picker.kind == RefPicker.Kind.UNIT
    val query = picker.query.trim()
    // Units are few and come all at once: filter them here. Foods are filtered by the server.
    val options = picker.options?.let { all ->
        if (isUnit && query.isNotEmpty()) all.filter { query.lowercase() in it.refName.lowercase() || query.lowercase() in it.abbreviation() } else all
    }
    val exact = options?.any { it.refName.equals(query, ignoreCase = true) } == true
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (isUnit) R.string.choose_unit else R.string.choose_food)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = picker.query,
                    onValueChange = onQuery,
                    leadingIcon = { Icon(Icons.Outlined.Search, null) },
                    placeholder = { Text(stringResource(R.string.search)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                LazyColumn(Modifier.heightIn(max = 340.dp)) {
                    if (query.isNotEmpty() && !exact && options != null) {
                        item(key = "create") {
                            ListItem(
                                colors = panelRowColors(),
                                headlineContent = { Text(stringResource(R.string.create_named, query)) },
                                leadingContent = {
                                    if (picker.creating) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                                    else Icon(Icons.Outlined.Add, null)
                                },
                                modifier = Modifier.clickable(enabled = !picker.creating, onClick = onCreate),
                            )
                        }
                    }
                    item(key = "none") {
                        ListItem(
                            colors = panelRowColors(),
                            headlineContent = {
                                Text(stringResource(if (isUnit) R.string.no_unit else R.string.no_food), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            },
                            modifier = Modifier.clickable { onPick(null) },
                        )
                        HorizontalDivider()
                    }
                    if (options == null) {
                        item(key = "loading") { LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp)) }
                    } else {
                        items(options, key = { it["id"]?.toString() ?: it.refName }) { option ->
                            ListItem(
                                colors = panelRowColors(),
                                headlineContent = { Text(option.refName) },
                                supportingContent = option.abbreviation().takeIf { isUnit && it.isNotEmpty() }?.let { { Text(it) } },
                                modifier = Modifier.clickable { onPick(option) },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

private fun JsonObject.abbreviation(): String =
    (this["abbreviation"] as? kotlinx.serialization.json.JsonPrimitive)?.takeIf { it.isString }?.content.orEmpty()

/** The number of each step as shown, counting only steps (not section rows). */
private fun List<StepRow>.runningNumbers(): List<Int> {
    var n = 0
    return map { if (it.isSection) n else ++n }
}

private fun <T> List<T>.replaced(index: Int, value: T) = toMutableList().also { it[index] = value }

private fun <T> List<T>.removedAt(index: Int) = toMutableList().also { it.removeAt(index) }

private fun <T> List<T>.moved(index: Int, up: Boolean): List<T> {
    val target = if (up) index - 1 else index + 1
    if (target !in indices) return this
    return toMutableList().also { java.util.Collections.swap(it, index, target) }
}
