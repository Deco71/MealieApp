package com.decoapps.mealieapp.mobile.ui.mealplan

import com.decoapps.mealieapp.mobile.ui.common.panelRowColors
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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

/** Picks the shopping list that gets the ingredients; [lists] is null while loading. */
@Composable
fun ShoppingListPickerDialog(
    lists: List<ShoppingListSummary>?,
    adding: Boolean,
    onPick: (ShoppingListSummary) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.choose_shopping_list)) },
        text = {
            when {
                lists == null || adding -> Box(Modifier.fillMaxWidth().padding(24.dp), Alignment.Center) {
                    CircularProgressIndicator()
                }
                lists.isEmpty() -> Text(stringResource(R.string.no_shopping_lists))
                else -> Column(Modifier.verticalScroll(rememberScrollState())) {
                    lists.forEach { list ->
                        ListItem(
                            colors = panelRowColors(),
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
