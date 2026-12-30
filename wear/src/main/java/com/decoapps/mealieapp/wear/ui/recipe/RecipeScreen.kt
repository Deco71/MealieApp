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
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnScope
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.foundation.pager.HorizontalPager
import androidx.wear.compose.foundation.pager.rememberPagerState
import androidx.wear.compose.material3.AnimatedPage
import androidx.wear.compose.material3.CheckboxButton
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.EdgeButtonSize
import androidx.wear.compose.material3.HorizontalPagerScaffold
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
import com.decoapps.mealieapp.shared.cooking.CookingPages
import com.decoapps.mealieapp.shared.recipe.baseServings
import com.decoapps.mealieapp.shared.recipe.formatQuantity
import com.decoapps.mealieapp.shared.recipe.ingredientSections
import com.decoapps.mealieapp.shared.markdown.Markdown
import com.decoapps.mealieapp.shared.markdown.MarkdownBlock
import com.decoapps.mealieapp.shared.markdown.MarkdownText
import com.decoapps.mealieapp.shared.settings.WatchSettings
import kotlinx.coroutines.flow.Flow
import com.decoapps.mealieapp.shared.recipe.stepSections
import com.decoapps.mealieapp.shared.recipe.text
import com.decoapps.mealieapp.shared.recipe.times
import com.decoapps.mealieapp.wear.R
import com.decoapps.mealieapp.wear.ui.common.SwipeBackBox
import kotlin.math.roundToInt

@Composable
fun RecipeScreen(viewModel: RecipeViewModel, settings: Flow<WatchSettings>, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val watchSettings by settings.collectAsStateWithLifecycle(WatchSettings())
    RecipeContent(
        state = state,
        imageUrl = viewModel::imageUrl,
        onRefresh = viewModel::refresh,
        onToggleIngredient = viewModel::toggleIngredient,
        onPageShown = viewModel::onPageShown,
        onBack = onBack,
        stepImageUrl = if (watchSettings.stepImages) viewModel::markdownImageUrl else null,
    )
}

/** Stateless: used by the screen and the screenshot tests. */
@Composable
fun RecipeContent(
    state: WatchRecipeState,
    imageUrl: (Recipe) -> String?,
    onRefresh: () -> Unit,
    onToggleIngredient: (Int) -> Unit,
    onPageShown: (Int) -> Unit,
    /** Swipe right on the first page, or the button on the last one: back to the home. */
    onBack: () -> Unit = {},
    /** Where images in recipe texts load from; null hides them (the user's setting). */
    stepImageUrl: ((String) -> String?)? = null,
    /** Screenshot tests only: the step page whose ingredients start open. */
    ingredientsOpenOn: Int? = null,
) {
    val recipe = state.recipe
    if (recipe == null) {
        Loading(state, onRefresh)
    } else {
        CompositionLocalProvider(LocalStepImageUrl provides stepImageUrl) {
            RecipePages(recipe, state, imageUrl(recipe), onToggleIngredient, onPageShown, onBack, ingredientsOpenOn)
        }
    }
}

/**
 * Ingredients, then one page per step, then "done", swiped sideways. Under every
 * step the ingredients wait one level down (see [TwoLevelPage]).
 */
