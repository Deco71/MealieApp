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
