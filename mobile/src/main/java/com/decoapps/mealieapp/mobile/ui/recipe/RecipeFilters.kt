package com.decoapps.mealieapp.mobile.ui.recipe

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.decoapps.mealieapp.mobile.R
import com.decoapps.mealieapp.shared.api.OrganizerKind
import com.decoapps.mealieapp.shared.api.refId
import com.decoapps.mealieapp.shared.api.toggled
import kotlinx.serialization.json.JsonObject

/** Which categories, tags and tools the recipes must have. */
data class RecipeFilter(
    val chosen: Map<OrganizerKind, List<JsonObject>> = emptyMap(),
    /** Kinds of which a recipe must have every chosen one; any is enough for the others. */
    val requireAll: Set<OrganizerKind> = emptySet(),
) {
    val count get() = chosen.values.sumOf { it.size }

    fun of(kind: OrganizerKind) = chosen[kind].orEmpty()

    fun ids(kind: OrganizerKind) = of(kind).map { it.refId }

    fun toggled(kind: OrganizerKind, item: JsonObject) = copy(chosen = chosen + (kind to of(kind).toggled(item)))

    fun requiring(kind: OrganizerKind, all: Boolean) = copy(requireAll = if (all) requireAll + kind else requireAll - kind)
}

/** Beside a search field: says how many filters are active and opens their sheet, which offers [kinds]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilterButton(
    filter: RecipeFilter,
    onOrganizers: (OrganizerKind) -> Unit,
    onFilter: (RecipeFilter) -> Unit,
    kinds: List<OrganizerKind> = OrganizerKind.entries,
) {
    var open by remember { mutableStateOf(false) }
    IconButton(onClick = { open = true }) {
        BadgedBox(badge = { if (filter.count > 0) Badge { Text(filter.count.toString()) } }) {
            Icon(Icons.Outlined.FilterList, stringResource(R.string.filters))
        }
    }
    if (open) {
        ModalBottomSheet(onDismissRequest = { open = false }) {
            FilterForm(filter, onFilter, onOrganizers, onClose = { open = false }, kinds)
        }
    }
}

/** The filters sheet. Every change searches at once, so there is nothing to confirm. */
@Composable
internal fun FilterForm(
    filter: RecipeFilter,
    onFilter: (RecipeFilter) -> Unit,
    onOrganizers: (OrganizerKind) -> Unit,
    onClose: () -> Unit,
    kinds: List<OrganizerKind> = OrganizerKind.entries,
) {
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.filters), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = { onFilter(RecipeFilter()) }, enabled = filter.count > 0) { Text(stringResource(R.string.clear_filters)) }
        }
        kinds.forEach { kind ->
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
