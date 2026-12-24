package com.decoapps.mealieapp.mobile.data

import android.graphics.Bitmap
import coil3.ImageLoader
import coil3.request.CachePolicy
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.ImageResult
import coil3.request.SuccessResult
import com.decoapps.mealieapp.mobile.MealieApplication
import com.decoapps.mealieapp.shared.api.tls.CertificatePinMismatchException
import com.decoapps.mealieapp.shared.api.tls.isUntrustedCertificate
import com.decoapps.mealieapp.shared.api.tls.pinMismatch
import com.decoapps.mealieapp.shared.api.tls.sha256Fingerprint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream

/** The app's own image loader against real HTTPS servers with self-signed certificates. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class ServerImagesTest {

    private class Server(name: String) {
        val certificate: HeldCertificate = HeldCertificate.Builder().commonName(name).addSubjectAlternativeName(name).build()
        val pin = certificate.certificate.sha256Fingerprint()
        val web = MockWebServer().apply {
            useHttps(HandshakeCertificates.Builder().heldCertificate(certificate).build().sslSocketFactory())
            dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest) =
                    MockResponse.Builder().addHeader("Content-Type", "image/png").body(Buffer().write(photo())).build()
            }
            start()
        }
        val url = "https://127.0.0.1:${web.port}"
    }

    private val app = RuntimeEnvironment.getApplication() as MealieApplication
    private val loader: ImageLoader = app.newImageLoader(app)
    private val home = Server("mealie.home")
    private val other = Server("other.home")

    @After
    fun stop() {
        home.web.close()
        other.web.close()
    }

    private fun signIn(server: Server, pin: String?) = app.container.client(Session(server.url, "secret-token", pin))

    private fun load(url: String): ImageResult = runBlocking(Dispatchers.IO) {
        loader.execute(
            ImageRequest.Builder(app).data("$url/api/media/recipes/1/images/min-original.webp")
                .memoryCachePolicy(CachePolicy.DISABLED).diskCachePolicy(CachePolicy.DISABLED).build(),
        )
    }

    @Test
    fun `an approved certificate loads images, without sending the token`() {
        signIn(home, home.pin)
        assertTrue(load(home.url).toString(), load(home.url) is SuccessResult)
        assertNull(home.web.takeRequest().headers["Authorization"])
    }

    @Test
    fun `a certificate nobody approved does not`() {
        signIn(home, null)
        val error = load(home.url) as ErrorResult
        assertTrue(error.throwable.toString(), error.throwable.isUntrustedCertificate())
    }

    @Test
    fun `another certificate than the approved one does not`() {
        signIn(home, other.pin)
        val error = load(home.url) as ErrorResult
        val mismatch: CertificatePinMismatchException? = error.throwable.pinMismatch()
        assertEquals(home.pin, mismatch?.actual)
    }

    @Test
    fun `after signing in elsewhere the new certificate counts, and the old one no more`() {
        signIn(home, home.pin)
        assertTrue(load(home.url) is SuccessResult)
        signIn(other, other.pin)
        assertTrue(load(other.url) is SuccessResult)
        assertTrue(load(home.url) is ErrorResult)
    }

    @Test
    fun `the approved certificate is for the server only, not for other sites`() {
        // A site that presents the very same certificate at another address.
        val elsewhere = MockWebServer().apply {
            useHttps(HandshakeCertificates.Builder().heldCertificate(home.certificate).build().sslSocketFactory())
            start()
        }
        signIn(home, home.pin)
        assertTrue(load("https://127.0.0.1:${elsewhere.port}") is ErrorResult)
        elsewhere.close()
    }

    @Test
    fun `images from other sites still load`() {
        val site = MockWebServer().apply {
            dispatcher = home.web.dispatcher
            start()
        }
        signIn(home, home.pin)
        assertTrue(load("http://127.0.0.1:${site.port}") is SuccessResult)
        site.close()
    }

    private companion object {
        fun photo(): ByteArray = ByteArrayOutputStream().also {
            Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it)
        }.toByteArray()
    }
}
