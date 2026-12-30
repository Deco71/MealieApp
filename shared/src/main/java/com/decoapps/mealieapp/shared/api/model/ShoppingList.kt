package com.decoapps.mealieapp.shared.api.model

import kotlinx.serialization.Serializable

/** Shopping list in lists (ShoppingListSummary): no items. */
@Serializable
data class ShoppingListSummary(
    val id: String,
    val name: String? = null,
)

/** Shopping list with its items (ShoppingListOut). */
@Serializable
data class ShoppingList(
    val id: String,
    val name: String? = null,
    val listItems: List<ShoppingListItem> = emptyList(),
    /** The order of the labels on this list, as set in Mealie. */
    val labelSettings: List<ShoppingListLabelSetting> = emptyList(),
)

@Serializable
data class ShoppingListLabelSetting(val labelId: String, val position: Int = 0)

@Serializable
data class ShoppingListItem(
    val id: String,
    val shoppingListId: String,
    val checked: Boolean = false,
    val position: Int = 0,
    val quantity: Double = 1.0,
    val unit: IngredientUnit? = null,
    val food: IngredientFood? = null,
    val note: String? = null,
    val labelId: String? = null,
    /** Ready-made text from Mealie, e.g. "2 l milk". */
    val display: String = "",
    val label: ShoppingListLabel? = null,
) {
    val text: String get() = display.ifBlank { note.orEmpty() }
}

@Serializable
data class ShoppingListLabel(
    val id: String,
    val name: String,
    val color: String? = null,
)

/**
 * Body of POST /api/households/shopping/items: a free-text item. With quantity 0
 * Mealie shows the text alone ("milk"), with 1 it shows "1 milk". Without a
 * label Mealie looks for one itself.
 */
@Serializable
data class ShoppingListItemCreate(
    val shoppingListId: String,
    val note: String,
    val quantity: Double = 0.0,
    val labelId: String? = null,
    val position: Int = 0,
    val checked: Boolean = false,
)
