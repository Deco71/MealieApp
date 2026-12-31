package com.decoapps.mealieapp.mobile.ui.mealplan

import android.os.Looper
import com.decoapps.mealieapp.mobile.R
import com.decoapps.mealieapp.shared.api.MealieClient
import com.decoapps.mealieapp.shared.api.OrganizerKind
import com.decoapps.mealieapp.shared.api.model.PlanEntryType
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.Parameters
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration
import java.util.Collections

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MealPlannerViewModelTest {

    private val monday = LocalDate(2026, 12, 21)
    private val tuesday = LocalDate(2026, 12, 22)

    /** Days the server has saved, in order. */
    private val saved: MutableList<String> = Collections.synchronizedList(mutableListOf())

    private val searches: MutableList<Parameters> = Collections.synchronizedList(mutableListOf())

    @Volatile private var failOn: String? = null
    @Volatile private var plansRead = 0
    @Volatile private var puts = 0
    @Volatile private var scale = 1.0
    @Volatile private var failMove = false
    @Volatile private var moved: JsonObject? = null
    @Volatile private var order: String? = null
    @Volatile private var created: JsonObject? = null
    /** The server answers a new order only once this is complete. */
    private val orderAccepted = CompletableDeferred<Unit>()

    /** Deletions and random meals are answered only once this is complete. */
    private val serverReady = CompletableDeferred<Unit>()
    @Volatile private var deleted: String? = null
    @Volatile private var random: String? = null

    private val server = MockEngine { request ->
        val json = headersOf(HttpHeaders.ContentType, "application/json")
        val path = request.url.encodedPath
        when {
            path.endsWith("/organizers/tags") ->
                respond("""{"page":1,"per_page":-1,"total":1,"total_pages":1,"items":[$SUMMER]}""", headers = json)
            path.endsWith("/api/recipes") -> {
                searches += request.url.parameters
                respond("""{"page":1,"per_page":30,"total":1,"total_pages":1,"items":[{"id":"r","name":"Ragù","slug":"ragu"}]}""", headers = json)
            }
            path.endsWith("/mealplans/random") -> {
                serverReady.await()
                random = entry(9, "2026-12-21")
                respond(random!!, HttpStatusCode.Created, json)
            }
            request.method == HttpMethod.Delete && "mealplans" !in path -> respond("null", headers = json)
            request.method == HttpMethod.Delete -> {
                serverReady.await()
                if (failMove) respond("""{"detail":"broken"}""", HttpStatusCode.InternalServerError, json)
                else { deleted = path; saved.clear(); respond("null", headers = json) }
            }
            "shopping" in path -> respond("""{"detail":"broken"}""", HttpStatusCode.InternalServerError, json)
            path.endsWith("/mealplans/reorder") -> {
                orderAccepted.await()
                order = (request.body as TextContent).text
                respond("[]", headers = json)
            }
            path.endsWith("/mealplans/1") -> {
                if (request.method == HttpMethod.Put && failMove) {
                    respond("""{"detail":"broken"}""", HttpStatusCode.InternalServerError, json)
                } else {
                    if (request.method == HttpMethod.Put) {
                        puts++
                        moved = Json.parseToJsonElement((request.body as TextContent).text).jsonObject
                        saved[0] = moved!!["date"]!!.jsonPrimitive.content
                    }
                    respond(stored(1, saved[0]), headers = json)
                }
            }
            request.method == HttpMethod.Post -> {
                created = Json.parseToJsonElement((request.body as TextContent).text).jsonObject
                val day = created!!["date"]!!.jsonPrimitive.content
                if (day == failOn) {
                    respond("""{"detail":"broken"}""", HttpStatusCode.InternalServerError, json)
                } else {
                    saved += day
                    respond(entry(saved.size, day), HttpStatusCode.Created, json)
                }
            }
            else -> {
                plansRead++
                val items = saved.toList().mapIndexed { i, day -> stored(i + 1, day) } + listOfNotNull(random)
                respond("""{"page":1,"per_page":100,"total":${items.size},"total_pages":1,"items":$items}""", headers = json)
            }
        }
    }

    /** What was saved, as Mealie would give it back: its answer may come before the test looks. */
    private fun stored(id: Int, day: String) = moved?.takeIf { id == 1 }?.toString() ?: entry(id, day)

    private fun entry(id: Int, day: String) =
        """{"id":$id,"date":"$day","entryType":"dinner","recipeScale":$scale,"title":"Pizza","text":"","groupId":"g","userId":"u","householdId":"h"}"""

    private val client = MealieClient("https://mealie.test", { "token" }, server)
    private val viewModel = MealPlannerViewModel(client, monday)

    private fun fillForm(vararg days: LocalDate) {
        viewModel.openNewAnyTime()
        viewModel.editEditor { it.copy(mode = EditorMode.NOTE, title = "Pizza", wholeWeek = false, dates = days.toList()) }
    }

    private fun saveAndWait() {
        viewModel.saveEditor()
        waitUntil("the save to end") { viewModel.state.value.editor?.saving != true }
    }

    @Test
    fun `after an error only the days not saved are tried again`() {
        fillForm(monday, tuesday)
        failOn = "2026-12-22"
        val readsBefore = plansRead
        saveAndWait()

        assertEquals("only what is missing stays in the form", listOf(tuesday), viewModel.state.value.editor?.dates)
        assertEquals(R.string.error_server, viewModel.state.value.message?.message)
        waitUntil("the plan to show the saved day") { plansRead > readsBefore && viewModel.state.value.entries.any { it.date == monday } }

        failOn = null
        saveAndWait()
        assertEquals(listOf("2026-12-21", "2026-12-22"), saved.toList())
        assertNull(viewModel.state.value.editor)
    }

    @Test
    fun `the main button proposes the whole week, saved once whatever the days`() {
        viewModel.openNewAnyTime()
        val editor = viewModel.state.value.editor!!
        assertTrue(editor.anyTime && editor.wholeWeek)
        assertTrue("the week of today", monday in editor.week..editor.week + DatePeriod(days = 6))

        viewModel.editEditor { it.copy(mode = EditorMode.NOTE, title = "Pizza", dates = listOf(monday, tuesday), week = monday) }
        saveAndWait()
        assertEquals(listOf("2026-12-21"), saved.toList())
        assertEquals("2026-12-27", created!!["endDate"]!!.jsonPrimitive.content)
    }

    @Test
    fun `the button of a day asks for no week and no other days`() {
        viewModel.openNew(tuesday)
        val editor = viewModel.state.value.editor!!
        assertFalse(editor.anyTime || editor.wholeWeek)
        assertEquals(listOf(tuesday), editor.startDates)
    }

    @Test
    fun `when nothing was saved the form stays as it was`() {
        fillForm(monday)
        failOn = "2026-12-21"
        saveAndWait()
        assertEquals(listOf(monday), viewModel.state.value.editor?.dates)
        assertFalse(viewModel.state.value.editor!!.saving)
        assertNotNull(viewModel.state.value.message)
    }

    @Test
    fun `recipes are searched by words and filter together`() {
        viewModel.openNew(monday)
        viewModel.openOrganizers(OrganizerKind.TAG)
        waitUntil("the tags") { viewModel.state.value.editor?.organizerPicker?.options != null }
        val summer = viewModel.state.value.editor!!.organizerPicker!!.options!!.single()
        viewModel.setFilter(viewModel.state.value.editor!!.filter.toggled(OrganizerKind.TAG, summer))
        viewModel.search("rag")
        waitUntil("the search") { searches.any { it["search"] == "rag" } && viewModel.state.value.editor?.searching == false }
        // Not the last one received: a search given up on may arrive late.
        assertEquals("t1", searches.single { it["search"] == "rag" }["tags"])
        assertEquals("Ragù", viewModel.state.value.editor!!.results.single().name)

        viewModel.closeEditor()
        viewModel.openNew(monday)
        assertEquals("a new form has no filter", 0, viewModel.state.value.editor!!.filter.count)
    }

    @Test
    fun `editing a meal leaves its servings alone`() {
        scale = 2.5
        plannedOnMonday()
        viewModel.openEdit(viewModel.state.value.entries.single())
        viewModel.editEditor { it.copy(title = "Pizza bianca") }
        saveAndWait()
        assertEquals("Pizza bianca", moved!!["title"]!!.jsonPrimitive.content)
        assertEquals("2.5", moved!!["recipeScale"]!!.jsonPrimitive.content)
    }

    private fun plannedOnMonday() {
        saved += "2026-12-21"
        viewModel.refresh()
        waitUntil("the plan") { viewModel.state.value.entries.size == saved.size }
    }

    @Test
    fun `a meal moved to another day shows there at once and is saved with all its fields`() {
        plannedOnMonday()
        viewModel.place(viewModel.state.value.entries.single(), PlanDrop(PlanSlot(tuesday), PlanEntryType.DINNER, 0))
        assertEquals(listOf(tuesday), viewModel.state.value.layout.days.filter { !it.isEmpty }.map { it.date })

        waitUntil("the save") { moved != null && !viewModel.state.value.loading }
        assertEquals("2026-12-22", moved!!["date"]!!.jsonPrimitive.content)
        assertEquals(JsonNull, moved!!["endDate"])
        assertNull("alone on its day, it has no order to save", order)
        assertEquals("u", moved!!["userId"]!!.jsonPrimitive.content)
        assertEquals(tuesday, viewModel.state.value.entries.single().date)
    }

    @Test
    fun `a removed meal goes at once, before the server answers`() {
        plannedOnMonday()
        viewModel.delete(viewModel.state.value.entries.single())
        assertTrue(viewModel.state.value.entries.isEmpty())
        assertFalse("nothing to wait for", viewModel.state.value.loading)
        assertNull(deleted)
        val before = plansRead
        serverReady.complete(Unit)
        waitUntil("the check") { deleted != null && plansRead > before }
        assertTrue(viewModel.state.value.entries.isEmpty())
    }

    @Test
    fun `a removal the server refuses is undone`() {
        plannedOnMonday()
        failMove = true
        viewModel.delete(viewModel.state.value.entries.single())
        serverReady.complete(Unit)
        waitUntil("the meal to come back") { viewModel.state.value.entries.size == 1 }
        assertEquals(R.string.error_server, viewModel.state.value.message?.message)
    }

    @Test
    fun `servings tapped quickly are saved once, when the taps are over`() {
        plannedOnMonday()
        repeat(3) { viewModel.changeServings(viewModel.state.value.entries.single(), up = true) }
        assertEquals(2.5, viewModel.state.value.entries.single().recipeScale, 0.0)
        val before = plansRead
        waitUntil("the save and the check") { plansRead > before && moved != null }
        assertEquals("2.5", moved!!["recipeScale"]!!.jsonPrimitive.content)
        assertEquals(1, puts)
        assertEquals(2.5, viewModel.state.value.entries.single().recipeScale, 0.0)
    }

    @Test
    fun `one more and one less sends nothing`() {
        plannedOnMonday()
        val before = plansRead
        viewModel.changeServings(viewModel.state.value.entries.single(), up = true)
        viewModel.changeServings(viewModel.state.value.entries.single(), up = false)
        waitUntil("the taps to be over") { plansRead > before }
        assertEquals(0, puts)
    }

    @Test
    fun `servings of a meal removed right after are not sent`() {
        plannedOnMonday()
        viewModel.changeServings(viewModel.state.value.entries.single(), up = true)
        viewModel.delete(viewModel.state.value.entries.single())
        serverReady.complete(Unit)
        val before = plansRead
        waitUntil("the check") { deleted != null && plansRead > before }
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        assertEquals(0, puts)
        assertNull(viewModel.state.value.message)
    }

    @Test
    fun `the meal to replace waits, then the new one takes its place`() {
        plannedOnMonday()
        viewModel.replaceWithRandom(viewModel.state.value.entries.single())
        assertEquals(setOf(1), viewModel.state.value.replacing)
        assertTrue("the screen says it is working", viewModel.state.value.loading)
        serverReady.complete(Unit)
        waitUntil("the new meal") { viewModel.state.value.entries.map { it.id } == listOf(9) }
        waitUntil("the end") { viewModel.state.value.replacing.isEmpty() && deleted != null }
        assertTrue(deleted!!.endsWith("/mealplans/1"))
    }

    @Test
    fun `a dinner moved to lunch changes type, and keeps its day`() {
        plannedOnMonday()
        viewModel.place(viewModel.state.value.entries.single(), PlanDrop(PlanSlot(monday), PlanEntryType.LUNCH, 0))
        assertEquals(PlanEntryType.LUNCH, viewModel.state.value.layout.days.first().sections.single().type)
        waitUntil("the save") { moved != null && !viewModel.state.value.loading }
        assertEquals("lunch", moved!!["entryType"]!!.jsonPrimitive.content)
        assertEquals("2026-12-21", moved!!["date"]!!.jsonPrimitive.content)
        assertNull("alone at lunch, it has no order to save", order)
    }

    @Test
    fun `a new order within the day shows at once and is sent whole`() {
        saved += "2026-12-21"
        plannedOnMonday()
        viewModel.place(viewModel.state.value.entries.first { it.id == 2 }, PlanDrop(PlanSlot(monday), PlanEntryType.DINNER, 0))
        val shown = viewModel.state.value.layout.days.first().sections.single().entries
        assertEquals(listOf(2, 1), shown.map { it.id })

        orderAccepted.complete(Unit)
        waitUntil("the save") { order != null }
        val day = Json.parseToJsonElement(order!!).jsonArray.single().jsonObject
        assertEquals("[2,1]", day.values.single { it is JsonArray }.toString())
        assertNull("its day did not change", moved)
    }

    @Test
    fun `a move the server refuses is undone`() {
        plannedOnMonday()
        failMove = true
        viewModel.place(viewModel.state.value.entries.single(), PlanDrop(PlanSlot(tuesday), PlanEntryType.DINNER, 0))
        waitUntil("the meal to go back") { viewModel.state.value.entries.single().date == monday }
        assertEquals(R.string.error_server, viewModel.state.value.message?.message)
    }

    @Test
    fun `the plan is read again when a recipe is deleted`() {
        waitUntil("the first load") { plansRead > 0 && !viewModel.state.value.loading }
        val before = plansRead
        runBlocking { client.recipes.delete("ragu") }
        waitUntil("another load") { plansRead > before && !viewModel.state.value.loading }
    }

    @Test
    fun `the shopping list dialog closes when the lists cannot be loaded`() {
        viewModel.openShoppingPicker(ShoppingTarget.Day(monday))
        waitUntil("the error") { viewModel.state.value.message != null }
        assertNull(viewModel.state.value.shoppingPicker)
        assertEquals(R.string.error_server, viewModel.state.value.message?.message)
    }

    private fun waitUntil(what: String, condition: () -> Boolean) {
        repeat(300) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(10))
            if (condition()) return
            Thread.sleep(10)
        }
        fail("Timed out waiting for: $what")
    }

    private companion object {
        const val SUMMER = """{"id":"t1","name":"Summer","slug":"summer"}"""
    }
}
