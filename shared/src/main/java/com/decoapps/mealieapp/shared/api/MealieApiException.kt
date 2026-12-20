package com.decoapps.mealieapp.shared.api

import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

/** Mealie answered with an HTTP error. [message] carries Mealie's own detail when there is one. */
open class MealieApiException(val status: Int, message: String) : Exception(message) {
    companion object {
        internal suspend fun from(response: HttpResponse, json: Json): MealieApiException {
            val status = response.status.value
            val detail = runCatching { detailOf(json.parseToJsonElement(response.bodyAsText()).jsonObject) }
                .getOrNull()
            val message = detail ?: "HTTP $status"
            return when (status) {
                401, 403 -> MealieUnauthorizedException(status, message)
                404 -> MealieNotFoundException(message)
                else -> MealieApiException(status, message)
            }
        }

        /** Mealie errors look like {"detail": "..."}, {"detail": {"message": "..."}} or a validation list. */
        private fun detailOf(body: JsonObject): String? = when (val detail = body["detail"]) {
            is JsonPrimitive -> detail.contentOrNull
            is JsonObject -> (detail["message"] as? JsonPrimitive)?.contentOrNull ?: detail.toString()
            is JsonArray -> detail.joinToString("; ") { item ->
                ((item as? JsonObject)?.get("msg") as? JsonPrimitive)?.contentOrNull ?: item.toString()
            }
            else -> null
        }
    }
}

/** Missing, wrong or expired API token, or not allowed. */
class MealieUnauthorizedException(status: Int, message: String) : MealieApiException(status, message)

class MealieNotFoundException(message: String) : MealieApiException(404, message)

/** The server runs a Mealie version older than v3. */
class UnsupportedServerException(val version: String) :
    Exception("Mealie $version is not supported: v3 or later is required")
