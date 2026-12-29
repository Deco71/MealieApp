package com.decoapps.mealieapp.wear.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.wear.compose.material3.AppScaffold
import com.decoapps.mealieapp.shared.api.model.Recipe
import com.decoapps.mealieapp.shared.api.model.RecipeIngredient
import com.decoapps.mealieapp.shared.api.model.RecipeStep
import com.decoapps.mealieapp.shared.cooking.CookingProgress
import com.decoapps.mealieapp.wear.theme.AppTheme
import com.decoapps.mealieapp.wear.ui.recipe.RecipeContent
import com.decoapps.mealieapp.wear.ui.recipe.WatchRecipeState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Back to the home: on a recipe's first page with a swipe right from anywhere, on its last with a button. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w227dp-h227dp-small-notlong-round-watch-xhdpi-keyshidden-nonav")
class RecipeSwipeBackTest {

    @get:Rule
    val compose = createComposeRule()

    private val recipe = Recipe(
        id = "r", name = "Ragù", slug = "r",
        recipeIngredient = List(8) { RecipeIngredient(display = "Ingrediente $it") },
        recipeInstructions = listOf(RecipeStep(text = "Soffriggi."), RecipeStep(text = "Cuoci.")),
    )

    private var backs = 0
    private var page = -1

    private fun show(startPage: Int) {
        val state = WatchRecipeState(recipe, progress = CookingProgress.start(recipe), page = startPage)
        compose.setContent {
            AppTheme {
                AppScaffold(timeText = {}) {
                    RecipeContent(state, { null }, {}, {}, onPageShown = { page = it }, onBack = { backs++ })
                }
            }
        }
        compose.waitForIdle()
    }

    /** A drag between two points given as fractions of the screen. */
    private fun drag(from: Offset, to: Offset, millis: Long = 300) {
        compose.onRoot().performTouchInput {
            swipe(Offset(width * from.x, height * from.y), Offset(width * to.x, height * to.y), millis)
        }
        compose.waitForIdle()
    }

    @Test
    fun `swipe right from the middle goes back once`() {
        show(0)
        drag(Offset(0.45f, 0.5f), Offset(0.9f, 0.5f))
        assertEquals(1, backs)
    }

    @Test
    fun `a slightly slanted, short flick goes back too`() {
        show(0)
        drag(Offset(0.3f, 0.5f), Offset(0.55f, 0.6f), millis = 100)
        assertEquals(1, backs)
    }

    @Test
    fun `a small slow drag does not`() {
        show(0)
        drag(Offset(0.4f, 0.5f), Offset(0.55f, 0.5f), millis = 1000)
        assertEquals(0, backs)
        assertEquals(0, page)
    }

    @Test
    fun `swipe left still opens the first step`() {
        show(0)
        drag(Offset(0.8f, 0.5f), Offset(0.2f, 0.5f))
        assertEquals(0, backs)
        assertEquals(1, page)
    }

    @Test
    fun `scrolling the ingredients does not go back`() {
        show(0)
        drag(Offset(0.5f, 0.8f), Offset(0.6f, 0.2f))
        assertEquals(0, backs)
        assertEquals(0, page)
    }

    @Test
    fun `on a step, swipe right only returns to the page before`() {
        show(1)
        drag(Offset(0.3f, 0.5f), Offset(0.9f, 0.5f))
        assertEquals(0, backs)
        assertEquals(0, page)
    }

    @Test
    fun `when the recipe is done, a button goes home`() {
        show(3)
        compose.onNodeWithContentDescription("Back to the home screen").performClick()
        assertEquals(1, backs)
    }
}
