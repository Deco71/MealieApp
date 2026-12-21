package com.decoapps.mealieapp.shared.plan

import com.decoapps.mealieapp.shared.api.model.MealPlanEntry
import com.decoapps.mealieapp.shared.api.model.PlanEntryType
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus
import kotlin.math.round

// Pure Kotlin (no Android): how the planner groups entries. Used by phone and watch, reusable on iOS.

/** Entries of one meal type, in Mealie's order. */
data class MealSection(val type: PlanEntryType, val entries: List<MealPlanEntry>)

/** A single day of the range, possibly empty. */
data class DayPlan(val date: LocalDate, val sections: List<MealSection>) {
    val isEmpty get() = sections.isEmpty()
}

/** Entries planned for a whole week ([start] to [end], 7 days). */
data class WeekPlan(val start: LocalDate, val end: LocalDate, val sections: List<MealSection>)

data class PlanLayout(val weeks: List<WeekPlan>, val days: List<DayPlan>) {
    val weekEntryCount get() = weeks.sumOf { week -> week.sections.sumOf { it.entries.size } }
}

/** Groups [entries] into every day from [start] to [end] (empty days included) and week blocks. */
fun buildPlanLayout(entries: List<MealPlanEntry>, start: LocalDate, end: LocalDate): PlanLayout {
    val (weekEntries, dayEntries) = entries.partition { it.endDate != null }
    val byDate = dayEntries.groupBy { it.date }
    val days = (0..start.daysUntil(end)).map { offset ->
        val date = start + DatePeriod(days = offset)
        DayPlan(date, sectionsOf(byDate[date].orEmpty()))
    }
    val weeks = weekEntries
        .groupBy { it.date to it.endDate!! }
        .toSortedMap(compareBy { it.first })
        .map { (range, list) -> WeekPlan(range.first, range.second, sectionsOf(list)) }
    return PlanLayout(weeks, days)
}

/** Sections in meal order (breakfast first), entries by position. */
fun sectionsOf(entries: List<MealPlanEntry>): List<MealSection> =
    entries.groupBy { it.entryType }
        .toSortedMap(compareBy { it.ordinal })
        .map { (type, list) -> MealSection(type, list.sortedWith(compareBy({ it.position }, { it.id }))) }

/**
 * The bucket's entries (same day, or same week) in a new order where [entry] moved one place
 * up or down among the entries of its own type. Null when it cannot move.
 */
fun reorderedBucket(bucket: List<MealPlanEntry>, entry: MealPlanEntry, up: Boolean): List<MealPlanEntry>? {
    val ordered = sectionsOf(bucket).flatMap { it.entries }.toMutableList()
    val index = ordered.indexOfFirst { it.id == entry.id }
    val target = if (up) index - 1 else index + 1
    if (index < 0 || target !in ordered.indices || ordered[target].entryType != entry.entryType) return null
    ordered[index] = ordered[target].also { ordered[target] = ordered[index] }
    return ordered
}

/**
 * Servings shown on a card and the scale for one more or one less.
 * With known servings it steps by one serving, otherwise by half the recipe.
 */
object Servings {
    fun shown(recipeServings: Double, scale: Double): Double =
        if (recipeServings > 0) recipeServings * scale else scale

    fun step(recipeServings: Double, scale: Double, up: Boolean): Double? = if (recipeServings > 0) {
        val servings = round(recipeServings * scale) + if (up) 1 else -1
        if (servings < 1) null else servings / recipeServings
    } else {
        val next = scale + if (up) 0.5 else -0.5
        if (next <= 0) null else next
    }
}
