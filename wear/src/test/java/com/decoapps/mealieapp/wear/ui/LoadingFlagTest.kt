package com.decoapps.mealieapp.wear.ui

import com.decoapps.mealieapp.shared.api.MealieClient
import com.decoapps.mealieapp.wear.ui.mealplan.MealPlanViewModel
import com.decoapps.mealieapp.wear.ui.recipe.RecipeViewModel
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

/** A refresh that replaces a running one: the old load ends late, and must not say the new one is done. */
@OptIn(ExperimentalCoroutinesApi::class)
class LoadingFlagTest {

    private val calls = AtomicInteger()
    private val oldLoad = CompletableDeferred<Unit>()
    private val newLoad = CompletableDeferred<Unit>()

    private fun client(answer: String) = MealieClient("https://mealie.test", { "token" }, MockEngine {
        // Busy, as when parsing: cancelling does not stop it at once.
        if (calls.incrementAndGet() == 1) withContext(NonCancellable) { oldLoad.await() } else newLoad.await()
        respond(answer, headers = headersOf(HttpHeaders.ContentType, "application/json"))
    })

    @Before
    fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun reset() = Dispatchers.resetMain()

    @Test
    fun `meal plan`() {
        val viewModel = MealPlanViewModel(client("""{"page":1,"total_pages":1,"items":[]}""")) { LocalDate(2026, 12, 24) }
        viewModel.refresh()
        replaced(viewModel::refresh) { viewModel.state.value.loading }
    }

    @Test
    fun recipe() {
        val viewModel = RecipeViewModel(client("""{"id":"r","name":"Torta","slug":"torta"}"""), "torta")
        replaced(viewModel::refresh) { viewModel.state.value.loading }
    }

    private fun replaced(refresh: () -> Unit, loading: () -> Boolean) {
        waitFor { calls.get() == 1 }
        refresh()
        waitFor { calls.get() == 2 }
        oldLoad.complete(Unit)
        repeat(30) {
            assertTrue("still loading", loading())
            Thread.sleep(10)
        }
        newLoad.complete(Unit)
        waitFor { !loading() }
        assertFalse(loading())
    }

    private fun waitFor(condition: () -> Boolean) {
        repeat(300) { if (condition()) return else Thread.sleep(10) }
        assertTrue("timed out", condition())
    }
}
