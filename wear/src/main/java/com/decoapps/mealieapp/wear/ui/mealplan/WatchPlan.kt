package com.decoapps.mealieapp.wear.ui.mealplan

import com.decoapps.mealieapp.shared.api.model.MealPlanEntry
import com.decoapps.mealieapp.shared.plan.DayPlan
import com.decoapps.mealieapp.shared.plan.PlanBlock
import com.decoapps.mealieapp.shared.plan.buildPlanLayout
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

// Pure Kotlin: what the watch shows. Reusable for an Apple Watch app's logic.

/** Days shown on the watch: today and the next six. */
const val WATCH_DAYS = 7

/** The watch's view of the plan: today and the upcoming days that have meals, with whole-week meals where their week begins. */
data class WatchPlan(val blocks: List<PlanBlock>) {
    val hasMeals get() = blocks.any { it.sections.isNotEmpty() }
}

fun lastWatchDay(today: LocalDate): LocalDate = today + DatePeriod(days = WATCH_DAYS - 1)

/** Today is always listed (also when empty, to say so); other empty days are skipped. */
fun buildWatchPlan(entries: List<MealPlanEntry>, today: LocalDate): WatchPlan {
    val layout = buildPlanLayout(entries, today, lastWatchDay(today))
    return WatchPlan(layout.blocks.filter { it.sections.isNotEmpty() || (it is DayPlan && it.date == today) })
}
