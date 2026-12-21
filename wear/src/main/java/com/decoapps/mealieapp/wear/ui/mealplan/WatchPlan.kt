package com.decoapps.mealieapp.wear.ui.mealplan

import com.decoapps.mealieapp.shared.api.model.MealPlanEntry
import com.decoapps.mealieapp.shared.plan.DayPlan
import com.decoapps.mealieapp.shared.plan.WeekPlan
import com.decoapps.mealieapp.shared.plan.buildPlanLayout
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

// Pure Kotlin: what the watch shows. Reusable for an Apple Watch app's logic.

/** Days shown on the watch: today and the next six. */
const val WATCH_DAYS = 7

/** The watch's view of the plan: whole-week meals, then today and the upcoming days that have meals. */
data class WatchPlan(val weeks: List<WeekPlan>, val days: List<DayPlan>) {
    val hasMeals get() = weeks.isNotEmpty() || days.any { !it.isEmpty }
}

fun lastWatchDay(today: LocalDate): LocalDate = today + DatePeriod(days = WATCH_DAYS - 1)

/** Today is always listed (also when empty, to say so); other empty days are skipped. */
fun buildWatchPlan(entries: List<MealPlanEntry>, today: LocalDate): WatchPlan {
    val layout = buildPlanLayout(entries, today, lastWatchDay(today))
    return WatchPlan(
        weeks = layout.weeks,
        days = layout.days.filter { it.date == today || !it.isEmpty },
    )
}
