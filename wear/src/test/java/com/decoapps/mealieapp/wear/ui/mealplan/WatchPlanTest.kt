package com.decoapps.mealieapp.wear.ui.mealplan

import com.decoapps.mealieapp.shared.api.model.MealPlanEntry
import com.decoapps.mealieapp.shared.api.model.PlanEntryType
import com.decoapps.mealieapp.shared.plan.DayPlan
import com.decoapps.mealieapp.shared.plan.WeekPlan
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchPlanTest {
    private val today = LocalDate(2026, 12, 21)

    private fun entry(id: Int, date: LocalDate, type: PlanEntryType = PlanEntryType.DINNER, endDate: LocalDate? = null) =
        MealPlanEntry(id = id, date = date, endDate = endDate, entryType = type, title = "Meal $id")

    private fun WatchPlan.days() = blocks.filterIsInstance<DayPlan>()

    @Test
    fun todayIsAlwaysShownAndOtherEmptyDaysAreSkipped() {
        val plan = buildWatchPlan(listOf(entry(1, LocalDate(2026, 12, 23))), today)

        assertEquals(listOf(today, LocalDate(2026, 12, 23)), plan.days().map { it.date })
        assertTrue(plan.days().first().isEmpty)
        assertTrue(plan.hasMeals)
    }

    @Test
    fun onlyTheNextSevenDays() {
        val plan = buildWatchPlan(listOf(entry(1, LocalDate(2026, 12, 27)), entry(2, LocalDate(2026, 12, 28))), today)
        assertEquals(listOf(today, LocalDate(2026, 12, 27)), plan.days().map { it.date })
    }

    @Test
    fun weekEntriesAreSeparateAndMealsFollowMealOrder() {
        val plan = buildWatchPlan(
            listOf(
                entry(1, today, PlanEntryType.DINNER),
                entry(2, today, PlanEntryType.BREAKFAST),
                entry(3, today, PlanEntryType.SNACK, endDate = LocalDate(2026, 12, 27)),
            ),
            today,
        )
        assertEquals(listOf(3), plan.blocks.filterIsInstance<WeekPlan>().single().sections.flatMap { s -> s.entries.map { it.id } })
        assertEquals(listOf(2, 1), plan.days().single().sections.flatMap { s -> s.entries.map { it.id } })
    }

    /** Its own first day has no meals, so it is not shown. */
    @Test
    fun aComingWeekIsWhereItBeginsAndTheCurrentOneOnTop() {
        fun day(number: Int) = LocalDate(2026, 12, number)
        val plan = buildWatchPlan(
            listOf(
                entry(1, day(14), PlanEntryType.SNACK, endDate = day(20)),
                entry(2, day(7), PlanEntryType.SNACK, endDate = day(13)),
                entry(3, day(12)),
                entry(4, day(15)),
            ),
            day(9),
        )
        val shown = plan.blocks.map { if (it is WeekPlan) "week ${it.start.day}" else "${(it as DayPlan).date.day}" }
        assertEquals(listOf("week 7", "9", "12", "week 14", "15"), shown)
    }

    @Test
    fun emptyWeek() {
        assertFalse(buildWatchPlan(emptyList(), today).hasMeals)
    }
}
