package com.decoapps.mealieapp.mobile.ui.recipe

import android.os.Looper
import com.decoapps.mealieapp.shared.api.MealieClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.CopyOnWriteArrayList

/** The list follows what happens to its recipes on the pages opened from it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RecipeListChangesTest {

    /** The slugs on the server, in order: three pages. */
    private val slugs = CopyOnWriteArrayList((1..70).map { "r%02d".format(it) })
    @Volatile private var listBroken = false

    private val server = MockEngine { request ->
        val json = headersOf(HttpHeaders.ContentType, "application/json")
        val slug = request.url.encodedPath.substringAfterLast('/')
        when {
            request.method == HttpMethod.Delete -> {
                slugs -= slug
                respond("null", headers = json)
            }
            request.method == HttpMethod.Put -> {
                slugs[slugs.indexOf(slug)] = "renamed"
                respond(recipe("renamed"), headers = json)
            }
            listBroken -> respond("""{"detail":"broken"}""", HttpStatusCode.InternalServerError, json)
            else -> {
                val page = request.url.parameters["page"]!!.toInt()
                val size = request.url.parameters["perPage"]!!.toInt()
                val items = slugs.drop((page - 1) * size).take(size).map(::recipe)
                val pages = (slugs.size + size - 1) / size
                respond("""{"page":$page,"per_page":$size,"total":${slugs.size},"total_pages":$pages,"items":$items}""", headers = json)
            }
        }
    }

    private fun recipe(slug: String) = """{"id":"id-$slug","name":"$slug","slug":"$slug"}"""

    private val client = MealieClient("https://mealie.test", { "token" }, server)
    private val viewModel = RecipeListViewModel(client)
    private val shown get() = viewModel.state.value.recipes.map { it.slug }

    private fun loadTwoPages() {
        waitUntil("the first page") { shown.size == 30 }
        viewModel.loadMore()
        waitUntil("the second page") { shown.size == 60 }
    }

    @Test
    fun `a deleted recipe leaves the list, and the next page skips none`() {
        loadTwoPages()
        runBlocking { client.recipes.delete("r05") }
        waitUntil("the recipe to go") { "r05" !in shown }
        waitUntil("the reload") { !viewModel.state.value.loadingMore }
        assertEquals("the pages already read are full again", slugs.take(60), shown)
        assertTrue(viewModel.state.value.hasMore)

        viewModel.loadMore()
        waitUntil("the last page") { shown.size == 69 }
        assertEquals(slugs.toList(), shown)
        assertFalse(viewModel.state.value.hasMore)
    }

    @Test
    fun `a deleted recipe goes even if the list cannot be read again`() {
        loadTwoPages()
        listBroken = true
        runBlocking { client.recipes.delete("r05") }
        waitUntil("the error") { viewModel.state.value.message != null }
        assertFalse("r05" in shown)
        assertFalse(viewModel.state.value.loadingMore)
    }

    @Test
    fun `a renamed recipe opens at its new address`() {
        loadTwoPages()
        listBroken = true
        runBlocking { client.recipes.put("r05", JsonObject(emptyMap())) }
        waitUntil("the new address") { "renamed" in shown }
        assertFalse("r05" in shown)
    }

    private fun waitUntil(what: String, condition: () -> Boolean) {
        repeat(300) {
            shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return
            Thread.sleep(10)
        }
        fail("Timed out waiting for: $what")
    }
}
