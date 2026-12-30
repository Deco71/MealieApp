package com.decoapps.mealieapp.mobile.ui.mealplan

import androidx.compose.material.icons.outlined.Cake
import androidx.compose.material.icons.outlined.Cookie
import androidx.compose.material.icons.outlined.FreeBreakfast
import androidx.compose.material.icons.outlined.LocalDrink
import androidx.compose.material.icons.outlined.LunchDining
import androidx.compose.ui.graphics.vector.ImageVector
import com.decoapps.mealieapp.shared.plan.DayPlan
import com.decoapps.mealieapp.shared.plan.MealSection
import com.decoapps.mealieapp.shared.plan.PlanLayout
import com.decoapps.mealieapp.shared.plan.WeekPlan
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Color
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AddShoppingCart
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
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
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.decoapps.mealieapp.mobile.R
import com.decoapps.mealieapp.mobile.ui.recipe.OrganizerDialog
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
            override fun replaceWithRandom(entry: MealPlanEntry) = viewModel.replaceWithRandom(entry)
            override fun place(entry: MealPlanEntry, drop: PlanDrop) = viewModel.place(entry, drop)
            override fun add(date: LocalDate, wholeWeek: Boolean) = viewModel.openNew(date, wholeWeek)
            override fun addAnyTime() = viewModel.openNewAnyTime()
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
            onFilter = viewModel::setFilter,
            onOrganizers = viewModel::openOrganizers,
        )
        editor.organizerPicker?.let { picker ->
            OrganizerDialog(
                picker = picker,
                chosen = editor.filter.of(picker.kind),
                onQuery = viewModel::setOrganizerQuery,
                onToggle = { viewModel.setFilter(editor.filter.toggled(picker.kind, it)) },
                onCreate = null,
                onDismiss = viewModel::closeOrganizers,
            )
        }
    }
    state.shoppingPicker?.let { picker ->
        ShoppingListPickerDialog(picker.lists, picker.adding, onPick = viewModel::addToShoppingList, onDismiss = viewModel::closeShoppingPicker)
    }
}

/** Callbacks for a day or week block, and for the button that belongs to none. */
interface DayActions {
    fun add(date: LocalDate, wholeWeek: Boolean)
    fun addAnyTime()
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
    onRefresh: () -> Unit,
    onLogout: () -> Unit,
    onSettings: (() -> Unit)? = null,
    bottomBar: @Composable () -> Unit = {},
) where A : MealActions, A : DayActions {
    var menuOpen by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val drag = remember(listState) { PlanDragState(listState) }
    val layout = remember(state.layout, drag.opened) { state.layout.withEveryType(drag.opened) }
    val rows = remember(layout) { layout.rows() }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.meal_plan_title)) },
                actions = {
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
                onClick = actions::addAnyTime,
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
                modifier = Modifier.fillMaxSize().planDrag(drag, rows, actions::place),
            ) {
                item(key = "range") {
                    RangeBar(state, onShiftRange, onSetRange)
                }
                state.loadError?.let { error -> item(key = "error") { ErrorMessage(error) } }
                layout.blocks.forEach { block ->
                    when (block) {
                        is WeekPlan -> block(
                            key = block.key,
                            title = rangeText(block.start, block.end),
                            highlighted = true,
                            weekBlock = true,
                            date = block.start,
                            endDate = block.end,
                            sections = block.sections,
                            state = state,
                            drag = drag,
                            actions = actions,
                        )
                        is DayPlan -> block(
                            key = block.key,
                            title = block.date.dayTitle(),
                            highlighted = block.date == state.today,
                            weekBlock = false,
                            date = block.date,
                            endDate = null,
                            sections = block.sections,
                            state = state,
                            drag = drag,
                            actions = actions,
                        )
                    }
                }
            }
            CarriedMeal(drag, actions::imageUrl, Modifier.padding(horizontal = 16.dp))
        }
    }
}

