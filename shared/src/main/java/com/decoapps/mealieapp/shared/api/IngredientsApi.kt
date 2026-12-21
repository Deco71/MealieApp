package com.decoapps.mealieapp.shared.api

import com.decoapps.mealieapp.shared.api.model.Page
import io.ktor.client.call.body
import io.ktor.client.request.parameter
import io.ktor.http.HttpMethod
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

/**
 * Units and foods, the building blocks of a structured ingredient.
 * They stay raw JSON: a recipe embeds them whole, so the editor puts back
 * exactly what the server sent.
 */
class IngredientsApi internal constructor(private val client: MealieClient) {

    /** Every unit (there are few). */
    suspend fun units(): List<JsonObject> = client.call(HttpMethod.Get, "api/units") {
        parameter("page", 1)
        parameter("perPage", -1)
        parameter("orderBy", "name")
        parameter("orderDirection", "asc")
    }.body<Page<JsonObject>>().items

    /** Foods whose name matches [search] (there can be thousands). */
    suspend fun foods(search: String, perPage: Int = 30): List<JsonObject> = client.call(HttpMethod.Get, "api/foods") {
        parameter("page", 1)
        parameter("perPage", perPage)
        parameter("orderBy", "name")
        parameter("orderDirection", "asc")
        if (search.isNotBlank()) parameter("search", search.trim())
    }.body<Page<JsonObject>>().items

    suspend fun createFood(name: String): JsonObject =
        client.callWithBody(HttpMethod.Post, "api/foods", buildJsonObject { put("name", name.trim()) }).body()

    suspend fun createUnit(name: String): JsonObject =
        client.callWithBody(HttpMethod.Post, "api/units", buildJsonObject { put("name", name.trim()) }).body()
}

/** The display name of a unit or food as raw JSON. */
val JsonObject.refName: String get() = (this["name"] as? JsonPrimitive)?.contentOrNull.orEmpty()
