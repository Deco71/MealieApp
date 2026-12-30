package com.decoapps.mealieapp.mobile.ui.recipe

import com.decoapps.mealieapp.mobile.ui.common.panelRowColors
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import com.decoapps.mealieapp.shared.api.OrganizerKind
import com.decoapps.mealieapp.shared.api.refId
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.decoapps.mealieapp.mobile.R
import com.decoapps.mealieapp.mobile.ui.common.ErrorMessage
import com.decoapps.mealieapp.mobile.ui.common.RecipeImage
import com.decoapps.mealieapp.shared.api.model.RecipeSummary
import com.decoapps.mealieapp.shared.recipe.times

@Composable
fun RecipeListScreen(
    viewModel: RecipeListViewModel,
    onOpenRecipe: (slug: String, edit: Boolean) -> Unit,
    onLogout: () -> Unit,
    onSettings: (() -> Unit)? = null,
    bottomBar: @Composable () -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val resources = LocalResources.current

    LaunchedEffect(state.message) {
        state.message?.let { message ->
            viewModel.messageShown()
            snackbar.showSnackbar(resources.getString(message.message) + (message.detail?.let { ": $it" } ?: ""))
        }
    }
    LaunchedEffect(state.opened) {
        state.opened?.let { slug ->
            onOpenRecipe(slug, state.openEditor)
            viewModel.openedHandled()
        }
    }

    RecipeListContent(
        state = state,
        snackbar = snackbar,
        imageUrl = viewModel::imageUrl,
        onQuery = viewModel::setQuery,
        onSort = viewModel::setSort,
        onFilter = viewModel::setFilter,
        onOrganizers = viewModel::openOrganizers,
        onRefresh = viewModel::refresh,
        onLoadMore = viewModel::loadMore,
        onOpen = { onOpenRecipe(it.slug, false) },
        onImport = viewModel::openImport,
        onCreate = viewModel::openCreate,
        onLogout = onLogout,
        onSettings = onSettings,
        bottomBar = bottomBar,
    )

    state.organizerPicker?.let { picker ->
        OrganizerDialog(
            picker = picker,
            chosen = state.filter.of(picker.kind),
            onQuery = viewModel::setOrganizerQuery,
            onToggle = { viewModel.setFilter(state.filter.toggled(picker.kind, it)) },
            onCreate = null,
            onDismiss = viewModel::closeOrganizers,
        )
    }
    when (val dialog = state.dialog) {
        is AddRecipeDialog.Import -> ImportDialog(dialog, viewModel::editDialog, viewModel::import, viewModel::closeDialog)
        is AddRecipeDialog.Create -> CreateDialog(dialog, viewModel::editDialog, viewModel::create, viewModel::closeDialog)
        null -> Unit
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecipeListContent(
    state: RecipeListState,
    snackbar: SnackbarHostState,
    imageUrl: (RecipeSummary) -> String?,
    onQuery: (String) -> Unit,
    onSort: (RecipeSort) -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onOpen: (RecipeSummary) -> Unit,
    onImport: () -> Unit,
    onCreate: () -> Unit,
    onLogout: () -> Unit,
    onSettings: (() -> Unit)? = null,
    onFilter: (RecipeFilter) -> Unit = {},
    onOrganizers: (OrganizerKind) -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
) {
    var filtersOpen by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var sortOpen by remember { mutableStateOf(false) }
    var addOpen by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val nearEnd by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            info.totalItemsCount > 0 && (info.visibleItemsInfo.lastOrNull()?.index ?: 0) >= info.totalItemsCount - 5
        }
    }
    // The results of another search or order start from the top; the list would stay on the recipe
    // it was showing. Remembered across screens: coming back from a recipe keeps the position.
    var topShownFor by rememberSaveable { mutableStateOf(state.shownFor) }
    LaunchedEffect(state.shownFor) {
        if (topShownFor != state.shownFor) {
            topShownFor = state.shownFor
            listState.requestScrollToItem(0)
        }
    }
    LaunchedEffect(nearEnd, state.recipes.size) { if (nearEnd) onLoadMore() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.recipes_title)) },
                actions = {
                    Box {
                        IconButton(onClick = { sortOpen = true }) {
                            Icon(Icons.AutoMirrored.Outlined.Sort, stringResource(R.string.sort))
                        }
                        DropdownMenu(expanded = sortOpen, onDismissRequest = { sortOpen = false }) {
                            RecipeSort.entries.forEach { sort ->
                                DropdownMenuItem(
                                    text = { Text(stringResource(sort.label())) },
                                    leadingIcon = {
                                        if (sort == state.sort) Icon(Icons.Outlined.Check, null) else Spacer(Modifier.size(24.dp))
                                    },
                                    onClick = { sortOpen = false; onSort(sort) },
                                )
                            }
                        }
                    }
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Outlined.MoreVert, stringResource(R.string.more_options))
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            if (onSettings != null) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.settings)) },
                                    leadingIcon = { Icon(Icons.Outlined.Settings, null) },
                                    onClick = { menuOpen = false; onSettings() },
                                )
                                HorizontalDivider()
                            }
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
                onClick = { addOpen = true },
                icon = { Icon(Icons.Outlined.Add, null) },
                text = { Text(stringResource(R.string.add_recipe)) },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = bottomBar,
    ) { padding ->
        // Above the keyboard while searching: the last results must be reachable.
        Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()) {
            Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = onQuery,
                    placeholder = { Text(stringResource(R.string.search_recipe)) },
                    leadingIcon = { Icon(Icons.Outlined.Search, null) },
                    trailingIcon = {
                        if (state.query.isNotEmpty()) {
                            IconButton(onClick = { onQuery("") }) { Icon(Icons.Outlined.Clear, stringResource(R.string.clear)) }
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    shape = MaterialTheme.shapes.extraLarge,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { filtersOpen = true }) {
                    BadgedBox(badge = { if (state.filter.count > 0) Badge { Text(state.filter.count.toString()) } }) {
                        Icon(Icons.Outlined.FilterList, stringResource(R.string.filters))
                    }
                }
            }
            if (state.filter.count > 0) {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.filter.chosen.forEach { (kind, chosen) ->
                        items(chosen, key = { "$kind-${it.refId}" }) { item ->
                            OrganizerChip(item) { onFilter(state.filter.toggled(kind, item)) }
                        }
                    }
                }
            }
            PullToRefreshBox(isRefreshing = state.loading, onRefresh = onRefresh, modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    state.loadError?.let { error -> item(key = "error") { ErrorMessage(error) } }
                    if (!state.loading && state.loadError == null && state.recipes.isEmpty()) {
                        item(key = "empty") {
                            Text(
                                stringResource(if (state.query.isBlank() && state.filter.count == 0) R.string.no_recipes else R.string.no_recipes_found),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(8.dp),
                            )
                        }
                    }
                    items(state.recipes, key = { it.id }) { recipe ->
                        RecipeCard(recipe, imageUrl(recipe), onClick = { onOpen(recipe) })
                    }
                    if (state.loadingMore) {
                        item(key = "more") { LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 8.dp)) }
                    }
                }
            }
        }
    }

    if (filtersOpen) {
        ModalBottomSheet(onDismissRequest = { filtersOpen = false }) {
            FilterForm(state.filter, onFilter, onOrganizers, onClose = { filtersOpen = false })
        }
    }
    if (addOpen) {
        ModalBottomSheet(onDismissRequest = { addOpen = false }) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                SheetAction(Icons.Outlined.Link, R.string.import_from_link, R.string.import_from_link_hint) { addOpen = false; onImport() }
                SheetAction(Icons.Outlined.EditNote, R.string.create_recipe, R.string.create_recipe_hint) { addOpen = false; onCreate() }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

/** The filters sheet. Every change searches at once, so there is nothing to confirm. */
@Composable
internal fun FilterForm(filter: RecipeFilter, onFilter: (RecipeFilter) -> Unit, onOrganizers: (OrganizerKind) -> Unit, onClose: () -> Unit) {
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.filters), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = { onFilter(RecipeFilter()) }, enabled = filter.count > 0) { Text(stringResource(R.string.clear_filters)) }
        }
        OrganizerKind.entries.forEach { kind ->
            val chosen = filter.of(kind)
            Column {
                OrganizerField(kind, chosen, onRemove = { onFilter(filter.toggled(kind, it)) }, onChoose = { onOrganizers(kind) })
                // With one chosen, any and all are the same.
                if (chosen.size > 1) {
                    val all = kind in filter.requireAll
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(!all, onClick = { onFilter(filter.requiring(kind, all = false)) }, label = { Text(stringResource(R.string.match_any)) })
                        FilterChip(all, onClick = { onFilter(filter.requiring(kind, all = true)) }, label = { Text(stringResource(R.string.match_all)) })
                    }
                }
            }
        }
        Button(onClick = onClose, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.show_recipes)) }
    }
}

