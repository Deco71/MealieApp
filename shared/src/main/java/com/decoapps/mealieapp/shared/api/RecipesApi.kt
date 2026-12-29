package com.decoapps.mealieapp.shared.api

import kotlinx.serialization.json.contentOrNull
import io.ktor.http.HttpHeaders
import io.ktor.http.Headers
import io.ktor.client.request.forms.formData
import io.ktor.client.request.forms.MultiPartFormDataContent
import com.decoapps.mealieapp.shared.api.model.Page
import com.decoapps.mealieapp.shared.api.model.Recipe
import com.decoapps.mealieapp.shared.api.model.RecipeSummary
import io.ktor.client.call.body
import io.ktor.client.plugins.timeout
import io.ktor.client.request.parameter
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import io.ktor.http.encodeURLPathPart
import kotlin.time.Instant
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** A recipe changed by this app, for the screens that already show it. */
sealed interface RecipeChange {
    /** The address the recipe had until now. */
    val slug: String

    data class Deleted(override val slug: String) : RecipeChange

    /** The slug follows the name: [recipe] may have another one. */
    data class Saved(override val slug: String, val recipe: Recipe) : RecipeChange
}

class RecipesApi internal constructor(private val client: MealieClient) {

    private val _changes = MutableSharedFlow<RecipeChange>(extraBufferCapacity = 16, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /** What was deleted or saved through this client. Changes made elsewhere are not here. */
    val changes: SharedFlow<RecipeChange> = _changes

    /**
     * One page of recipes. [categories], [tags] and [tools] take ids or slugs: any of them
     * is enough, unless their kind is in [requireAll].
     */
    suspend fun list(
        page: Int = 1,
        perPage: Int = 50,
        search: String? = null,
        categories: List<String> = emptyList(),
        tags: List<String> = emptyList(),
        tools: List<String> = emptyList(),
        requireAll: Set<OrganizerKind> = emptySet(),
        orderBy: String = "name",
        ascending: Boolean = true,
    ): Page<RecipeSummary> = client.call(HttpMethod.Get, "api/recipes") {
        parameter("page", page)
        parameter("perPage", perPage)
        parameter("orderBy", orderBy)
        parameter("orderDirection", if (ascending) "asc" else "desc")
        if (!search.isNullOrBlank()) parameter("search", search)
        categories.forEach { parameter("categories", it) }
        tags.forEach { parameter("tags", it) }
        tools.forEach { parameter("tools", it) }
        requireAll.forEach { parameter(it.requireAll, true) }
    }.body()

    suspend fun get(slug: String): Recipe = client.call(HttpMethod.Get, path(slug)).body()

    /** Creates an empty recipe and returns its slug. */
    suspend fun create(name: String): String =
        client.callWithBody(HttpMethod.Post, "api/recipes", buildJsonObject { put("name", name) }).jsonString()

    /**
     * Changes only the given fields (Mealie's camelCase names), e.g.
     * `buildJsonObject { put("description", "...") }`.
     */
    suspend fun patch(slug: String, fields: JsonObject): Recipe =
        client.callWithBody(HttpMethod.Patch, path(slug), fields).saved(slug)

    /** Records that the recipe was made at [at], unless it was made again after that. */
    suspend fun markMade(slug: String, at: Instant) {
        val last = client.call(HttpMethod.Get, "api/households/self/recipes/${slug.encodeURLPathPart()}").body<JsonObject>()["lastMade"]
            ?.jsonPrimitive?.contentOrNull?.let(Instant::parseOrNull)
        if (last != null && last >= at) return
        client.callWithBody(HttpMethod.Patch, "${path(slug)}/last-made", buildJsonObject { put("timestamp", at.toString()) }).saved(slug)
    }

    /** Adds a comment to the recipe's timeline and returns its id, for [setTimelineImage]. */
    suspend fun addToTimeline(recipeId: String, subject: String, message: String?, at: Instant): String =
        client.callWithBody(
            HttpMethod.Post,
            "api/recipes/timeline/events",
            buildJsonObject {
                put("recipeId", recipeId)
                put("subject", subject)
                put("eventType", "comment")
                if (!message.isNullOrBlank()) put("eventMessage", message.trim())
                put("timestamp", at.toString())
            },
        ).body<JsonObject>().getValue("id").jsonPrimitive.content

    /** Gives a timeline event its picture. There is only one: a second call replaces it. */
    suspend fun setTimelineImage(eventId: String, jpeg: ByteArray) {
        client.call(HttpMethod.Put, "api/recipes/timeline/events/$eventId/image") {
            timeout { requestTimeoutMillis = UPLOAD_TIMEOUT_MILLIS; socketTimeoutMillis = UPLOAD_TIMEOUT_MILLIS }
            setBody(
                MultiPartFormDataContent(
                    formData {
                        append("image", jpeg, Headers.build {
                            append(HttpHeaders.ContentType, ContentType.Image.JPEG.toString())
                            append(HttpHeaders.ContentDisposition, "filename=\"image.jpg\"")
                        })
                        append("extension", "jpg")
                    },
                ),
            )
        }
    }

    /**
     * Changes the whole recipe: GET as raw JSON, [transform], PUT back.
     * Returns the saved recipe; its slug changes when the name does.
     */
    suspend fun update(slug: String, transform: (JsonObject) -> JsonObject): Recipe =
        client.modify(path(slug), transform).saved(slug)

    /** The recipe as raw JSON, with every field Mealie sends (for the editor). */
    suspend fun getJson(slug: String): JsonObject = client.call(HttpMethod.Get, path(slug)).body()

    /** PUTs [recipe] (raw JSON as read with [getJson] and changed). */
    suspend fun put(slug: String, recipe: JsonObject): Recipe =
        client.callWithBody(HttpMethod.Put, path(slug), recipe).saved(slug)

    /**
     * Asks Mealie to import the recipe published at [url]: the server downloads
     * and parses the page. Returns the new recipe's slug. Slow sites can take a
     * while, so this waits longer than other requests.
     */
    suspend fun importFromUrl(url: String, includeTags: Boolean = false, includeCategories: Boolean = false): String =
        client.call(HttpMethod.Post, "api/recipes/create/url") {
            timeout { requestTimeoutMillis = IMPORT_TIMEOUT_MILLIS; socketTimeoutMillis = IMPORT_TIMEOUT_MILLIS }
            contentType(ContentType.Application.Json)
            setBody(
                buildJsonObject {
                    put("url", url.trim())
                    put("includeTags", includeTags)
                    put("includeCategories", includeCategories)
                },
            )
        }.jsonString()

    suspend fun delete(slug: String) {
        client.call(HttpMethod.Delete, path(slug))
        _changes.tryEmit(RecipeChange.Deleted(slug))
    }

    /** Address of a recipe image; Mealie serves these without a token. */
    fun imageUrl(recipeId: String, size: ImageSize = ImageSize.MEDIUM): String =
        "${client.baseUrl}/api/media/recipes/$recipeId/images/${size.fileName}"

    enum class ImageSize(val fileName: String) {
        ORIGINAL("original.webp"),
        MEDIUM("min-original.webp"),
        SMALL("tiny-original.webp"),
    }

    private suspend fun HttpResponse.saved(slug: String): Recipe =
        body<Recipe>().also { _changes.tryEmit(RecipeChange.Saved(slug, it)) }

    /** Mealie answers some calls with a bare JSON string, which Ktor would give back with its quotes. */
    private suspend fun HttpResponse.jsonString(): String = body<JsonElement>().jsonPrimitive.content

    private companion object {
        const val IMPORT_TIMEOUT_MILLIS = 90_000L
        const val UPLOAD_TIMEOUT_MILLIS = 90_000L
    }

    private fun path(slug: String) = "api/recipes/${slug.encodeURLPathPart()}"
}
