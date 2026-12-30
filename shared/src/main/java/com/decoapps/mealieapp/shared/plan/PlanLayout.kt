package com.decoapps.mealieapp.shared.plan

import com.decoapps.mealieapp.shared.api.model.MealPlanEntry
import com.decoapps.mealieapp.shared.api.model.PlanEntryType
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlin.math.round

// Pure Kotlin (no Android): how the planner groups entries. Used by phone and watch, reusable on iOS.

/** Entries of one meal type, in Mealie's order. */
data class MealSection(val type: PlanEntryType, val entries: List<MealPlanEntry>)

/** What the planner lists: a day, or the meals of a whole week. */
sealed interface PlanBlock {
    val sections: List<MealSection>
}

/** A single day of the range, possibly empty. */
data class DayPlan(val date: LocalDate, override val sections: List<MealSection>) : PlanBlock {
    val isEmpty get() = sections.isEmpty()
}

/** Entries planned for a whole week ([start] to [end], 7 days). */
data class WeekPlan(val start: LocalDate, val end: LocalDate, override val sections: List<MealSection>) : PlanBlock

data class PlanLayout(val weeks: List<WeekPlan>, val days: List<DayPlan>) {
    /** Each week right before the first of its days: on top if it had already begun before the range. */
    val blocks: List<PlanBlock>
        get() = days.flatMapIndexed { i, day ->
            weeks.filter { it.start == day.date || (i == 0 && it.start < day.date) } + day
        }
}

/** First day of the week [date] is in, for weeks that begin on [firstDay]. */
fun weekStart(date: LocalDate, firstDay: DayOfWeek): LocalDate =
    date - DatePeriod(days = (date.dayOfWeek.isoDayNumber - firstDay.isoDayNumber + 7) % 7)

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
 * The [bucket] (same day, or same week) as it is once [entry] is at [index] among the entries of
 * its own type. The entry may come from another bucket. Positions are numbered like Mealie does.
 */
fun reorderedBucket(bucket: List<MealPlanEntry>, entry: MealPlanEntry, index: Int): List<MealPlanEntry> {
    val sections = sectionsOf(bucket.filter { it.id != entry.id })
    val sameType = sections.firstOrNull { it.type == entry.entryType }?.entries.orEmpty().toMutableList()
    sameType.add(index.coerceIn(0, sameType.size), entry)
    val others = sections.filter { it.type != entry.entryType }.flatMap { it.entries }
    return (others + sameType).sortedBy { it.entryType.ordinal }.mapIndexed { i, it -> it.copy(position = i) }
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