@Composable
private fun SheetAction(icon: androidx.compose.ui.graphics.vector.ImageVector, title: Int, hint: Int, onClick: () -> Unit) {
    ListItem(
        colors = panelRowColors(),
        headlineContent = { Text(stringResource(title)) },
        supportingContent = { Text(stringResource(hint)) },
        leadingContent = { Icon(icon, null) },
        modifier = Modifier.clickable(onClick = onClick).padding(horizontal = 8.dp),
    )
}

@Composable
fun RecipeCard(recipe: RecipeSummary, imageUrl: String?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    ElevatedCard(onClick = onClick, modifier = modifier.fillMaxWidth()) {
        Row(Modifier.height(112.dp)) {
            RecipeImage(imageUrl, Modifier.width(112.dp).fillMaxHeight())
            Column(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 10.dp)) {
                Text(
                    recipe.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                recipe.description?.takeIf { it.isNotBlank() }?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.weight(1f))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    recipe.times().total?.let { SmallInfo(Icons.Outlined.Schedule, it) }
                    recipe.rating?.takeIf { it > 0 }?.let { SmallInfo(Icons.Outlined.Star, formatRating(it)) }
                }
            }
        }
    }
}

@Composable
private fun SmallInfo(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(4.dp))
        Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

fun formatRating(rating: Double): String =
    if (rating % 1.0 == 0.0) rating.toInt().toString() else "%.1f".format(rating)

