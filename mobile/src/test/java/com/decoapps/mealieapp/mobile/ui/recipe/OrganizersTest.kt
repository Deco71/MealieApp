package com.decoapps.mealieapp.mobile.ui.recipe

import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.MaterialTheme
import android.os.Looper
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.decoapps.mealieapp.mobile.theme.AppTheme
import com.decoapps.mealieapp.shared.api.MealieClient
import com.decoapps.mealieapp.shared.api.OrganizerKind
import com.decoapps.mealieapp.shared.api.refName
import com.decoapps.mealieapp.shared.recipe.RecipeDraft
import com.github.takahirom.roborazzi.captureRoboImage
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.Parameters
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration

/** Categories, tags and tools: given to a recipe in the editor, and used as filters in the list. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class OrganizersTest {

    @get:Rule
    val compose = createComposeRule()

    private val summer = organizer("t1", "Summer")
    private val quick = organizer("t2", "Quick")

    @Volatile private var saved: JsonObject? = null
    @Volatile private var lastSearch: Parameters? = null
    @Volatile private var createFails = false

    private val server = MockEngine { request ->
        val json = headersOf(HttpHeaders.ContentType, "application/json")
        val path = request.url.encodedPath
        when {
            path == "/api/organizers/tags" && request.method == HttpMethod.Post ->
                if (createFails) respond("""{"detail":"broken"}""", HttpStatusCode.InternalServerError, json)
                else respond(organizer("new", "Party").toString(), HttpStatusCode.Created, json)
            path == "/api/organizers/tags" -> respond("""{"page":1,"items":[$quick,$summer]}""", headers = json)
            path == "/api/recipes" -> {
                lastSearch = request.url.parameters
                respond("""{"page":1,"per_page":30,"total":0,"total_pages":0,"items":[]}""", headers = json)
            }
            request.method == HttpMethod.Put -> {
                saved = Json.parseToJsonElement((request.body as TextContent).text).jsonObject
                respond("""{"id":"r","name":"Torta","slug":"torta"}""", headers = json)
            }
            else -> respond("""{"id":"r","name":"Torta","slug":"torta","tags":[$summer],"tools":[]}""", headers = json)
        }
    }

    private val client = MealieClient("https://mealie.test", { "token" }, server)

    private fun organizer(id: String, name: String) =
        Json.parseToJsonElement("""{"id":"$id","groupId":"g","name":"$name","slug":"${name.lowercase()}"}""").jsonObject

    @Test
    fun `the editor adds, removes and creates tags, and saves them whole`() {
        val viewModel = RecipeEditorViewModel(client, "torta")
        val state = { viewModel.state.value }
        waitUntil("the recipe") { state().draft != null }
        viewModel.openOrganizers(OrganizerKind.TAG)
        waitUntil("the tags") { state().organizerPicker?.options != null }

        viewModel.edit { it.toggled(OrganizerKind.TAG, summer) }
        viewModel.edit { it.toggled(OrganizerKind.TAG, quick) }
        viewModel.setOrganizerQuery("Party")
        createFails = true
        viewModel.createOrganizer()
        waitUntil("the error, in the dialog") { state().organizerPicker?.error != null }
        createFails = false
        viewModel.createOrganizer()
        waitUntil("the new tag") { state().draft!!.organizersOf(OrganizerKind.TAG).size == 2 }
        assertEquals("", state().organizerPicker!!.query)

        viewModel.save()
        waitUntil("the save") { state().savedSlug != null }
        assertEquals("[$quick,${organizer("new", "Party")}]", saved!!["tags"].toString())
        assertNull("a field the recipe did not have is not invented", saved!!["recipeCategory"])
    }

    @Test
    fun `filters go into the search, and clearing them asks again`() {
        val viewModel = RecipeListViewModel(client)
        waitUntil("the first search") { !viewModel.state.value.loading }
        val before = viewModel.state.value.shownFor

        viewModel.setFilter(RecipeFilter().toggled(OrganizerKind.TAG, summer).toggled(OrganizerKind.TAG, quick).requiring(OrganizerKind.TAG, all = true))
        waitUntil("the filtered search") { lastSearch?.getAll("tags") != null && !viewModel.state.value.loading }
        assertEquals(listOf("t1", "t2"), lastSearch!!.getAll("tags"))
        assertEquals("true", lastSearch!!["requireAllTags"])
        assertFalse("the list must go back to the top", before == viewModel.state.value.shownFor)

        viewModel.setFilter(RecipeFilter())
        waitUntil("the search without filters") { lastSearch?.getAll("tags") == null && !viewModel.state.value.loading }
        assertEquals(before, viewModel.state.value.shownFor)
    }

    private val filter = RecipeFilter().toggled(OrganizerKind.CATEGORY, organizer("c", "First courses"))
        .toggled(OrganizerKind.TAG, summer).toggled(OrganizerKind.TAG, quick)

    private fun show(content: @Composable () -> Unit) = compose.setContent { AppTheme { Surface { content() } } }

    private fun shot(name: String) = compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")

    @Test
    fun `the sheet offers any or all once two are chosen`() {
        val changes = mutableListOf<RecipeFilter>()
        show { FilterForm(filter, onFilter = { changes += it }, onOrganizers = {}, onClose = {}) }
        shot("recipe-filters")
        compose.onNodeWithText("All of them").performClick()
        assertEquals(setOf(OrganizerKind.TAG), changes.last().requireAll)
        compose.onNodeWithText("Clear all").performClick()
        assertEquals(0, changes.last().count)
    }

    @Test
    fun `active filters stay in sight above the list, and a tap removes one`() {
        var changed: RecipeFilter? = null
        show {
            RecipeListContent(
                RecipeListState(filter = filter), SnackbarHostState(), { null }, onQuery = {}, onSort = {}, onRefresh = {}, onLoadMore = {},
                onOpen = {}, onImport = {}, onCreate = {}, onLogout = {}, onFilter = { changed = it },
            )
        }
        shot("recipe-list-filtered")
        compose.onNodeWithText("No recipes match your search").assertExists()
        compose.onNodeWithText("Summer").performClick()
        assertEquals(listOf("Quick"), changed!!.of(OrganizerKind.TAG).map { it.refName })
    }

    @Test
    fun `a new name can be created only where that is allowed`() {
        val picker = OrganizerPicker(OrganizerKind.TAG, query = "Party", options = listOf(quick, summer))
        var created = false
        show { OrganizerChoices(picker, listOf(summer), {}, {}, onCreate = { created = true }) }
        compose.onNodeWithText("Create \"Party\"").performClick()
        assertTrue(created)
    }

    @Test
    fun `the editor shows what the recipe has`() {
        val json = Json.parseToJsonElement("""{"name":"Torta","tags":[$summer,$quick]}""").jsonObject
        show { RecipeEditorContent(RecipeEditorState("torta", loading = false, draft = RecipeDraft.from(json)), {}, { _, _ -> }, {}, {}, {}) }
        shot("recipe-editor-organizers")
        compose.onNodeWithText("Summer").assertExists()
    }

    @Test
    fun `the choices have the colour of the dialog around them`() {
        var panel = Color.Unspecified
        compose.setContent {
            AppTheme(darkTheme = true) {
                panel = MaterialTheme.colorScheme.surfaceContainerHigh
                Surface(color = panel) {
                    OrganizerChoices(OrganizerPicker(OrganizerKind.TAG, options = listOf(quick, summer)), listOf(summer), {}, {}, onCreate = null)
                }
            }
        }
        shot("recipe-organizer-choices")
        val row = compose.onNodeWithText("Quick").captureToImage()
        assertEquals(panel, row.toPixelMap()[0, 0])
    }

    private fun waitUntil(what: String, condition: () -> Boolean) {
        repeat(300) {
            // Its clock stands still by itself, and a search waits 300 ms.
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(10))
            if (condition()) return
            Thread.sleep(10)
        }
        fail("Timed out waiting for: $what")
    }
}
