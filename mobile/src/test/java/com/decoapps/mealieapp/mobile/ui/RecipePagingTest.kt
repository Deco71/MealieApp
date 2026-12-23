package com.decoapps.mealieapp.mobile.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToIndex
import com.decoapps.mealieapp.mobile.theme.AppTheme
import com.decoapps.mealieapp.mobile.ui.recipe.RecipeListScreen
import com.decoapps.mealieapp.mobile.ui.recipe.RecipeListViewModel
import com.decoapps.mealieapp.shared.api.MealieClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.headersOf
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Collections

/** Scrolling the recipe list to its end loads the next page, until there are no more. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class RecipePagingTest {

    @get:Rule
    val compose = createComposeRule()

    private val asked: MutableList<Int> = Collections.synchronizedList(mutableListOf())

    /** Answers like Mealie, field names included. */
    private val server = MockEngine { request ->
        val page = request.url.parameters["page"]!!.toInt()
        val perPage = request.url.parameters["perPage"]!!.toInt()
        asked += page
        val items = (0 until TOTAL).drop((page - 1) * perPage).take(perPage)
            .joinToString(",") { """{"id":"$it","name":"Ricetta $it","slug":"r$it"}""" }
        val pages = (TOTAL + perPage - 1) / perPage
        respond(
            """{"page":$page,"per_page":$perPage,"total":$TOTAL,"total_pages":$pages,"items":[$items],"next":null,"previous":null}""",
            headers = headersOf(HttpHeaders.ContentType, "application/json"),
        )
    }

    @Test
    fun `scrolling down loads every page once`() {
        val viewModel = RecipeListViewModel(MealieClient("https://mealie.test", { "token" }, server))
        compose.setContent { AppTheme { RecipeListScreen(viewModel, { _, _ -> }, {}) } }

        waitForRecipes(viewModel, 30)
        assertEquals("nothing more is asked before scrolling", listOf(1), asked.toList())
        scrollTo(29)
        waitForRecipes(viewModel, 60)
        scrollTo(59)
        waitForRecipes(viewModel, TOTAL)
        scrollTo(TOTAL - 1)
        compose.onNodeWithText("Ricetta ${TOTAL - 1}").assertIsDisplayed()
        assertEquals(listOf(1, 2, 3), asked.toList())
    }

    private fun scrollTo(index: Int) {
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(index)
        compose.waitForIdle()
    }

    private fun waitForRecipes(viewModel: RecipeListViewModel, count: Int) =
        compose.waitUntil("$count recipes", 10_000) { viewModel.state.value.recipes.size == count }

    private companion object {
        const val TOTAL = 70
    }
}