private fun RecipeSort.label() = when (this) {
    RecipeSort.NAME -> R.string.sort_name
    RecipeSort.NEWEST -> R.string.sort_newest
    RecipeSort.UPDATED -> R.string.sort_updated
    RecipeSort.RATING -> R.string.sort_rating
    RecipeSort.LAST_MADE -> R.string.sort_last_made
}

@Composable
fun ImportDialog(
    state: AddRecipeDialog.Import,
    onChange: ((AddRecipeDialog) -> AddRecipeDialog) -> Unit,
    onImport: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Link, null) },
        title = { Text(stringResource(R.string.import_from_link)) },
        text = { ImportForm(state, onChange, onImport) },
        confirmButton = {
            TextButton(onClick = onImport, enabled = !state.working && state.url.isNotBlank()) {
                Text(stringResource(R.string.import_action))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !state.working) { Text(stringResource(R.string.cancel)) }
        },
    )
}

/** The dialog's content, apart so that tests can show it without a dialog. */
@Composable
internal fun ImportForm(
    state: AddRecipeDialog.Import,
    onChange: ((AddRecipeDialog) -> AddRecipeDialog) -> Unit,
    onImport: () -> Unit,
) {
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.import_intro), style = MaterialTheme.typography.bodyMedium)
        OutlinedTextField(
            value = state.url,
            onValueChange = { url -> onChange { (it as AddRecipeDialog.Import).copy(url = url, error = null) } },
            label = { Text(stringResource(R.string.recipe_url)) },
            placeholder = { Text("https://") },
            singleLine = true,
            enabled = !state.working,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onGo = { onImport() }),
            modifier = Modifier.fillMaxWidth(),
        )
        Column {
            ImportOption(R.string.import_tags, state.includeTags, !state.working) { on ->
                onChange { (it as AddRecipeDialog.Import).copy(includeTags = on) }
            }
            ImportOption(R.string.import_then_edit, state.thenEdit, !state.working) { on ->
                onChange { (it as AddRecipeDialog.Import).copy(thenEdit = on) }
            }
        }
        if (state.working) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                Text(stringResource(R.string.importing), style = MaterialTheme.typography.bodyMedium)
            }
        }
        state.error?.let { ErrorMessage(it) }
    }
}

@Composable
private fun ImportOption(@StringRes label: Int, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        // The whole row is the checkbox, for the finger and for screen readers.
        Modifier.fillMaxWidth().toggleable(checked, enabled = enabled, role = Role.Checkbox, onValueChange = onChange).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Checkbox(checked, onCheckedChange = null, enabled = enabled)
        Text(stringResource(label), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun CreateDialog(
    state: AddRecipeDialog.Create,
    onChange: ((AddRecipeDialog) -> AddRecipeDialog) -> Unit,
    onCreate: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.create_recipe)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = state.name,
                    onValueChange = { name -> onChange { (it as AddRecipeDialog.Create).copy(name = name, error = null) } },
                    label = { Text(stringResource(R.string.recipe_name)) },
                    singleLine = true,
                    enabled = !state.working,
                    modifier = Modifier.fillMaxWidth(),
                )
                state.error?.let { ErrorMessage(it) }
            }
        },
        confirmButton = {
            TextButton(onClick = onCreate, enabled = !state.working && state.name.isNotBlank()) {
                Text(stringResource(R.string.create))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !state.working) { Text(stringResource(R.string.cancel)) }
        },
    )
}
