package com.decoapps.mealieapp.mobile.ui.setup

import android.os.Looper
import com.decoapps.mealieapp.mobile.MealieApplication
import com.decoapps.mealieapp.mobile.data.Session
import com.decoapps.mealieapp.shared.api.tls.sha256Fingerprint
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Connecting, disconnecting and connecting again without closing the app: the view model stays the same. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SetupViewModelTest {

    private val certificate = HeldCertificate.Builder().commonName("mealie.home").addSubjectAlternativeName("mealie.home").build()
    private val server = MockWebServer().apply {
        useHttps(HandshakeCertificates.Builder().heldCertificate(certificate).build().sslSocketFactory())
        dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest) = MockResponse.Builder()
                .addHeader("Content-Type", "application/json")
                .body(if ("about" in request.target) """{"version":"v3.1.0"}""" else """{"id":"u","username":"cook","email":"c@example.com"}""")
                .build()
        }
        start()
    }
    private val url = "https://127.0.0.1:${server.port}"
    private val saved = mutableListOf<Session>()
    private val viewModel = SetupViewModel((RuntimeEnvironment.getApplication() as MealieApplication).container) { saved += it }
    private val state get() = viewModel.state.value

    @After
    fun stop() = server.close()

    @Test
    fun `once connected it forgets the token and the approved certificate, not the address`() {
        viewModel.onUrlChange(url)
        viewModel.onTokenChange("secret-token")
        viewModel.connect()
        waitUntil("the certificate question") { state.untrustedCertificate != null }
        viewModel.trustCertificate()
        waitUntil("the session") { saved.size == 1 && !state.connecting }
        assertEquals(Session(url, "secret-token", certificate.certificate.sha256Fingerprint()), saved.single())

        assertEquals("", state.token)
        assertEquals(url, state.url)
        assertFalse(viewModel.canConnect)

        // After disconnecting: the certificate is asked again, so a new one can be approved.
        viewModel.onTokenChange("secret-token")
        viewModel.connect()
        waitUntil("the certificate question again") { state.untrustedCertificate != null }
        assertEquals(1, saved.size)
    }

    private fun waitUntil(what: String, condition: () -> Boolean) {
        repeat(500) {
            shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return
            Thread.sleep(10)
        }
        fail("Timed out waiting for: $what ($state)")
    }
}
