package com.decoapps.mealieapp.mobile.ui

import android.os.Looper
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import com.decoapps.mealieapp.mobile.theme.AppTheme
import com.decoapps.mealieapp.mobile.ui.shopping.ItemDraft
import com.decoapps.mealieapp.mobile.ui.shopping.ItemForm
import com.decoapps.mealieapp.mobile.ui.shopping.ShoppingActions
import com.decoapps.mealieapp.mobile.ui.shopping.ShoppingContent
import com.decoapps.mealieapp.mobile.ui.shopping.ShoppingDialog
import com.decoapps.mealieapp.mobile.ui.shopping.ShoppingScreen
import com.decoapps.mealieapp.mobile.ui.shopping.ShoppingUiState
import com.decoapps.mealieapp.mobile.ui.shopping.ShoppingViewModel
import com.decoapps.mealieapp.shared.api.MealieClient
import com.decoapps.mealieapp.shared.api.model.IngredientFood
import com.decoapps.mealieapp.shared.api.model.IngredientUnit
import com.decoapps.mealieapp.shared.api.model.ShoppingList
import com.decoapps.mealieapp.shared.api.model.ShoppingListItem
import com.decoapps.mealieapp.shared.api.model.ShoppingListLabel
import com.decoapps.mealieapp.shared.api.model.ShoppingListSummary
import com.decoapps.mealieapp.shared.shopping.FileShoppingStorage
import com.decoapps.mealieapp.shared.shopping.MealieShoppingRemote
import com.decoapps.mealieapp.shared.shopping.ShoppingRepository
import com.decoapps.mealieapp.shared.shopping.ShoppingState
import com.github.takahirom.roborazzi.captureRoboImage
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.IOException
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [31, 36], qualifiers = "it-w411dp-h891dp-xxhdpi")
class ShoppingScreenTest {

    @get:Rule(order = 0)
    val folder = TemporaryFolder()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    // --- A server with one list, answering like Mealie ---

    private class Item(val id: String, var note: String, var checked: Boolean = false)

    private val items = MutableList(25) { Item("id-$it", "Voce $it") }

    private val created = mutableListOf<JsonObject>()

    @Volatile private var down = false

    private fun Item.json() =
        """{"id":"$id","shoppingListId":"l1","note":"$note","display":"$note","checked":$checked,"position":${items.indexOf(this)},"quantity":0}"""

    private val server = MockEngine { request ->
        if (down) throw IOException("no network")
        val path = request.url.encodedPath.removePrefix("/api/households/shopping/")
        val body = (request.body as? TextContent)?.text?.let { Json.parseToJsonElement(it).jsonObject }
        val answer = synchronized(items) {
            when {
                path == "lists" -> """{"page":1,"per_page":-1,"total":1,"total_pages":1,"items":[{"id":"l1","name":"Settimana"}]}"""
                path == "lists/l1" -> """{"id":"l1","name":"Settimana","listItems":[${items.joinToString(",") { it.json() }}],"labelSettings":[]}"""
                path == "items" && request.method == HttpMethod.Delete -> {
                    request.url.parameters.getAll("ids")!!.forEach { id -> items.removeAll { it.id == id } }
                    "{}"
                }
                path == "/api/groups/labels" -> """{"page":1,"per_page":-1,"total":1,"total_pages":1,"items":[{"id":"d","name":"Latticini"}]}"""
                path == "items" && request.method == HttpMethod.Post -> {
                    created += body!!
                    val item = Item("id-${items.size}", body["note"]!!.jsonPrimitive.content).also { items += it }
                    """{"createdItems":[${item.json()}],"updatedItems":[],"deletedItems":[]}"""
                }
                else -> {
                    val item = items.first { it.id == path.removePrefix("items/") }
                    if (request.method == HttpMethod.Put) {
                        item.checked = body!!["checked"]!!.jsonPrimitive.boolean
                        """{"createdItems":[],"updatedItems":[${item.json()}],"deletedItems":[]}"""
                    } else {
                        item.json()
                    }
                }
            }
        }
        respond(answer, headers = headersOf(HttpHeaders.ContentType, "application/json"))
    }

