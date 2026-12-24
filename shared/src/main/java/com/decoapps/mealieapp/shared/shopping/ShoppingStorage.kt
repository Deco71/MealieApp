package com.decoapps.mealieapp.shared.shopping

import com.decoapps.mealieapp.shared.api.model.ShoppingList
import com.decoapps.mealieapp.shared.api.model.ShoppingListSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException

/** What a device keeps, so the list is there without a connection. */
@Serializable
data class ShoppingSnapshot(
    val lists: List<ShoppingListSummary> = emptyList(),
    val selectedId: String? = null,
    /** The selected list as the server last gave it. */
    val list: ShoppingList? = null,
    /** Ticks made here that the server does not have yet: item id to ticked or not. */
    val pending: Map<String, Boolean> = emptyMap(),
)

interface ShoppingStorage {
    suspend fun load(): ShoppingSnapshot
    suspend fun save(snapshot: ShoppingSnapshot)
}

/** One JSON file, replaced as a whole. */
class FileShoppingStorage(private val file: File) : ShoppingStorage {

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun load(): ShoppingSnapshot = withContext(Dispatchers.IO) {
        // Missing or unreadable (e.g. from another version): start empty, the server has the list.
        runCatching { json.decodeFromString(ShoppingSnapshot.serializer(), file.readText()) }.getOrDefault(ShoppingSnapshot())
    }

    override suspend fun save(snapshot: ShoppingSnapshot) = withContext(Dispatchers.IO) {
        val next = File(file.path + ".new")
        next.writeText(json.encodeToString(ShoppingSnapshot.serializer(), snapshot))
        if (!next.renameTo(file)) throw IOException("Could not replace ${file.name}")
    }
}
