package com.decoapps.mealieapp.mobile.relay

import com.decoapps.mealieapp.shared.relay.RelayRequest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the phone fetches for the watch: Mealie's API, and nothing else on the server. */
class RelayFilterTest {

    private fun allowed(path: String, method: String = "GET") = RelayRequest(method, path).isAllowed()

    @Test
    fun `the watch's own requests pass`() {
        listOf(
            "/api/households/mealplans?page=1&perPage=100&start_date=2026-12-24",
            "/api/recipes/rag%C3%B9-alla-bolognese",
            "/api/media/recipes/1/images/tiny-original.webp?v=a1B2",
            "/api/media/recipes/1/assets/foto%20torta%20100%25.jpg",
        ).forEach { assertTrue(it, allowed(it)) }
    }

    @Test
    fun `nothing leaves the api, however it is written`() {
        listOf(
            "/login", "/api/../login", "/api/%2e%2e/login", "/api/%2E%2e/login", "/api/.%2e/login", "/api/%2e./login",
            "/api/x%2f..%2flogin", "/api/%2e%2e%2flogin", "/api\\..\\login", "/api/%5c%2e%2e", "/api/.\t./login", "/api/.\n./login",
            "https://elsewhere.example/api/", "/api/https://elsewhere.example",
        ).forEach { assertFalse(it, allowed(it)) }
        assertFalse(allowed("/api/recipes", method = "DELETE"))
    }
}
