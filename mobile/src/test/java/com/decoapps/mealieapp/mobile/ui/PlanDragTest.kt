package com.decoapps.mealieapp.mobile.ui

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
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
import com.decoapps.mealieapp.mobile.ui.mealplan.PlanDrop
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
    private var entries by mutableStateOf(listOf(
        MealPlanEntry(1, monday, title = "Pizza"),
        MealPlanEntry(2, LocalDate(2026, 12, 22), title = "Soup"),
        MealPlanEntry(3, monday, endDate = sunday, title = "Cookies"),
    ))

    /** Monday with a lunch and two dinners. */
    private fun lunchAndTwoDinners() {
        entries = listOf(
            MealPlanEntry(1, monday, entryType = PlanEntryType.LUNCH, title = "Pasta"),
            MealPlanEntry(2, monday, title = "Pizza"),
            MealPlanEntry(3, monday, title = "Soup"),
        )
        compose.waitForIdle()
    }

    private val moves = mutableListOf<Pair<Int, PlanDrop>>()
    private val opened = mutableListOf<Int>()

    private val actions = object : MealActions, DayActions {
        override fun open(entry: MealPlanEntry) { opened += entry.id }
        override fun edit(entry: MealPlanEntry) = Unit
        override fun delete(entry: MealPlanEntry) = Unit
        override fun changeServings(entry: MealPlanEntry, up: Boolean) = Unit
        override fun replaceWithRandom(entry: MealPlanEntry) = Unit
        override fun place(entry: MealPlanEntry, drop: PlanDrop) { moves += entry.id to drop }
        override fun add(date: LocalDate, wholeWeek: Boolean) = Unit
        override fun addAnyTime() = Unit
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
                onShiftRange = {}, onSetRange = { _, _ -> }, onRefresh = {}, onLogout = {},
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
        assertEquals(listOf(1 to PlanDrop(PlanSlot(LocalDate(2026, 12, 22)), PlanEntryType.DINNER, 0)), moves)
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
        assertEquals(listOf(3, 1), moves.map { it.first })
        assertEquals(listOf(PlanSlot(monday), PlanSlot(monday, sunday)), moves.map { it.second.slot })
    }

    @Test
    fun `at the edge the list scrolls to the days below`() {
        val from = place("Pizza")
        hold(from)
        val bottom = with(compose.density) { Offset(from.x, 880.dp.toPx()) }
        touch { moveTo(bottom) }
        compose.mainClock.advanceTimeBy(3_000)
        touch { up() }
        assertEquals(listOf(1 to PlanDrop(PlanSlot(sunday), PlanEntryType.DINNER, 0)), moves)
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

    @Test
    fun `within its meal type a meal takes the place where it is dropped`() {
        lunchAndTwoDinners()
        val pizza = place("Pizza")
        val soup = place("Soup")
        hold(pizza)
        touch { moveTo(soup) }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/planner-reorder.png")
        touch { up() }
        hold(soup)
        touch { moveTo(pizza); up() }
        assertEquals(listOf(2 to PlanDrop(PlanSlot(monday), PlanEntryType.DINNER, 1), 3 to PlanDrop(PlanSlot(monday), PlanEntryType.DINNER, 0)), moves)
    }

    @Test
    fun `over a meal of another type it takes that type`() {
        lunchAndTwoDinners()
        val pasta = place("Pasta")
        hold(place("Soup"))
        touch { moveTo(pasta - Offset(0f, 60f)); up() }
        assertEquals(listOf(3 to PlanDrop(PlanSlot(monday), PlanEntryType.LUNCH, 0)), moves)
    }

    @Test
    fun `resting on a day shows its empty meal types, without moving what is under the finger`() {
        val pizza = place("Pizza")
        hold(pizza)
        touch { moveTo(pizza + Offset(0f, 60f)) }
        compose.onNodeWithText("LUNCH").assertDoesNotExist()
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        assertEquals(pizza.y, place("Pizza").y, 1f)
        val lunch = place("LUNCH")
        touch { moveTo(lunch) }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/planner-drag-type.png")
        touch { up() }
        compose.waitForIdle()
        assertEquals(listOf(1 to PlanDrop(PlanSlot(monday), PlanEntryType.LUNCH, 0)), moves)
        compose.onNodeWithText("LUNCH").assertDoesNotExist()
    }

    @Test
    fun `on a day without meals too`() {
        val tuesday = place("Tuesday, December 22")
        entries = entries.filter { it.id != 2 }
        compose.waitForIdle()
        hold(place("Pizza"))
        touch { moveTo(tuesday) }
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        val breakfast = place("BREAKFAST")
        touch { moveTo(breakfast); up() }
        assertEquals(listOf(1 to PlanDrop(PlanSlot(LocalDate(2026, 12, 22)), PlanEntryType.BREAKFAST, 0)), moves)
    }

    @Test
    fun `screen readers move meals from their menu`() {
        lunchAndTwoDinners()
        fun menu(meal: String) = compose.onNodeWithText(meal).fetchSemanticsNode().config[SemanticsActions.CustomActions]
        assertTrue("the only lunch cannot move", menu("Pasta").isEmpty())
        assertEquals(listOf("Move down"), menu("Pizza").map { it.label })
        val up = menu("Soup").single()
        compose.runOnIdle { up.action() }
        assertEquals(listOf(3 to PlanDrop(PlanSlot(monday), PlanEntryType.DINNER, 0)), moves)
    }
}
