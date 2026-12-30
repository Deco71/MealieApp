package com.decoapps.mealieapp.wear.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToIndex
import androidx.wear.compose.material3.AppScaffold
import com.decoapps.mealieapp.shared.api.model.MealPlanEntry
import com.decoapps.mealieapp.shared.api.model.PlanEntryType
import com.decoapps.mealieapp.shared.api.model.Recipe
import com.decoapps.mealieapp.shared.api.model.RecipeIngredient
import com.decoapps.mealieapp.shared.api.model.RecipeNote
import com.decoapps.mealieapp.shared.api.model.RecipeStep
import com.decoapps.mealieapp.shared.api.model.RecipeSummary
import com.decoapps.mealieapp.shared.cooking.CookingProgress
import com.decoapps.mealieapp.wear.ui.recipe.RecipeContent
import com.decoapps.mealieapp.wear.ui.recipe.WatchRecipeState
import com.decoapps.mealieapp.wear.R
import com.decoapps.mealieapp.wear.theme.AppTheme
import com.decoapps.mealieapp.wear.ui.mealplan.MealPlanContent
import com.decoapps.mealieapp.wear.ui.mealplan.MealPlanState
import com.decoapps.mealieapp.wear.ui.mealplan.buildWatchPlan
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.datetime.LocalDate
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.ColorImage
import coil3.annotation.DelicateCoilApi
import coil3.test.FakeImageLoaderEngine
import org.robolectric.RuntimeEnvironment
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders the watch screens on the JVM. Images are null here, so the meal icon shows.
 * Record with: ./gradlew :wear:testDebugUnitTest -Proborazzi.record
 * (PNGs in wear/build/outputs/roborazzi/).
 */
