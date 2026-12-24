package com.decoapps.mealieapp.shared.api

import com.decoapps.mealieapp.shared.api.model.Page
import com.decoapps.mealieapp.shared.api.model.ShoppingList
import com.decoapps.mealieapp.shared.api.model.ShoppingListItem
import com.decoapps.mealieapp.shared.api.model.ShoppingListItemCreate
import com.decoapps.mealieapp.shared.api.model.ShoppingListLabel
import com.decoapps.mealieapp.shared.api.model.ShoppingListSummary
import io.ktor.client.call.body
import io.ktor.client.request.parameter
import io.ktor.http.HttpMethod
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class ShoppingListsApi internal constructor(private val client: MealieClient) {

    suspend fun lists(page: Int = 1, perPage: Int = 50): Page<ShoppingListSummary> =
        client.call(HttpMethod.Get, LISTS) {
            parameter("page", page)
            parameter("perPage", perPage)
            parameter("orderBy", "name")
            parameter("orderDirection", "asc")
        }.body()

    suspend fun createList(name: String): ShoppingListSummary =
        client.callWithBody(HttpMethod.Post, LISTS, buildJsonObject { put("name", name) }).body()

    suspend fun deleteList(listId: String) {
        client.call(HttpMethod.Delete, "$LISTS/$listId")
    }

    /** Every label of the group: the sections of a list. */
    suspend fun labels(): List<ShoppingListLabel> = client.call(HttpMethod.Get, "api/groups/labels") {
        parameter("page", 1)
        parameter("perPage", -1)
        parameter("orderBy", "name")
        parameter("orderDirection", "asc")
    }.body<Page<ShoppingListLabel>>().items

    /** A list with all its items. */
    suspend fun get(listId: String): ShoppingList = client.call(HttpMethod.Get, "$LISTS/$listId").body()

    /** Adds the ingredients of [recipes] to a list, each scaled by its quantity (1.0 = as written). */
    suspend fun addRecipes(listId: String, recipes: List<RecipeToAdd>): ShoppingList =
        client.callWithBody(HttpMethod.Post, "$LISTS/$listId/recipe", recipes).body()

    /**
     * Adds a free-text item and returns it. When the same item is already there,
     * unticked, Mealie adds the quantity to it instead: then that one is returned.
     */
    suspend fun addItem(item: ShoppingListItemCreate): ShoppingListItem =
        client.callWithBody(HttpMethod.Post, ITEMS, item).body<ItemsChange>().let { it.createdItems + it.updatedItems }.first()

    /**
     * Ticks or unticks an item. Mealie may merge or move items when they change,
     * so this returns every item it touched.
     */
    suspend fun setChecked(itemId: String, checked: Boolean): List<ShoppingListItem> =
        updateItem(itemId) { item -> JsonObject(item + ("checked" to JsonPrimitive(checked))) }

    /** Changes an item; [transform] edits Mealie's raw JSON, keeping the fields it does not touch. */
    suspend fun updateItem(itemId: String, transform: (JsonObject) -> JsonObject): List<ShoppingListItem> =
        client.modify("$ITEMS/$itemId", transform).body<ItemsChange>().let { it.createdItems + it.updatedItems }

    /** Changes what the app can edit of an item; its food, unit and recipes stay as they are. */
    suspend fun editItem(itemId: String, note: String, quantity: Double, labelId: String?): List<ShoppingListItem> =
        updateItem(itemId) { item ->
            JsonObject(
                // "label" is the old label in full: Mealie goes by labelId.
                item - "label" + mapOf(
                    "note" to JsonPrimitive(note),
                    "quantity" to JsonPrimitive(quantity),
                    "labelId" to JsonPrimitive(labelId),
                ),
            )
        }

    suspend fun deleteItems(itemIds: List<String>) {
        if (itemIds.isEmpty()) return
        client.call(HttpMethod.Delete, ITEMS) { itemIds.forEach { parameter("ids", it) } }
    }

    /** ShoppingListAddRecipeParamsBulk. */
    @Serializable
    data class RecipeToAdd(val recipeId: String, val recipeIncrementQuantity: Double = 1.0)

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
