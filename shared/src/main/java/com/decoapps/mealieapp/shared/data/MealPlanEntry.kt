package com.decoapps.mealieapp.shared.data

import kotlinx.serialization.Serializable

/**
 * A single meal plan entry, as exchanged between the phone and the watch.
 * Deliberately smaller than Mealie's API model: the watch only needs what it shows.
 */
@Serializable
data class MealPlanEntry(
    val id: Int,
    /** ISO-8601 date, e.g. "2026-12-19". */
    val date: String,
    /** Mealie entry type: breakfast, lunch, dinner, side, snack... */
    val entryType: String,
    val title: String,
    val recipeId: String? = null,
    val recipeName: String? = null,
)
