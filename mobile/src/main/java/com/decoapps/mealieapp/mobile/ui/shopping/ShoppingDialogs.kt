package com.decoapps.mealieapp.mobile.ui.shopping

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.decoapps.mealieapp.mobile.R
import com.decoapps.mealieapp.shared.api.model.ShoppingListLabel
import com.decoapps.mealieapp.shared.shopping.checkedItems

@Composable
fun ShoppingDialogs(state: ShoppingUiState, viewModel: ShoppingViewModel) {
    val close = { viewModel.setDialog(null) }
    when (val dialog = state.dialog) {
        null -> Unit
        is ShoppingDialog.NewList -> AlertDialog(
            onDismissRequest = close,
            title = { Text(stringResource(R.string.shopping_new_list)) },
            text = {
                OutlinedTextField(
                    value = dialog.name,
                    onValueChange = { viewModel.setDialog(ShoppingDialog.NewList(it)) },
                    label = { Text(stringResource(R.string.shopping_list_name)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = viewModel::createList, enabled = dialog.name.isNotBlank() && !state.working) {
                    Text(stringResource(R.string.create))
                }
            },
            dismissButton = { TextButton(onClick = close) { Text(stringResource(R.string.cancel)) } },
        )
        is ShoppingDialog.EditItem -> AlertDialog(
            onDismissRequest = close,
            title = { Text(stringResource(if (dialog.draft.item == null) R.string.shopping_new_item else R.string.shopping_edit_item)) },
            text = {
                ItemForm(dialog.draft, state.labels) { viewModel.setDialog(ShoppingDialog.EditItem(it)) }
            },
            confirmButton = {
                TextButton(onClick = viewModel::saveItem, enabled = dialog.draft.canSave && !state.working) {
                    Text(stringResource(if (dialog.draft.item == null) R.string.add else R.string.save))
                }
            },
            dismissButton = {
                Row {
                    if (dialog.draft.item != null) {
                        TextButton(onClick = viewModel::deleteItem, enabled = !state.working) {
                            Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
                        }
                    }
                    TextButton(onClick = close) { Text(stringResource(R.string.cancel)) }
                }
            },
        )
        ShoppingDialog.DeleteList -> ConfirmDelete(
            title = stringResource(R.string.shopping_delete_list),
            text = stringResource(R.string.shopping_delete_list_confirm, state.shopping.list?.name.orEmpty()),
            enabled = !state.working, onDelete = viewModel::deleteList, onDismiss = close,
        )
        ShoppingDialog.DeleteChecked -> {
            val count = state.shopping.list?.checkedItems().orEmpty().size
            ConfirmDelete(
                title = stringResource(R.string.shopping_delete_checked),
                text = pluralStringResource(R.plurals.shopping_delete_checked_confirm, count, count),
                enabled = !state.working, onDelete = viewModel::deleteChecked, onDismiss = close,
            )
        }
    }
}

@Composable
private fun ConfirmDelete(title: String, text: String, enabled: Boolean, onDelete: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = onDelete, enabled = enabled) {
                Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
fun ItemForm(draft: ItemDraft, labels: List<ShoppingListLabel>, onChange: (ItemDraft) -> Unit) {
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        draft.item?.food?.let { Text(it.name, style = MaterialTheme.typography.titleMedium) }
        OutlinedTextField(
            value = draft.note,
            onValueChange = { onChange(draft.copy(note = it)) },
            label = { Text(stringResource(if (draft.item?.food == null) R.string.shopping_item_text else R.string.shopping_item_note)) },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = draft.quantity,
            onValueChange = { onChange(draft.copy(quantity = it)) },
            label = { Text(stringResource(R.string.shopping_item_quantity)) },
            suffix = draft.item?.unit?.let { unit -> { Text(unit.name) } },
            isError = draft.amount == null,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth(),
        )
        if (labels.isNotEmpty() || draft.label != null) {
            // Mealie looks for a label by itself when a new item comes without one.
            val none = if (draft.item == null) R.string.shopping_label_automatic else R.string.shopping_no_label
            LabelField(draft.label, labels, stringResource(none)) { onChange(draft.copy(label = it)) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LabelField(
    selected: ShoppingListLabel?,
    labels: List<ShoppingListLabel>,
    none: String,
    onPick: (ShoppingListLabel?) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = open, onExpandedChange = { open = it }) {
        OutlinedTextField(
            value = selected?.name ?: none,
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text(stringResource(R.string.shopping_item_label)) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(open) },
            modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text(none) }, onClick = { open = false; onPick(null) })
            labels.forEach { label ->
                DropdownMenuItem(text = { Text(label.name) }, onClick = { open = false; onPick(label) })
            }
        }
    }
}
