package com.decoapps.mealieapp.wear.ui.shopping

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.UnfoldMore
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnScope
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.CheckboxButton
import androidx.wear.compose.material3.CheckboxButtonDefaults
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.CompactButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.ListSubHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.RadioButton
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.TransformationSpec
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import com.decoapps.mealieapp.shared.api.model.ShoppingListItem
import com.decoapps.mealieapp.shared.shopping.ShoppingRepository
import com.decoapps.mealieapp.shared.shopping.ShoppingState
import com.decoapps.mealieapp.shared.shopping.checkedItems
import com.decoapps.mealieapp.shared.shopping.sections
import com.decoapps.mealieapp.wear.R
import com.decoapps.mealieapp.wear.ui.common.RefreshButton
import com.decoapps.mealieapp.wear.ui.mealplan.watchMessage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds

/** The shopping list on the wrist: items can be ticked, everything else is for the phone. */
@Composable
fun ShoppingScreen(repository: ShoppingRepository, isCurrent: Boolean, onPickList: () -> Unit) {
    val state by repository.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(repository, isCurrent, lifecycle) {
        if (!isCurrent) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            launch { repository.listen() }
            while (true) {
                repository.refresh()
                delay(UPDATE_EVERY)
            }
        }
    }
    ShoppingContent(
        state = state,
        onCheck = { item, checked -> repository.setChecked(item.id, checked) },
        onRefresh = { scope.launch { repository.refresh() } },
        onPickList = onPickList,
    )
}

/** Every update goes over Bluetooth: less often than on the phone. The phone's own ticks arrive by themselves. */
private val UPDATE_EVERY = 30.seconds

/** Stateless: used by the screen and the screenshot tests. */
@Composable
fun ShoppingContent(
    state: ShoppingState,
    onCheck: (ShoppingListItem, Boolean) -> Unit,
    onRefresh: () -> Unit,
    onPickList: () -> Unit,
) {
    val listState = rememberTransformingLazyColumnState()
    val spec = rememberTransformationSpec()
    val list = state.list
    val sections = remember(list) { list?.sections().orEmpty() }
    val checked = remember(list) { list?.checkedItems().orEmpty() }

    ScreenScaffold(scrollState = listState) { contentPadding ->
        // No keys on the items, on purpose: a ticked item moves to the cart at the
        // bottom, and with a key the list would scroll down after it.
        TransformingLazyColumn(state = listState, contentPadding = contentPadding) {
            item(contentType = "title") {
                ListHeader(Modifier.transformedHeight(this, spec), transformation = SurfaceTransformation(spec)) {
                    Text(
                        list?.name ?: stringResource(R.string.shopping_title),
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (state.lists.size > 1) {
                item(contentType = "button") {
                    Box(Modifier.fillMaxWidth().transformedHeight(this, spec), contentAlignment = Alignment.Center) {
                        CompactButton(
                            onClick = onPickList,
                            colors = ButtonDefaults.filledTonalButtonColors(),
                            icon = { Icon(Icons.Outlined.UnfoldMore, null, Modifier.size(ButtonDefaults.ExtraSmallIconSize)) },
                        ) { Text(stringResource(R.string.shopping_change_list)) }
                    }
                }
            }
            state.error?.let { error ->
                item(contentType = "message") {
                    Message(
                        when {
                            state.pending > 0 -> pluralStringResource(R.plurals.shopping_pending, state.pending, state.pending)
                            list != null -> stringResource(R.string.shopping_offline)
                            else -> stringResource(error.watchMessage())
                        },
                        Modifier.transformedHeight(this, spec),
                    )
                }
            }
            when {
                list != null && list.listItems.isEmpty() ->
                    item(contentType = "message") { Message(stringResource(R.string.shopping_empty), Modifier.transformedHeight(this, spec)) }
                list != null && sections.isEmpty() ->
                    item(contentType = "message") { Message(stringResource(R.string.shopping_all_done), Modifier.transformedHeight(this, spec)) }
                list == null && state.loaded && state.lists.isEmpty() ->
                    item(contentType = "message") { Message(stringResource(R.string.shopping_no_lists), Modifier.transformedHeight(this, spec)) }
                list == null && state.error == null -> item(contentType = "loading") {
                    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(Modifier.size(32.dp))
                    }
                }
            }
            sections.forEach { section ->
                // One group without a label needs no title.
                if (section.label != null || sections.size > 1) subHeader(spec) { section.label?.name ?: stringResource(R.string.shopping_no_label) }
                section.items.forEach { itemRow(it, spec, onCheck) }
            }
            if (checked.isNotEmpty()) {
                subHeader(spec) { stringResource(R.string.shopping_checked, checked.size) }
                checked.forEach { itemRow(it, spec, onCheck) }
            }
            item(contentType = "button") { RefreshButton(onRefresh, enabled = !state.loading, Modifier.transformedHeight(this, spec)) }
        }
    }
}

private fun TransformingLazyColumnScope.subHeader(spec: TransformationSpec, text: @Composable () -> String) {
    item(contentType = "header") {
        ListSubHeader(Modifier.transformedHeight(this, spec), transformation = SurfaceTransformation(spec)) { Text(text()) }
    }
}

private fun TransformingLazyColumnScope.itemRow(item: ShoppingListItem, spec: TransformationSpec, onCheck: (ShoppingListItem, Boolean) -> Unit) {
    item(contentType = "item") {
        CheckboxButton(
            checked = item.checked,
            onCheckedChange = { onCheck(item, it) },
            modifier = Modifier.fillMaxWidth().transformedHeight(this, spec),
            transformation = SurfaceTransformation(spec),
            // What is in the cart steps back; the theme would make it stand out instead.
            colors = CheckboxButtonDefaults.checkboxButtonColors(
                checkedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                checkedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
            label = {
                Text(item.text, maxLines = 4, textDecoration = if (item.checked) TextDecoration.LineThrough else null)
            },
        )
    }
}

/** Picks which list to show; only when there is more than one. */
@Composable
fun ShoppingListPicker(state: ShoppingState, onPick: (listId: String) -> Unit) {
    val listState = rememberTransformingLazyColumnState()
    val spec = rememberTransformationSpec()
    ScreenScaffold(scrollState = listState) { contentPadding ->
        TransformingLazyColumn(state = listState, contentPadding = contentPadding) {
            item {
                ListHeader(Modifier.transformedHeight(this, spec), transformation = SurfaceTransformation(spec)) {
                    Text(stringResource(R.string.shopping_lists))
                }
            }
            state.lists.forEach { list ->
                item(key = list.id, contentType = "list") {
                    RadioButton(
                        selected = list.id == state.list?.id,
                        onSelect = { onPick(list.id) },
                        modifier = Modifier.fillMaxWidth().transformedHeight(this, spec),
                        transformation = SurfaceTransformation(spec),
                        label = { Text(list.name ?: stringResource(R.string.shopping_title), maxLines = 2) },
                    )
                }
            }
        }
    }
}

@Composable
private fun Message(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
