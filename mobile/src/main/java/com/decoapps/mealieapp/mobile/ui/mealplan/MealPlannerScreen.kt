package com.decoapps.mealieapp.mobile.ui.mealplan

import com.decoapps.mealieapp.shared.plan.DayPlan
import com.decoapps.mealieapp.shared.plan.MealSection
import com.decoapps.mealieapp.shared.plan.PlanLayout
import com.decoapps.mealieapp.shared.plan.WeekPlan
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowRight
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AddShoppingCart
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Casino
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EditOff
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.RiceBowl
import androidx.compose.material.icons.outlined.SoupKitchen
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.decoapps.mealieapp.mobile.R
import com.decoapps.mealieapp.mobile.ui.common.ErrorMessage
import com.decoapps.mealieapp.shared.api.model.MealPlanEntry
import com.decoapps.mealieapp.shared.api.model.PlanEntryType
import com.decoapps.mealieapp.shared.api.model.RecipeSummary
import kotlinx.datetime.LocalDate

/** Connects the view model to the stateless [MealPlannerContent]. */
@Composable
fun MealPlannerScreen(
    viewModel: MealPlannerViewModel,
    onOpenRecipe: (slug: String) -> Unit,
    onLogout: () -> Unit,
    onSettings: (() -> Unit)? = null,
    bottomBar: @Composable () -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val resources = LocalResources.current

    LaunchedEffect(state.message) {
        state.message?.let { message ->
            val text = resources.getString(message.message) + (message.detail?.let { ": $it" } ?: "")
            viewModel.messageShown()
            snackbar.showSnackbar(text)
        }
    }

    val actions = remember(viewModel) {
        object : MealActions, DayActions {
            override fun open(entry: MealPlanEntry) {
                val slug = entry.recipe?.slug
                if (slug != null) onOpenRecipe(slug) else viewModel.openEdit(entry)
            }
            override fun edit(entry: MealPlanEntry) = viewModel.openEdit(entry)
            override fun delete(entry: MealPlanEntry) = viewModel.delete(entry)
            override fun changeServings(entry: MealPlanEntry, up: Boolean) = viewModel.changeServings(entry, up)
            override fun cookedToday(entry: MealPlanEntry) = viewModel.markCookedToday(entry)
            override fun replaceWithRandom(entry: MealPlanEntry) = viewModel.replaceWithRandom(entry)
            override fun move(entry: MealPlanEntry, up: Boolean) = viewModel.move(entry, up)
            override fun canMove(entry: MealPlanEntry, up: Boolean) = viewModel.canMove(entry, up)
            override fun moveTo(entry: MealPlanEntry, slot: PlanSlot) = viewModel.moveTo(entry, slot)
            override fun add(date: LocalDate, wholeWeek: Boolean) = viewModel.openNew(date, wholeWeek = wholeWeek)
            override fun random(date: LocalDate, endDate: LocalDate?, type: PlanEntryType) =
                viewModel.addRandom(date, endDate, type)
            override fun toShoppingList(target: ShoppingTarget) = viewModel.openShoppingPicker(target)
            override fun imageUrl(recipe: RecipeSummary) = viewModel.imageUrl(recipe)
        }
    }

    MealPlannerContent(
        state = state,
        actions = actions,
        snackbar = snackbar,
        onShiftRange = viewModel::shiftRange,
        onSetRange = viewModel::setRange,
        onShowWeeks = viewModel::setShowWeeks,
        onToggleEdit = viewModel::toggleEditMode,
        onRefresh = viewModel::refresh,
        onLogout = onLogout,
        onSettings = onSettings,
        bottomBar = bottomBar,
    )

    state.editor?.let { editor ->
        EntryEditorSheet(
            state = editor,
            imageUrl = actions::imageUrl,
            onChange = viewModel::editEditor,
            onSearch = viewModel::search,
            onSave = viewModel::saveEditor,
            onDismiss = viewModel::closeEditor,
        )
    }
    state.shoppingPicker?.let { picker ->
        ShoppingListPickerDialog(picker.lists, picker.adding, onPick = viewModel::addToShoppingList, onDismiss = viewModel::closeShoppingPicker)
    }
}

