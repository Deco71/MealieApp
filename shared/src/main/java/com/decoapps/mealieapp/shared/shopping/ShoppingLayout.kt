package com.decoapps.mealieapp.shared.shopping

import com.decoapps.mealieapp.shared.api.model.ShoppingList
import com.decoapps.mealieapp.shared.api.model.ShoppingListItem
import com.decoapps.mealieapp.shared.api.model.ShoppingListLabel

/** Items under one label; [label] is null for those without. */
data class ShoppingSection(val label: ShoppingListLabel?, val items: List<ShoppingListItem>)

/** What is still to buy: first the items without a label, then the labels in the list's own order. */
fun ShoppingList.sections(): List<ShoppingSection> {
    val order = labelSettings.associate { it.labelId to it.position }
    return listItems.filterNot { it.checked }
        .sortedBy { it.position }
        .groupBy { it.label?.id }
        .map { (_, items) -> ShoppingSection(items.first().label, items) }
        .sortedWith(
            compareBy<ShoppingSection> { it.label != null }
                .thenBy { order[it.label?.id] ?: Int.MAX_VALUE }
                .thenBy { it.label?.name?.lowercase() },
        )
}

/** What is already in the cart. */
fun ShoppingList.checkedItems(): List<ShoppingListItem> = listItems.filter { it.checked }.sortedBy { it.position }
