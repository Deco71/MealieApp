package com.decoapps.mealieapp.mobile.ui.recipe

import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.StarHalf
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AddShoppingCart
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.OutdoorGrill
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Watch
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.decoapps.mealieapp.mobile.R
import com.decoapps.mealieapp.mobile.ui.common.ErrorMessage
import com.decoapps.mealieapp.mobile.ui.common.MarkdownText
import com.decoapps.mealieapp.mobile.ui.common.RecipeImage
import com.decoapps.mealieapp.mobile.ui.mealplan.ShoppingListPickerDialog
import com.decoapps.mealieapp.shared.api.model.OrganizerRef
import com.decoapps.mealieapp.shared.api.model.Recipe
import com.decoapps.mealieapp.shared.recipe.formatQuantity
import com.decoapps.mealieapp.shared.recipe.ingredientSections
import com.decoapps.mealieapp.shared.recipe.stepSections
import com.decoapps.mealieapp.shared.recipe.text
import com.decoapps.mealieapp.shared.recipe.times
import kotlin.math.roundToInt

@Composable
fun RecipeDetailScreen(
    viewModel: RecipeDetailViewModel,
    onBack: () -> Unit,
    onEdit: (slug: String) -> Unit,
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
    LaunchedEffect(state.deleted) { if (state.deleted) onBack() }

    val actions = remember(viewModel) {
        object : RecipeDetailActions {
            override fun back() = onBack()
            override fun edit() = onEdit(viewModel.state.value.slug)
            override fun refresh() = viewModel.refresh()
            override fun changeServings(up: Boolean) = viewModel.changeServings(up)
            override fun resetScale() = viewModel.resetScale()
            override fun toggleIngredient(index: Int) = viewModel.toggleIngredient(index)
            override fun toggleStep(index: Int) = viewModel.toggleStep(index)
            override fun markMade() = viewModel.markMade()
            override fun shoppingList() = viewModel.openShoppingPicker()
            override fun delete() = viewModel.askDelete(true)
            override fun sendToWatch() = viewModel.sendToWatch()
            override fun resetProgress() = viewModel.resetProgress()
            override fun imageUrl(recipe: Recipe) = viewModel.imageUrl(recipe)
        }
    }
    RecipeDetailContent(state, actions, snackbar)

    if (state.shoppingOpen) {
        ShoppingListPickerDialog(
            lists = state.shoppingLists,
            adding = state.shoppingAdding,
            onPick = viewModel::addToShoppingList,
            onDismiss = viewModel::closeShoppingPicker,
        )
    }
    if (state.confirmDelete) {
        AlertDialog(
            onDismissRequest = { viewModel.askDelete(false) },
            icon = { Icon(Icons.Outlined.Delete, null) },
            title = { Text(stringResource(R.string.delete_recipe)) },
            text = { Text(stringResource(R.string.delete_recipe_text, state.recipe?.name.orEmpty())) },
            confirmButton = { TextButton(onClick = viewModel::delete) { Text(stringResource(R.string.delete)) } },
            dismissButton = { TextButton(onClick = { viewModel.askDelete(false) }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

interface RecipeDetailActions {
    fun back()
    fun edit()
    fun refresh()
    fun changeServings(up: Boolean)
    fun resetScale()
    fun toggleIngredient(index: Int)
    fun toggleStep(index: Int)
    fun markMade()
    fun shoppingList()
    fun delete()
    fun sendToWatch()
    fun resetProgress()
    fun imageUrl(recipe: Recipe): String?
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecipeDetailContent(state: RecipeDetailState, actions: RecipeDetailActions, snackbar: SnackbarHostState) {
    var menuOpen by remember { mutableStateOf(false) }
    val uriHandler = LocalUriHandler.current
    val recipe = state.recipe
    Scaffold(
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    IconButton(onClick = actions::back) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back))
                    }
                },
                actions = {
                    if (recipe != null && state.watchAvailable) {
                        IconButton(onClick = actions::sendToWatch, enabled = !state.sendingToWatch) {
                            Icon(Icons.Outlined.Watch, stringResource(R.string.send_to_watch))
                        }
                    }
                    if (recipe != null) {
                        IconButton(onClick = actions::edit) { Icon(Icons.Outlined.Edit, stringResource(R.string.edit_recipe)) }
                        IconButton(onClick = actions::shoppingList) {
                            Icon(Icons.Outlined.AddShoppingCart, stringResource(R.string.choose_shopping_list))
                        }
                    }
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Outlined.MoreVert, stringResource(R.string.more_options))
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            if (recipe != null) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.cooked_today)) },
                                    leadingIcon = { Icon(Icons.Outlined.OutdoorGrill, null) },
                                    onClick = { menuOpen = false; actions.markMade() },
                                )
                                if (state.progress?.isEmpty == false) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.reset_progress)) },
                                        leadingIcon = { Icon(Icons.Outlined.RestartAlt, null) },
                                        onClick = { menuOpen = false; actions.resetProgress() },
                                    )
                                }
                                recipe.orgUrl?.takeIf { it.startsWith("http") }?.let { url ->
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.open_original)) },
                                        leadingIcon = { Icon(Icons.AutoMirrored.Outlined.OpenInNew, null) },
                                        onClick = { menuOpen = false; runCatching { uriHandler.openUri(url) }.let { } },
                                    )
                                }
                            }
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.refresh)) },
                                leadingIcon = { Icon(Icons.Outlined.Refresh, null) },
                                onClick = { menuOpen = false; actions.refresh() },
                            )
                            if (recipe != null) {
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.delete_recipe)) },
                                    leadingIcon = { Icon(Icons.Outlined.Delete, null) },
                                    onClick = { menuOpen = false; actions.delete() },
                                )
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = state.loading && recipe != null,
            onRefresh = actions::refresh,
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                if (state.loading && recipe == null) {
                    item(key = "loading") { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                }
                state.loadError?.let { error -> item(key = "error") { ErrorMessage(error) } }
                if (recipe != null) recipeBody(recipe, state, actions)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
private fun LazyListScope.recipeBody(recipe: Recipe, state: RecipeDetailState, actions: RecipeDetailActions) {
    item(key = "header") {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            RecipeImage(
                actions.imageUrl(recipe),
                Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(20.dp)),
                iconSize = 64.dp,
            )
            Text(recipe.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            recipe.rating?.takeIf { it > 0 }?.let { Stars(it) }
            recipe.description?.takeIf { it.isNotBlank() }?.let {
                MarkdownText(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val times = recipe.times()
            if (!times.isEmpty) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    times.total?.let { TimeBox(R.string.time_total, it) }
                    times.prep?.let { TimeBox(R.string.time_prep, it) }
                    times.cook?.let { TimeBox(R.string.time_cook, it) }
                }
            }
            val organizers: List<OrganizerRef> = recipe.recipeCategory + recipe.tags + recipe.tools
            if (organizers.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    organizers.forEach { SuggestionChip(onClick = {}, label = { Text(it.name) }) }
                }
            }
        }
    }

    item(key = "ingredients-title") { SectionTitle(stringResource(R.string.ingredients)) }
    item(key = "servings") { ServingsScaler(state, actions) }
    if (recipe.recipeIngredient.isEmpty()) {
        item(key = "no-ingredients") { EmptyText(R.string.no_ingredients) }
    }
    var index = 0
    ingredientSections(recipe.recipeIngredient).forEachIndexed { sectionIndex, section ->
        section.title?.let { title -> item(key = "ing-section-$sectionIndex") { SubTitle(title) } }
        section.ingredients.forEach { ingredient ->
            val i = index++
            item(key = "ing-$i") {
                val checked = i in state.checkedIngredients
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { actions.toggleIngredient(i) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = checked, onCheckedChange = { actions.toggleIngredient(i) })
                    Text(
                        ingredient.text(state.scale),
                        style = MaterialTheme.typography.bodyLarge,
                        textDecoration = if (checked) TextDecoration.LineThrough else null,
                        color = if (checked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }

    item(key = "steps-title") { SectionTitle(stringResource(R.string.instructions)) }
    if (recipe.recipeInstructions.isEmpty()) {
        item(key = "no-steps") { EmptyText(R.string.no_steps) }
    }
    stepSections(recipe.recipeInstructions).forEachIndexed { sectionIndex, section ->
        section.title?.let { title -> item(key = "step-section-$sectionIndex") { SubTitle(title) } }
        section.steps.forEach { numbered ->
            val i = numbered.number - 1
            item(key = "step-$i") {
                StepCard(numbered.number, numbered.step.summary, numbered.step.text, i in state.checkedSteps) { actions.toggleStep(i) }
            }
        }
    }

    if (recipe.notes.isNotEmpty()) {
        item(key = "notes-title") { SectionTitle(stringResource(R.string.notes)) }
        recipe.notes.forEachIndexed { i, note ->
            item(key = "note-$i") {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (note.title.isNotBlank()) Text(note.title, style = MaterialTheme.typography.titleSmall)
                        MarkdownText(note.text, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun Stars(rating: Double) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        repeat(5) { i ->
            val filled = rating - i
            Icon(
                when {
                    filled >= 0.75 -> Icons.Outlined.Star
                    filled >= 0.25 -> Icons.AutoMirrored.Outlined.StarHalf
                    else -> Icons.Outlined.StarOutline
                },
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(6.dp))
        Text(formatRating(rating), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun TimeBox(label: Int, value: String) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
            Text(stringResource(label), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleSmall)
        }
    }
}

@Composable
private fun ServingsScaler(state: RecipeDetailState, actions: RecipeDetailActions) {
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.primaryContainer) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            val servings = state.servings
            val text = if (servings != null) {
                pluralStringResource(R.plurals.servings, servings.roundToInt().coerceAtLeast(1), formatQuantity(servings))
            } else {
                stringResource(R.string.scale_times, formatQuantity(state.scale))
            }
            Column(Modifier.weight(1f)) {
                Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                if (state.scale != 1.0) {
                    Text(
                        stringResource(R.string.reset_scale),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable(onClick = actions::resetScale),
                    )
                }
            }
            FilledTonalIconButton(onClick = { actions.changeServings(false) }) {
                Icon(Icons.Outlined.Remove, stringResource(R.string.servings_less))
            }
            FilledTonalIconButton(onClick = { actions.changeServings(true) }) {
                Icon(Icons.Outlined.Add, stringResource(R.string.servings_more))
            }
        }
    }
}

@Composable
private fun StepCard(number: Int, summary: String?, text: String, done: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val toggle by rememberUpdatedState(onClick)
    OutlinedCard(
        border = BorderStroke(1.dp, if (done) colors.outlineVariant else colors.outline.copy(alpha = 0.4f)),
        colors = CardDefaults.outlinedCardColors(containerColor = if (done) colors.surfaceContainer else colors.surface),
        modifier = Modifier
            .fillMaxWidth()
            // Taps only, not a clickable: a card-wide clickable kept wide tables
            // in the step from scrolling sideways.
            .pointerInput(Unit) { detectTapGestures(onTap = { toggle() }) }
            .semantics { role = Role.Checkbox; toggleableState = ToggleableState(done); onClick { toggle(); true } },
    ) {
        Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Surface(shape = CircleShape, color = if (done) colors.surfaceContainerHighest else colors.primary, modifier = Modifier.size(28.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        number.toString(),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (done) colors.onSurfaceVariant else colors.onPrimary,
                    )
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                summary?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.titleSmall) }
                MarkdownText(
                    text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (done) colors.onSurfaceVariant else colors.onSurface,
                )
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 16.dp),
    )
}

@Composable
private fun SubTitle(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 8.dp, start = 4.dp),
    )
}

@Composable
private fun EmptyText(text: Int) {
    Text(stringResource(text), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(4.dp))
}

