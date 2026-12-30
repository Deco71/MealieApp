package com.decoapps.mealieapp.mobile.ui.recipe

import android.os.Looper
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.decoapps.mealieapp.mobile.theme.AppTheme
import com.decoapps.mealieapp.shared.api.MealieClient
import com.github.takahirom.roborazzi.captureRoboImage
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The import dialog decides whether the new recipe opens to read or to edit. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class RecipeImportTest {

    @get:Rule
    val compose = createComposeRule()

    private val server = MockEngine { request ->
        val json = headersOf(HttpHeaders.ContentType, "application/json")
        if (request.method == HttpMethod.Post) {
            respond("\"ragu\"", HttpStatusCode.Created, json)
        } else {
            respond("""{"page":1,"per_page":30,"total":0,"total_pages":0,"items":[]}""", headers = json)
        }
    }

    private val viewModel = RecipeListViewModel(MealieClient("https://mealie.test", { "token" }, server))

    private fun importAndWait(thenEdit: Boolean) {
        viewModel.openImport()
        viewModel.editDialog { (it as AddRecipeDialog.Import).copy(url = "https://example.com/ragu", thenEdit = thenEdit) }
        viewModel.import()
        repeat(300) {
            shadowOf(Looper.getMainLooper()).idle()
            if (viewModel.state.value.opened != null) return
            Thread.sleep(10)
        }
        fail("The recipe was not imported")
    }

    @Test
    fun `an imported recipe opens to read`() {
        importAndWait(thenEdit = false)
        assertEquals("ragu" to false, viewModel.state.value.run { opened to openEditor })
    }

    @Test
    fun `when asked, it opens in the editor`() {
        importAndWait(thenEdit = true)
        assertEquals("ragu" to true, viewModel.state.value.run { opened to openEditor })
    }

    @Test
    fun `the dialog has a checkbox for it, off at first`() {
        var state: AddRecipeDialog by mutableStateOf(AddRecipeDialog.Import(url = "https://example.com/ragu"))
        compose.setContent {
            AppTheme { Surface { ImportForm(state as AddRecipeDialog.Import, onChange = { state = it(state) }, onImport = {}) } }
        }
        val option = compose.onNodeWithText("Open for editing after importing")
        option.assertIsOff().performClick()
        option.assertIsOn()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/recipe-import.png")
    }
}
