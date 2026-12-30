package com.decoapps.mealieapp.mobile.ui.shopping

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.decoapps.mealieapp.mobile.ui.common.UiMessage
import com.decoapps.mealieapp.mobile.ui.common.toUiMessage
import com.decoapps.mealieapp.shared.api.MealieClient
import com.decoapps.mealieapp.shared.api.model.ShoppingListItem
import com.decoapps.mealieapp.shared.api.model.ShoppingListItemCreate
import com.decoapps.mealieapp.shared.api.model.ShoppingListLabel
import com.decoapps.mealieapp.shared.recipe.formatQuantity
import com.decoapps.mealieapp.shared.recipe.parseQuantity
import com.decoapps.mealieapp.shared.shopping.ShoppingRepository
import com.decoapps.mealieapp.shared.shopping.ShoppingState
import com.decoapps.mealieapp.shared.shopping.checkedItems
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** An item being edited, or a new one. Food and unit are shown but not changed here. */
data class ItemDraft(
    /** Null for a new item. */
    val item: ShoppingListItem?,
    val quantity: String = "",
    val note: String = "",
    val label: ShoppingListLabel? = null,
) {
    /** Empty means "no quantity". */
    val amount: Double? get() = if (quantity.isBlank()) 0.0 else parseQuantity(quantity)

    val canSave: Boolean get() = amount != null && (item?.food != null || note.isNotBlank())

    companion object {
        fun of(item: ShoppingListItem) = ItemDraft(
            item = item,
            quantity = item.quantity.takeIf { it > 0 }?.let(::formatQuantity).orEmpty(),
            note = item.note.orEmpty(),
            label = item.label,
        )
    }
}

sealed interface ShoppingDialog {
    data class NewList(val name: String = "") : ShoppingDialog
    /** Also for a new item, with all its details. */
    data class EditItem(val draft: ItemDraft) : ShoppingDialog
    data object DeleteList : ShoppingDialog
    data object DeleteChecked : ShoppingDialog
}

data class ShoppingUiState(
    val shopping: ShoppingState = ShoppingState(),
    /** What is being typed in the "add" field. */
    val newItem: String = "",
    val labels: List<ShoppingListLabel> = emptyList(),
    val dialog: ShoppingDialog? = null,
    /** The user pulled the list down; the regular updates stay quiet. */
    val refreshing: Boolean = false,
    /** A change is on its way to the server. */
    val working: Boolean = false,
    val message: UiMessage? = null,
    /** Items deleted from their row: gone from the screen without waiting for the server. */
    val deleted: Set<String> = emptySet(),
)

/**
 * The shopping list. Ticks go through [repository] and work offline; every other
 * change needs the server.
 */
