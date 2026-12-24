package com.decoapps.mealieapp.shared.recipe

import com.decoapps.mealieapp.shared.api.model.IngredientFood
import com.decoapps.mealieapp.shared.api.model.IngredientUnit
import com.decoapps.mealieapp.shared.api.model.RecipeIngredient
import com.decoapps.mealieapp.shared.api.model.RecipeStep
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecipeTest {

    private val raw = Json.parseToJsonElement(
        """
        {"id":"r1","slug":"pizza","name":"Pizza","description":"Good","recipeServings":4,"recipeYieldQuantity":0,
         "recipeYield":"","totalTime":null,"totalTimeSeconds":5400,"prepTime":"20 min","prepTimeSeconds":null,
         "performTime":null,"performTimeSeconds":null,"nutrition":{"calories":"800"},"futureField":[1,2],
         "recipeIngredient":[
           {"quantity":500,"unit":{"id":"g","name":"gram","abbreviation":"g","useAbbreviation":true},"food":{"id":"f","name":"flour"},
            "note":"","display":"500 g flour","title":"Dough","referenceId":"ref1"},
           {"quantity":0.5,"unit":null,"food":{"id":"y","name":"yeast"},"note":"fresh","display":"½ yeast fresh","title":"","referenceId":"ref2"}
         ],
         "recipeInstructions":[{"id":"s1","title":"","text":"Mix","ingredientReferences":[{"referenceId":"ref1"}]},
                               {"id":"s2","title":"Bake","text":"Bake it"}],
         "notes":[{"title":"Tip","text":"Use a stone"}]}
        """,
    ).jsonObject

    @Test
    fun `draft reads sections and times`() {
        val draft = RecipeDraft.from(raw)
        assertEquals("4", draft.servings)
        assertEquals(RecipeDraft.TimeField("1", "30"), draft.totalTime)
        assertEquals(RecipeDraft.TimeField("", "20"), draft.prepTime)
        assertEquals(listOf(true, false, false), draft.ingredients.map { it.isSection })
        assertEquals("Dough", draft.ingredients[0].title)
        assertEquals("0.5", draft.ingredients[2].quantity)
        assertEquals(listOf(false, true, false), draft.steps.map { it.isSection })
    }

    @Test
    fun `untouched draft keeps everything but display`() {
        val out = RecipeDraft.from(raw).applyTo(raw)
        assertEquals(raw["nutrition"], out["nutrition"])
        assertEquals(raw["futureField"], out["futureField"])
        assertEquals(5400, out["totalTimeSeconds"]!!.jsonPrimitive.int)
        assertEquals("20 min", out["prepTime"]!!.jsonPrimitive.content)
        val first = out["recipeIngredient"]!!.jsonArray[0].jsonObject
        assertEquals("Dough", first["title"]!!.jsonPrimitive.content)
        assertEquals("ref1", first["referenceId"]!!.jsonPrimitive.content)
        assertNull(first["display"])
        val steps = out["recipeInstructions"]!!.jsonArray.map { it.jsonObject }
        assertEquals(listOf("", "Bake"), steps.map { it["title"]!!.jsonPrimitive.content })
        assertEquals(raw["recipeInstructions"]!!.jsonArray[0].jsonObject["ingredientReferences"], steps[0]["ingredientReferences"])
    }

    @Test
    fun `edited draft writes new rows, sections and times`() {
        val draft = RecipeDraft.from(raw)
        val edited = draft.copy(
            name = " Pizza 2 ",
            prepTime = RecipeDraft.TimeField("", "25"),
            totalTime = RecipeDraft.TimeField(),
            ingredients = draft.ingredients.drop(1) + RecipeDraft.IngredientRow(isSection = true, title = "Topping") +
                RecipeDraft.IngredientRow(quantity = "1 1/2", note = "mozzarella"),
        )
        val out = edited.applyTo(raw)
        assertEquals("Pizza 2", out["name"]!!.jsonPrimitive.content)
        // prepTimeSeconds exists: newer Mealie, so the time goes there and the text is cleared.
        assertEquals(1500, out["prepTimeSeconds"]!!.jsonPrimitive.int)
        assertEquals(JsonNull, out["prepTime"])
        assertEquals(JsonNull, out["totalTimeSeconds"])
        val ingredients = out["recipeIngredient"]!!.jsonArray.map { it.jsonObject }
        assertEquals(listOf("", "", "Topping"), ingredients.map { it["title"]!!.jsonPrimitive.content })
        assertEquals(1.5, ingredients[2]["quantity"]!!.jsonPrimitive.double, 0.0)
        assertEquals(JsonNull, ingredients[2]["unit"])
        assertFalse("referenceId" in ingredients[2])
    }

    @Test
    fun `old servers get the time as text`() {
        val old = JsonObject(raw - "prepTimeSeconds")
        val out = RecipeDraft.from(old).copy(prepTime = RecipeDraft.TimeField("1", "5")).applyTo(old)
        assertEquals("1 h 5 min", out["prepTime"]!!.jsonPrimitive.content)
        assertFalse("prepTimeSeconds" in out)
    }

    @Test
    fun `quantities parse and format`() {
        assertEquals(1.5, parseQuantity("1 1/2")!!, 0.0)
        assertEquals(1.5, parseQuantity("1,5")!!, 0.0)
        assertEquals(0.5, parseQuantity("½")!!, 0.0)
        assertEquals(2.25, parseQuantity("2¼")!!, 0.0)
        assertNull(parseQuantity("a bit"))
        assertNull(parseQuantity("1/0"))
        assertEquals("1½", formatQuantity(1.5))
        assertEquals("⅓", formatQuantity(1.0 / 3))
        assertEquals("3", formatQuantity(2.999))
        assertEquals("2.4", formatQuantity(2.4))
        assertEquals("53", formatQuantity(160.0 / 3))
    }

    @Test
    fun `ingredient text scales`() {
        val flour = RecipeIngredient(
            quantity = 1.0,
            unit = IngredientUnit(name = "cup", pluralName = "cups"),
            food = IngredientFood(name = "flour"),
            note = "sifted",
            display = "1 cup flour sifted",
        )
        assertEquals("1 cup flour sifted", flour.text())
        assertEquals("1½ cups flour sifted", flour.text(1.5))
        val free = RecipeIngredient(note = "salt to taste", display = "salt to taste")
        assertEquals("salt to taste", free.text(2.0))
    }

    @Test
    fun `sections group and steps keep counting`() {
        val sections = stepSections(
            listOf(RecipeStep(text = "a"), RecipeStep(title = "Sauce", text = "b"), RecipeStep(text = "c")),
        )
        assertEquals(listOf(null, "Sauce"), sections.map { it.title })
        assertEquals(listOf(2, 3), sections[1].steps.map { it.number })
        assertTrue(ingredientSections(emptyList()).isEmpty())
    }

    @Test
    fun `durations and markdown`() {
        assertEquals("1 h 30 min", formatDuration(5400))
        assertEquals("45 min", formatDuration(2700))
        assertEquals(5400, parseLegacyDuration("1 hour 30 minutes"))
        assertEquals(5400, parseLegacyDuration("PT1H30M"))
        assertNull(parseLegacyDuration("overnight"))
    }

    @Test
    fun `free-text durations, compact and decimal ones included`() {
        val hourAndHalf = 90 * 60
        listOf("1h30m", "1.5 hours", "1,5 ore", "1h30", "1 h 30", "1 h 30 min", "1h 30m", "1 hour 30 minutes", "90", "PT1H30M", "90min")
            .forEach { assertEquals(it, hourAndHalf, parseLegacyDuration(it)) }
        assertEquals(70 * 60, parseLegacyDuration("1 ora e 10 minuti"))
        assertEquals(45 * 60, parseLegacyDuration("45 min"))
        assertEquals(2 * 3600, parseLegacyDuration("2h"))
        // Not understood is better than wrong: the text then stays as it is.
        listOf("overnight", "2 days", "1/2 hour", "1 1/2 hours", "", "3 months").forEach { assertNull(it, parseLegacyDuration(it)) }
    }
}
