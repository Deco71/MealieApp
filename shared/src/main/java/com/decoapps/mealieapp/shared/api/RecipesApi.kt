package com.decoapps.mealieapp.shared.api

import com.decoapps.mealieapp.shared.api.model.Page
import com.decoapps.mealieapp.shared.api.model.Recipe
import com.decoapps.mealieapp.shared.api.model.RecipeSummary
import io.ktor.client.call.body
import io.ktor.client.request.parameter
import io.ktor.http.HttpMethod
import io.ktor.http.encodeURLPathPart
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.time.Clock
import kotlin.time.Instant

class RecipesApi internal constructor(private val client: MealieClient) {

    /**
     * One page of recipes. [categories], [tags] and [tools] take ids or slugs.
     */
    suspend fun list(
        page: Int = 1,
        perPage: Int = 50,
        search: String? = null,
        categories: List<String> = emptyList(),
        tags: List<String> = emptyList(),
        tools: List<String> = emptyList(),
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
    }.body()

    suspend fun get(slug: String): Recipe = client.call(HttpMethod.Get, path(slug)).body()

    /** Creates an empty recipe and returns its slug. */
    suspend fun create(name: String): String =
        client.callWithBody(HttpMethod.Post, "api/recipes", buildJsonObject { put("name", name) }).body()

    /**
     * Changes only the given fields (Mealie's camelCase names), e.g.
     * `buildJsonObject { put("description", "...") }`.
     */
    suspend fun patch(slug: String, fields: JsonObject): Recipe =
        client.callWithBody(HttpMethod.Patch, path(slug), fields).body()

    /** "Cooking it today": records that the recipe was made at [at]. */
    suspend fun markMade(slug: String, at: Instant = Clock.System.now()): Recipe =
        client.callWithBody(
            HttpMethod.Patch,
            "${path(slug)}/last-made",
            buildJsonObject { put("timestamp", at.toString()) },
        ).body()

    suspend fun delete(slug: String) {
        client.call(HttpMethod.Delete, path(slug))
    }

    /** Address of a recipe image; Mealie serves these without a token. */
    fun imageUrl(recipeId: String, size: ImageSize = ImageSize.MEDIUM): String =
        "${client.baseUrl}/api/media/recipes/$recipeId/images/${size.fileName}"

    enum class ImageSize(val fileName: String) {
        ORIGINAL("original.webp"),
        MEDIUM("min-original.webp"),
        SMALL("tiny-original.webp"),
    }

    private fun path(slug: String) = "api/recipes/${slug.encodeURLPathPart()}"
}
