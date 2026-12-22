package com.decoapps.mealieapp.mobile.ui

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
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
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Recipe screens with sample data. Record with: ./gradlew :mobile:testDebugUnitTest -Proborazzi.record */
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

    private fun shot(name: String, dark: Boolean = false, scrollTo: Int? = null, content: @Composable () -> Unit) {
        compose.setContent { AppTheme(darkTheme = dark) { content() } }
        scrollTo?.let { compose.onNode(hasScrollToIndexAction()).performScrollToIndex(it) }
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

    @Test fun recipeEditor() = shot("recipe-editor", scrollTo = 3) {
        RecipeEditorContent(RecipeEditorState("l", loading = false, draft = RecipeDraft.from(recipeJson())), {}, { _, _ -> }, {}, {}, {})
    }

    // No shot of the import dialog: a text field inside a dialog window never gets idle under Robolectric.

    private fun recipeJson(): JsonObject {
        val json = Json { encodeDefaults = true }
        return json.encodeToJsonElement(Recipe.serializer(), recipe).jsonObject
    }
}