@Composable
private fun RecipePages(
    recipe: Recipe,
    state: WatchRecipeState,
    imageUrl: String?,
    onToggleIngredient: (Int) -> Unit,
    onPageShown: (Int) -> Unit,
    onBack: () -> Unit,
    ingredientsOpenOn: Int?,
) {
    val steps = remember(recipe) {
        stepSections(recipe.recipeInstructions).flatMap { section ->
            section.steps.mapIndexed { i, step -> Triple(step, section.title.takeIf { i == 0 }, step.number) }
        }
    }
    val ingredients = remember(recipe) {
        ingredientSections(recipe.recipeIngredient).map { section -> IngredientGroup(section.title, section.ingredients.map { it.text() }) }
    }
    // The pages get only the ticks, not the whole state: moving to another page
    // changes the state too, and must not recompose their lists.
    val checked = state.checkedIngredients
    val pageCount = CookingPages.pageCount(steps.size)
    val pagerState = rememberPagerState(initialPage = state.page.coerceIn(0, pageCount - 1)) { pageCount }

    // The phone moved the progress: follow it.
    LaunchedEffect(state.pageRequest) {
        val target = state.page.coerceIn(0, pageCount - 1)
        if (pagerState.currentPage != target) pagerState.animateScrollToPage(target)
    }
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect(onPageShown)
    }

    SwipeBackBox(
        // Also while the page is still settling, or a second quick swipe would be lost.
        enabled = { pagerState.currentPage == 0 },
        onBack = onBack,
    ) {
        HorizontalPagerScaffold(pagerState = pagerState) {
            HorizontalPager(state = pagerState) { page ->
                AnimatedPage(page, pagerState) {
                    when (page) {
                        0 -> IngredientsPage(recipe, ingredients, checked, imageUrl, onToggleIngredient)
                        pageCount - 1 -> DonePage(recipe, onHome = onBack)
                        else -> {
                            val (numbered, section, number) = steps[page - 1]
                            StepPage(
                                ingredients, checked, numbered.step.text, section, number, steps.size, onToggleIngredient,
                                isCurrentPage = { pagerState.currentPage == page },
                                isSettled = { pagerState.settledPage == page && !pagerState.isScrollInProgress },
                                initiallyOpen = ingredientsOpenOn == page,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun IngredientsPage(
    recipe: Recipe,
    ingredients: List<IngredientGroup>,
    checked: Set<Int>,
    imageUrl: String?,
    onToggleIngredient: (Int) -> Unit,
) {
    val listState = rememberTransformingLazyColumnState()
    val spec = rememberTransformationSpec()
    ScreenScaffold(scrollState = listState) { contentPadding ->
        TransformingLazyColumn(state = listState, contentPadding = contentPadding) {
            item(key = "title") {
                ListHeader(Modifier.transformedHeight(this, spec), transformation = SurfaceTransformation(spec)) {
                    Text(recipe.name, textAlign = TextAlign.Center, maxLines = 3)
                }
            }
            item(key = "image") {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(88.dp)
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
            info(recipe, spec)
            header("ingredients", R.string.ingredients, spec)
            ingredients(ingredients, checked, spec, onToggleIngredient)
            if (recipe.notes.isNotEmpty()) {
                header("notes", R.string.notes, spec)
                recipe.notes.forEachIndexed { i, note ->
                    item(key = "note-$i") {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp).transformedHeight(this, spec)) {
                            if (note.title.isNotBlank()) {
                                Text(note.title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            }
                            MarkdownText(note.text, watchMarkdownStyle(MaterialTheme.typography.bodySmall)) { WatchMarkdownImage(it) }
                        }
                    }
                }
            }
            if (recipe.recipeInstructions.isNotEmpty()) {
                // Last line of the list, where a round screen is narrowest: wide margins, so it wraps instead of being cut.
                item(key = "swipe") { Hint(stringResource(R.string.swipe_to_start), Modifier.fillMaxWidth().padding(horizontal = 32.dp).transformedHeight(this, spec)) }
            }
        }
    }
}

@Composable
private fun StepPage(
    ingredients: List<IngredientGroup>,
    checked: Set<Int>,
    text: String,
    section: String?,
    number: Int,
    stepCount: Int,
    onToggleIngredient: (Int) -> Unit,
    isCurrentPage: () -> Boolean,
    isSettled: () -> Boolean,
    initiallyOpen: Boolean,
) {
    val stepList = rememberTransformingLazyColumnState()
    val ingredientList = rememberTransformingLazyColumnState()
    val spec = rememberTransformationSpec()
    val hasIngredients = ingredients.isNotEmpty()
    val blocks = remember(text) { Markdown.parse(text) }
    val markdownStyle = watchMarkdownStyle()
    TwoLevelPage(
        mainState = stepList,
        belowState = ingredientList,
        isCurrentPage = isCurrentPage,
        isSettled = isSettled,
        initiallyOpen = initiallyOpen && hasIngredients,
        main = { pull ->
            ScreenScaffold(scrollState = stepList) { contentPadding ->
                TransformingLazyColumn(state = stepList, contentPadding = contentPadding) {
                    item(key = "number") {
                        ListHeader(Modifier.transformedHeight(this, spec), transformation = SurfaceTransformation(spec)) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                section?.let {
                                    Text(it.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                }
                                Text(stringResource(R.string.step_of, number, stepCount))
                            }
                        }
                    }
                    // One item per block, so each image is loaded only when it comes on screen.
                    // No scroll morphing: a long text would be squeezed while it is read.
                    // Wider side margins than a plain text: list numbers sit at the
                    // very start of the line, where the round screen cuts in.
                    blocks.forEachIndexed { i, block ->
                        item(key = "text-$i", contentType = "text") {
                            if (isShown(block)) {
                                MarkdownBlock(block, markdownStyle, Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 3.dp)) {
                                    WatchMarkdownImage(it)
                                }
                            }
                        }
                    }
                    if (hasIngredients) {
                        item(key = "hint") { LevelHint(stringResource(R.string.ingredients), down = true, pull = pull) }
                    }
                }
            }
        },
        below = { pull ->
            ScreenScaffold(scrollState = ingredientList) { contentPadding ->
                TransformingLazyColumn(state = ingredientList, contentPadding = contentPadding) {
                    item(key = "back") { LevelHint(stringResource(R.string.step_number_short, number), down = false, pull = pull) }
                    header("ingredients", R.string.ingredients, spec)
                    ingredients(ingredients, checked, spec, onToggleIngredient)
                }
            }
        },
    )
}

/**
 * Quiet hint that another level is there: a chevron and a word, dimmed. It
 * brightens and moves with the push, so the user sees the gesture working.
 */
@Composable
private fun LevelHint(label: String, down: Boolean, pull: () -> Float) {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = if (down) 12.dp else 0.dp, bottom = if (down) 0.dp else 4.dp)
            .graphicsLayer {
                alpha = 0.55f + 0.45f * pull()
                translationY = (if (down) -1 else 1) * pull() * 6.dp.toPx()
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (!down) Icon(Icons.Outlined.KeyboardArrowUp, null, Modifier.size(18.dp), tint = color)
        Text(label, style = MaterialTheme.typography.labelSmall, color = color)
        if (down) Icon(Icons.Outlined.KeyboardArrowDown, null, Modifier.size(18.dp), tint = color)
    }
}

@Composable
private fun DonePage(recipe: Recipe, onHome: () -> Unit) {
    val listState = rememberTransformingLazyColumnState()
    val spec = rememberTransformationSpec()
    ScreenScaffold(
        scrollState = listState,
        edgeButton = {
            EdgeButton(onClick = onHome, buttonSize = EdgeButtonSize.Small) {
                Icon(Icons.Outlined.Home, stringResource(R.string.go_home))
            }
        },
    ) { contentPadding ->
        TransformingLazyColumn(state = listState, contentPadding = contentPadding) {
            item(key = "icon") {
                Box(Modifier.fillMaxWidth().transformedHeight(this, spec), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.TaskAlt, null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.primary)
                }
            }
            item(key = "done") {
                ListHeader(Modifier.transformedHeight(this, spec), transformation = SurfaceTransformation(spec)) {
                    Text(stringResource(R.string.recipe_done), textAlign = TextAlign.Center)
                }
            }
            item(key = "name") {
                // One line: the button below shrinks when the text needs more room.
                Text(
                    recipe.name,
                    Modifier.fillMaxWidth().transformedHeight(this, spec),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private fun TransformingLazyColumnScope.info(recipe: Recipe, spec: TransformationSpec) {
    val times = recipe.times()
    val servings = recipe.baseServings().takeIf { it > 0 }
    if (times.isEmpty && servings == null) return
    item(key = "info") {
        Column(
            Modifier.fillMaxWidth().padding(top = 4.dp).transformedHeight(this, spec),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            times.total?.let { Hint(stringResource(R.string.time_total, it)) }
            if (times.total == null) {
                times.prep?.let { Hint(stringResource(R.string.time_prep, it)) }
                times.cook?.let { Hint(stringResource(R.string.time_cook, it)) }
            }
            servings?.let {
                Hint(pluralStringResource(R.plurals.servings, it.roundToInt().coerceAtLeast(1), formatQuantity(it)))
            }
        }
    }
}

/** Ingredients under one heading, already as text. */
private data class IngredientGroup(val title: String?, val ingredients: List<String>)

/** The ingredients, ticked together on every page (and on the phone). */
private fun TransformingLazyColumnScope.ingredients(
    groups: List<IngredientGroup>,
    checked: Set<Int>,
    spec: TransformationSpec,
    onToggleIngredient: (Int) -> Unit,
) {
    if (groups.isEmpty()) {
        item(key = "no-ing") { Hint(stringResource(R.string.none), Modifier.fillMaxWidth()) }
        return
    }
    var index = 0
    groups.forEachIndexed { s, group ->
        group.title?.let { title ->
            item(key = "ing-s-$s", contentType = "section") {
                Text(
                    title.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxWidth().padding(start = 12.dp, top = 6.dp, bottom = 2.dp).transformedHeight(this, spec),
                )
            }
        }
        group.ingredients.forEach { ingredient ->
            val i = index++
            item(key = "ing-$i", contentType = "ingredient") {
                CheckboxButton(
                    checked = i in checked,
                    onCheckedChange = { onToggleIngredient(i) },
                    modifier = Modifier.fillMaxWidth().transformedHeight(this, spec),
                    transformation = SurfaceTransformation(spec),
                    label = { Text(ingredient, maxLines = 4) },
                )
            }
        }
    }
}

private fun TransformingLazyColumnScope.header(key: String, @StringRes text: Int, spec: TransformationSpec) {
    item(key = key) {
        ListSubHeader(Modifier.transformedHeight(this, spec), transformation = SurfaceTransformation(spec)) { Text(stringResource(text)) }
    }
}

@Composable
private fun Loading(state: WatchRecipeState, onRefresh: () -> Unit) {
    val listState = rememberTransformingLazyColumnState()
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
                if (state.error != null) {
                    Hint(stringResource(state.error), Modifier.fillMaxWidth().padding(top = 24.dp))
                } else {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(Modifier.size(32.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun Hint(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