/** Range navigation: previous, picker, next. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RangeBar(
    state: MealPlannerState,
    onShiftRange: (Boolean) -> Unit,
    onSetRange: (LocalDate, LocalDate) -> Unit,
) {
    var picking by remember { mutableStateOf(false) }
    Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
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
    if (sections.all { it.entries.isEmpty() }) {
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
        if (section.entries.isEmpty()) {
            item(key = section.key(key)) {
                val target = drag.target
                EmptyType(section.type, aimed = target?.slot == PlanSlot(date, endDate) && target.type == section.type)
            }
            return@forEach
        }
        item(key = section.key(key)) {
            Text(
                stringResource(section.type.label()).uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 4.dp, top = 4.dp),
            )
        }
        itemsIndexed(section.entries, key = { _, entry -> entry.key }) { index, entry ->
            val url = entry.recipe?.let(actions::imageUrl)
            val moves = moveActions(index, section.entries.size) { actions.place(entry, PlanDrop(entry.slot, entry.entryType, it)) }
            MealCard(entry, url, actions, Modifier.alpha(if (drag.entry?.id == entry.id) 0.3f else 1f).semantics { customActions = moves })
        }
    }
}

/** A meal type with nothing planned, shown only while a meal is carried over its day. */
@Composable
private fun EmptyType(type: PlanEntryType, aimed: Boolean) {
    val colors = MaterialTheme.colorScheme
    Text(
        stringResource(type.label()).uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = if (aimed) colors.onPrimaryContainer else colors.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .background(if (aimed) colors.primaryContainer else Color.Transparent, RoundedCornerShape(12.dp))
            .border(1.dp, if (aimed) colors.primary else colors.outlineVariant, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
    )
}

/** Dragging is not possible with a screen reader: these are in its menu instead. */
@Composable
private fun moveActions(index: Int, count: Int, onMove: (index: Int) -> Unit) = listOfNotNull(
    CustomAccessibilityAction(stringResource(R.string.move_up)) { onMove(index - 1); true }.takeIf { index > 0 },
    CustomAccessibilityAction(stringResource(R.string.move_down)) { onMove(index + 1); true }.takeIf { index < count - 1 },
)

/** The [slots] with all their meal types, also those without meals. */
private fun PlanLayout.withEveryType(slots: Set<PlanSlot>): PlanLayout {
    if (slots.isEmpty()) return this
    fun List<MealSection>.all() = PlanEntryType.entries.map { type -> firstOrNull { it.type == type } ?: MealSection(type, emptyList()) }
    return PlanLayout(
        weeks.map { if (PlanSlot(it.start, it.end) in slots) it.copy(sections = it.sections.all()) else it },
        days.map { if (PlanSlot(it.date) in slots) it.copy(sections = it.sections.all()) else it },
    )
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
            put(section.key(block), PlanRow(slot, section.type))
            section.entries.forEach { put(it.key, PlanRow(slot, section.type, it)) }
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
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    PlanEntryType.entries.forEach { type ->
                        val (label, icon) = type.random()
                        DropdownMenuItem(
                            text = { Text(stringResource(label)) },
                            leadingIcon = { Icon(icon, null) },
                            onClick = { menuOpen = false; actions.random(date, endDate, type) },
                        )
                    }
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text(stringResource(if (weekBlock) R.string.add_week_to_list else R.string.add_day_to_list)) },
                        leadingIcon = { Icon(Icons.Outlined.AddShoppingCart, null) },
                        onClick = {
                            menuOpen = false
                            actions.toShoppingList(if (weekBlock) ShoppingTarget.Week(date) else ShoppingTarget.Day(date))
                        },
                    )
                }
            }
        }
    }
}

/** Label and icon of "a random meal of this type". */
private fun PlanEntryType.random(): Pair<Int, ImageVector> = when (this) {
    PlanEntryType.BREAKFAST -> R.string.random_breakfast to Icons.Outlined.FreeBreakfast
    PlanEntryType.LUNCH -> R.string.random_lunch to Icons.Outlined.LunchDining
    PlanEntryType.DINNER -> R.string.random_dinner to Icons.Outlined.SoupKitchen
    PlanEntryType.SIDE -> R.string.random_side to Icons.Outlined.RiceBowl
    PlanEntryType.SNACK -> R.string.random_snack to Icons.Outlined.Cookie
    PlanEntryType.DRINK -> R.string.random_drink to Icons.Outlined.LocalDrink
    PlanEntryType.DESSERT -> R.string.random_dessert to Icons.Outlined.Cake
}