/** Callbacks for a day or week block. */
interface DayActions {
    fun add(date: LocalDate, wholeWeek: Boolean)
    fun random(date: LocalDate, endDate: LocalDate?, type: PlanEntryType)
    fun toShoppingList(target: ShoppingTarget)
    fun imageUrl(recipe: RecipeSummary): String?
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <A> MealPlannerContent(
    state: MealPlannerState,
    actions: A,
    snackbar: SnackbarHostState,
    onShiftRange: (forward: Boolean) -> Unit,
    onSetRange: (LocalDate, LocalDate) -> Unit,
    onShowWeeks: (Boolean) -> Unit,
    onToggleEdit: () -> Unit,
    onRefresh: () -> Unit,
    onLogout: () -> Unit,
    onSettings: (() -> Unit)? = null,
    bottomBar: @Composable () -> Unit = {},
) where A : MealActions, A : DayActions {
    var menuOpen by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val drag = remember(listState) { PlanDragState(listState) }
    val rows = remember(state.layout) { state.layout.rows() }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.meal_plan_title)) },
                actions = {
                    IconButton(onClick = onToggleEdit) {
                        if (state.editMode) Icon(Icons.Outlined.EditOff, stringResource(R.string.done_editing))
                        else Icon(Icons.Outlined.Edit, stringResource(R.string.edit_plan))
                    }
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Outlined.MoreVert, stringResource(R.string.more_options))
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.add_all_to_list)) },
                                leadingIcon = { Icon(Icons.Outlined.AddShoppingCart, null) },
                                onClick = { menuOpen = false; actions.toShoppingList(ShoppingTarget.All) },
                            )
                            if (onSettings != null) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.settings)) },
                                    leadingIcon = { Icon(Icons.Outlined.Settings, null) },
                                    onClick = { menuOpen = false; onSettings() },
                                )
                            }
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.logout)) },
                                leadingIcon = { Icon(Icons.AutoMirrored.Outlined.Logout, null) },
                                onClick = { menuOpen = false; onLogout() },
                            )
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { actions.add(maxOf(state.today, state.start).coerceAtMost(state.end), wholeWeek = false) },
                icon = { Icon(Icons.Outlined.Add, null) },
                text = { Text(stringResource(R.string.new_meal)) },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = bottomBar,
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = state.loading,
            onRefresh = onRefresh,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize().planDrag(drag, rows, actions::moveTo),
            ) {
                item(key = "range") {
                    RangeBar(state, onShiftRange, onSetRange, onShowWeeks)
                }
                state.loadError?.let { error -> item(key = "error") { ErrorMessage(error) } }
                if (state.showWeeks) {
                    state.layout.weeks.forEach { week ->
                        block(
                            key = week.key,
                            title = rangeText(week.start, week.end),
                            highlighted = true,
                            weekBlock = true,
                            date = week.start,
                            endDate = week.end,
                            sections = week.sections,
                            state = state,
                            drag = drag,
                            actions = actions,
                        )
                    }
                }
                state.layout.days.forEach { day ->
                    block(
                        key = day.key,
                        title = day.date.dayTitle(),
                        highlighted = day.date == state.today,
                        weekBlock = false,
                        date = day.date,
                        endDate = null,
                        sections = day.sections,
                        state = state,
                        drag = drag,
                        actions = actions,
                    )
                }
            }
            CarriedMeal(drag, actions::imageUrl, Modifier.padding(horizontal = 16.dp))
        }
    }
}

/** Range navigation (previous, picker, next) and the Weeks / Days toggle. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RangeBar(
    state: MealPlannerState,
    onShiftRange: (Boolean) -> Unit,
    onSetRange: (LocalDate, LocalDate) -> Unit,
    onShowWeeks: (Boolean) -> Unit,
) {
    var picking by remember { mutableStateOf(false) }
    Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onShiftRange(false) }) {
                Icon(Icons.Outlined.ChevronLeft, stringResource(R.string.previous_period))
            }
            FilledTonalButton(onClick = { picking = true }, modifier = Modifier.weight(1f)) {
                Icon(Icons.Outlined.CalendarMonth, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(rangeText(state.start, state.end))
            }
            IconButton(onClick = { onShiftRange(true) }) {
                Icon(Icons.Outlined.ChevronRight, stringResource(R.string.next_period))
            }
        }
        val hidden = state.layout.weekEntryCount
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = state.showWeeks,
                onClick = { onShowWeeks(true) },
                shape = SegmentedButtonDefaults.itemShape(0, 2),
            ) { Text(stringResource(R.string.weeks)) }
            SegmentedButton(
                selected = !state.showWeeks,
                onClick = { onShowWeeks(false) },
                shape = SegmentedButtonDefaults.itemShape(1, 2),
            ) { Text(stringResource(R.string.days)) }
        }
        if (!state.showWeeks && hidden > 0) {
            Text(
                pluralStringResource(R.plurals.week_meals_hidden, hidden, hidden),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    if (picking) {
        val pickerState = rememberDateRangePickerState(
            initialSelectedStartDateMillis = state.start.toEpochMillis(),
            initialSelectedEndDateMillis = state.end.toEpochMillis(),
        )
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(
                    enabled = pickerState.selectedStartDateMillis != null,
                    onClick = {
                        picking = false
                        val start = pickerState.selectedStartDateMillis!!.toLocalDate()
                        val end = pickerState.selectedEndDateMillis?.toLocalDate() ?: start
                        onSetRange(start, end)
                    },
                ) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text(stringResource(R.string.cancel)) } },
        ) { DateRangePicker(pickerState, Modifier.height(500.dp)) }
    }
}

/** A day (or week) header followed by its meals, grouped by type. */
private fun <A> LazyListScope.block(
    key: String,
    title: String,
    highlighted: Boolean,
    weekBlock: Boolean,
    date: LocalDate,
    endDate: LocalDate?,
    sections: List<MealSection>,
    state: MealPlannerState,
    drag: PlanDragState,
    actions: A,
) where A : MealActions, A : DayActions {
    item(key = key) {
        BlockHeader(title, highlighted, weekBlock, date, endDate, isToday = date == state.today && !weekBlock, actions)
    }
    if (sections.isEmpty()) {
        item(key = emptyKey(key)) {
            Text(
                stringResource(R.string.no_meals),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 8.dp, bottom = 8.dp),
            )
        }
    }
    sections.forEach { section ->
        item(key = section.key(key)) {
            Text(
                stringResource(section.type.label()).uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 4.dp, top = 4.dp),
            )
        }
        items(section.entries, key = { it.key }) { entry ->
            val url = entry.recipe?.let(actions::imageUrl)
            val carried = Modifier.alpha(if (drag.entry?.id == entry.id) 0.3f else 1f)
            if (state.editMode) MealEditRow(entry, url, actions, carried) else MealCard(entry, url, actions, carried)
        }
    }
}