@OptIn(DelicateCoilApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = LARGE_ROUND)
class WatchScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    private val today = LocalDate(2026, 12, 21)

    private fun recipe(id: String, name: String) = RecipeSummary(id = id, name = name, slug = id)

    private val entries = listOf(
        MealPlanEntry(1, today, entryType = PlanEntryType.BREAKFAST, recipeId = "p", recipe = recipe("p", "Pancake allo sciroppo d'acero")),
        MealPlanEntry(2, today, entryType = PlanEntryType.DINNER, recipeId = "l", recipe = recipe("l", "Lasagne alla bolognese")),
        MealPlanEntry(3, today, entryType = PlanEntryType.SIDE, title = "Insalata dell'orto"),
        MealPlanEntry(4, LocalDate(2026, 12, 22), entryType = PlanEntryType.DINNER, recipeId = "r", recipe = recipe("r", "Risotto ai funghi porcini")),
        MealPlanEntry(5, LocalDate(2026, 12, 24), entryType = PlanEntryType.DINNER, recipeId = "b", recipe = recipe("b", "Baccalà alla vicentina")),
        MealPlanEntry(
            6, today, endDate = LocalDate(2026, 12, 27), entryType = PlanEntryType.SNACK,
            recipeId = "c", recipe = recipe("c", "Biscotti con gocce di cioccolato"),
        ),
    )

    private fun capture(name: String, state: MealPlanState, scrollTo: Int? = null) {
        compose.setContent {
            Screen { MealPlanContent(state, imageUrl = { null }, onRefresh = {}, onOpenEntry = {}) }
        }
        scrollTo?.let { compose.onNode(hasScrollToIndexAction()).performScrollToIndex(it) }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    @Composable
    private fun Screen(content: @Composable () -> Unit) {
        // No AppScaffold time text: the clock would change every screenshot.
        AppTheme { AppScaffold(timeText = {}) { content() } }
    }

    @Test
    fun mealPlan() = capture("watch-meal-plan", MealPlanState(today, buildWatchPlan(entries, today)))

    @Test
    @Config(qualifiers = "it-$SMALL_ROUND")
    fun mealPlanSmallItalian() = capture("watch-meal-plan-small-it", MealPlanState(today, buildWatchPlan(entries, today)))

    @Test
    fun mealPlanToday() = capture("watch-meal-plan-today", MealPlanState(today, buildWatchPlan(entries, today)), scrollTo = 5)

    @Test
    fun mealPlanEnd() = capture("watch-meal-plan-end", MealPlanState(today, buildWatchPlan(entries, today)), scrollTo = 10)

    @Test
    fun mealPlanNextWeek() {
        val friday = LocalDate(2026, 12, 25)
        val next = MealPlanEntry(7, LocalDate(2026, 12, 28), endDate = LocalDate(2027, 1, 3), entryType = PlanEntryType.SIDE, title = "Lenticchie")
        capture("watch-meal-plan-next-week", MealPlanState(friday, buildWatchPlan(entries.takeLast(1) + next, friday)), scrollTo = 5)
    }

    @Test
    fun loading() = capture("watch-loading", MealPlanState(today, loading = true))

    @Test
    @Config(qualifiers = "it-$LARGE_ROUND")
    fun notSignedIn() = capture("watch-error-it", MealPlanState(today, error = R.string.error_not_signed_in))

    @Test
    fun staleDataWithError() = capture(
        "watch-stale",
        MealPlanState(today, buildWatchPlan(entries.take(2), today), error = R.string.error_no_phone),
    )

    private val recipe = Recipe(
        id = "l", name = "Lasagne alla bolognese", slug = "lasagne", recipeServings = 6.0, totalTimeSeconds = 4 * 3600,
        recipeIngredient = listOf(
            RecipeIngredient(500.0, title = "Ragù", display = "500 g macinato di manzo"),
            RecipeIngredient(700.0, display = "700 g passata di pomodoro"),
            RecipeIngredient(1.0, display = "1 cipolla tritata"),
            RecipeIngredient(1.0, title = "Besciamella", display = "1 l latte"),
        ),
        recipeInstructions = listOf(
            RecipeStep(text = "Soffriggi la cipolla nell'olio, aggiungi la carne e falla rosolare bene."),
            RecipeStep(text = "Unisci la passata e cuoci a fuoco basso per almeno **due ore**."),
        ),
        notes = listOf(RecipeNote("Consiglio", "Il giorno dopo è ancora più buona.")),
    )

    private fun captureRecipe(
        name: String,
        state: WatchRecipeState,
        scrollTo: Int? = null,
        openOn: Int? = null,
        stepImages: Boolean = false,
        toEnd: Boolean = false,
    ) {
        val engine = FakeImageLoaderEngine.Builder().default(ColorImage(0xFFE58325.toInt(), width = 1600, height = 900)).build()
        SingletonImageLoader.setUnsafe(ImageLoader.Builder(RuntimeEnvironment.getApplication()).components { add(engine) }.build())
        compose.setContent {
            Screen {
                RecipeContent(
                    state, imageUrl = { null }, onRefresh = {}, onToggleIngredient = {}, onPageShown = {},
                    stepImageUrl = if (stepImages) { url -> "https://mealie.relay$url" } else null,
                    ingredientsOpenOn = openOn,
                )
            }
        }
        // The first scrollable node is the pager; the page's list comes after it.
        scrollTo?.let { compose.onAllNodes(hasScrollToIndexAction())[1].performScrollToIndex(it) }
        if (toEnd) {
            repeat(6) {
                compose.onRoot().performTouchInput { swipeUp(durationMillis = 200) }
                compose.waitForIdle()
            }
        }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    /** The last line of the ingredients page, where the round screen is narrowest. */
    @Test
    @Config(qualifiers = "it-$LARGE_ROUND")
    fun recipeIngredientsEnd() = captureRecipe("watch-recipe-ingredients-end-it", WatchRecipeState(recipe, progress = progress), toEnd = true)

    @Test
    @Config(qualifiers = "it-$SMALL_ROUND")
    fun recipeIngredientsEndSmall() = captureRecipe("watch-recipe-ingredients-end-small-it", WatchRecipeState(recipe, progress = progress), toEnd = true)

    private val progress = CookingProgress.start(recipe).toggleIngredient(0)

    private val markdownRecipe = recipe.copy(
        recipeInstructions = listOf(RecipeStep(title = "Besciamella", text = "Prepara la besciamella:\n\n1. Sciogli **50 g di burro**\n2. Aggiungi la farina e mescola\n3. Versa il latte *a filo*\n\n<img src=\"/api/media/recipes/l/assets/besciamella.jpg\">\n\n> Non smettere mai di mescolare, o si formano ~~grumi~~ i grumi.\n\n| Strato | Ragù | Besciamella |\n|---|---|---|\n| 1–5 | 2 mestoli | 1 mestolo |\n| 6 | 3 mestoli | tutto il resto |")),
    )

    @Test
    @Config(qualifiers = "it-$LARGE_ROUND")
    fun recipeMarkdown() = captureRecipe("watch-recipe-markdown-it", WatchRecipeState(markdownRecipe, page = 1))

    @Test
    @Config(qualifiers = "it-$LARGE_ROUND")
    fun recipeMarkdownTable() = captureRecipe("watch-recipe-markdown-table-it", WatchRecipeState(markdownRecipe, page = 1), scrollTo = 5)

    private val bigTableRecipe = recipe.copy(recipeInstructions = listOf(RecipeStep(text = "Scegli l'impasto:\n\n| Impasto | Farina | Acqua | Sale | Lievito | Riposo | Forno |\n|---|---|---|---|---|---|---|\n| Napoletana | 1000 g tipo 00 | 650 ml | 28 g | 3 g fresco | 24 h in frigo | 450 °C, 90 s |\n| In teglia | 1000 g tipo 1 | 800 ml | 25 g | 5 g fresco | 48 h | 250 °C, 15 min |\n| Romana | 1000 g tipo 0 | 600 ml | 22 g | 4 g secco | 8 h | 300 °C, 4 min |\n| Integrale | 600 g integrale + 400 g tipo 1 | 750 ml | 25 g | 6 g fresco | 12 h | 280 °C, 8 min |\n| Senza glutine | 1000 g mix | 900 ml | 20 g | 10 g fresco | 4 h | 230 °C, 18 min |\n| Pinsa | 800 g grano + 200 g riso | 780 ml | 24 g | 4 g fresco | 72 h | 260 °C, 12 min |")))

    @Test
    @Config(qualifiers = "it-$LARGE_ROUND")
    fun recipeBigTable() = captureRecipe("watch-recipe-big-table-it", WatchRecipeState(bigTableRecipe, page = 1), scrollTo = 2)

    @Test
    @Config(qualifiers = "it-$LARGE_ROUND")
    fun recipeMarkdownImages() = captureRecipe(
        "watch-recipe-markdown-images-it", WatchRecipeState(markdownRecipe, page = 1), scrollTo = 3, stepImages = true,
    )

    @Test
    fun recipe() = captureRecipe("watch-recipe", WatchRecipeState(recipe, progress = progress))

    @Test
    @Config(qualifiers = "it-$LARGE_ROUND")
    fun recipeIngredients() = captureRecipe("watch-recipe-ingredients-it", WatchRecipeState(recipe, progress = progress), scrollTo = 5)

    @Test
    @Config(qualifiers = "it-$SMALL_ROUND")
    fun recipeDoneSmall() = captureRecipe("watch-recipe-done-small-it", WatchRecipeState(recipe, progress = progress, page = 3))

    @Test
    @Config(qualifiers = "it-$LARGE_ROUND")
    fun recipeStep() = captureRecipe("watch-recipe-step-it", WatchRecipeState(recipe, progress = progress, page = 2))

    @Test
    fun recipeStepIngredients() = captureRecipe("watch-recipe-step-ingredients", WatchRecipeState(recipe, progress = progress, page = 1), openOn = 1)

    @Test
    fun recipeDone() = captureRecipe("watch-recipe-done", WatchRecipeState(recipe, progress = progress, page = 3))
}

private const val LARGE_ROUND = "w227dp-h227dp-small-notlong-round-watch-xhdpi-keyshidden-nonav"
private const val SMALL_ROUND = "w192dp-h192dp-small-notlong-round-watch-xhdpi-keyshidden-nonav"
