package com.decoapps.mealieapp.shared.api

import com.decoapps.mealieapp.shared.api.model.Page
import com.decoapps.mealieapp.shared.api.model.ShoppingList
import com.decoapps.mealieapp.shared.api.model.ShoppingListItem
import com.decoapps.mealieapp.shared.api.model.ShoppingListItemCreate
import com.decoapps.mealieapp.shared.api.model.ShoppingListSummary
import io.ktor.client.call.body
import io.ktor.client.request.parameter
import io.ktor.http.HttpMethod
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class ShoppingListsApi internal constructor(private val client: MealieClient) {

    suspend fun lists(page: Int = 1, perPage: Int = 50): Page<ShoppingListSummary> =
        client.call(HttpMethod.Get, LISTS) {
            parameter("page", page)
            parameter("perPage", perPage)
            parameter("orderBy", "name")
            parameter("orderDirection", "asc")
        }.body()

    /** A list with all its items. */
    suspend fun get(listId: String): ShoppingList = client.call(HttpMethod.Get, "$LISTS/$listId").body()

    /** Adds a free-text item and returns it. */
    suspend fun addItem(item: ShoppingListItemCreate): ShoppingListItem =
        client.callWithBody(HttpMethod.Post, ITEMS, item).body<ItemsChange>().createdItems.first()

    /**
     * Ticks or unticks an item. Mealie may merge or move items when they change,
     * so this returns every item it touched.
     */
    suspend fun setChecked(itemId: String, checked: Boolean): List<ShoppingListItem> =
        updateItem(itemId) { item -> JsonObject(item + ("checked" to JsonPrimitive(checked))) }

    /** Changes an item; [transform] edits Mealie's raw JSON, keeping the fields it does not touch. */
    suspend fun updateItem(itemId: String, transform: (JsonObject) -> JsonObject): List<ShoppingListItem> =
        client.modify("$ITEMS/$itemId", transform).body<ItemsChange>().let { it.createdItems + it.updatedItems }

    suspend fun deleteItem(itemId: String) {
        client.call(HttpMethod.Delete, "$ITEMS/$itemId")
    }

    /** ShoppingListItemsCollectionOut. */
    @Serializable
    private data class ItemsChange(
        val createdItems: List<ShoppingListItem> = emptyList(),
        val updatedItems: List<ShoppingListItem> = emptyList(),
        val deletedItems: List<ShoppingListItem> = emptyList(),
    )

    private companion object {
        const val LISTS = "api/households/shopping/lists"
        const val ITEMS = "api/households/shopping/items"
    }
}
