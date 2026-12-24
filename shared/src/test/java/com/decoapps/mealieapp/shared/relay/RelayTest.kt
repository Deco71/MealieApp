package com.decoapps.mealieapp.shared.relay

import com.decoapps.mealieapp.shared.api.MealieClient
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.get
import io.ktor.client.statement.readRawBytes
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Watch client -> RelayEngine -> protocol bytes -> phone getRaw -> mock Mealie, and back. */
class RelayTest {

    private val serverRequests = mutableListOf<HttpRequestData>()
    private val image = ByteArray(2000) { (it % 251).toByte() }

    private val phoneClient = MealieClient("https://home.lan/mealie", { "secret" }, MockEngine { request ->
        serverRequests += request
        when {
            request.url.encodedPath.endsWith(".webp") ->
                respond(image, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "image/webp"))
            request.url.encodedPath.endsWith("/mealplans") -> respond(
                """{"page":1,"per_page":50,"total":1,"total_pages":1,"items":[
                   {"id":7,"date":"2026-12-21","entryType":"dinner","title":"","recipeId":"r1",
                    "recipe":{"id":"r1","slug":"lasagne","name":"Lasagne"}}]}""",
                HttpStatusCode.OK,
                headersOf(HttpHeaders.ContentType, "application/json"),
            )
            else -> respond("""{"detail":"Not found"}""", HttpStatusCode.NotFound,
                headersOf(HttpHeaders.ContentType, "application/json"))
        }
    })

    /** What the phone's relay service does, minus the Data Layer. */
    private suspend fun phone(bytes: ByteArray): ByteArray {
        val request = RelayProtocol.decodeRequest(bytes)
        val raw = phoneClient.getRaw(request.path)
        return RelayProtocol.encodeResponse(RelayResponse(raw.status, raw.contentType, raw.body))
    }

    private val engine = RelayEngine { request ->
        RelayProtocol.decodeResponse(phone(RelayProtocol.encodeRequest(request)))
    }
    private val watchClient = MealieClient(RELAY_BASE, { "unused" }, engine)

    @Test
    fun mealPlansGoThroughThePhoneWithItsServerAndToken() = runTest {
        val entries = watchClient.mealPlans.listAll(LocalDate(2026, 12, 21), LocalDate(2026, 12, 27))

        assertEquals("Lasagne", entries.single().recipe?.name)
        val sent = serverRequests.single()
        assertEquals("home.lan", sent.url.host)
        assertTrue(sent.url.encodedPath, sent.url.encodedPath.startsWith("/mealie/api/households/mealplans"))
        assertEquals("2026-12-21", sent.url.parameters["start_date"])
        assertEquals("Bearer secret", sent.headers[HttpHeaders.Authorization])
    }

    @Test
    fun imagesKeepTheirBytes() = runTest {
        val http = HttpClient(engine)
        val bytes = http.get(watchClient.recipes.imageUrl("r1")).readRawBytes()
        assertArrayEquals(image, bytes)
    }

    @Test
    fun serverErrorsKeepTheirStatus() = runTest {
        try {
            watchClient.recipes.get("missing")
            fail("Expected an error")
        } catch (e: com.decoapps.mealieapp.shared.api.MealieNotFoundException) {
            assertEquals(404, e.status)
        }
    }

    @Test
    fun writesAreNotRelayed() = runTest {
        try {
            watchClient.recipes.delete("lasagne")
            fail("Expected an error")
        } catch (e: RelayException) {
            assertEquals(RelayError.NOT_ALLOWED, e.error)
        }
        assertTrue(serverRequests.isEmpty())
    }

    @Test
    fun phoneErrorsReachTheWatch() = runTest {
        val failing = MealieClient(RELAY_BASE, { "unused" }, RelayEngine {
            RelayProtocol.decodeResponse(RelayProtocol.encodeResponse(RelayResponse.failure(RelayError.NOT_SIGNED_IN)))
        })
        try {
            failing.users.self()
            fail("Expected an error")
        } catch (e: RelayException) {
            assertEquals(RelayError.NOT_SIGNED_IN, e.error)
        }
    }

    @Test
    fun jsonIsCompressed() {
        val body = """{"items":[${(1..200).joinToString(",") { """{"id":$it,"name":"Recipe $it"}""" }}]}"""
            .encodeToByteArray()
        val encoded = RelayProtocol.encodeResponse(RelayResponse(200, "application/json", body))
        assertTrue("${encoded.size} vs ${body.size}", encoded.size < body.size / 3)
        assertArrayEquals(body, RelayProtocol.decodeResponse(encoded).body)
    }

    private companion object {
        const val RELAY_BASE = "https://relay.invalid"
    }

    @Test
    fun `a tick keeps its item and value`() {
        val request = CheckItemRequest("20e36dcc-ef01-4ce8-a158-5ca653cf0cff", checked = false)
        assertEquals(request, RelayProtocol.decodeCheckItem(RelayProtocol.encodeCheckItem(request)))
    }
}
