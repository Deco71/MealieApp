package com.decoapps.mealieapp.shared.api.model

import kotlinx.datetime.LocalDate
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Recipe as returned in lists (RecipeSummary). */
@Serializable
data class RecipeSummary(
    val id: String,
    val name: String,
    val slug: String,
    val description: String? = null,
    val image: String? = null,
    val recipeServings: Double = 0.0,
    val recipeYield: String? = null,
    val totalTime: String? = null,
    val prepTime: String? = null,
    val performTime: String? = null,
    /** Newer Mealie keeps times here (seconds); the text fields above are legacy. */
    val totalTimeSeconds: Int? = null,
    val prepTimeSeconds: Int? = null,
    val performTimeSeconds: Int? = null,
    val rating: Double? = null,
    val recipeCategory: List<OrganizerRef> = emptyList(),
    val tags: List<OrganizerRef> = emptyList(),
    val tools: List<OrganizerRef> = emptyList(),
    @SerialName("orgURL") val orgUrl: String? = null,
    val dateAdded: LocalDate? = null,
)

/** Full recipe (RecipeOut). */
@Serializable
data class Recipe(
    val id: String,
    val name: String,
    val slug: String,
    val description: String? = null,
    val image: String? = null,
    val recipeServings: Double = 0.0,
    val recipeYield: String? = null,
    val totalTime: String? = null,
    val prepTime: String? = null,
    val performTime: String? = null,
    /** Newer Mealie keeps times here (seconds); the text fields above are legacy. */
    val totalTimeSeconds: Int? = null,
    val prepTimeSeconds: Int? = null,
    val performTimeSeconds: Int? = null,
    val rating: Double? = null,
    val recipeCategory: List<OrganizerRef> = emptyList(),
    val tags: List<OrganizerRef> = emptyList(),
    val tools: List<OrganizerRef> = emptyList(),
    @SerialName("orgURL") val orgUrl: String? = null,
    val recipeYieldQuantity: Double = 0.0,
    val recipeIngredient: List<RecipeIngredient> = emptyList(),
    val recipeInstructions: List<RecipeStep> = emptyList(),
    val notes: List<RecipeNote> = emptyList(),
)

@Serializable
data class RecipeIngredient(
    val quantity: Double? = null,
    val unit: IngredientUnit? = null,
    val food: IngredientFood? = null,
    val note: String? = null,
    /** Ready-made text from Mealie, e.g. "2 cups flour, sifted". */
    val display: String = "",
    /** Section title: when set, this entry starts a group of ingredients. */
    val title: String? = null,
    val originalText: String? = null,
    val referenceId: String? = null,
)

@Serializable
data class IngredientUnit(
    val id: String? = null,
    val name: String,
    val pluralName: String? = null,
    val abbreviation: String = "",
    val useAbbreviation: Boolean = false,
)

@Serializable
data class IngredientFood(
    val id: String? = null,
    val name: String,
    val pluralName: String? = null,
)

@Serializable
data class RecipeStep(
    val id: String? = null,
    /** Section title: when set, this step starts a group of steps. */
    val title: String? = null,
    val summary: String? = null,
    val text: String,
)

@Serializable
data class RecipeNote(
    val title: String = "",
    val text: String = "",
)
