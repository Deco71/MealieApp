package com.decoapps.mealieapp.shared.relay

import com.decoapps.mealieapp.shared.api.MealieApiException
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException
import java.net.ConnectException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** Which way the watch's requests go in hybrid mode. */
@OptIn(ExperimentalCoroutinesApi::class)
class HybridRouteTest {

    /** Both routes write here, in order: "direct read", "phone tick"... */
    private val calls = mutableListOf<String>()

    private inner class FakeRoute(private val name: String) : WatchRoute {
        var read: suspend () -> RelayResponse = { answer(name) }
        var tick: suspend () -> Unit = {}

        override suspend fun send(request: RelayRequest): RelayResponse {
            calls += if (request.path == "/api/users/self") "$name probe" else "$name read"
            return read()
        }

        override suspend fun checkItem(itemId: String, checked: Boolean) {
            calls += "$name tick"
            tick()
        }
    }

    private val phone = FakeRoute("phone")
    private val direct = FakeRoute("direct")
    private var now: Duration = 0.seconds
    private var enabled = true

    private fun TestScope.route() = HybridRoute(phone, { direct.takeIf { enabled } }, backgroundScope, { now })

    private fun answer(body: String, status: Int = 200, type: String = "application/json") =
        RelayResponse(status, type, body.encodeToByteArray())

    private suspend fun HybridRoute.read() = send(RelayRequest("GET", "/api/recipes")).let { it.body.decodeToString() }

    /** The calls since the last time this was asked. */
    private fun newCalls() = calls.toList().also { calls.clear() }

    @Test
    fun `while off, everything goes through the phone`() = runTest {
        enabled = false
        val route = route()
        assertEquals("phone", route.read())
        route.checkItem("i", true)
        assertEquals(listOf("phone read", "phone tick"), newCalls())
    }

    @Test
    fun `the first read goes both ways, then direct if it answered`() = runTest {
        val route = route()
        route.read()
        runCurrent()
        assertEquals(setOf("direct read", "phone read"), newCalls().toSet())
        assertEquals("direct", route.read())
        assertEquals(listOf("direct read"), newCalls())
    }

    @Test
    fun `a slower direct answer still decides the route`() = runTest {
        val late = CompletableDeferred<RelayResponse>()
        direct.read = { late.await() }
        val route = route()
        assertEquals("phone", route.read())
        late.complete(answer("direct"))
        runCurrent()
        newCalls()
        assertEquals("direct", route.read())
        assertEquals(listOf("direct read"), newCalls())
    }

    @Test
    fun `a direct failure is repeated through the phone, and checked again only after a minute`() = runTest {
        val route = route()
        route.read()
        runCurrent()
        newCalls()
        direct.read = { throw IOException() }

        assertEquals("phone", route.read())
        assertEquals(listOf("direct read", "phone read"), newCalls())
        now += 59.seconds
        route.read()
        assertEquals(listOf("phone read"), newCalls())
        now += 1.seconds
        direct.read = { answer("direct") }
        route.read()
        runCurrent()
        assertEquals(setOf("direct read", "phone read"), newCalls().toSet())
        assertEquals("direct", route.read())
    }

    @Test
    fun `another network is checked at the next read`() = runTest {
        direct.read = { throw ConnectException() }
        val route = route()
        assertEquals("phone", route.read())
        direct.read = { answer("direct") }
        newCalls()
        route.recheck()
        route.read()
        runCurrent()
        assertEquals(setOf("direct read", "phone read"), newCalls().toSet())
        assertEquals("direct", route.read())
    }

    @Test
    fun `a login page or a refusal on the way does not count as Mealie`() = runTest {
        for (wrong in listOf(answer("<html>", type = "text/html; charset=utf-8"), answer("no", 403), answer("down", 502))) {
            direct.read = { wrong }
            val route = route()
            assertEquals("phone", route.read())
            runCurrent()
            newCalls()
            route.read()
            assertEquals(listOf("phone read"), newCalls())
        }
    }

