package com.decoapps.mealieapp.mobile.ui.shopping

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.RemoveDone
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.decoapps.mealieapp.mobile.R
import com.decoapps.mealieapp.mobile.ui.common.ErrorMessage
import com.decoapps.mealieapp.mobile.ui.common.toUiMessage
import com.decoapps.mealieapp.shared.api.model.ShoppingListItem
import com.decoapps.mealieapp.shared.api.model.ShoppingListLabel
import com.decoapps.mealieapp.shared.shopping.checkedItems
import com.decoapps.mealieapp.shared.shopping.sections
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds

@Composable
fun ShoppingScreen(
    viewModel: ShoppingViewModel,
    onSettings: (() -> Unit)?,
    onLogout: () -> Unit,
    bottomBar: @Composable () -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val resources = LocalResources.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    // Kept up to date while on screen: ticks made on the watch arrive by themselves,
    // what others change is read from the server.
    LaunchedEffect(viewModel, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            launch { viewModel.listen() }
            while (true) {
                viewModel.update()
                delay(UPDATE_EVERY)
            }
        }
    }
    LaunchedEffect(state.message) {
        state.message?.let { message ->
            viewModel.messageShown()
            snackbar.showSnackbar(resources.getString(message.message) + (message.detail?.let { ": $it" } ?: ""))
        }
    }

    ShoppingContent(
        state = state,
        snackbar = snackbar,
        actions = remember(viewModel, onLogout) {
            object : ShoppingActions {
                override fun select(listId: String) = viewModel.select(listId)
                override fun check(item: ShoppingListItem, checked: Boolean) = viewModel.setChecked(item, checked)
                override fun edit(item: ShoppingListItem) = viewModel.edit(item)
                override fun delete(item: ShoppingListItem) = viewModel.delete(item)
                override fun typeNewItem(text: String) = viewModel.setNewItem(text)
                override fun addItem() = viewModel.addItem()
                override fun addWithDetails() = viewModel.addWithDetails()
                override fun refresh() = viewModel.refresh()
                override fun openDialog(dialog: ShoppingDialog) = viewModel.setDialog(dialog)
                override fun logout() = onLogout()
            }
        },
        onSettings = onSettings,
        bottomBar = bottomBar,
    )
    ShoppingDialogs(state, viewModel)
}

private val UPDATE_EVERY = 10.seconds

interface ShoppingActions {
    fun select(listId: String)
    fun check(item: ShoppingListItem, checked: Boolean)
    fun edit(item: ShoppingListItem)
    fun delete(item: ShoppingListItem)
    fun typeNewItem(text: String)
    fun addItem()
    fun addWithDetails()
    fun refresh()
    fun openDialog(dialog: ShoppingDialog)
    fun logout()
}

/** Stateless: used by the screen and the tests. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShoppingContent(
    state: ShoppingUiState,
    snackbar: SnackbarHostState,
    actions: ShoppingActions,
    onSettings: (() -> Unit)? = null,
    bottomBar: @Composable () -> Unit = {},
) {
    val shopping = state.shopping
    val list = shopping.list
    val sections = remember(list) { list?.sections().orEmpty() }
    val checked = remember(list) { list?.checkedItems().orEmpty() }
    val listState = rememberLazyListState()
    // A ticked item moves to the cart at the bottom. If it was the first one on screen the
    // list would scroll down after it: hold the place by position instead.
    DisposableEffect(list) {
        listState.requestScrollToItem(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)
        onDispose { }
    }
    var showChecked by rememberSaveable { mutableStateOf(true) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { ListPicker(state, actions) },
                actions = { ShoppingMenu(hasList = list != null, hasChecked = checked.isNotEmpty(), actions, onSettings) },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = bottomBar,
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()) {
            if (list != null) AddField(state.newItem, actions)
            PullToRefreshBox(isRefreshing = state.refreshing, onRefresh = actions::refresh, modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    shopping.error?.let { error ->
                        item(key = "error") {
                            // With a list to show, being offline is no more than a note.
                            if (list == null) ErrorMessage(error.toUiMessage()) else OfflineNote(shopping.pending)
                        }
                    }
                    if (list == null) {
                        item(key = "empty") {
                            when {
                                shopping.loaded && shopping.lists.isEmpty() -> NoLists { actions.openDialog(ShoppingDialog.NewList()) }
                                shopping.loading -> LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 8.dp))
                            }
                        }
                    } else if (list.listItems.isEmpty()) {
                        item(key = "empty") { Hint(stringResource(R.string.shopping_empty)) }
                    } else if (sections.isEmpty()) {
                        item(key = "empty") { Hint(stringResource(R.string.shopping_all_done)) }
                    }
                    sections.forEach { section ->
                        // One group without a label needs no title.
                        if (section.label != null || sections.size > 1) {
                            item(key = "label-${section.label?.id}", contentType = "label") {
                                LabelTitle(section.label, Modifier.animateItem())
                            }
                        }
                        items(section.items, key = { it.id }, contentType = { "item" }) { item ->
                            ItemRow(item, actions, Modifier.animateItem())
                        }
                    }
                    if (checked.isNotEmpty()) {
                        item(key = "checked") {
                            CheckedTitle(checked.size, showChecked, Modifier.animateItem()) { showChecked = !showChecked }
                        }
                        if (showChecked) {
                            items(checked, key = { it.id }, contentType = { "item" }) { item ->
                                ItemRow(item, actions, Modifier.animateItem())
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The list's name; with a tap, the other lists and a new one. */
@Composable
private fun ListPicker(state: ShoppingUiState, actions: ShoppingActions) {
    var open by remember { mutableStateOf(false) }
    val list = state.shopping.list
    if (state.shopping.lists.isEmpty()) {
        Text(stringResource(R.string.shopping_title))
        return
    }
    Box {
        Row(
            Modifier
                .clip(MaterialTheme.shapes.small)
                .clickable(onClickLabel = stringResource(R.string.shopping_change_list), role = Role.DropdownList) { open = true }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                list?.let { it.name ?: stringResource(R.string.untitled_list) } ?: stringResource(R.string.shopping_title),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Icon(Icons.Outlined.ArrowDropDown, null)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            state.shopping.lists.forEach { other ->
                DropdownMenuItem(
                    text = { Text(other.name ?: stringResource(R.string.untitled_list)) },
                    leadingIcon = { if (other.id == list?.id) Icon(Icons.Outlined.Check, null) else Spacer(Modifier.size(24.dp)) },
                    onClick = { open = false; actions.select(other.id) },
                )
            }
            HorizontalDivider()
            DropdownMenuItem(
                text = { Text(stringResource(R.string.shopping_new_list)) },
                leadingIcon = { Icon(Icons.Outlined.Add, null) },
                onClick = { open = false; actions.openDialog(ShoppingDialog.NewList()) },
            )
        }
    }
}

