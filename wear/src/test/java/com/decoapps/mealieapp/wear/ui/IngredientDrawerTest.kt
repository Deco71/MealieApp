package com.decoapps.mealieapp.wear.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performRotaryScrollInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.wear.compose.material3.AppScaffold
import com.decoapps.mealieapp.shared.api.model.Recipe
import com.decoapps.mealieapp.shared.api.model.RecipeIngredient
import com.decoapps.mealieapp.shared.api.model.RecipeStep
import com.decoapps.mealieapp.shared.cooking.CookingProgress
import com.decoapps.mealieapp.wear.theme.AppTheme
import com.decoapps.mealieapp.wear.ui.recipe.RecipeContent
import com.decoapps.mealieapp.wear.ui.recipe.WatchRecipeState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The ingredients under a step open only with a push past the end, not while reading. */
@RunWith(RobolectricTestRunner::class)
// Native graphics: text must be measured for real, or a long step would look short.
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w227dp-h227dp-small-notlong-round-watch-xhdpi-keyshidden-nonav")
@OptIn(ExperimentalTestApi::class)
class IngredientDrawerTest {

    @get:Rule
    val compose = createComposeRule()

    private val longText = (1..4).joinToString(" ") { "Mescola con cura e assaggia il sugo, regolando il sale." }

    private val recipe = Recipe(
        id = "r", name = "Ragù", slug = "r",
        recipeIngredient = listOf(RecipeIngredient(display = "500 g macinato")),
        recipeInstructions = listOf(RecipeStep(text = "Soffriggi."), RecipeStep(text = longText)),
    )

    private fun show(page: Int) {
        val state = WatchRecipeState(recipe, progress = CookingProgress.start(recipe), page = page)
        compose.setContent {
            AppTheme { AppScaffold(timeText = {}) { RecipeContent(state, { null }, {}, {}, {}, {}) } }
        }
    }

    private val ingredient get() = compose.onNodeWithText("500 g macinato")

    @Test
    fun `push past a short step opens the ingredients`() {
        show(page = 1)
        ingredient.assertIsNotDisplayed()
        compose.onRoot().performTouchInput { swipeUp(startY = bottom * 0.8f, endY = top + 10f, durationMillis = 400) }
        compose.waitForIdle()
        ingredient.assertIsDisplayed()
    }

    @Test
    fun `a small push past the end is not enough`() {
        show(page = 1)
        compose.onRoot().performTouchInput { swipeUp(startY = centerY + 20f, endY = centerY - 40f, durationMillis = 300) }
        compose.waitForIdle()
        ingredient.assertIsNotDisplayed()
    }

    @Test
    fun `reading a long step to the end does not open the ingredients`() {
        show(page = 2)
        // One drag that scrolls the whole text and goes on past its end.
        compose.onRoot().performTouchInput { swipeUp(startY = bottom - 5f, endY = top + 5f, durationMillis = 300) }
        compose.waitForIdle()
        ingredient.assertIsNotDisplayed()
        // A new drag from the end is a real push.
        compose.onRoot().performTouchInput { swipeUp(startY = bottom * 0.8f, endY = top + 10f, durationMillis = 400) }
        compose.waitForIdle()
        ingredient.assertIsDisplayed()
    }

    @Test
    fun `the crown opens the ingredients of a short step`() {
        show(page = 1)
        // Short step: already at the end, so the first turn counts.
        compose.onRoot().performRotaryScrollInput {
            repeat(12) { rotateToScrollVertically(40f); advanceEventTime(30) }
        }
        compose.waitForIdle()
        ingredient.assertIsDisplayed()
    }

    @Test
    fun `the crown that scrolls to the end needs a pause before going on`() {
        show(page = 2)
        // One long, steady turn: reaches the end and keeps going.
        compose.onRoot().performRotaryScrollInput {
            repeat(60) { rotateToScrollVertically(40f); advanceEventTime(20) }
        }
        compose.waitForIdle()
        ingredient.assertIsNotDisplayed()
        // After a pause at the end, a new turn opens them.
        compose.onRoot().performRotaryScrollInput {
            advanceEventTime(500)
            repeat(12) { rotateToScrollVertically(40f); advanceEventTime(30) }
        }
        compose.waitForIdle()
        ingredient.assertIsDisplayed()
    }
}
