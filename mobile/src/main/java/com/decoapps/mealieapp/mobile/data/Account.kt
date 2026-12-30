package com.decoapps.mealieapp.mobile.data

import com.decoapps.mealieapp.shared.api.MealieClient
import com.decoapps.mealieapp.shared.api.model.UserSelf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** What the user can change of themselves. */
data class ProfileForm(val fullName: String = "", val username: String = "", val email: String = "") {
    /** Mealie signs in by either of them; the full name may be missing. */
    val valid get() = username.isNotBlank() && email.isNotBlank()
}

fun UserSelf.toForm() = ProfileForm(fullName.orEmpty(), username.orEmpty(), email.orEmpty())

/** The Mealie user of the session, for the picture at the top of the tabs and the profile page. */
class Account(private val client: MealieClient) {
    private val _user = MutableStateFlow<UserSelf?>(null)

    /** Null until the server has answered once. */
    val user: StateFlow<UserSelf?> = _user.asStateFlow()

    suspend fun refresh(): UserSelf = client.users.self().also { _user.value = it }

    suspend fun save(form: ProfileForm): UserSelf {
        client.users.updateSelf {
            JsonObject(
                it + mapOf(
                    "fullName" to JsonPrimitive(form.fullName.trim()),
                    "username" to JsonPrimitive(form.username.trim()),
                    "email" to JsonPrimitive(form.email.trim()),
                ),
            )
        }
        return refresh()
    }

    suspend fun setImage(jpeg: ByteArray): UserSelf {
        client.users.setImage((_user.value ?: refresh()).id, jpeg)
        return refresh()
    }

    fun imageUrl(user: UserSelf) = client.users.imageUrl(user)
}
