package com.decoapps.mealieapp.shared.api

import com.decoapps.mealieapp.shared.api.model.Page
import io.ktor.client.call.body
import io.ktor.client.request.parameter
import io.ktor.http.HttpMethod
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

/**
 * What recipes are sorted by. [path] is the name in addresses, [field] the one in a recipe,
 * [requireAll] the search parameter that asks for every chosen one and not any.
 */
enum class OrganizerKind(val path: String, val field: String, val requireAll: String) {
    CATEGORY("categories", "recipeCategory", "requireAllCategories"),
    TAG("tags", "tags", "requireAllTags"),
    TOOL("tools", "tools", "requireAllTools"),
}

/** Categories, tags and tools. Raw JSON like units and foods, because a recipe embeds them whole. */
class OrganizersApi internal constructor(private val client: MealieClient) {

    /** All of a kind, by name. */
    suspend fun all(kind: OrganizerKind): List<JsonObject> = client.call(HttpMethod.Get, "api/organizers/${kind.path}") {
        parameter("page", 1)
        parameter("perPage", -1)
        parameter("orderBy", "name")
        parameter("orderDirection", "asc")
    }.body<Page<JsonObject>>().items

    suspend fun create(kind: OrganizerKind, name: String): JsonObject =
        client.callWithBody(HttpMethod.Post, "api/organizers/${kind.path}", buildJsonObject { put("name", name.trim()) }).body()
}

/** Tells one organizer from another. */
val JsonObject.refId: String get() = (this["id"] as? JsonPrimitive)?.contentOrNull ?: refName

/** Without [item] if it was there, with it otherwise. */
fun List<JsonObject>.toggled(item: JsonObject): List<JsonObject> =
    if (any { it.refId == item.refId }) filter { it.refId != item.refId } else this + item
