package com.decoapps.mealieapp.shared.api

import com.decoapps.mealieapp.shared.api.model.MealPlanEntryCreate
import com.decoapps.mealieapp.shared.api.model.PlanEntryType
import com.decoapps.mealieapp.shared.api.model.ShoppingListItemCreate
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class MealieClientTest {

    private val requests = mutableListOf<HttpRequestData>()

    private fun client(
        baseUrl: String = "https://mealie.test",
        token: String? = "secret",
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
    ) = MealieClient(baseUrl, { token }, MockEngine { request ->
        requests += request
        handler(request)
    })

    private fun MockRequestHandleScope.json(body: String, status: HttpStatusCode = HttpStatusCode.OK) =
        respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))

    private fun HttpRequestData.jsonBody(): JsonObject =
        Json.parseToJsonElement((body as OutgoingContent.ByteArrayContent).bytes().decodeToString()).jsonObject

    @Test
    fun `checkServer accepts v3 and sends no token`() = runTest {
        val info = client { json("""{"version":"v3.33.0","production":true,"extra":1}""") }.app.checkServer()

        assertEquals("v3.33.0", info.version)
        assertEquals("https://mealie.test/api/app/about", requests.single().url.toString())
        assertNull(requests.single().headers[HttpHeaders.Authorization])
    }

    @Test
    fun `checkServer rejects v2`() = runTest {
        try {
            client { json("""{"version":"v2.8.0"}""") }.app.checkServer()
            fail("Expected UnsupportedServerException")
        } catch (e: UnsupportedServerException) {
            assertEquals("v2.8.0", e.version)
        }
    }

    @Test
    fun `majorVersion parses usual formats`() {
        assertEquals(3, AppApi.majorVersion("v3.33.0"))
        assertEquals(3, AppApi.majorVersion("3.1"))
        assertNull(AppApi.majorVersion("nightly"))
    }

    @Test
    fun `base url keeps a sub path and gets https when no scheme`() = runTest {
        client(baseUrl = "example.lan/mealie/") { json("""{"version":"3.0.0"}""") }.app.about()

        assertEquals("https://example.lan/mealie/api/app/about", requests.single().url.toString())
    }

    @Test
    fun `recipes list sends token, paging and filters`() = runTest {
        val page = client {
            json(
                """{"page":1,"per_page":2,"total":3,"total_pages":2,"items":[
                  {"id":"r1","name":"Pasta","slug":"pasta","tags":[{"id":"t1","name":"Quick","slug":"quick"}],
                   "orgURL":"https://x","dateAdded":"2026-12-01","unknownField":true},
                  {"id":"r2","name":"Soup","slug":"soup","rating":null}]}"""
            )
        }.recipes.list(perPage = 2, search = "pa", tags = listOf("quick", "vegan"))

        val request = requests.single()
        assertEquals("Bearer secret", request.headers[HttpHeaders.Authorization])
        assertEquals("/api/recipes", request.url.encodedPath)
        assertEquals("2", request.url.parameters["perPage"])
        assertEquals("pa", request.url.parameters["search"])
        assertEquals(listOf("quick", "vegan"), request.url.parameters.getAll("tags"))
        assertEquals(2, page.items.size)
        assertTrue(page.hasNext)
        assertEquals("https://x", page.items[0].orgUrl)
        assertEquals(LocalDate(2026, 12, 1), page.items[0].dateAdded)
    }

    @Test
    fun `recipes can be asked with all the chosen tags, or any of the categories`() = runTest {
        client { json("""{"page":1,"items":[]}""") }.recipes
            .list(categories = listOf("c1", "c2"), tags = listOf("t1", "t2"), requireAll = setOf(OrganizerKind.TAG))

        val parameters = requests.single().url.parameters
        assertEquals("true", parameters["requireAllTags"])
        assertNull(parameters["requireAllCategories"])
        assertEquals(listOf("c1", "c2"), parameters.getAll("categories"))
    }

    @Test
    fun `organizers are read all at once and created by name`() = runTest {
        val api = client { request ->
            json(if (request.method == HttpMethod.Post) """{"id":"n","name":"Veloce"}""" else """{"page":1,"items":[{"id":"t","name":"Estate"}]}""")
        }.organizers
        assertEquals(listOf("Estate"), api.all(OrganizerKind.TAG).map { it.refName })
        assertEquals("n", api.create(OrganizerKind.CATEGORY, " Veloce ").refId)

        assertEquals("/api/organizers/tags", requests[0].url.encodedPath)
        assertEquals("-1", requests[0].url.parameters["perPage"])
        assertEquals("/api/organizers/categories", requests[1].url.encodedPath)
        assertEquals("Veloce", requests[1].jsonBody()["name"]!!.jsonPrimitive.content)
    }

    @Test
    fun `recipe detail parses ingredients and steps`() = runTest {
        val recipe = client {
            json(
                """{"id":"r1","name":"Pasta","slug":"pasta",
                  "recipeIngredient":[{"quantity":2,"unit":{"name":"cup","abbreviation":"c"},
                     "food":{"name":"flour"},"display":"2 c flour","referenceId":"i1"}],
                  "recipeInstructions":[{"id":"s1","title":"","text":"Mix"}],
                  "nutrition":{"calories":"100"}}"""
            )
        }.recipes.get("pasta")

        assertEquals("/api/recipes/pasta", requests.single().url.encodedPath)
        assertEquals("2 c flour", recipe.recipeIngredient.single().display)
        assertEquals("flour", recipe.recipeIngredient.single().food?.name)
        assertEquals("Mix", recipe.recipeInstructions.single().text)
    }

    @Test
    fun `meal plan create sends entry type and date`() = runTest {
        val entry = client {
            json("""{"id":7,"date":"2026-12-21","entryType":"dinner","title":"Pizza night","groupId":"g","userId":"u"}""")
        }.mealPlans.create(MealPlanEntryCreate(date = LocalDate(2026, 12, 21), title = "Pizza night"))

        val request = requests.single()
        assertEquals(HttpMethod.Post, request.method)
        val body = request.jsonBody()
        assertEquals("2026-12-21", body["date"]!!.jsonPrimitive.content)
        assertEquals("dinner", body["entryType"]!!.jsonPrimitive.content)
        assertFalse("null recipeId must not be sent", "recipeId" in body)
        assertEquals(PlanEntryType.DINNER, entry.entryType)
    }

    @Test
    fun `meal plan list sends date range`() = runTest {
        client { json("""{"page":1,"total_pages":1,"items":[]}""") }
            .mealPlans.listAll(LocalDate(2026, 12, 21), LocalDate(2026, 12, 27))

        val params = requests.single().url.parameters
        assertEquals("2026-12-21", params["start_date"])
        assertEquals("2026-12-27", params["end_date"])
    }

    @Test
    fun `setChecked keeps the fields the app does not know`() = runTest {
        val items = client { request ->
            when (request.method) {
                HttpMethod.Get -> json(
                    """{"id":"i1","shoppingListId":"l1","checked":false,"note":"milk",
                       "foodId":"f1","recipeReferences":[{"id":"rr1"}],"futureField":"keep me"}"""
                )
                else -> json(
                    """{"createdItems":[],"updatedItems":[{"id":"i1","shoppingListId":"l1","checked":true,"note":"milk"}],
                       "deletedItems":[]}"""
                )
            }
        }.shoppingLists.setChecked("i1", checked = true)

        assertEquals(listOf(HttpMethod.Get, HttpMethod.Put), requests.map { it.method })
        assertEquals("/api/households/shopping/items/i1", requests[1].url.encodedPath)
        val sent = requests[1].jsonBody()
        assertTrue(sent["checked"]!!.jsonPrimitive.boolean)
        assertEquals("keep me", sent["futureField"]!!.jsonPrimitive.content)
        assertEquals("f1", sent["foodId"]!!.jsonPrimitive.content)
        assertTrue(items.single().checked)
    }

    @Test
    fun `adding an item that is already on the list returns the merged one`() = runTest {
        val item = client {
            json("""{"createdItems":[],"updatedItems":[{"id":"i1","shoppingListId":"l1","note":"milk","display":"3 milk"}],"deletedItems":[]}""")
        }.shoppingLists.addItem(ShoppingListItemCreate("l1", "milk"))
        assertEquals("3 milk", item.text)
    }

    @Test
    fun `editItem changes the label by id and keeps the food`() = runTest {
        client { request ->
            if (request.method == HttpMethod.Get) {
                json("""{"id":"i1","shoppingListId":"l1","note":"","foodId":"f1","food":{"id":"f1","name":"milk"},"labelId":"old","label":{"id":"old","name":"Old"}}""")
            } else {
                json("""{"createdItems":[],"updatedItems":[],"deletedItems":[]}""")
            }
        }.shoppingLists.editItem("i1", "fresh", 2.0, null)
        val sent = requests[1].jsonBody()
        assertFalse("label" in sent)
        assertEquals("fresh", sent["note"]!!.jsonPrimitive.content)
        assertEquals("f1", sent["foodId"]!!.jsonPrimitive.content)
        assertEquals(kotlinx.serialization.json.JsonNull, sent["labelId"])
    }

    @Test
    fun `deleteItems sends every id`() = runTest {
        client { json("{}") }.shoppingLists.deleteItems(listOf("i1", "i2"))
        assertEquals(HttpMethod.Delete, requests.single().method)
        assertEquals(listOf("i1", "i2"), requests.single().url.parameters.getAll("ids"))
    }

    @Test
    fun `401 becomes MealieUnauthorizedException with Mealie's detail`() = runTest {
        try {
            client { json("""{"detail":"Could not validate credentials"}""", HttpStatusCode.Unauthorized) }
                .users.self()
            fail("Expected MealieUnauthorizedException")
        } catch (e: MealieUnauthorizedException) {
            assertEquals(401, e.status)
            assertEquals("Could not validate credentials", e.message)
        }
    }

    @Test
    fun `404 with object detail`() = runTest {
        try {
            client { json("""{"detail":{"message":"Recipe not found"}}""", HttpStatusCode.NotFound) }
                .recipes.get("missing")
            fail("Expected MealieNotFoundException")
        } catch (e: MealieNotFoundException) {
            assertEquals("Recipe not found", e.message)
        }
    }

    @Test
    fun `no token fails before any request`() = runTest {
        try {
            client(token = null) { json("{}") }.users.self()
            fail("Expected MealieUnauthorizedException")
        } catch (e: MealieUnauthorizedException) {
            assertTrue(requests.isEmpty())
        }
    }

    @Test
    fun `importFromUrl posts the url and returns the slug`() = runTest {
        val slug = client { json("\"pasta-al-pomodoro\"", HttpStatusCode.Created) }
            .recipes.importFromUrl(" https://example.com/pasta ", includeTags = true)

        assertEquals("pasta-al-pomodoro", slug)
        val request = requests.single()
        assertEquals(HttpMethod.Post, request.method)
        assertEquals("https://mealie.test/api/recipes/create/url", request.url.toString())
        val body = request.jsonBody()
        assertEquals("https://example.com/pasta", body["url"]!!.jsonPrimitive.content)
        assertTrue(body["includeTags"]!!.jsonPrimitive.boolean)
        assertFalse(body["includeCategories"]!!.jsonPrimitive.boolean)
    }

    @Test
    fun `units asks for all of them`() = runTest {
        val units = client { json("""{"page":1,"per_page":-1,"total":1,"total_pages":1,"items":[{"id":"u1","name":"cup","x":1}]}""") }
            .ingredients.units()

        assertEquals("cup", units.single().refName)
        assertEquals("-1", requests.single().url.parameters["perPage"])
    }
}
