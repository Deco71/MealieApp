package com.decoapps.mealieapp.shared.plan

import com.decoapps.mealieapp.shared.api.model.MealPlanEntry
import com.decoapps.mealieapp.shared.api.model.PlanEntryType
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanLayoutTest {

    private val mon = LocalDate(2026, 12, 21)
    private val tue = LocalDate(2026, 12, 22)
    private val sun = LocalDate(2026, 12, 27)

    private fun entry(id: Int, date: LocalDate, type: PlanEntryType, position: Int = 0, endDate: LocalDate? = null) =
        MealPlanEntry(id = id, date = date, endDate = endDate, entryType = type, title = "e$id", position = position)

    @Test
    fun `every day of the range is present, empty days included`() {
        val layout = buildPlanLayout(listOf(entry(1, tue, PlanEntryType.DINNER)), mon, sun)

        assertEquals(7, layout.days.size)
        assertTrue(layout.days.first().isEmpty)
        assertEquals(1, layout.days[1].sections.single().entries.size)
    }

    @Test
    fun `sections follow meal order and entries their position`() {
        val day = buildPlanLayout(
            listOf(
                entry(1, mon, PlanEntryType.DINNER, position = 1),
                entry(2, mon, PlanEntryType.BREAKFAST),
                entry(3, mon, PlanEntryType.DINNER, position = 0),
            ),
            mon, mon,
        ).days.single()

        assertEquals(listOf(PlanEntryType.BREAKFAST, PlanEntryType.DINNER), day.sections.map { it.type })
        assertEquals(listOf(3, 1), day.sections[1].entries.map { it.id })
    }

    @Test
    fun `week entries go to their own block, not to a day`() {
        val layout = buildPlanLayout(
            listOf(entry(1, mon, PlanEntryType.SNACK, endDate = sun), entry(2, mon, PlanEntryType.LUNCH)),
            mon, sun,
        )

        assertEquals(1, layout.weeks.single().sections.single().entries.single().id)
        assertEquals(sun, layout.weeks.single().end)
        assertEquals(2, layout.days.first().sections.single().entries.single().id)
    }

    @Test
    fun `each week comes before the first of its days, the one in progress on top`() {
        fun day(number: Int) = LocalDate(2026, 12, number)
        val layout = buildPlanLayout(
            listOf(
                entry(1, day(14), PlanEntryType.SNACK, endDate = day(20)),
                entry(2, day(7), PlanEntryType.SNACK, endDate = day(13)),
                entry(3, day(7), PlanEntryType.LUNCH, endDate = day(13)),
            ),
            day(9), day(16),
        )

        val shown = layout.blocks.map { if (it is WeekPlan) "week ${it.start.day}" else "${(it as DayPlan).date.day}" }
        assertEquals(listOf("week 7", "9", "10", "11", "12", "13", "week 14", "14", "15", "16"), shown)
    }

    @Test
    fun `a week begins on the day the country says`() {
        assertEquals(mon, weekStart(sun, DayOfWeek.MONDAY))
        assertEquals(mon, weekStart(mon, DayOfWeek.MONDAY))
        assertEquals(sun, weekStart(sun, DayOfWeek.SUNDAY))
        assertEquals(LocalDate(2026, 12, 20), weekStart(mon, DayOfWeek.SUNDAY))
    }

    @Test
    fun `an entry takes its place among those of its own type`() {
        val a = entry(1, mon, PlanEntryType.DINNER, position = 0)
        val b = entry(2, mon, PlanEntryType.DINNER, position = 1)
        val c = entry(3, mon, PlanEntryType.LUNCH)
        val bucket = listOf(a, b, c)

        assertEquals(listOf(3, 2, 1), reorderedBucket(bucket, b, index = 0).map { it.id })
        assertEquals(listOf(3, 2, 1), reorderedBucket(bucket, a, index = 1).map { it.id })
        assertEquals("positions follow the new order", listOf(0, 1, 2), reorderedBucket(bucket, b, index = 0).map { it.position })
    }

    @Test
    fun `an entry from another day goes between, or starts its own section`() {
        val bucket = listOf(entry(1, mon, PlanEntryType.DINNER, position = 0), entry(2, mon, PlanEntryType.DINNER, position = 1))

        assertEquals(listOf(1, 9, 2), reorderedBucket(bucket, entry(9, mon, PlanEntryType.DINNER), index = 1).map { it.id })
        assertEquals(listOf(9, 1, 2), reorderedBucket(bucket, entry(9, mon, PlanEntryType.LUNCH), index = 0).map { it.id })
    }

    @Test
    fun `servings step by one serving, or by half when servings are unknown`() {
        assertEquals(6.0, Servings.shown(4.0, 1.5), 0.0)
        assertEquals(1.25, Servings.step(4.0, 1.0, up = true)!!, 1e-9)
        assertNull("never below one serving", Servings.step(4.0, 0.25, up = false))
        assertEquals(1.5, Servings.step(0.0, 1.0, up = true)!!, 0.0)
        assertNull(Servings.step(0.0, 0.5, up = false))
    }
}
