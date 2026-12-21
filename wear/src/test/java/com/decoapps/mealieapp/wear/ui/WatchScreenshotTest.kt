package com.decoapps.mealieapp.wear.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToIndex
import androidx.wear.compose.material3.AppScaffold
import com.decoapps.mealieapp.shared.api.model.MealPlanEntry
import com.decoapps.mealieapp.shared.api.model.PlanEntryType
import com.decoapps.mealieapp.shared.api.model.RecipeSummary
import com.decoapps.mealieapp.wear.R
import com.decoapps.mealieapp.wear.theme.AppTheme
import com.decoapps.mealieapp.wear.ui.mealplan.MealPlanContent
import com.decoapps.mealieapp.wear.ui.mealplan.MealPlanState
import com.decoapps.mealieapp.wear.ui.mealplan.buildWatchPlan
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.datetime.LocalDate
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
    fun loading() = capture("watch-loading", MealPlanState(today, loading = true))

    @Test
    @Config(qualifiers = "it-$LARGE_ROUND")
    fun notSignedIn() = capture("watch-error-it", MealPlanState(today, error = R.string.error_not_signed_in))

    @Test
    fun staleDataWithError() = capture(
        "watch-stale",
        MealPlanState(today, buildWatchPlan(entries.take(2), today), error = R.string.error_no_phone),
    )
}

private const val LARGE_ROUND = "w227dp-h227dp-small-notlong-round-watch-xhdpi-keyshidden-nonav"
private const val SMALL_ROUND = "w192dp-h192dp-small-notlong-round-watch-xhdpi-keyshidden-nonav"
