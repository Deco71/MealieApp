package com.decoapps.mealieapp.mobile.ui.mealplan

import com.decoapps.mealieapp.shared.api.model.MealPlanEntry
import com.decoapps.mealieapp.shared.api.model.PlanEntryType
import com.decoapps.mealieapp.shared.api.model.RecipeSummary
import kotlinx.datetime.LocalDate

enum class EditorMode { RECIPE, NOTE }

/** The "new / edit meal" form. On creation it can add the same meal to several days at once. */
data class EditorState(
    /** Null when creating. */
    val entryId: Int? = null,
    val mode: EditorMode = EditorMode.RECIPE,
    val dates: List<LocalDate>,
    val wholeWeek: Boolean = false,
    val type: PlanEntryType = PlanEntryType.DINNER,
    val scale: Double = 1.0,
    val recipe: RecipeSummary? = null,
    val title: String = "",
    val text: String = "",
    val query: String = "",
    val results: List<RecipeSummary> = emptyList(),
    val searching: Boolean = false,
    val saving: Boolean = false,
) {
    val isNew get() = entryId == null

    val canSave
        get() = !saving && dates.isNotEmpty() && when (mode) {
            EditorMode.RECIPE -> recipe != null
            EditorMode.NOTE -> title.isNotBlank()
        }

    companion object {
        fun forNew(date: LocalDate, type: PlanEntryType = PlanEntryType.DINNER, wholeWeek: Boolean = false) =
            EditorState(dates = listOf(date), type = type, wholeWeek = wholeWeek)

        fun forEdit(entry: MealPlanEntry) = EditorState(
            entryId = entry.id,
            mode = if (entry.recipe != null) EditorMode.RECIPE else EditorMode.NOTE,
            dates = listOf(entry.date),
            wholeWeek = entry.endDate != null,
            type = entry.entryType,
            scale = entry.recipeScale,
            recipe = entry.recipe,
            title = entry.title,
            text = entry.text,
        )
    }
}