// Keys of the list's rows, which also tell on which day a dragged meal is.
private val DayPlan.key get() = "day-$date"
private val WeekPlan.key get() = "week-$start"
private val MealPlanEntry.key get() = "entry-$id"
private fun emptyKey(block: String) = "$block-empty"
private fun MealSection.key(block: String) = "$block-$type"

private fun PlanLayout.rows(): Map<Any, PlanRow> = buildMap {
    fun add(block: String, slot: PlanSlot, sections: List<MealSection>) {
        put(block, PlanRow(slot))
        put(emptyKey(block), PlanRow(slot))
        sections.forEach { section ->
            put(section.key(block), PlanRow(slot))
            section.entries.forEach { put(it.key, PlanRow(slot, it)) }
        }
    }
    weeks.forEach { add(it.key, PlanSlot(it.start, it.end), it.sections) }
    days.forEach { add(it.key, PlanSlot(it.date), it.sections) }
}

@Composable
private fun BlockHeader(
    title: String,
    highlighted: Boolean,
    weekBlock: Boolean,
    date: LocalDate,
    endDate: LocalDate?,
    isToday: Boolean,
    actions: DayActions,
) {
    var menuOpen by remember { mutableStateOf(false) }
    var randomOpen by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Surface(
        color = if (highlighted) colors.primaryContainer else colors.surfaceContainerHigh,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
    ) {
        Row(
            Modifier.padding(start = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                if (isToday || weekBlock) {
                    Text(
                        stringResource(if (weekBlock) R.string.whole_week else R.string.today),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (highlighted) colors.onPrimaryContainer else colors.onSurfaceVariant,
                    )
                }
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (highlighted) colors.onPrimaryContainer else colors.onSurface,
                )
            }
            IconButton(onClick = { actions.add(date, wholeWeek = weekBlock) }) {
                Icon(Icons.Outlined.Add, stringResource(R.string.new_meal))
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Outlined.MoreVert, stringResource(R.string.more_options))
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false; randomOpen = false }) {
                    if (!randomOpen) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.random_dinner)) },
                            leadingIcon = { Icon(Icons.Outlined.SoupKitchen, null) },
                            onClick = { menuOpen = false; actions.random(date, endDate, PlanEntryType.DINNER) },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.random_side)) },
                            leadingIcon = { Icon(Icons.Outlined.RiceBowl, null) },
                            onClick = { menuOpen = false; actions.random(date, endDate, PlanEntryType.SIDE) },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.random_meal)) },
                            leadingIcon = { Icon(Icons.Outlined.Casino, null) },
                            trailingIcon = { Icon(Icons.AutoMirrored.Outlined.ArrowRight, null) },
                            onClick = { randomOpen = true },
                        )
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text(stringResource(if (weekBlock) R.string.add_week_to_list else R.string.add_day_to_list)) },
                            leadingIcon = { Icon(Icons.Outlined.AddShoppingCart, null) },
                            onClick = {
                                menuOpen = false
                                actions.toShoppingList(if (weekBlock) ShoppingTarget.Week(date) else ShoppingTarget.Day(date))
                            },
                        )
                    } else {
                        // Mealie's "random meal" submenu: one entry per meal type.
                        PlanEntryType.entries.forEach { type ->
                            DropdownMenuItem(
                                text = { Text(stringResource(type.label())) },
                                leadingIcon = { Icon(Icons.Outlined.Casino, null) },
                                onClick = { menuOpen = false; randomOpen = false; actions.random(date, endDate, type) },
                            )
                        }
                    }
                }
            }
        }
    }
}
