package com.decoapps.mealieapp.wear.ui.mealplan

import com.decoapps.mealieapp.shared.api.MealieClient
import com.decoapps.mealieapp.shared.api.model.RecipeSummary
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Every address asked costs a round trip through the phone. */
class PlanPhotosTest {

    private val viewModel = MealPlanViewModel(MealieClient("https://mealie.relay", { "token" })) { LocalDate(2026, 12, 24) }

    @Test
    fun `no address for a recipe without a photo`() = assertNull(viewModel.imageUrl(RecipeSummary("r1", "Torta", "torta")))

    @Test
    fun `the address changes with the photo`() = assertEquals(
        "https://mealie.relay/api/media/recipes/r1/images/tiny-original.webp?v=a1B2",
        viewModel.imageUrl(RecipeSummary("r1", "Torta", "torta", image = "a1B2")),
    )
}
