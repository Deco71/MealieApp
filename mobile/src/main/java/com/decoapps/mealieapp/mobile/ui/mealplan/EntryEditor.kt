package com.decoapps.mealieapp.mobile.ui.mealplan

import com.decoapps.mealieapp.mobile.ui.recipe.OrganizerPicker
import com.decoapps.mealieapp.mobile.ui.recipe.RecipeFilter
import com.decoapps.mealieapp.shared.api.model.MealPlanEntry
import com.decoapps.mealieapp.shared.api.model.PlanEntryType
import com.decoapps.mealieapp.shared.api.model.RecipeSummary
import kotlinx.datetime.LocalDate

enum class EditorMode { RECIPE, NOTE }

/** The "new / edit meal" form, for a whole week or for days. */
data class EditorState(
    /** Null when creating. */
    val entryId: Int? = null,
    val mode: EditorMode = EditorMode.RECIPE,
    /** Without [wholeWeek]. One, unless [anyTime]. */
    val dates: List<LocalDate>,
    val wholeWeek: Boolean = false,
    /** First day of the week, with [wholeWeek]. */
    val week: LocalDate = dates.first(),
    /** Opened without saying when: the form also asks whether for a week or for one or more days. */
    val anyTime: Boolean = false,
    val type: PlanEntryType = PlanEntryType.DINNER,
    val recipe: RecipeSummary? = null,
    val title: String = "",
    val text: String = "",
    val query: String = "",
    /** Narrows the search down to some categories and tags. */
    val filter: RecipeFilter = RecipeFilter(),
    val organizerPicker: OrganizerPicker? = null,
    val results: List<RecipeSummary> = emptyList(),
    val searching: Boolean = false,
    val saving: Boolean = false,
) {
    val isNew get() = entryId == null

    /** One entry each. */
    val startDates get() = if (wholeWeek) listOf(week) else dates

    val canSave
        get() = !saving && startDates.isNotEmpty() && when (mode) {
            EditorMode.RECIPE -> recipe != null
            EditorMode.NOTE -> title.isNotBlank()
        }

    companion object {
        /** A meal for this day, or for the week that begins on it. */
        fun forNew(date: LocalDate, wholeWeek: Boolean = false) = EditorState(dates = listOf(date), wholeWeek = wholeWeek)

        /** A meal for any time, first of all a whole week; [date] is proposed for days instead. */
        fun forAnyTime(date: LocalDate, week: LocalDate) =
            EditorState(dates = listOf(date), week = week, wholeWeek = true, anyTime = true)

        fun forEdit(entry: MealPlanEntry) = EditorState(
            entryId = entry.id,
            mode = if (entry.recipe != null) EditorMode.RECIPE else EditorMode.NOTE,
            dates = listOf(entry.date),
            wholeWeek = entry.endDate != null,
            type = entry.entryType,
            recipe = entry.recipe,
            title = entry.title,
            text = entry.text,
        )
    }
}
