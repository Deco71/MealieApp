package com.decoapps.mealieapp.wear.ui.recipe

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnScope
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.Card
import androidx.wear.compose.material3.CardDefaults
import androidx.wear.compose.material3.CheckboxButton
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.EdgeButtonSize
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.ListSubHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.TransformationSpec
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import coil3.compose.AsyncImage
import com.decoapps.mealieapp.shared.api.model.Recipe
import com.decoapps.mealieapp.shared.recipe.baseServings
import com.decoapps.mealieapp.shared.recipe.formatQuantity
import com.decoapps.mealieapp.shared.recipe.ingredientSections
import com.decoapps.mealieapp.shared.recipe.markdownToPlainText
import com.decoapps.mealieapp.shared.recipe.stepSections
import com.decoapps.mealieapp.shared.recipe.text
import com.decoapps.mealieapp.shared.recipe.times
import com.decoapps.mealieapp.wear.R
import kotlin.math.roundToInt

@Composable
fun RecipeScreen(viewModel: RecipeViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    RecipeContent(
        state = state,
        imageUrl = viewModel::imageUrl,
        onRefresh = viewModel::refresh,
        onToggleIngredient = viewModel::toggleIngredient,
        onToggleStep = viewModel::toggleStep,
    )
}

/** Stateless: used by the screen and the screenshot tests. */
@Composable
fun RecipeContent(
    state: WatchRecipeState,
    imageUrl: (Recipe) -> String?,
    onRefresh: () -> Unit,
    onToggleIngredient: (Int) -> Unit,
    onToggleStep: (Int) -> Unit,
) {
    val listState = rememberTransformingLazyColumnState()
    val spec = rememberTransformationSpec()
    val recipe = state.recipe

    ScreenScaffold(
        scrollState = listState,
        edgeButton = {
            // Only when there is nothing to read: at the end of a recipe it would cover the last step.
            if (recipe == null) {
                EdgeButton(onClick = onRefresh, buttonSize = EdgeButtonSize.ExtraSmall, enabled = !state.loading) {
                    Icon(Icons.Outlined.Refresh, stringResource(R.string.refresh))
                }
            }
        },
    ) { contentPadding ->
        TransformingLazyColumn(state = listState, contentPadding = contentPadding) {
            when {
                recipe == null && state.error != null -> item {
                    Message(stringResource(state.error), Modifier.fillMaxWidth().padding(top = 24.dp))
                }
                recipe == null -> item {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(Modifier.size(32.dp))
                    }
                }
                else -> recipe(recipe, state, spec, imageUrl(recipe), onToggleIngredient, onToggleStep)
            }
        }
    }
}

private fun TransformingLazyColumnScope.recipe(
    recipe: Recipe,
    state: WatchRecipeState,
    spec: TransformationSpec,
    imageUrl: String?,
    onToggleIngredient: (Int) -> Unit,
    onToggleStep: (Int) -> Unit,
) {
    item(key = "title") {
        ListHeader(Modifier.transformedHeight(this, spec), transformation = SurfaceTransformation(spec)) {
            Text(recipe.name, textAlign = TextAlign.Center, maxLines = 3)
        }
    }
    item(key = "image") {
        Box(
            Modifier
                .fillMaxWidth()
                .height(96.dp)
                .transformedHeight(this, spec)
                .clip(RoundedCornerShape(24.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Outlined.Restaurant, null, Modifier.size(28.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
            if (imageUrl != null) {
                AsyncImage(imageUrl, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
        }
    }
    val times = recipe.times()
    val servings = recipe.baseServings().takeIf { it > 0 }
    if (!times.isEmpty || servings != null) {
        item(key = "info") {
            Column(
                Modifier.fillMaxWidth().padding(top = 4.dp).transformedHeight(this, spec),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                times.total?.let { InfoLine(stringResource(R.string.time_total, it)) }
                if (times.total == null) {
                    times.prep?.let { InfoLine(stringResource(R.string.time_prep, it)) }
                    times.cook?.let { InfoLine(stringResource(R.string.time_cook, it)) }
                }
                servings?.let {
                    InfoLine(pluralStringResource(R.plurals.servings, it.roundToInt().coerceAtLeast(1), formatQuantity(it)))
                }
            }
        }
    }

    header("ingredients", R.string.ingredients, spec)
    if (recipe.recipeIngredient.isEmpty()) item(key = "no-ing") { Message(stringResource(R.string.none), Modifier.fillMaxWidth()) }
    var index = 0
    ingredientSections(recipe.recipeIngredient).forEachIndexed { s, section ->
        section.title?.let { sectionTitle("ing-s-$s", it, spec) }
        section.ingredients.forEach { ingredient ->
            val i = index++
            item(key = "ing-$i") {
                CheckboxButton(
                    checked = i in state.checkedIngredients,
                    onCheckedChange = { onToggleIngredient(i) },
                    modifier = Modifier.fillMaxWidth().transformedHeight(this, spec),
                    transformation = SurfaceTransformation(spec),
                    label = { Text(ingredient.text(), maxLines = 4) },
                )
            }
        }
    }

    header("steps", R.string.steps, spec)
    if (recipe.recipeInstructions.isEmpty()) item(key = "no-steps") { Message(stringResource(R.string.none), Modifier.fillMaxWidth()) }
    stepSections(recipe.recipeInstructions).forEachIndexed { s, section ->
        section.title?.let { sectionTitle("step-s-$s", it, spec) }
        section.steps.forEach { numbered ->
            val i = numbered.number - 1
            val done = i in state.doneSteps
            item(key = "step-$i") {
                Card(
                    onClick = { onToggleStep(i) },
                    modifier = Modifier.fillMaxWidth().transformedHeight(this, spec),
                    transformation = SurfaceTransformation(spec),
                    colors = if (done) CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                        else CardDefaults.cardColors(),
                ) {
                    Text(
                        stringResource(if (done) R.string.step_done else R.string.step_number, numbered.number),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        markdownToPlainText(numbered.step.text),
                        style = MaterialTheme.typography.bodyMedium,
                        textDecoration = if (done) TextDecoration.LineThrough else null,
                        color = if (done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }

    if (recipe.notes.isNotEmpty()) {
        header("notes", R.string.notes, spec)
        recipe.notes.forEachIndexed { i, note ->
            item(key = "note-$i") {
                Card(
                    onClick = {},
                    enabled = false,
                    modifier = Modifier.fillMaxWidth().transformedHeight(this, spec),
                    transformation = SurfaceTransformation(spec),
                ) {
                    if (note.title.isNotBlank()) {
                        Text(note.title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    }
                    Text(markdownToPlainText(note.text), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

private fun TransformingLazyColumnScope.header(key: String, @StringRes text: Int, spec: TransformationSpec) {
    item(key = key) {
        ListSubHeader(Modifier.transformedHeight(this, spec), transformation = SurfaceTransformation(spec)) { Text(stringResource(text)) }
    }
}

private fun TransformingLazyColumnScope.sectionTitle(key: String, text: String, spec: TransformationSpec) {
    item(key = key) {
        Text(
            text.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, top = 6.dp, bottom = 2.dp).transformedHeight(this, spec),
        )
    }
}

@Composable
private fun InfoLine(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
}

@Composable
private fun Message(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

