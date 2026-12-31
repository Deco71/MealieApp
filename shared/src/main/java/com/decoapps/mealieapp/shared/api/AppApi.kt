package com.decoapps.mealieapp.shared.api

import com.decoapps.mealieapp.shared.api.model.AppInfo
import com.decoapps.mealieapp.shared.api.model.UserSelf
import io.ktor.client.call.body
import io.ktor.http.HttpMethod
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive

class AppApi internal constructor(private val client: MealieClient) {

    /** Server info; needs no token. */
    suspend fun about(): AppInfo = client.call(HttpMethod.Get, "api/app/about", authenticated = false).body()

    /**
     * Checks that the server is Mealie v3 or later.
     * Versions that cannot be parsed (e.g. "nightly") are accepted.
     */
    suspend fun checkServer(): AppInfo {
        val info = about()
        val major = majorVersion(info.version)
        if (major != null && major < MIN_MAJOR_VERSION) throw UnsupportedServerException(info.version)
        return info
    }

    companion object {
        const val MIN_MAJOR_VERSION = 3

        /** "v3.33.0" or "3.33.0" -> 3; null if there is no leading number. */
        fun majorVersion(version: String): Int? =
            version.trim().removePrefix("v").takeWhile { it.isDigit() }.toIntOrNull()
    }
}

class UsersApi internal constructor(private val client: MealieClient) {

    /** The user the token belongs to; also a cheap way to check the token. */
    suspend fun self(): UserSelf = client.call(HttpMethod.Get, "api/users/self").body()

    /**
     * Changes the user the token belongs to: read as raw JSON, [transform], sent back.
     * Not [MealieClient.modify]: Mealie reads it at one address and saves it at another.
     */
    suspend fun updateSelf(transform: (JsonObject) -> JsonObject) {
        val user = client.call(HttpMethod.Get, "api/users/self").body<JsonObject>()
        client.callWithBody(HttpMethod.Put, "api/users/${user.getValue("id").jsonPrimitive.content}", transform(user))
    }

    /** Replaces the user's picture. Mealie then gives it a new [UserSelf.cacheKey]. */
    suspend fun setImage(userId: String, jpeg: ByteArray) {
        client.upload(HttpMethod.Post, "api/users/$userId/image", "profile", jpeg)
    }

    /** Address of the user's picture; Mealie serves it without a token. */
    fun imageUrl(user: UserSelf): String =
        "${client.baseUrl}/api/media/users/${user.id}/profile.webp?cacheKey=${user.cacheKey.orEmpty()}"
}
