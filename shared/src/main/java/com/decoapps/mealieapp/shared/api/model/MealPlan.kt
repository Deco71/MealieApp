package com.decoapps.mealieapp.shared.api.model

import kotlinx.datetime.LocalDate
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class PlanEntryType {
    @SerialName("breakfast") BREAKFAST,
    @SerialName("lunch") LUNCH,
    @SerialName("dinner") DINNER,
    @SerialName("side") SIDE,
    @SerialName("snack") SNACK,
    @SerialName("drink") DRINK,
    @SerialName("dessert") DESSERT,
}

/** Meal plan entry (PlanEntryOut). */
@Serializable
data class MealPlanEntry(
    val id: Int,
    val date: LocalDate,
    /** Set only on entries planned for a whole week: always [date] + 6 days. */
    val endDate: LocalDate? = null,
    val entryType: PlanEntryType = PlanEntryType.DINNER,
    val title: String = "",
    val text: String = "",
    val recipeId: String? = null,
    val recipeScale: Double = 1.0,
    val recipe: RecipeSummary? = null,
    val position: Int = 0,
)

/** Body of POST /api/households/mealplans: a recipe or a free-text title. */
@Serializable
data class MealPlanEntryCreate(
    val date: LocalDate,
    /** Only for whole-week entries: must be [date] + 6 days. */
    val endDate: LocalDate? = null,
    val entryType: PlanEntryType = PlanEntryType.DINNER,
    val title: String = "",
    val text: String = "",
    val recipeId: String? = null,
    val recipeScale: Double = 1.0,
) {
    init {
        require(recipeId != null || title.isNotBlank()) { "A recipe or a title is required" }
    }
}

/** Body of POST /api/households/mealplans/random: Mealie picks a recipe following the household's rules. */
@Serializable
data class RandomMealPlanEntryCreate(
    val date: LocalDate,
    val endDate: LocalDate? = null,
    val entryType: PlanEntryType = PlanEntryType.DINNER,
)

/** One day (or week, with [endDate]) of PUT /api/households/mealplans/reorder: entries in their new order. */
@Serializable
data class MealPlanReorderDay(
    val date: LocalDate,
    val endDate: LocalDate? = null,
    val entryIds: List<Int>,
)
