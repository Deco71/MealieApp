package com.decoapps.mealieapp.mobile.ui.mealplan

import com.decoapps.mealieapp.shared.plan.Servings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Casino
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EventBusy
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.OutdoorGrill
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.decoapps.mealieapp.mobile.R
import com.decoapps.mealieapp.mobile.ui.common.RecipeImage
import com.decoapps.mealieapp.shared.api.model.MealPlanEntry
import com.decoapps.mealieapp.shared.api.model.PlanEntryType
import kotlin.math.roundToInt

/** Callbacks of a meal card; one object instead of many lambdas. */
interface MealActions {
    /** Tap on a card: opens the recipe, or the editor for a note. */
    fun open(entry: MealPlanEntry)
    fun edit(entry: MealPlanEntry)
    fun delete(entry: MealPlanEntry)
    fun changeServings(entry: MealPlanEntry, up: Boolean)
    fun cookedToday(entry: MealPlanEntry)
    fun replaceWithRandom(entry: MealPlanEntry)
    fun move(entry: MealPlanEntry, up: Boolean)
    fun canMove(entry: MealPlanEntry, up: Boolean): Boolean
    /** Dropped on another day or week. */
    fun moveTo(entry: MealPlanEntry, slot: PlanSlot)
}

/** View mode: photo, name, description, servings and "cooking it today". */
@Composable
fun MealCard(entry: MealPlanEntry, imageUrl: String?, actions: MealActions, modifier: Modifier = Modifier) {
    val recipe = entry.recipe
    ElevatedCard(onClick = { actions.open(entry) }, modifier = modifier.fillMaxWidth()) {
        Row(Modifier.height(132.dp)) {
            MealThumb(entry, imageUrl, Modifier.width(112.dp).fillMaxHeight(), iconSize = 32.dp)
            Column(Modifier.weight(1f).padding(start = 12.dp, top = 8.dp, end = 4.dp, bottom = 4.dp)) {
                Row(verticalAlignment = Alignment.Top) {
                    Text(
                        text = recipe?.name ?: entry.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(top = 4.dp),
                    )
                    MealMenu(entry, actions)
                }
                val description = recipe?.description ?: entry.text
                if (description.isNotBlank()) {
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(Modifier.weight(1f))
                if (recipe != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ServingsControl(entry, actions, Modifier.weight(1f))
                        IconButton(onClick = { actions.cookedToday(entry) }) {
                            Icon(Icons.Outlined.OutdoorGrill, stringResource(R.string.cooked_today))
                        }
                    }
                }
            }
        }
    }
}

/** Edit mode: compact row with type, scale, reorder, random replace and delete. */
@Composable
fun MealEditRow(entry: MealPlanEntry, imageUrl: String?, actions: MealActions, modifier: Modifier = Modifier) {
    val recipe = entry.recipe
    ElevatedCard(modifier = modifier.fillMaxWidth()) {
        Row(
            Modifier
                .clickable { actions.edit(entry) }
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MealThumb(entry, imageUrl, Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)))
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(
                    recipe?.name ?: entry.title,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SuggestionChip(onClick = {}, label = { Text(stringResource(entry.entryType.label())) })
                    if (recipe != null && entry.recipeScale != 1.0) {
                        SuggestionChip(onClick = {}, label = { Text("${formatNumber(entry.recipeScale)}×") })
                    }
                }
            }
            Column {
                IconButton(onClick = { actions.move(entry, up = true) }, enabled = actions.canMove(entry, up = true)) {
                    Icon(Icons.Outlined.KeyboardArrowUp, stringResource(R.string.move_up))
                }
                IconButton(onClick = { actions.move(entry, up = false) }, enabled = actions.canMove(entry, up = false)) {
                    Icon(Icons.Outlined.KeyboardArrowDown, stringResource(R.string.move_down))
                }
            }
            if (recipe != null) {
                IconButton(onClick = { actions.replaceWithRandom(entry) }) {
                    Icon(Icons.Outlined.Casino, stringResource(R.string.replace_random))
                }
            }
            IconButton(onClick = { actions.delete(entry) }) {
                Icon(Icons.Outlined.Delete, stringResource(R.string.remove_from_plan))
            }
        }
    }
}

@Composable
private fun ServingsControl(entry: MealPlanEntry, actions: MealActions, modifier: Modifier = Modifier) {
    val servings = entry.recipe?.recipeServings ?: 0.0
    val shown = Servings.shown(servings, entry.recipeScale)
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        IconButton(
            onClick = { actions.changeServings(entry, up = false) },
            enabled = Servings.step(servings, entry.recipeScale, up = false) != null,
        ) { Icon(Icons.Outlined.Remove, stringResource(R.string.servings_less)) }
        Text(
            text = if (servings > 0) {
                pluralStringResource(R.plurals.servings, shown.roundToInt(), formatNumber(shown))
            } else {
                "${formatNumber(shown)}×"
            },
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
        )
        IconButton(onClick = { actions.changeServings(entry, up = true) }) {
            Icon(Icons.Outlined.Add, stringResource(R.string.servings_more))
        }
    }
}

@Composable
private fun MealMenu(entry: MealPlanEntry, actions: MealActions) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Outlined.MoreVert, stringResource(R.string.more_options))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.edit_meal)) },
                leadingIcon = { Icon(Icons.Outlined.Edit, null) },
                onClick = { open = false; actions.edit(entry) },
            )
            if (entry.recipe != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.cooked_today)) },
                    leadingIcon = { Icon(Icons.Outlined.OutdoorGrill, null) },
                    onClick = { open = false; actions.cookedToday(entry) },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.replace_random)) },
                    leadingIcon = { Icon(Icons.Outlined.Casino, null) },
                    onClick = { open = false; actions.replaceWithRandom(entry) },
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.remove_from_plan)) },
                leadingIcon = { Icon(Icons.Outlined.EventBusy, null) },
                onClick = { open = false; actions.delete(entry) },
            )
        }
    }
}

/** The recipe's photo, or an icon for a note. */
@Composable
internal fun MealThumb(entry: MealPlanEntry, imageUrl: String?, modifier: Modifier, iconSize: Dp = 24.dp) =
    if (entry.recipe != null) RecipeImage(imageUrl, modifier, iconSize = iconSize) else NoteIcon(modifier)

@Composable
private fun NoteIcon(modifier: Modifier) {
    Box(modifier.background(MaterialTheme.colorScheme.tertiaryContainer), contentAlignment = Alignment.Center) {
        Icon(
            Icons.AutoMirrored.Outlined.Notes,
            contentDescription = stringResource(R.string.note),
            tint = MaterialTheme.colorScheme.onTertiaryContainer,
            modifier = Modifier.size(32.dp),
        )
    }
}

/** "2", "1.5", "0.75": no trailing zeros. */
fun formatNumber(value: Double): String =
    if (value == value.roundToInt().toDouble()) value.roundToInt().toString()
    else ((value * 100).roundToInt() / 100.0).toString()

fun PlanEntryType.label(): Int = when (this) {
    PlanEntryType.BREAKFAST -> R.string.type_breakfast
    PlanEntryType.LUNCH -> R.string.type_lunch
    PlanEntryType.DINNER -> R.string.type_dinner
    PlanEntryType.SIDE -> R.string.type_side
    PlanEntryType.SNACK -> R.string.type_snack
    PlanEntryType.DRINK -> R.string.type_drink
    PlanEntryType.DESSERT -> R.string.type_dessert
}
