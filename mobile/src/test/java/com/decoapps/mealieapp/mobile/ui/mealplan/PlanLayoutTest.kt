package com.decoapps.mealieapp.mobile.ui.mealplan

import com.decoapps.mealieapp.shared.api.model.MealPlanEntry
import com.decoapps.mealieapp.shared.api.model.PlanEntryType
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
        assertEquals(1, layout.weekEntryCount)
    }

    @Test
    fun `moving swaps only within the same meal type`() {
        val a = entry(1, mon, PlanEntryType.DINNER, position = 0)
        val b = entry(2, mon, PlanEntryType.DINNER, position = 1)
        val c = entry(3, mon, PlanEntryType.LUNCH)
        val bucket = listOf(a, b, c)

        assertEquals(listOf(3, 2, 1), reorderedBucket(bucket, b, up = true)!!.map { it.id })
        assertNull("first dinner cannot go above lunch", reorderedBucket(bucket, a, up = true))
        assertNull(reorderedBucket(bucket, b, up = false))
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
