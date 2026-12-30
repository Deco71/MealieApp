package com.decoapps.mealieapp.mobile.ui.mealplan

import androidx.annotation.StringRes
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.ui.semantics.Role
import com.decoapps.mealieapp.mobile.ui.common.panelRowColors
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.decoapps.mealieapp.mobile.R
import com.decoapps.mealieapp.mobile.ui.common.RecipeImage
import com.decoapps.mealieapp.mobile.ui.recipe.FilterButton
import com.decoapps.mealieapp.mobile.ui.recipe.OrganizerChip
import com.decoapps.mealieapp.mobile.ui.recipe.RecipeFilter
import com.decoapps.mealieapp.shared.api.OrganizerKind
import com.decoapps.mealieapp.shared.api.model.PlanEntryType
import com.decoapps.mealieapp.shared.api.model.RecipeSummary
import com.decoapps.mealieapp.shared.plan.weekStart
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlin.math.roundToInt

/** Bottom sheet to create or edit a meal: recipe or note, when, type. Servings are on the meal's card. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntryEditorSheet(
    state: EditorState,
    imageUrl: (RecipeSummary) -> String?,
    onChange: ((EditorState) -> EditorState) -> Unit,
    onSearch: (String) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
    onFilter: (RecipeFilter) -> Unit,
    onOrganizers: (OrganizerKind) -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        EntryEditorContent(state, imageUrl, onChange, onSearch, onSave, onDismiss, onFilter, onOrganizers)
    }
}

/**
 * The sheet's content, without the sheet (for tests). The form scrolls and the
 * buttons stay below it, so nothing is squeezed when the keyboard takes half
 * of the screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntryEditorContent(
    state: EditorState,
    imageUrl: (RecipeSummary) -> String?,
    onChange: ((EditorState) -> EditorState) -> Unit,
    onSearch: (String) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
    onFilter: (RecipeFilter) -> Unit = {},
    onOrganizers: (OrganizerKind) -> Unit = {},
) {
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(scroll),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                stringResource(if (state.isNew) R.string.new_meal else R.string.edit_meal),
                style = MaterialTheme.typography.titleLarge,
            )

            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                EditorMode.entries.forEachIndexed { index, mode ->
                    SegmentedButton(
                        selected = state.mode == mode,
                        onClick = { onChange { it.copy(mode = mode) } },
                        shape = SegmentedButtonDefaults.itemShape(index, EditorMode.entries.size),
                        icon = {
                            Icon(
                                if (mode == EditorMode.RECIPE) Icons.Outlined.Restaurant else Icons.AutoMirrored.Outlined.Notes,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                    ) { Text(stringResource(if (mode == EditorMode.RECIPE) R.string.recipe else R.string.note)) }
                }
            }

            if (state.anyTime) WholeWeekOption(state.wholeWeek) { checked -> onChange { it.copy(wholeWeek = checked) } }
            if (state.wholeWeek) WeekField(state.week) { week -> onChange { it.copy(week = week) } } else DatesField(state, onChange)

            TypeField(state.type) { type -> onChange { it.copy(type = type) } }

            when (state.mode) {
                EditorMode.RECIPE -> RecipeFields(state, scroll, imageUrl, onChange, onSearch, onFilter, onOrganizers)
                EditorMode.NOTE -> {
                    OutlinedTextField(
                        value = state.title,
                        onValueChange = { title -> onChange { it.copy(title = title) } },
                        label = { Text(stringResource(R.string.note_title)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = state.text,
                        onValueChange = { text -> onChange { it.copy(text = text) } },
                        label = { Text(stringResource(R.string.note_text)) },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            Button(onClick = onSave, enabled = state.canSave) {
                Text(stringResource(if (state.isNew) R.string.create else R.string.save))
            }
        }
    }
}

@Composable
private fun WholeWeekOption(checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        // The whole row is the checkbox, for the finger and for screen readers.
        Modifier.fillMaxWidth().toggleable(checked, role = Role.Checkbox, onValueChange = onChange).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Checkbox(checked, onCheckedChange = null)
        Text(stringResource(R.string.whole_week), style = MaterialTheme.typography.bodyLarge)
    }
}

/** One week: the arrows go to the one before or after, the button to the one with a given day. */
@Composable
private fun WeekField(week: LocalDate, onChange: (LocalDate) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    Column {
        FieldLabel(R.string.week)
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onChange(week - DatePeriod(days = 7)) }) {
                Icon(Icons.Outlined.ChevronLeft, stringResource(R.string.previous_week))
            }
            FilledTonalButton(onClick = { picking = true }, modifier = Modifier.weight(1f)) {
                Text(rangeText(week, week + DatePeriod(days = 6)))
            }
            IconButton(onClick = { onChange(week + DatePeriod(days = 7)) }) {
                Icon(Icons.Outlined.ChevronRight, stringResource(R.string.next_week))
            }
        }
    }
    if (picking) DayPicker(week, onPick = { onChange(weekStart(it, week.dayOfWeek)) }, onDismiss = { picking = false })
}

@Composable
private fun FieldLabel(@StringRes text: Int) = Text(
    stringResource(text),
    style = MaterialTheme.typography.labelLarge,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
)