    private fun repository() = MealieClient("https://mealie.test", { "token" }, server).let { client ->
        client to ShoppingRepository(MealieShoppingRemote(client), FileShoppingStorage(File(folder.root, "shopping.json")), CoroutineScope(Dispatchers.Default))
    }

    @Test
    fun `add, tick, lose the connection and get it back`() {
        val (client, repository) = repository()
        val viewModel = ShoppingViewModel(client, repository)
        compose.setContent { AppTheme { ShoppingScreen(viewModel, {}, {}) } }
        waitUntil("the list") { repository.state.value.list?.listItems?.size == 25 }

        // A ticked item leaves its place to the next one; the list does not run after it.
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(3)
        compose.onNodeWithText("Voce 3").performClick()
        waitUntil("the tick on the server") { synchronized(items) { items[3].checked } }
        compose.onNodeWithText("Voce 4").assertIsDisplayed()
        compose.onNodeWithText("Voce 24").assertDoesNotExist()

        compose.onNode(hasSetTextAction()).performTextInput("Pane")
        compose.onNode(hasSetTextAction()).performImeAction()
        waitUntil("the new item") { repository.state.value.list!!.listItems.any { it.text == "Pane" } }

        down = true
        compose.onNodeWithText("Voce 5").performClick()
        waitUntil("the tick to wait") { repository.state.value.pending == 1 }
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(0)
        compose.onNodeWithText("Nessuna connessione: 1 modifica sarà inviata più tardi.").assertIsDisplayed()
        down = false
        // Nothing to press: the regular update sends it.
        waitUntil("the tick to be sent") { synchronized(items) { items[5].checked } }
        waitUntil("the note to go") { repository.state.value.error == null }
        assertEquals(0, repository.state.value.pending)
        assertTrue(repository.state.value.list!!.listItems.first { it.id == "id-5" }.checked)
    }

    @Test
    fun `a new item goes with all its details at once`() {
        val (client, repository) = repository()
        val viewModel = ShoppingViewModel(client, repository)
        repository.select("l1")
        waitUntil("the list") { repository.state.value.list != null }

        viewModel.setNewItem("Latte ")
        viewModel.addWithDetails()
        waitUntil("the labels") { viewModel.state.value.labels.isNotEmpty() }
        val draft = (viewModel.state.value.dialog as ShoppingDialog.EditItem).draft
        assertEquals(ItemDraft(item = null, note = "Latte"), draft)
        val filled = draft.copy(quantity = "1,5", label = viewModel.state.value.labels.single())

        // Without a connection the form stays, with what was typed.
        down = true
        viewModel.setDialog(ShoppingDialog.EditItem(filled))
        viewModel.saveItem()
        waitUntil("the error") { viewModel.state.value.message != null }
        assertEquals(ShoppingDialog.EditItem(filled), viewModel.state.value.dialog)

        down = false
        viewModel.saveItem()
        waitUntil("the form to close") { viewModel.state.value.dialog == null }
        waitUntil("the new item") { viewModel.state.value.shopping.list!!.listItems.any { it.text == "Latte" } }
        assertEquals("", viewModel.state.value.newItem)
        val sent = synchronized(items) { created.single() }
        assertEquals("Latte", sent["note"]!!.jsonPrimitive.content)
        assertEquals(1.5, sent["quantity"]!!.jsonPrimitive.double, 0.0)
        assertEquals("d", sent["labelId"]!!.jsonPrimitive.content)
    }

    @Test
    fun `a ticked item is deleted from its row, and comes back if the server cannot be told`() {
        synchronized(items) { items.retainAll { it.id in setOf("id-0", "id-1") }; items[1].checked = true }
        val (client, repository) = repository()
        val viewModel = ShoppingViewModel(client, repository)
        compose.setContent { AppTheme { ShoppingScreen(viewModel, {}, {}) } }
        waitUntil("the list") { repository.state.value.list != null }
        // One can still be edited, the other only deleted.
        compose.onNodeWithContentDescription("Modifica voce").assertIsDisplayed()

        down = true
        compose.onNodeWithContentDescription("Elimina voce").performClick()
        waitUntil("the item to come back") { viewModel.state.value.run { message == null && deleted.isEmpty() } }
        compose.onNodeWithText("Voce 1").assertIsDisplayed()

        down = false
        compose.onNodeWithContentDescription("Elimina voce").performClick()
        waitUntil("the item to go") { synchronized(items) { items.map { it.id } == listOf("id-0") } }
        compose.onNodeWithText("Voce 1").assertDoesNotExist()
        compose.onNodeWithText("Voce 0").assertIsDisplayed()
    }

