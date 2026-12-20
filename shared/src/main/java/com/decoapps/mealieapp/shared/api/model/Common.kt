package com.decoapps.mealieapp.shared.api.model

import kotlinx.serialization.Serializable

/** Mealie's paginated response (PaginationBase). */
@Serializable
data class Page<T>(
    val page: Int = 1,
    val perPage: Int = 0,
    val total: Int = 0,
    val totalPages: Int = 0,
    val items: List<T> = emptyList(),
    val next: String? = null,
    val previous: String? = null,
) {
    val hasNext: Boolean get() = page < totalPages
}

/** GET /api/app/about (no authentication needed). */
@Serializable
data class AppInfo(
    val version: String,
    val production: Boolean = true,
    val brandingName: String = "Mealie",
)

/** GET /api/users/self. */
@Serializable
data class UserSelf(
    val id: String,
    val username: String? = null,
    val fullName: String? = null,
    val email: String? = null,
    val admin: Boolean = false,
    val groupId: String? = null,
    val householdId: String? = null,
)

/** A category, tag or tool as embedded in a recipe. */
@Serializable
data class OrganizerRef(
    val id: String? = null,
    val name: String,
    val slug: String = "",
)