/** The day as a chip that changes it; with [EditorState.anyTime] several, to add and remove (Mealie's multi-date picker). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DatesField(state: EditorState, onChange: ((EditorState) -> EditorState) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    Column {
        FieldLabel(if (state.anyTime) R.string.days else R.string.day)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            state.dates.forEach { date ->
                InputChip(
                    selected = false,
                    onClick = { if (!state.anyTime) picking = true },
                    label = { Text(date.dayTitle()) },
                    trailingIcon = if (state.anyTime && state.dates.size > 1) {
                        {
                            Icon(
                                Icons.Outlined.Close,
                                stringResource(R.string.remove_day),
                                Modifier
                                    .size(18.dp)
                                    .clickable { onChange { it.copy(dates = it.dates - date) } },
                            )
                        }
                    } else null,
                )
            }
            if (state.anyTime) {
                InputChip(
                    selected = false,
                    onClick = { picking = true },
                    label = { Text(stringResource(R.string.add_day)) },
                    leadingIcon = { Icon(Icons.Outlined.Add, null, Modifier.size(18.dp)) },
                )
            }
        }
    }
    if (picking) {
        DayPicker(
            state.dates.last(),
            onPick = { date -> onChange { it.copy(dates = if (it.anyTime) (it.dates + date).distinct().sorted() else listOf(date)) } },
            onDismiss = { picking = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DayPicker(selected: LocalDate, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    val pickerState = rememberDatePickerState(initialSelectedDateMillis = selected.toEpochMillis())
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                onDismiss()
                pickerState.selectedDateMillis?.let { onPick(it.toLocalDate()) }
            }) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    ) { DatePicker(pickerState) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TypeField(type: PlanEntryType, onSelect: (PlanEntryType) -> Unit) {
    var open by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = open, onExpandedChange = { open = it }) {
        OutlinedTextField(
            value = stringResource(type.label()),
            onValueChange = {},
            readOnly = true,
            label = { Text(stringResource(R.string.meal_type)) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(open) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            PlanEntryType.entries.forEach { option ->
                DropdownMenuItem(
                    text = { Text(stringResource(option.label())) },
                    onClick = { open = false; onSelect(option) },
                )
            }
        }
    }
}

@Composable
private fun RecipeFields(
    state: EditorState,
    scroll: ScrollState,
    imageUrl: (RecipeSummary) -> String?,
    onChange: ((EditorState) -> EditorState) -> Unit,
    onSearch: (String) -> Unit,
    onFilter: (RecipeFilter) -> Unit,
    onOrganizers: (OrganizerKind) -> Unit,
) {
    // While searching, the field goes to the top so the results show above the
    // keyboard. The scroll range grows as the keyboard opens and results arrive.
    var searchTop by remember { mutableIntStateOf(0) }
    var searchFocused by remember { mutableStateOf(false) }
    LaunchedEffect(searchFocused, scroll.maxValue) {
        if (searchFocused) scroll.animateScrollTo(searchTop.coerceAtMost(scroll.maxValue))
    }
    Row(
        Modifier.onPlaced { searchTop = it.positionInParent().y.roundToInt() },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedTextField(
            value = state.query,
            onValueChange = onSearch,
            label = { Text(stringResource(R.string.search_recipe)) },
            leadingIcon = { Icon(Icons.Outlined.Search, null) },
            singleLine = true,
            modifier = Modifier.weight(1f).onFocusChanged { searchFocused = it.isFocused },
        )
        FilterButton(state.filter, onOrganizers, onFilter, kinds = FILTER_KINDS)
    }
    if (state.filter.count > 0) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            state.filter.chosen.forEach { (kind, chosen) ->
                chosen.forEach { item -> OrganizerChip(item) { onFilter(state.filter.toggled(kind, item)) } }
            }
        }
    }
    if (state.searching) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
    } else if (state.results.isEmpty() && (state.query.isNotBlank() || state.filter.count > 0)) {
        Text(stringResource(R.string.no_recipes_found), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }

    // The selected recipe stays on top even when the search no longer finds it.
    val results = listOfNotNull(state.recipe) + state.results.filter { it.id != state.recipe?.id }
    Column {
        results.forEach { recipe ->
            key(recipe.id) {
                val selected = recipe.id == state.recipe?.id
                ListItem(
                    colors = panelRowColors(),
                    headlineContent = { Text(recipe.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = recipe.description?.takeIf { it.isNotBlank() }?.let {
                        { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    },
                    leadingContent = {
                        RecipeImage(imageUrl(recipe), Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)), iconSize = 24.dp)
                    },
                    trailingContent = if (selected) {
                        { Icon(Icons.Outlined.CheckCircle, null, tint = MaterialTheme.colorScheme.primary) }
                    } else null,
                    modifier = Modifier.clickable { onChange { it.copy(recipe = recipe) } },
                )
            }
        }
    }
}

/** A meal is chosen by what it is; tools are a filter of the recipe list only. */
private val FILTER_KINDS = listOf(OrganizerKind.CATEGORY, OrganizerKind.TAG)

// Material date pickers work in UTC milliseconds.
private const val DAY_MILLIS = 86_400_000L

internal fun LocalDate.toEpochMillis(): Long = toEpochDays() * DAY_MILLIS

internal fun Long.toLocalDate(): LocalDate = LocalDate.fromEpochDays(this / DAY_MILLIS)