    @Test
    fun `the same refusal on both routes leaves the route alone`() = runTest {
        val route = route()
        route.read()
        runCurrent()
        direct.read = { answer("gone", 404) }
        phone.read = { answer("gone", 404) }
        assertEquals("gone", route.read())
        direct.read = { answer("direct") }
        newCalls()
        assertEquals("direct", route.read())
        assertEquals(listOf("direct read"), newCalls())
    }

    @Test
    fun `without the phone, reads work directly at any time`() = runTest {
        phone.read = { throw RelayException(RelayError.NO_PHONE) }
        direct.read = { throw ConnectException() }
        val route = route()
        try {
            route.read()
            fail("both are out of reach")
        } catch (e: RelayException) {
            assertEquals(RelayError.NO_PHONE, e.error)
        }
        // The minute is not over, but nothing else can answer.
        direct.read = { answer("direct") }
        assertEquals("direct", route.read())
    }

    @Test
    fun `without the phone, what the server says is what counts`() = runTest {
        phone.read = { RelayResponse.failure(RelayError.SERVER_UNREACHABLE) }
        direct.read = { answer("token", 401) }
        assertEquals(401, route().send(RelayRequest("GET", "/api/recipes")).status)
    }

    @Test
    fun `a tick never goes both ways, a harmless read checks the route first`() = runTest {
        val route = route()
        route.checkItem("i", true)
        assertEquals(listOf("direct probe", "direct tick"), newCalls())
        route.checkItem("i", false)
        assertEquals(listOf("direct tick"), newCalls())
    }

    @Test
    fun `a slow direct route leaves the tick to the phone`() = runTest {
        direct.read = { awaitCancellation() }
        route().checkItem("i", true)
        assertEquals(listOf("direct probe", "phone tick"), newCalls())
    }

    @Test
    fun `a tick that never left is sent through the phone`() = runTest {
        direct.tick = { throw ConnectException() }
        route().checkItem("i", true)
        assertEquals(listOf("direct probe", "direct tick", "phone tick"), newCalls())
    }

    @Test
    fun `a tick that may have arrived is looked up before it is repeated`() = runTest {
        for (lost in listOf(IOException("timeout"), MealieApiException(502, ""))) {
            direct.tick = { throw lost }
            phone.read = { answer("""{"id":"i","checked":true}""") }
            route().checkItem("i", true)
            assertEquals(listOf("direct probe", "direct tick", "phone read"), newCalls())

            phone.read = { answer("""{"id":"i","checked":false}""") }
            route().checkItem("i", true)
            assertEquals(listOf("direct probe", "direct tick", "phone read", "phone tick"), newCalls())
        }
    }

    @Test
    fun `direct requests go to the user's server, images without the token`() = runTest {
        val sent = mutableListOf<Pair<String, String?>>()
        val route = DirectRoute(
            DirectAccess("https://example.lan/mealie", "secret"),
            MockEngine {
                sent += it.url.toString() to it.headers[HttpHeaders.Authorization]
                respond("{}", headers = headersOf(HttpHeaders.ContentType, "application/json"))
            },
        )
        route.send(RelayRequest("GET", "/api/recipes?page=1"))
        route.send(RelayRequest("GET", "/api/media/recipes/r/images/tiny-original.webp"))
        assertEquals("https://example.lan/mealie/api/recipes?page=1" to "Bearer secret", sent[0])
        assertEquals("https://example.lan/mealie/api/media/recipes/r/images/tiny-original.webp", sent[1].first)
        assertNull(sent[1].second)
    }

    @Test
    fun `the access survives the way to the watch`() {
        val access = RelayProtocol.decodeAccess(RelayProtocol.encodeAccess(DirectAccess("https://a", "t", "AB:CD")))
        assertEquals(listOf("https://a", "t", "AB:CD"), listOf(access.serverUrl, access.token, access.certificateSha256))
    }
}
