package com.decoapps.mealieapp.wear.ui

import android.content.pm.PackageManager
import android.os.SystemClock
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.navigation.NavHostController
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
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
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Swipes back from a recipe inside the real navigation, which handles the
 * gesture differently on Wear OS 5.1 (API 35) and 6 (API 36).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35, 36], qualifiers = "w227dp-h227dp-small-notlong-round-watch-xhdpi-keyshidden-nonav")
class RecipeSwipeBackNavigationTest {

    /** The window treats swipes as a watch does (Wear OS 6 takes "back" there), so before it is created. */
    @get:Rule(order = 0)
    val watch = object : ExternalResource() {
        override fun before() {
            shadowOf(RuntimeEnvironment.getApplication().packageManager).setSystemFeature(PackageManager.FEATURE_WATCH, true)
        }
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val recipe = Recipe(
        id = "r", name = "Ragù", slug = "r",
        recipeIngredient = List(12) { RecipeIngredient(display = "Ingrediente $it") },
        recipeInstructions = listOf(RecipeStep(text = "Soffriggi."), RecipeStep(text = "Cuoci.")),
    )

    @Test
    fun `every plausible swipe right returns to the plan`() {
        lateinit var nav: NavHostController
        compose.setContent {
            AppTheme {
                AppScaffold(timeText = {}) {
                    nav = rememberSwipeDismissableNavController()
                    SwipeDismissableNavHost(nav, PLAN) {
                        composable(PLAN) { Box(Modifier.fillMaxSize()) }
                        composable(RECIPE) {
                            RecipeContent(
                                WatchRecipeState(recipe, progress = CookingProgress.start(recipe)), { null }, {}, {}, {}, {},
                                onBack = { nav.popBackStack(RECIPE, inclusive = true) },
                            )
                        }
                    }
                }
            }
        }
        val lost = mutableListOf<String>()
        for (slant in listOf(0f, 0.5f, 0.9f, 1.3f)) {
            for (start in listOf(0.02f, 0.1f, 0.2f, 0.4f)) {
                // Few moves on purpose at 16 ms: what a flick looks like when frames are dropped.
                for (millis in listOf(16, 80, 250, 500)) {
                    compose.runOnIdle { if (nav.currentDestination?.route == PLAN) nav.navigate(RECIPE) }
                    compose.waitForIdle()
                    arc(start, slant, millis / 16)
                    if (nav.currentDestination?.route != PLAN) lost += "start=$start slant=$slant millis=$millis"
                }
            }
        }
        assertEquals("lost swipes", emptyList<String>(), lost)
    }

    /** Half a screen to the right, bending down like a thumb does. */
    private fun arc(start: Float, slant: Float, steps: Int) {
        // Through the window, not straight to Compose: that is where the system can take the swipe.
        val window = compose.activity.window.decorView
        val from = Offset(window.width * start, window.height * 0.5f)
        val dx = window.width * 0.5f
        val downAt = SystemClock.uptimeMillis()
        fun send(action: Int, at: Offset, after: Long) = compose.runOnUiThread {
            val event = MotionEvent.obtain(downAt, downAt + after, action, at.x, at.y, 0)
            window.dispatchTouchEvent(event)
            event.recycle()
        }
        send(MotionEvent.ACTION_DOWN, from, 0)
        var last = from
        repeat(steps) { i ->
            val t = (i + 1f) / steps
            last = from + Offset(dx * t, dx * slant * t * (1 - t * 0.6f))
            send(MotionEvent.ACTION_MOVE, last, 16L * (i + 1))
        }
        send(MotionEvent.ACTION_UP, last, 16L * steps + 1)
        compose.waitForIdle()
    }

    private companion object {
        const val PLAN = "plan"
        const val RECIPE = "recipe"
    }
}
