package com.decoapps.mealieapp.mobile.ui.recipe

import com.decoapps.mealieapp.mobile.ui.common.panelRowColors
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.decoapps.mealieapp.mobile.R
import com.decoapps.mealieapp.mobile.ui.common.ErrorMessage
import com.decoapps.mealieapp.mobile.ui.common.UiMessage
import com.decoapps.mealieapp.mobile.ui.common.toUiMessage
import com.decoapps.mealieapp.shared.api.MealieClient
import com.decoapps.mealieapp.shared.api.OrganizerKind
import com.decoapps.mealieapp.shared.api.refId
import com.decoapps.mealieapp.shared.api.refName
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonObject

/** Choosing categories, tags or tools: for a recipe in the editor, as a filter in the list. */
data class OrganizerPicker(
    val kind: OrganizerKind,
    val query: String = "",
    /** All of them, filtered here; null while they load. */
    val options: List<JsonObject>? = null,
    val creating: Boolean = false,
    val error: UiMessage? = null,
)

/** [picker] with its options, or with the reason why there are none. */
suspend fun MealieClient.loadOptions(picker: OrganizerPicker): OrganizerPicker = try {
    picker.copy(options = organizers.all(picker.kind))
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    picker.copy(options = emptyList(), error = e.toUiMessage())
}

fun OrganizerKind.label() = when (this) {
    OrganizerKind.CATEGORY -> R.string.categories
    OrganizerKind.TAG -> R.string.tags
    OrganizerKind.TOOL -> R.string.tools
}

/** The chosen ones of a kind, each with a cross, and a chip to choose more. */
@Composable
fun OrganizerField(kind: OrganizerKind, chosen: List<JsonObject>, onRemove: (JsonObject) -> Unit, onChoose: () -> Unit) {
    Column {
        Text(stringResource(kind.label()), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            chosen.forEach { item -> OrganizerChip(item) { onRemove(item) } }
            AssistChip(
                onClick = onChoose,
                label = { Text(stringResource(R.string.choose)) },
                leadingIcon = { Icon(Icons.Outlined.Add, null, Modifier.size(InputChipDefaults.IconSize)) },
            )
        }
    }
}

/** Tapping it takes it away. */
@Composable
fun OrganizerChip(item: JsonObject, onRemove: () -> Unit) {
    InputChip(
        selected = true,
        onClick = onRemove,
        label = { Text(item.refName) },
        trailingIcon = { Icon(Icons.Outlined.Close, stringResource(R.string.remove), Modifier.size(InputChipDefaults.IconSize)) },
    )
}

/** [onCreate] null: only what exists can be chosen. */
@Composable
fun OrganizerDialog(
    picker: OrganizerPicker,
    chosen: List<JsonObject>,
    onQuery: (String) -> Unit,
    onToggle: (JsonObject) -> Unit,
    onCreate: (() -> Unit)?,
    onDismiss: () -> Unit,
) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(picker.kind.label())) },
    text = { OrganizerChoices(picker, chosen, onQuery, onToggle, onCreate) },
    confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.done)) } },
)

/** The dialog's content, apart so that tests can show it without a dialog. */
@Composable
internal fun OrganizerChoices(
    picker: OrganizerPicker,
    chosen: List<JsonObject>,
    onQuery: (String) -> Unit,
    onToggle: (JsonObject) -> Unit,
    onCreate: (() -> Unit)?,
) {
    val query = picker.query.trim()
    val shown = picker.options?.filter { it.refName.contains(query, ignoreCase = true) }
    val exists = shown?.any { it.refName.equals(query, ignoreCase = true) } == true
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = picker.query,
            onValueChange = onQuery,
            leadingIcon = { Icon(Icons.Outlined.Search, null) },
            placeholder = { Text(stringResource(R.string.search)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        picker.error?.let { ErrorMessage(it) }
        LazyColumn(Modifier.heightIn(max = 340.dp)) {
            if (shown == null) item(key = "loading") { LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp)) }
            if (onCreate != null && shown != null && query.isNotEmpty() && !exists) {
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
            } else if (shown?.isEmpty() == true && picker.error == null) {
                item(key = "none") {
                    Text(stringResource(R.string.nothing_to_choose), Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(shown.orEmpty(), key = { it.refId }) { option ->
                val on = chosen.any { it.refId == option.refId }
                ListItem(
                    colors = panelRowColors(),
                    headlineContent = { Text(option.refName) },
                    leadingContent = { Checkbox(on, onCheckedChange = null) },
                    modifier = Modifier.toggleable(on, role = Role.Checkbox) { onToggle(option) },
                )
            }
        }
    }
}
