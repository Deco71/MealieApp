package com.decoapps.mealieapp.shared.recipe

import com.decoapps.mealieapp.shared.api.model.Recipe
import com.decoapps.mealieapp.shared.api.model.RecipeIngredient
import com.decoapps.mealieapp.shared.api.model.RecipeStep
import com.decoapps.mealieapp.shared.cooking.CookingPages
import com.decoapps.mealieapp.shared.cooking.CookingProgress
import com.decoapps.mealieapp.shared.cooking.cookingFingerprint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CookingTest {

    private val recipe = Recipe(
        id = "r", name = "R", slug = "r",
        recipeIngredient = listOf(RecipeIngredient(display = "a"), RecipeIngredient(display = "b")),
        recipeInstructions = listOf(RecipeStep(text = "1"), RecipeStep(text = "2"), RecipeStep(text = "3")),
    )

    @Test
    fun `swiping forward marks the page left, back unmarks it`() {
        var p = CookingProgress.start(recipe)
        assertEquals(0, CookingPages.pageOf(p, 3))
        p = CookingPages.moved(p, 0, 1)
        assertTrue(p.ingredientsDone)
        assertEquals(1, CookingPages.pageOf(p, 3))
        p = CookingPages.moved(p, 1, 2)
        p = CookingPages.moved(p, 2, 3)
        assertEquals(setOf(0, 1), p.doneSteps)
        assertEquals(3, CookingPages.pageOf(p, 3))
        p = CookingPages.moved(p, 3, 4) // last "done" page
        assertEquals(setOf(0, 1, 2), p.doneSteps)
        assertEquals(4, CookingPages.pageOf(p, 3))
        p = CookingPages.moved(p, 4, 2)
        assertEquals(setOf(0), p.doneSteps)
        assertEquals(2, CookingPages.pageOf(p, 3))
    }

    @Test
    fun `steps ticked on the phone move the watch to the first open step`() {
        val p = CookingProgress.start(recipe).toggleStep(0).toggleStep(2)
        assertEquals(2, CookingPages.pageOf(p, 3))
    }

    @Test
    fun `fingerprint changes with the recipe`() {
        val other = recipe.copy(recipeInstructions = recipe.recipeInstructions + RecipeStep(text = "4"))
        assertEquals(recipe.cookingFingerprint(), recipe.copy(name = "Other").cookingFingerprint())
        assertNotEquals(recipe.cookingFingerprint(), other.cookingFingerprint())
    }
}
