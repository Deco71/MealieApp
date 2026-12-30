package com.decoapps.mealieapp.mobile.ui.recipe

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Looper
import androidx.compose.material3.Surface
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import coil3.ColorImage
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.test.FakeImageLoaderEngine
import coil3.test.default
import com.decoapps.mealieapp.mobile.R
import com.decoapps.mealieapp.mobile.theme.AppTheme
import com.decoapps.mealieapp.shared.api.MealieClient
import com.github.takahirom.roborazzi.captureRoboImage
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList

/** "I cooked it today": nothing is saved before the form is, and a failure halfway never saves twice. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [31, 36], qualifiers = "w411dp-h891dp-xxhdpi")
class RecipeMadeTest {

    @get:Rule
    val compose = createComposeRule()

    /** Changes the server was asked for: "METHOD path body". */
    private val changes = CopyOnWriteArrayList<String>()

    @Volatile private var imageFails = false
    @Volatile private var lastMade = "null"

    private val client = MealieClient("https://mealie.test", { "token" }, MockEngine { request ->
        val path = request.url.encodedPath
        if (request.method != HttpMethod.Get) changes += "${request.method.value} $path ${request.body.toByteArray().decodeToString()}"
        val json = headersOf(HttpHeaders.ContentType, "application/json")
        when {
            path == "/api/users/self" -> respond("""{"id":"u","fullName":"Anna"}""", headers = json)
            path == "/api/households/self/recipes/torta" -> respond("""{"recipeId":"r","lastMade":$lastMade}""", headers = json)
            path == "/api/recipes/timeline/events" -> respond("""{"id":"e1"}""", HttpStatusCode.Created, json)
            path.endsWith("/image") ->
                if (imageFails) respond("""{"detail":"broken"}""", HttpStatusCode.InternalServerError, json)
                else respond("""{"image":"has image"}""", headers = json)
            else -> respond("""{"id":"r","name":"Torta","slug":"torta"}""", headers = json)
        }
    })

    private fun opened() = RecipeDetailViewModel(client, "torta").also { viewModel ->
        waitUntil("the recipe") { viewModel.state.value.recipe != null }
        viewModel.openMade()
    }

    @Test
    fun `the event, the date and the photo are saved only on save`() {
        val viewModel = opened()
        viewModel.editMade { it.copy(date = LocalDate(2026, 12, 24), comment = " Ottima ") }
        viewModel.setMadePhoto { "PHOTO".toByteArray() }
        waitUntil("the photo") { viewModel.state.value.made?.photo != null && !viewModel.state.value.made!!.readingPhoto }
        assertTrue("nothing is saved yet", changes.isEmpty())

        viewModel.saveMade { "$it made this" }
        waitUntil("the save") { viewModel.state.value.made == null }

        assertEquals(R.string.made_done, viewModel.state.value.message?.message)
        val (event, date, photo) = changes.also { assertEquals(3, it.size) }
        assertTrue(event, event.startsWith("POST /api/recipes/timeline/events "))
        listOf("\"recipeId\":\"r\"", "\"subject\":\"Anna made this\"", "\"eventType\":\"comment\"", "\"eventMessage\":\"Ottima\"")
            .forEach { assertTrue("$it in $event", it in event) }
        assertTrue(date, date.startsWith("PATCH /api/recipes/torta/last-made ") && "2026-12-2" in date)
        assertTrue(photo, photo.startsWith("PUT /api/recipes/timeline/events/e1/image "))
        listOf("PHOTO", "name=\"image\"", "filename=\"image.jpg\"", "name=\"extension\"").forEach { assertTrue("$it in $photo", it in photo) }
    }

    @Test
    fun `after a failed photo, saving again does not add a second event`() {
        val viewModel = opened()
        viewModel.setMadePhoto { "PHOTO".toByteArray() }
        waitUntil("the photo") { viewModel.state.value.made?.readingPhoto == false }
        imageFails = true
        viewModel.saveMade { it }
        waitUntil("the error") { viewModel.state.value.made?.error != null }
        assertEquals("e1", viewModel.state.value.made!!.eventId)

        imageFails = false
        viewModel.saveMade { it }
        waitUntil("the save") { viewModel.state.value.made == null }
        assertEquals(1, changes.count { it.startsWith("POST") })
    }

    @Test
    fun `cooked again since then, the last time stays`() {
        lastMade = "\"2099-01-01T00:00:00Z\""
        val viewModel = opened()
        viewModel.saveMade { it }
        waitUntil("the save") { viewModel.state.value.made == null }
        assertEquals(listOf("POST"), changes.map { it.substringBefore(' ') })
    }

    @Test
    fun `a photo that cannot be read is said in the form`() {
        val viewModel = opened()
        viewModel.setMadePhoto { error("not a picture") }
        waitUntil("the error") { viewModel.state.value.made?.error != null }
        assertNull(viewModel.state.value.made!!.photo)
    }

    @Test
    fun `photos are made smaller, keeping their shape`() {
        val file = File(RuntimeEnvironment.getApplication().cacheDir, "big.png")
        file.outputStream().use { Bitmap.createBitmap(4096, 2048, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }
        val jpeg = runBlocking { readPhoto(RuntimeEnvironment.getApplication(), Uri.fromFile(file)) }
        val read = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size)
        assertEquals(2048 to 1024, read.width to read.height)
    }

    @Test
    fun `the camera gets an address it can write to`() {
        assertNotNull(cameraUri(RuntimeEnvironment.getApplication()))
    }

    @OptIn(DelicateCoilApi::class)
    @Test
    fun `the form`() {
        val engine = FakeImageLoaderEngine.Builder().default(ColorImage(0xFFE58325.toInt(), width = 1600, height = 900)).build()
        SingletonImageLoader.setUnsafe(ImageLoader.Builder(RuntimeEnvironment.getApplication()).components { add(engine) }.build())
        var saved = false
        val form = MadeForm(LocalDate(2026, 12, 29), comment = "Più sale la prossima volta", photo = byteArrayOf(1))
        compose.setContent { AppTheme { Surface { MadeContent(form, {}, {}, {}, onSave = { saved = true }, onDismiss = {}) } } }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/recipe-made.png")
        compose.onNodeWithText("Save").performClick()
        assertTrue(saved)
    }

    @Test
    fun `once the event is saved its comment cannot change`() {
        val form = MadeForm(LocalDate(2026, 12, 29), comment = "Ottima", eventId = "e1")
        compose.setContent { AppTheme { Surface { MadeContent(form, {}, {}, null, {}, {}) } } }
        compose.onNodeWithText("Ottima").assertIsNotEnabled()
        compose.onNodeWithText("Take a photo").assertDoesNotExist()
    }

    private fun waitUntil(what: String, condition: () -> Boolean) {
        repeat(300) {
            shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return
            Thread.sleep(10)
        }
        fail("Timed out waiting for: $what")
    }
}
