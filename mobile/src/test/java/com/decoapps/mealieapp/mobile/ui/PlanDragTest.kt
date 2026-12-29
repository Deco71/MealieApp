package com.decoapps.mealieapp.mobile.ui

import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.decoapps.mealieapp.mobile.theme.AppTheme
import com.decoapps.mealieapp.mobile.ui.mealplan.DayActions
import com.decoapps.mealieapp.mobile.ui.mealplan.MealActions
import com.decoapps.mealieapp.mobile.ui.mealplan.MealPlannerContent
import com.decoapps.mealieapp.mobile.ui.mealplan.MealPlannerState
import com.decoapps.mealieapp.mobile.ui.mealplan.PlanSlot
import com.decoapps.mealieapp.mobile.ui.mealplan.ShoppingTarget
import com.decoapps.mealieapp.shared.api.model.MealPlanEntry
import com.decoapps.mealieapp.shared.api.model.PlanEntryType
import com.decoapps.mealieapp.shared.api.model.RecipeSummary
import com.decoapps.mealieapp.shared.plan.buildPlanLayout
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class PlanDragTest {

    @get:Rule
    val compose = createComposeRule()

    private val monday = LocalDate(2026, 12, 21)
    private val sunday = LocalDate(2026, 12, 27)
    private val entries = listOf(
        MealPlanEntry(1, monday, title = "Pizza"),
        MealPlanEntry(2, LocalDate(2026, 12, 22), title = "Soup"),
        MealPlanEntry(3, monday, endDate = sunday, title = "Cookies"),
    )

    private val moves = mutableListOf<Pair<Int, PlanSlot>>()
    private val opened = mutableListOf<Int>()

    private val actions = object : MealActions, DayActions {
        override fun open(entry: MealPlanEntry) { opened += entry.id }
        override fun edit(entry: MealPlanEntry) = Unit
        override fun delete(entry: MealPlanEntry) = Unit
        override fun changeServings(entry: MealPlanEntry, up: Boolean) = Unit
        override fun cookedToday(entry: MealPlanEntry) = Unit
        override fun replaceWithRandom(entry: MealPlanEntry) = Unit
        override fun move(entry: MealPlanEntry, up: Boolean) = Unit
        override fun canMove(entry: MealPlanEntry, up: Boolean) = false
        override fun moveTo(entry: MealPlanEntry, slot: PlanSlot) { moves += entry.id to slot }
        override fun add(date: LocalDate, wholeWeek: Boolean) = Unit
        override fun random(date: LocalDate, endDate: LocalDate?, type: PlanEntryType) = Unit
        override fun toShoppingList(target: ShoppingTarget) = Unit
        override fun imageUrl(recipe: RecipeSummary): String? = null
    }

    @Before
    fun show() = compose.setContent {
        AppTheme {
            MealPlannerContent(
                state = MealPlannerState(monday, sunday, monday, entries = entries, layout = buildPlanLayout(entries, monday, sunday)),
                actions = actions, snackbar = SnackbarHostState(),
                onShiftRange = {}, onSetRange = { _, _ -> }, onShowWeeks = {}, onToggleEdit = {}, onRefresh = {}, onLogout = {},
            )
        }
    }

    /** Where a text is, in pixels from the top left of the screen. */
    private fun place(text: String): Offset {
        val bounds = compose.onNodeWithText(text).getUnclippedBoundsInRoot()
        return with(compose.density) { Offset(((bounds.left + bounds.right) / 2).toPx(), ((bounds.top + bounds.bottom) / 2).toPx()) }
    }

    private fun touch(block: TouchInjectionScope.() -> Unit) = compose.onRoot().performTouchInput(block)

    private fun hold(at: Offset) {
        touch { down(at); advanceEventTime(600) }
        compose.mainClock.advanceTimeBy(600)
    }

    @Test
    fun `a meal dropped on another day moves there`() {
        val from = place("Pizza")
        val to = place("Tuesday, December 22")
        hold(from)
        touch { moveTo((from + to) / 2f) }
        touch { moveTo(to) }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/planner-drag.png")
        touch { up() }
        assertEquals(listOf(1 to PlanSlot(LocalDate(2026, 12, 22))), moves)
        assertTrue(opened.isEmpty())
    }

    @Test
    fun `a meal of the whole week can go on a day and back`() {
        val week = place("Cookies")
        val day = place("Pizza")
        hold(week)
        touch { moveTo(day); up() }
        hold(day)
        touch { moveTo(week); up() }
        assertEquals(listOf(3 to PlanSlot(monday), 1 to PlanSlot(monday, sunday)), moves)
    }

    @Test
    fun `at the edge the list scrolls to the days below`() {
        val from = place("Pizza")
        hold(from)
        val bottom = with(compose.density) { Offset(from.x, 880.dp.toPx()) }
        touch { moveTo(bottom) }
        compose.mainClock.advanceTimeBy(3_000)
        touch { up() }
        assertEquals(listOf(1 to PlanSlot(sunday)), moves)
    }

    @Test
    fun `held and let go in place nothing happens, and a tap still opens`() {
        val pizza = place("Pizza")
        hold(pizza)
        touch { up() }
        assertTrue(moves.isEmpty())
        assertTrue(opened.isEmpty())
        touch { down(pizza); up() }
        assertEquals(listOf(1), opened)
    }

    @Test
    fun `without holding, the same movement scrolls`() {
        val soup = place("Soup")
        touch { down(soup); moveBy(Offset(0f, -400f)); up() }
        assertTrue(moves.isEmpty())
        assertTrue(opened.isEmpty())
    }
}