class ShoppingViewModel(
    private val client: MealieClient,
    private val repository: ShoppingRepository,
) : ViewModel() {

    private val ui = MutableStateFlow(ShoppingUiState())

    val state: StateFlow<ShoppingUiState> = combine(ui, repository.state) { ui, shopping -> ui.copy(shopping = shopping.without(ui.deleted)) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, ShoppingUiState())

    /** Reads the list again; the screen calls it regularly, as others may be shopping too. */
    suspend fun update() = repository.refresh()

    /** Follows the ticks made on the watch. */
    suspend fun listen() = repository.listen()

    fun refresh() {
        ui.update { it.copy(refreshing = true) }
        viewModelScope.launch {
            repository.refresh()
            ui.update { it.copy(refreshing = false) }
        }
    }

    fun select(listId: String) {
        repository.select(listId)
    }

    fun setChecked(item: ShoppingListItem, checked: Boolean) {
        repository.setChecked(item.id, checked)
    }

    fun setNewItem(text: String) = ui.update { it.copy(newItem = text) }

    fun addItem() {
        val text = ui.value.newItem.trim()
        if (text.isEmpty()) return
        // Emptied at once, so the next item can be typed while this one is sent.
        ui.update { it.copy(newItem = "") }
        change(onError = { ui.update { if (it.newItem.isEmpty()) it.copy(newItem = text) else it } }) {
            create(ItemDraft(item = null, note = text))
        }
    }

    /** A new item with all its details; it starts from what is in the "add" field. */
    fun addWithDetails() = open(ItemDraft(item = null, note = ui.value.newItem.trim()))

    fun edit(item: ShoppingListItem) = open(ItemDraft.of(item))

    private fun open(draft: ItemDraft) {
        ui.update { it.copy(dialog = ShoppingDialog.EditItem(draft)) }
        if (ui.value.labels.isNotEmpty()) return
        viewModelScope.launch {
            try {
                val labels = client.shoppingLists.labels()
                ui.update { it.copy(labels = labels) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // The item can still be edited; only the label cannot be changed.
            }
        }
    }

    fun setDialog(dialog: ShoppingDialog?) = ui.update { it.copy(dialog = dialog) }

    fun saveItem() {
        val draft = (ui.value.dialog as? ShoppingDialog.EditItem)?.draft ?: return
        val amount = draft.amount ?: return
        change(closesDialog = true) {
            if (draft.item == null) {
                create(draft)
                ui.update { it.copy(newItem = "") }
            } else {
                client.shoppingLists.editItem(draft.item.id, draft.note.trim(), amount, draft.label?.id)
            }
        }
    }

    /** Puts a new item at the end of the list. */
    private suspend fun create(draft: ItemDraft) {
        val list = repository.state.value.list ?: return
        val position = (list.listItems.maxOfOrNull { it.position } ?: -1) + 1
        client.shoppingLists.addItem(
            ShoppingListItemCreate(list.id, draft.note.trim(), draft.amount ?: 0.0, draft.label?.id, position),
        )
    }

    /** Deletes the item that is open in the form. */
    fun deleteItem() {
        val item = (ui.value.dialog as? ShoppingDialog.EditItem)?.draft?.item ?: return
        change(closesDialog = true) { client.shoppingLists.deleteItems(listOf(item.id)) }
    }

    /** Deletes an item from its row; it comes back if the server cannot be told. */
    fun delete(item: ShoppingListItem) {
        ui.update { it.copy(deleted = it.deleted + item.id) }
        change(onError = { ui.update { it.copy(deleted = it.deleted - item.id) } }) {
            client.shoppingLists.deleteItems(listOf(item.id))
        }
    }

    fun deleteChecked() {
        val ids = state.value.shopping.list?.checkedItems().orEmpty().map { it.id }
        change(closesDialog = true) { client.shoppingLists.deleteItems(ids) }
    }

    fun createList() {
        val name = (ui.value.dialog as? ShoppingDialog.NewList)?.name?.trim().orEmpty()
        if (name.isEmpty()) return
        change(closesDialog = true) { repository.select(client.shoppingLists.createList(name).id).join() }
    }

    fun deleteList() {
        val list = repository.state.value.list ?: return
        change(closesDialog = true) { client.shoppingLists.deleteList(list.id) }
    }

    fun messageShown() = ui.update { it.copy(message = null) }

    /** A change on the server, then the list as it is after it. On failure the dialog stays, with what was typed. */
    private fun change(closesDialog: Boolean = false, onError: () -> Unit = {}, action: suspend () -> Unit) {
        ui.update { it.copy(working = true) }
        viewModelScope.launch {
            try {
                action()
                if (closesDialog) ui.update { it.copy(dialog = null) }
                repository.refresh()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ui.update { it.copy(message = e.toUiMessage()) }
                onError()
            } finally {
                ui.update { it.copy(working = false) }
            }
        }
    }
}

private fun ShoppingState.without(ids: Set<String>): ShoppingState =
    if (ids.isEmpty()) this else copy(list = list?.let { list -> list.copy(listItems = list.listItems.filter { it.id !in ids }) })
