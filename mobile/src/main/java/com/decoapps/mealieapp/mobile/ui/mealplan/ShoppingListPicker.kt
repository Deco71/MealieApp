package com.decoapps.mealieapp.mobile.ui.mealplan

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ListAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.decoapps.mealieapp.mobile.R
import com.decoapps.mealieapp.shared.api.model.ShoppingListSummary

/** Picks the shopping list that gets the ingredients of the chosen meals. */
@Composable
fun ShoppingListPickerDialog(
    state: ShoppingPickerState,
    onPick: (ShoppingListSummary) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.choose_shopping_list)) },
        text = {
            val lists = state.lists
            when {
                lists == null || state.adding -> Box(Modifier.fillMaxWidth().padding(24.dp), Alignment.Center) {
                    CircularProgressIndicator()
                }
                lists.isEmpty() -> Text(stringResource(R.string.no_shopping_lists))
                else -> Column {
                    lists.forEach { list ->
                        ListItem(
                            headlineContent = { Text(list.name ?: stringResource(R.string.untitled_list)) },
                            leadingContent = { Icon(Icons.AutoMirrored.Outlined.ListAlt, null) },
                            modifier = Modifier.clickable { onPick(list) },
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
