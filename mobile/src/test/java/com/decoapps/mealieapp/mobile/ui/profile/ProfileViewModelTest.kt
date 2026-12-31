package com.decoapps.mealieapp.mobile.ui.profile

import android.os.Looper
import com.decoapps.mealieapp.mobile.R
import com.decoapps.mealieapp.mobile.data.Account
import com.decoapps.mealieapp.shared.api.MealieClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ProfileViewModelTest {

    @Volatile private var user = Json.parseToJsonElement(
        """{"id":"u1","username":"giulia","fullName":"Giulia","email":"g@example.com","canInvite":true,"future":"kept","cacheKey":"1"}""",
    ).jsonObject
    @Volatile private var refuse = false
    @Volatile private var upload = ""

    private val client = MealieClient("https://mealie.test", { "t" }, MockEngine { request ->
        val json = headersOf(HttpHeaders.ContentType, "application/json")
        when (request.method to request.url.encodedPath) {
            HttpMethod.Get to "/api/users/self" -> respond(user.toString(), headers = json)
            HttpMethod.Put to "/api/users/u1" -> if (refuse) {
                respond("""{"detail":{"message":"Failed to update user"}}""", HttpStatusCode.BadRequest, json)
            } else {
                user = Json.parseToJsonElement((request.body as TextContent).text).jsonObject
                respond("""{"message":"User updated"}""", headers = json)
            }
            HttpMethod.Post to "/api/users/u1/image" -> {
                upload = request.body.toByteArray().decodeToString()
                user = JsonObject(user + ("cacheKey" to JsonPrimitive("2")))
                respond("null", headers = json)
            }
            else -> error("Unexpected ${request.method.value} ${request.url.encodedPath}")
        }
    })
    private val account = Account(client)
    private val viewModel = ProfileViewModel(account)
    private val state get() = viewModel.state.value

    private fun loaded() = waitUntil("the user") { state.user != null }

    @Test
    fun `new names are saved with everything else as it was`() {
        loaded()
        viewModel.edit(state.form.copy(fullName = " Giulia Rossi "))
        viewModel.save()
        waitUntil("the save") { state.message != null }
        assertEquals(R.string.profile_saved, state.message?.message)
        assertEquals("Giulia Rossi", user["fullName"]!!.jsonPrimitive.content)
        assertEquals("kept", user["future"]!!.jsonPrimitive.content)
        assertEquals("the tabs show it too", "Giulia Rossi", account.user.value?.fullName)
        assertFalse("nothing left to save", state.changed)
    }

    @Test
    fun `a name already taken is explained, and what was typed stays`() {
        loaded()
        refuse = true
        viewModel.edit(state.form.copy(username = "admin"))
        viewModel.save()
        waitUntil("the answer") { state.message != null }
        assertEquals(R.string.profile_refused, state.message?.message)
        assertEquals("admin", state.form.username)
        assertTrue(state.canSave)
    }

    @Test
    fun `a new photo changes the picture's address, not what is being typed`() {
        loaded()
        viewModel.edit(state.form.copy(email = "new@example.com"))
        viewModel.setPhoto { "a photo".encodeToByteArray() }
        waitUntil("the upload") { state.message != null }
        assertTrue(upload, "name=profile" in upload.replace("\"", "") && "a photo" in upload)
        assertEquals("https://mealie.test/api/media/users/u1/profile.webp?cacheKey=2", viewModel.imageUrl(state.user!!))
        assertEquals("new@example.com", state.form.email)
    }

    @Test
    fun `a photo that cannot be read is not sent`() {
        loaded()
        viewModel.setPhoto { throw IOException("broken") }
        waitUntil("the answer") { state.message != null }
        assertEquals(R.string.photo_unreadable, state.message?.message)
        assertEquals("", upload)
        assertFalse(state.busy)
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
