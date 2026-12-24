package com.decoapps.mealieapp.mobile.ui.recipe

import android.os.Looper
import com.decoapps.mealieapp.shared.api.MealieClient
import com.decoapps.mealieapp.shared.api.refName
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RecipeEditorViewModelTest {

    @Volatile private var unitsFail = true

    private val server = MockEngine { request ->
        val json = headersOf(HttpHeaders.ContentType, "application/json")
        val path = request.url.encodedPath
        when {
            path == "/api/recipes/torta" ->
                respond("""{"id":"r","name":"Torta","slug":"torta","recipeIngredient":[{"quantity":1,"note":"farina"}]}""", headers = json)
            path == "/api/units" && request.method == HttpMethod.Post ->
                respond("""{"id":"new","name":"pizzico"}""", HttpStatusCode.Created, json)
            unitsFail -> respond("""{"detail":"broken"}""", HttpStatusCode.InternalServerError, json)
            else -> respond("""{"page":1,"items":[{"id":"g","name":"grammo"},{"id":"new","name":"pizzico"}]}""", headers = json)
        }
    }

    private val viewModel by lazy { RecipeEditorViewModel(MealieClient("https://mealie.test", { "token" }, server), "torta") }
    private val state get() = viewModel.state.value

    @Test
    fun `a unit created while the others could not be loaded does not hide them`() {
        waitUntil("the recipe") { state.draft != null }
        val row = state.draft!!.ingredients.first().key

        viewModel.openPicker(row, RefPicker.Kind.UNIT)
        waitUntil("the failed units") { state.picker?.options != null }
        viewModel.setPickerQuery("pizzico")
        viewModel.createAndPick()
        waitUntil("the new unit") { state.picker == null }
        assertEquals("pizzico", state.draft!!.ingredients.first().unit?.refName)

        unitsFail = false
        viewModel.openPicker(row, RefPicker.Kind.UNIT)
        waitUntil("the units") { state.picker?.options != null }
        assertEquals(listOf("grammo", "pizzico"), state.picker!!.options!!.map { it.refName })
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
