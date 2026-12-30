package com.decoapps.mealieapp.shared.api

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.plugins.timeout
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.forms.FormBuilder
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.request.url
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.readRawBytes
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Client for the Mealie v3 REST API.
 *
 * [baseUrl] is the server address as the user typed it, optionally with a path
 * (e.g. https://example.lan/mealie). [tokenProvider] returns the API token, so
 * the caller decides where it is stored. [engine] is OkHttp by default; tests
 * use a mock engine, and the watch can plug in its own transport.
 */
class MealieClient(
    baseUrl: String,
    private val tokenProvider: suspend () -> String?,
    engine: HttpClientEngine = OkHttp.create(),
    connectTimeout: Duration = 10.seconds,
    requestTimeout: Duration = 30.seconds,
) : AutoCloseable {

    /** Base URL without trailing slash, e.g. https://example.lan/mealie. */
    val baseUrl: String = normalizeBaseUrl(baseUrl)

    internal val json = Json {
        ignoreUnknownKeys = true
        // Send defaults (e.g. entryType), so Mealie never falls back to its own.
        encodeDefaults = true
        explicitNulls = false
        coerceInputValues = true
    }

    internal val http = HttpClient(engine) {
        install(ContentNegotiation) { json(json) }
        install(HttpTimeout) {
            connectTimeoutMillis = connectTimeout.inWholeMilliseconds
            requestTimeoutMillis = requestTimeout.inWholeMilliseconds
        }
        defaultRequest { url("${this@MealieClient.baseUrl}/") }
        expectSuccess = false
    }

    val app = AppApi(this)
    val users = UsersApi(this)
    val recipes = RecipesApi(this)
    val mealPlans = MealPlansApi(this)
    val shoppingLists = ShoppingListsApi(this)
    val ingredients = IngredientsApi(this)
    val organizers = OrganizersApi(this)

    /** Sends a request to [path] (relative, e.g. "api/recipes") and throws [MealieApiException] on HTTP errors. */
    internal suspend fun call(
        method: HttpMethod,
        path: String,
        authenticated: Boolean = true,
        block: HttpRequestBuilder.() -> Unit = {},
    ): HttpResponse {
        val response = http.request {
            this.method = method
            url(path)
            if (authenticated) {
                val token = tokenProvider() ?: throw MealieUnauthorizedException(401, "No API token")
                bearerAuth(token)
            }
            block()
        }
        if (!response.status.isSuccess()) throw MealieApiException.from(response, json)
        return response
    }

    /** Sends [body] as JSON (reified, so the serializer matches the exact type). */
    internal suspend inline fun <reified T> callWithBody(method: HttpMethod, path: String, body: T): HttpResponse =
        call(method, path) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }

    /** Sends a JPEG as the form field [field], with any other fields in [form]. */
    internal suspend fun upload(
        method: HttpMethod,
        path: String,
        field: String,
        jpeg: ByteArray,
        form: FormBuilder.() -> Unit = {},
    ): HttpResponse = call(method, path) {
        timeout { requestTimeoutMillis = UPLOAD_TIMEOUT_MILLIS; socketTimeoutMillis = UPLOAD_TIMEOUT_MILLIS }
        setBody(
            MultiPartFormDataContent(
                formData {
                    append(field, jpeg, Headers.build {
                        append(HttpHeaders.ContentType, ContentType.Image.JPEG.toString())
                        append(HttpHeaders.ContentDisposition, "filename=\"image.jpg\"")
                    })
                    form()
                },
            ),
        )
    }

    /**
     * Read-modify-write: GET the object as raw JSON, change it with [transform], PUT it back.
     * Fields the app does not know about are sent back untouched, so a newer
     * Mealie never loses data because of an older app.
     */
    internal suspend fun modify(path: String, transform: (JsonObject) -> JsonObject): HttpResponse {
        val current = call(HttpMethod.Get, path).body<JsonObject>()
        return callWithBody(HttpMethod.Put, path, transform(current))
    }

    /**
     * GET [path] (relative to the server, with query) and return the answer as is,
     * errors included. Used for what the watch asks. Images are served without a token, so none is sent.
     */
    suspend fun getRaw(path: String): RawResponse {
        val response = http.request {
            method = HttpMethod.Get
            url(path.removePrefix("/"))
            if (!path.startsWith("/api/media/")) tokenProvider()?.let { bearerAuth(it) }
        }
        return RawResponse(response.status.value, response.contentType()?.toString(), response.readRawBytes())
    }

    /** An answer of [getRaw]. */
    class RawResponse(val status: Int, val contentType: String?, val body: ByteArray)

    override fun close() = http.close()

    companion object {
        private const val UPLOAD_TIMEOUT_MILLIS = 90_000L

        /** Adds https:// when no scheme is given and drops trailing slashes. */
        fun normalizeBaseUrl(url: String): String {
            val trimmed = url.trim().trimEnd('/')
            return if ("://" in trimmed) trimmed else "https://$trimmed"
        }
    }
}