@Composable
private fun ShoppingMenu(hasList: Boolean, hasChecked: Boolean, actions: ShoppingActions, onSettings: (() -> Unit)?) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Outlined.MoreVert, stringResource(R.string.more_options)) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (hasChecked) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.shopping_delete_checked)) },
                    leadingIcon = { Icon(Icons.Outlined.RemoveDone, null) },
                    onClick = { open = false; actions.openDialog(ShoppingDialog.DeleteChecked) },
                )
            }
            if (hasList) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.shopping_delete_list)) },
                    leadingIcon = { Icon(Icons.Outlined.Delete, null) },
                    onClick = { open = false; actions.openDialog(ShoppingDialog.DeleteList) },
                )
                HorizontalDivider()
            }
            if (onSettings != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.settings)) },
                    leadingIcon = { Icon(Icons.Outlined.Settings, null) },
                    onClick = { open = false; onSettings() },
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.logout)) },
                leadingIcon = { Icon(Icons.AutoMirrored.Outlined.Logout, null) },
                onClick = { open = false; actions.logout() },
            )
        }
    }
}

/** Drawn like one more row of the list, not as a box: it is always there and should not stand out. */
@Composable
private fun AddField(text: String, actions: ShoppingActions) {
    val focus = remember { FocusRequester() }
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    TextField(
        value = text,
        onValueChange = actions::typeNewItem,
        placeholder = { Text(stringResource(R.string.shopping_add_item)) },
        leadingIcon = {
            // With nothing to add yet, the plus starts the typing.
            IconButton(onClick = { if (text.isBlank()) focus.requestFocus() else actions.addItem() }) {
                Icon(
                    Icons.Outlined.Add,
                    stringResource(R.string.add),
                    tint = if (text.isBlank()) quiet else MaterialTheme.colorScheme.primary,
                )
            }
        },
        trailingIcon = { SmallAction(Icons.Outlined.Tune, R.string.shopping_add_details, actions::addWithDetails) },
        singleLine = true,
        // The keyboard stays open, ready for the next item.
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
        keyboardActions = KeyboardActions(onSend = { actions.addItem() }),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        ),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).focusRequester(focus),
    )
}

/** The whole row ticks: easy to hit while pushing a cart. */
@Composable
private fun ItemRow(item: ShoppingListItem, actions: ShoppingActions, modifier: Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .toggleable(item.checked, role = Role.Checkbox) { actions.check(item, it) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = item.checked, onCheckedChange = null, modifier = Modifier.padding(12.dp))
        Text(
            item.text,
            style = MaterialTheme.typography.bodyLarge,
            color = if (item.checked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            textDecoration = if (item.checked) TextDecoration.LineThrough else null,
            modifier = Modifier.weight(1f).padding(vertical = 8.dp),
        )
        // What is in the cart needs no more changes: it can only go.
        if (item.checked) {
            SmallAction(Icons.Outlined.Delete, R.string.shopping_delete_item) { actions.delete(item) }
        } else {
            SmallAction(Icons.Outlined.Edit, R.string.shopping_edit_item) { actions.edit(item) }
        }
    }
}

/** The quiet icon at the end of a row. */
@Composable
private fun SmallAction(icon: ImageVector, @StringRes description: Int, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(icon, stringResource(description), tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun LabelTitle(label: ShoppingListLabel?, modifier: Modifier) {
    Row(
        modifier.fillMaxWidth().padding(top = 16.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        label?.color?.toColor()?.let { Box(Modifier.size(10.dp).background(it, CircleShape)) }
        Text(
            label?.name ?: stringResource(R.string.shopping_no_label),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.semantics { heading() },
        )
    }
}

@Composable
private fun CheckedTitle(count: Int, open: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.fillMaxWidth().padding(top = 16.dp)) {
        HorizontalDivider()
        Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.shopping_checked, count),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Icon(if (open) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun OfflineNote(pending: Int) {
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.CloudOff, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            if (pending == 0) stringResource(R.string.shopping_offline)
            else pluralStringResource(R.plurals.shopping_offline_pending, pending, pending),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun NoLists(onCreate: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Hint(stringResource(R.string.shopping_no_lists))
        Button(onClick = onCreate) { Text(stringResource(R.string.shopping_new_list)) }
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(8.dp))
}

/** "#959595" or "#959595FF", as Mealie writes it. */
internal fun String.toColor(): Color? {
    val hex = removePrefix("#")
    val value = hex.toLongOrNull(16) ?: return null
    return when (hex.length) {
        6 -> Color(0xFF000000 or value)
        8 -> Color(((value and 0xFF) shl 24) or (value shr 8))
        else -> null
    }
}
