package com.decoapps.mealieapp.shared.api.tls

import com.decoapps.mealieapp.shared.api.MealieClient
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

/** Against a real local HTTPS server with a self-signed certificate. */
class TrustOnFirstUseTest {

    // Issued to a name that does not match 127.0.0.1, like a home server reached by IP.
    private val certificate = HeldCertificate.Builder().commonName("mealie.home").addSubjectAlternativeName("mealie.home").build()
    private val server = MockWebServer()
    private lateinit var baseUrl: String

    @Before
    fun start() {
        server.useHttps(HandshakeCertificates.Builder().heldCertificate(certificate).build().sslSocketFactory())
        server.start()
        baseUrl = "https://127.0.0.1:${server.port}"
    }

    @After
    fun stop() = server.close()

    private fun respondUser() = server.enqueue(
        MockResponse.Builder()
            .addHeader("Content-Type", "application/json")
            .body("""{"id":"u1","username":"cook","email":"c@example.com"}""")
            .build(),
    )

    private fun client(pin: String?) = MealieClient(baseUrl, { "token" }, mealieEngine(pin))

    @Test
    fun untrustedCertificateIsRefusedAndRecognised() = runBlocking {
        try {
            client(null).users.self()
            fail("A self-signed certificate must not be trusted by default")
        } catch (e: Exception) {
            assertTrue(e.toString(), e.isUntrustedCertificate())
            assertEquals(null, e.pinMismatch())
        }
    }

    @Test
    fun fetchedFingerprintMatchesTheServerCertificate() = runBlocking {
        val info = fetchServerCertificate(baseUrl)
        assertEquals(certificate.certificate.sha256Fingerprint(), info.sha256)
        assertTrue(info.subject, "mealie.home" in info.subject)
        assertTrue(info.selfSigned)
        assertEquals(95, info.sha256.length) // 32 bytes as "AB:" groups
    }

    @Test
    fun approvedCertificateIsTrustedEvenWithAnotherName() = runBlocking {
        respondUser()
        val pin = fetchServerCertificate(baseUrl).sha256
        val user = client(pin).users.self()
        assertEquals("cook", user.username)
        assertEquals("Bearer token", server.takeRequest().headers["Authorization"])
    }

    @Test
    fun anotherCertificateIsRefused() = runBlocking {
        val other = HeldCertificate.Builder().commonName("attacker").build().certificate.sha256Fingerprint()
        try {
            client(other).users.self()
            fail("A different certificate must be refused")
        } catch (e: Exception) {
            val mismatch = requireNotNull(e.pinMismatch()) { "Expected a pin mismatch, got $e" }
            assertEquals(other, mismatch.expected)
            assertEquals(certificate.certificate.sha256Fingerprint(), mismatch.actual)
            assertFalse(e.isUntrustedCertificate())
        }
    }
}
