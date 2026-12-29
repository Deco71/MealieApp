package com.decoapps.mealieapp.mobile.ui

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performScrollToIndex
import com.decoapps.mealieapp.mobile.theme.AppTheme
import com.decoapps.mealieapp.mobile.ui.recipe.RecipeDetailActions
import com.decoapps.mealieapp.mobile.ui.recipe.RecipeDetailContent
import com.decoapps.mealieapp.mobile.ui.recipe.RecipeDetailState
import com.decoapps.mealieapp.mobile.ui.recipe.RecipeEditorContent
import com.decoapps.mealieapp.mobile.ui.recipe.RecipeEditorState
import com.decoapps.mealieapp.mobile.ui.recipe.RecipeListContent
import com.decoapps.mealieapp.mobile.ui.recipe.RecipeListState
import com.decoapps.mealieapp.shared.api.model.IngredientFood
import com.decoapps.mealieapp.shared.api.model.IngredientUnit
import com.decoapps.mealieapp.shared.api.model.OrganizerRef
import com.decoapps.mealieapp.shared.api.model.Recipe
import com.decoapps.mealieapp.shared.api.model.RecipeIngredient
import com.decoapps.mealieapp.shared.api.model.RecipeNote
import com.decoapps.mealieapp.shared.api.model.RecipeStep
import com.decoapps.mealieapp.shared.api.model.RecipeSummary
import com.decoapps.mealieapp.shared.cooking.CookingProgress
import com.decoapps.mealieapp.shared.recipe.RecipeDraft
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import androidx.compose.runtime.CompositionLocalProvider
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.test.FakeImageLoaderEngine
import coil3.ColorImage
import coil3.annotation.DelicateCoilApi
import com.decoapps.mealieapp.mobile.ui.common.LocalServerUrl
import com.decoapps.mealieapp.mobile.ui.settings.SettingsContent
import com.decoapps.mealieapp.shared.settings.WatchSettings
import org.robolectric.RuntimeEnvironment
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Recipe screens with sample data. Record with: ./gradlew :mobile:testDebugUnitTest -Proborazzi.record */
@OptIn(DelicateCoilApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class RecipeScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    private val gram = IngredientUnit(name = "gram", abbreviation = "g", useAbbreviation = true)

    private fun ing(quantity: Double?, unit: IngredientUnit?, food: String, note: String = "", title: String? = null, display: String) =
        RecipeIngredient(quantity, unit, IngredientFood(name = food), note, display, title)

    private val recipe = Recipe(
        id = "l", name = "Lasagne alla bolognese", slug = "lasagne-alla-bolognese",
        description = "La ricetta della domenica, con **ragù** cotto a lungo e besciamella fatta in casa.",
        recipeServings = 6.0, totalTimeSeconds = 4 * 3600, prepTimeSeconds = 3600, performTimeSeconds = 3 * 3600,
        rating = 4.5,
        recipeCategory = listOf(OrganizerRef(name = "Primi")), tags = listOf(OrganizerRef(name = "Domenica"), OrganizerRef(name = "Al forno")),
        recipeIngredient = listOf(
            ing(500.0, gram, "macinato di manzo", title = "Ragù", display = "500 g macinato di manzo"),
            ing(700.0, gram, "passata di pomodoro", display = "700 g passata di pomodoro"),
            ing(1.0, null, "cipolla", note = "tritata", display = "1 cipolla tritata"),
            ing(1.0, IngredientUnit(name = "litro", abbreviation = "l", useAbbreviation = true), "latte", title = "Besciamella", display = "1 l latte"),
            ing(80.0, gram, "burro", display = "80 g burro"),
            ing(null, null, "noce moscata", note = "q.b.", display = "noce moscata q.b."),
        ),
        recipeInstructions = listOf(
            RecipeStep(text = "Soffriggi la cipolla nell'olio, aggiungi la carne e falla rosolare bene."),
            RecipeStep(text = "Unisci la passata e cuoci a fuoco basso per almeno **due ore**."),
            RecipeStep(title = "Montaggio", text = "Alterna sfoglia, ragù e besciamella per sei strati."),
            RecipeStep(text = "Inforna a 180 °C per 40 minuti."),
        ),
        notes = listOf(RecipeNote("Consiglio", "Il giorno dopo è ancora più buona.")),
    )

    private val actions = object : RecipeDetailActions {
        override fun back() = Unit
        override fun edit() = Unit
        override fun refresh() = Unit
        override fun changeServings(up: Boolean) = Unit
        override fun resetScale() = Unit
        override fun toggleIngredient(index: Int) = Unit
        override fun toggleStep(index: Int) = Unit
        override fun markMade() = Unit
        override fun shoppingList() = Unit
        override fun delete() = Unit
        override fun sendToWatch() = Unit
        override fun resetProgress() = Unit
        override fun imageUrl(recipe: Recipe): String? = null
    }

    private fun shot(
        name: String,
        dark: Boolean = false,
        scrollTo: Int? = null,
        swipeTableLeft: Boolean = false,
        content: @Composable () -> Unit,
    ) {
        // Every image is a plain orange picture, 16:9.
        val engine = FakeImageLoaderEngine.Builder().default(ColorImage(0xFFE58325.toInt(), width = 1600, height = 900)).build()
        SingletonImageLoader.setUnsafe(ImageLoader.Builder(RuntimeEnvironment.getApplication()).components { add(engine) }.build())
        compose.setContent {
            CompositionLocalProvider(LocalServerUrl provides "https://mealie.test") { AppTheme(darkTheme = dark) { content() } }
        }
        scrollTo?.let { compose.onNode(hasScrollToIndexAction()).performScrollToIndex(it) }
        if (swipeTableLeft) {
            // A finger drag across the table, right to left: about half of it.
            compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.HorizontalScrollAxisRange))[2].performTouchInput {
                down(Offset(right - 40f, centerY))
                repeat(12) { moveBy(Offset(-50f, 0f)) }
                up()
            }
            compose.waitForIdle()
        }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    private val summaries = listOf(
        RecipeSummary("l", "Lasagne alla bolognese", "l", "La ricetta della domenica.", totalTimeSeconds = 14400, rating = 4.5),
        RecipeSummary("r", "Risotto ai funghi porcini", "r", "Cremoso, con porcini secchi e brodo vegetale.", totalTimeSeconds = 2700, rating = 4.0),
        RecipeSummary("p", "Pancake allo sciroppo d'acero", "p", "Soffici e dorati.", totalTime = "20 min"),
        RecipeSummary("b", "Biscotti con gocce di cioccolato", "b", "Per la merenda di tutta la settimana.", rating = 5.0),
    )

    @Composable
    private fun List(query: String = "") = RecipeListContent(
        state = RecipeListState(query = query, recipes = summaries),
        snackbar = SnackbarHostState(), imageUrl = { null }, onQuery = {}, onSort = {}, onRefresh = {},
        onLoadMore = {}, onOpen = {}, onImport = {}, onCreate = {}, onLogout = {},
    )

    @Test fun recipeList() = shot("recipe-list") { List() }

    @Test fun recipeDetail() = shot("recipe-detail") {
        RecipeDetailContent(RecipeDetailState("l", recipe, progress = CookingProgress.start(recipe).toggleIngredient(0), watchAvailable = true), actions, SnackbarHostState())
    }

    @Test fun recipeDetailScaledDark() = shot("recipe-detail-steps-dark", dark = true, scrollTo = 11) {
        RecipeDetailContent(RecipeDetailState("l", recipe, scale = 4.0 / 6, progress = CookingProgress.start(recipe).toggleStep(0)), actions, SnackbarHostState())
    }

    private val markdownRecipe = Recipe(
        id = "m", name = "Lasagne alla bolognese", slug = "m",
        recipeInstructions = listOf(RecipeStep(title = "Besciamella", text = "Prepara la besciamella:\n\n1. Sciogli **50 g di burro**\n2. Aggiungi la farina e mescola\n3. Versa il latte *a filo*\n\n<img src=\"https://mealie.test/api/media/recipes/l/assets/besciamella.jpg\">\n\n> Non smettere mai di mescolare, o si formano ~~grumi~~ i grumi.\n\n| Strato | Ragù | Besciamella |\n|---|---|---|\n| 1–5 | 2 mestoli | 1 mestolo |\n| 6 | 3 mestoli | tutto il resto |")),
    )

    @Test fun recipeMarkdown() = shot("recipe-markdown", scrollTo = 2) {
        RecipeDetailContent(RecipeDetailState("m", markdownRecipe, progress = CookingProgress.start(markdownRecipe)), actions, SnackbarHostState())
    }

    private val bigTableRecipe = Recipe(
        id = "p", name = "Impasti per pizza", slug = "p",
        recipeInstructions = listOf(RecipeStep(text = "Scegli l'impasto:\n\n| Impasto | Farina | Acqua | Sale | Lievito | Riposo | Forno |\n|---|---|---|---|---|---|---|\n| Napoletana | 1000 g tipo 00 | 650 ml | 28 g | 3 g fresco | 24 h in frigo | 450 °C, 90 s |\n| In teglia | 1000 g tipo 1 | 800 ml | 25 g | 5 g fresco | 48 h | 250 °C, 15 min |\n| Romana | 1000 g tipo 0 | 600 ml | 22 g | 4 g secco | 8 h | 300 °C, 4 min |\n| Integrale | 600 g integrale + 400 g tipo 1 | 750 ml | 25 g | 6 g fresco | 12 h | 280 °C, 8 min |\n| Senza glutine | 1000 g mix | 900 ml | 20 g | 10 g fresco | 4 h | 230 °C, 18 min |\n| Pinsa | 800 g grano + 200 g riso | 780 ml | 24 g | 4 g fresco | 72 h | 260 °C, 12 min |")),
    )

    @Test fun recipeBigTable() = shot("recipe-big-table", scrollTo = 2) {
        RecipeDetailContent(RecipeDetailState("p", bigTableRecipe, progress = CookingProgress.start(bigTableRecipe)), actions, SnackbarHostState())
    }

    @Test fun recipeBigTableScrolled() = shot("recipe-big-table-scrolled", swipeTableLeft = true) {
        RecipeDetailContent(RecipeDetailState("p", bigTableRecipe, progress = CookingProgress.start(bigTableRecipe)), actions, SnackbarHostState())
    }

    @Test fun settings() = shot("settings") { SettingsContent(WatchSettings(stepImages = true), {}, {}, {}) }

    @Test fun recipeEditor() = shot("recipe-editor", scrollTo = 3) {
        RecipeEditorContent(RecipeEditorState("l", loading = false, draft = RecipeDraft.from(recipeJson())), {}, { _, _ -> }, {}, {}, {})
    }

    // No shot of the import dialog: a text field inside a dialog window never gets idle under Robolectric.

    private fun recipeJson(): JsonObject {
        val json = Json { encodeDefaults = true }
        return json.encodeToJsonElement(Recipe.serializer(), recipe).jsonObject
    }
}