    /** Also moves both clocks on, Android's and Compose's: the regular update waits on them. */
    private fun waitUntil(what: String, condition: () -> Boolean) {
        repeat(300) {
            if (condition()) return compose.waitForIdle()
            Thread.sleep(10)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
            compose.mainClock.advanceTimeBy(100)
            compose.waitForIdle()
        }
        fail("Timed out waiting for: $what")
    }

    // --- Screenshots ---

    private val dairy = ShoppingListLabel("d", "Latticini", "#1E88E5")
    private val fruit = ShoppingListLabel("f", "Frutta e verdura", "#43A047")
    private fun item(id: Int, text: String, label: ShoppingListLabel? = null, checked: Boolean = false) =
        ShoppingListItem("$id", "l", checked, id, display = text, note = text, label = label)

    private val lists = listOf(ShoppingListSummary("l", "Spesa della settimana"), ShoppingListSummary("m", "Mercato"))
    private val list = ShoppingList(
        "l", "Spesa della settimana",
        listOf(
            item(0, "Sacchetti per il freezer"), item(1, "1 l latte intero", dairy), item(2, "200 g parmigiano", dairy),
            item(3, "6 mele", fruit), item(4, "1 kg patate a pasta gialla, quelle per gli gnocchi della domenica", fruit), item(5, "Basilico", fruit),
            item(6, "12 uova", dairy, checked = true), item(7, "Pane", checked = true),
        ),
    )
    private val none = object : ShoppingActions {
        override fun select(listId: String) = Unit
        override fun check(item: ShoppingListItem, checked: Boolean) = Unit
        override fun edit(item: ShoppingListItem) = Unit
        override fun delete(item: ShoppingListItem) = Unit
        override fun typeNewItem(text: String) = Unit
        override fun addItem() = Unit
        override fun addWithDetails() = Unit
        override fun refresh() = Unit
        override fun openDialog(dialog: ShoppingDialog) = Unit
        override fun logout() = Unit
    }

    private fun shot(name: String, dark: Boolean = false, content: @Composable () -> Unit) {
        compose.setContent { AppTheme(darkTheme = dark) { Surface { content() } } }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    @Test fun shopping() = shot("shopping") {
        ShoppingContent(ShoppingUiState(ShoppingState(lists, list, loaded = true)), SnackbarHostState(), none)
    }

    @Test fun shoppingOfflineDark() = shot("shopping-offline-dark", dark = true) {
        ShoppingContent(ShoppingUiState(ShoppingState(lists, list, loaded = true, error = IOException(), pending = 2)), SnackbarHostState(), none)
    }

    @Test fun shoppingNoLists() = shot("shopping-none") {
        ShoppingContent(ShoppingUiState(ShoppingState(loaded = true)), SnackbarHostState(), none)
    }

    @Test fun shoppingTyping() = shot("shopping-typing", dark = true) {
        ShoppingContent(ShoppingUiState(ShoppingState(lists, list, loaded = true), newItem = "Latte di avena"), SnackbarHostState(), none)
    }

    @Test fun newItemForm() = shot("shopping-new-item-form") {
        ItemForm(ItemDraft(item = null, note = "Latte di avena"), listOf(dairy, fruit)) {}
    }

    @Test fun itemForm() = shot("shopping-item-form") {
        val milk = item(1, "1 l latte intero", dairy).copy(note = "intero", food = IngredientFood("f", "latte"), unit = IngredientUnit("u", "litro"))
        ItemForm(ItemDraft.of(milk), listOf(dairy, fruit)) {}
    }
}
