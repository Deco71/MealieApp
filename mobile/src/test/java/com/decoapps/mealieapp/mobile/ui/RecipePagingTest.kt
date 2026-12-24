package com.decoapps.mealieapp.mobile.ui

import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToIndex
import com.decoapps.mealieapp.mobile.theme.AppTheme
import com.decoapps.mealieapp.mobile.ui.recipe.RecipeListScreen
import com.decoapps.mealieapp.mobile.ui.recipe.RecipeListViewModel
import com.decoapps.mealieapp.mobile.ui.recipe.RecipeSort
import com.decoapps.mealieapp.shared.api.MealieClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.headersOf
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration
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
        val items = (if (request.url.parameters["orderDirection"] == "desc") (0 until TOTAL).reversed() else (0 until TOTAL)).drop((page - 1) * perPage).take(perPage)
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

    @Test
    fun `a new search or order starts from the top, coming back does not`() {
        val viewModel = RecipeListViewModel(MealieClient("https://mealie.test", { "token" }, server))
        val restoration = StateRestorationTester(compose)
        restoration.setContent { AppTheme { RecipeListScreen(viewModel, { _, _ -> }, {}) } }
        waitForRecipes(viewModel, 30)

        // Every recipe matches, so the one on screen is in the results too: the hard case.
        scrollTo(20)
        compose.onNodeWithText("Ricetta 0").assertDoesNotExist()
        viewModel.setQuery("Ricetta")
        waitUntil("search results") { viewModel.state.value.shownFor.endsWith("Ricetta") }
        compose.onNodeWithText("Ricetta 0").assertIsDisplayed()

        scrollTo(20)
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("Ricetta 20").assertIsDisplayed()

        val descending = RecipeSort.entries.first { !it.ascending }
        viewModel.setSort(descending)
        waitUntil("new order") { viewModel.state.value.shownFor.startsWith(descending.name) }
        compose.onNodeWithText("Ricetta ${TOTAL - 1}").assertIsDisplayed()
    }

    private fun scrollTo(index: Int) {
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(index)
        compose.waitForIdle()
    }

    private fun waitForRecipes(viewModel: RecipeListViewModel, count: Int) =
        waitUntil("$count recipes") { viewModel.state.value.recipes.size == count }

    /** Also moves Android's own clock on: the pause after typing waits on it. */
    private fun waitUntil(what: String, condition: () -> Boolean) {
        repeat(200) {
            if (condition()) return compose.waitForIdle()
            Thread.sleep(10)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50))
            compose.waitForIdle()
        }
        fail("Timed out waiting for: $what")
    }

    private companion object {
        const val TOTAL = 70
    }
}
