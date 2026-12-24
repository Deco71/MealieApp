package com.decoapps.mealieapp.wear.ui.mealplan

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnScope
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.Card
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
import com.decoapps.mealieapp.shared.api.model.MealPlanEntry
import com.decoapps.mealieapp.shared.api.model.PlanEntryType
import com.decoapps.mealieapp.shared.api.model.RecipeSummary
import com.decoapps.mealieapp.shared.plan.MealSection
import com.decoapps.mealieapp.wear.R
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.plus

@Composable
fun MealPlanScreen(viewModel: MealPlanViewModel, onOpenRecipe: (slug: String) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleResumeEffect(viewModel) {
        viewModel.refreshIfStale()
        onPauseOrDispose { }
    }
    MealPlanContent(
        state = state,
        imageUrl = viewModel::imageUrl,
        onRefresh = viewModel::refresh,
        // Notes have nothing more to show than the card.
        onOpenEntry = { entry -> entry.recipe?.slug?.let(onOpenRecipe) },
    )
}

/** Stateless: used by the screen, previews and screenshot tests. */
@Composable
fun MealPlanContent(
    state: MealPlanState,
    imageUrl: (RecipeSummary) -> String?,
    onRefresh: () -> Unit,
    onOpenEntry: (MealPlanEntry) -> Unit,
) {
    val listState = rememberTransformingLazyColumnState()
    val spec = rememberTransformationSpec()
    val plan = state.plan

    ScreenScaffold(
        scrollState = listState,
        edgeButton = {
            EdgeButton(onClick = onRefresh, buttonSize = EdgeButtonSize.ExtraSmall, enabled = !state.loading) {
                Icon(Icons.Outlined.Refresh, stringResource(R.string.refresh))
            }
        },
    ) { contentPadding ->
        TransformingLazyColumn(state = listState, contentPadding = contentPadding) {
            item {
                ListHeader(Modifier.transformedHeight(this, spec), transformation = SurfaceTransformation(spec)) {
                    Text(stringResource(R.string.meal_plan))
                }
            }
            when {
                plan == null && state.error != null -> item { Message(state.error, Modifier.fillMaxWidth()) }
                plan == null -> item {
                    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(Modifier.size(32.dp))
                    }
                }
                else -> {
                    // Old data stays visible; the error just says why it was not updated.
                    state.error?.let { error -> item { Message(error, Modifier.fillMaxWidth()) } }
                    plan.weeks.forEach { week ->
                        subHeader(
                            if (state.today in week.start..week.end) {
                                R.string.this_week to null
                            } else {
                                R.string.week_of to week.start.watchShortText()
                            },
                            spec,
                        )
                        meals(week.sections, spec, imageUrl, onOpenEntry)
                    }
                    plan.days.forEach { day ->
                        val label = when (day.date) {
                            state.today -> R.string.today_on to day.date.watchDayText()
                            state.today + DatePeriod(days = 1) -> R.string.tomorrow_on to day.date.watchDayText()
                            else -> R.string.plain to day.date.watchDayText()
                        }
                        subHeader(label, spec)
                        if (day.isEmpty) {
                            item { Message(R.string.nothing_planned, Modifier.fillMaxWidth().transformedHeight(this, spec)) }
                        }
                        meals(day.sections, spec, imageUrl, onOpenEntry)
                    }
                    if (!plan.hasMeals) {
                        item { Message(R.string.nothing_this_week, Modifier.fillMaxWidth()) }
                    }
                }
            }
        }
    }
}

private fun TransformingLazyColumnScope.subHeader(
    label: Pair<Int, String?>,
    spec: TransformationSpec,
) {
    item(contentType = "header") {
        ListSubHeader(Modifier.transformedHeight(this, spec), transformation = SurfaceTransformation(spec)) {
            val (res, arg) = label
            Text(if (arg == null) stringResource(res) else stringResource(res, arg))
        }
    }
}

private fun TransformingLazyColumnScope.meals(
    sections: List<MealSection>,
    spec: TransformationSpec,
    imageUrl: (RecipeSummary) -> String?,
    onOpenEntry: (MealPlanEntry) -> Unit,
) {
    sections.forEach { section ->
        section.entries.forEach { entry ->
            item(key = entry.id, contentType = "meal") {
                MealCard(
                    entry = entry,
                    imageUrl = entry.recipe?.let(imageUrl),
                    onClick = { onOpenEntry(entry) },
                    modifier = Modifier.fillMaxWidth().transformedHeight(this, spec),
                    transformation = SurfaceTransformation(spec),
                )
            }
        }
    }
}

/** One planned meal: recipe photo, meal type and recipe name (or the note's title). */
@Composable
fun MealCard(
    entry: MealPlanEntry,
    imageUrl: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    transformation: SurfaceTransformation? = null,
) {
    val recipe = entry.recipe
    val title = recipe?.name ?: entry.title.ifBlank { entry.text }
    Card(onClick = onClick, modifier = modifier, transformation = transformation) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (recipe != null) Icons.Outlined.Restaurant else Icons.AutoMirrored.Outlined.Notes,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(20.dp),
                )
                if (imageUrl != null) {
                    AsyncImage(
                        model = imageUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    stringResource(entry.entryType.label()),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun Message(@StringRes text: Int, modifier: Modifier = Modifier) {
    Text(
        stringResource(text),
        modifier = modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@StringRes
fun PlanEntryType.label(): Int = when (this) {
    PlanEntryType.BREAKFAST -> R.string.type_breakfast
    PlanEntryType.LUNCH -> R.string.type_lunch
    PlanEntryType.DINNER -> R.string.type_dinner
    PlanEntryType.SIDE -> R.string.type_side
    PlanEntryType.SNACK -> R.string.type_snack
    PlanEntryType.DRINK -> R.string.type_drink
    PlanEntryType.DESSERT -> R.string.type_dessert
}
