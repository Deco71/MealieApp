package com.decoapps.mealieapp.shared.shopping

import com.decoapps.mealieapp.shared.api.MealieApiException
import com.decoapps.mealieapp.shared.api.MealieClient
import com.decoapps.mealieapp.shared.api.MealieUnauthorizedException
import com.decoapps.mealieapp.shared.api.model.ShoppingList
import com.decoapps.mealieapp.shared.api.model.ShoppingListSummary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/** The server as the shopping list needs it. */
interface ShoppingRemote {
    suspend fun lists(): List<ShoppingListSummary>
    suspend fun list(id: String): ShoppingList
    suspend fun setChecked(itemId: String, checked: Boolean)
}

/** [ShoppingRemote] over Mealie's API; the watch passes its own [check], as it can only read. */
class MealieShoppingRemote(
    private val client: MealieClient,
    private val check: suspend (itemId: String, checked: Boolean) -> Unit = { id, checked ->
        client.shoppingLists.setChecked(id, checked)
    },
) : ShoppingRemote {
    override suspend fun lists() = client.shoppingLists.lists(perPage = -1).items
    override suspend fun list(id: String) = client.shoppingLists.get(id)
    override suspend fun setChecked(itemId: String, checked: Boolean) = check(itemId, checked)
}

data class ShoppingState(
    val lists: List<ShoppingListSummary> = emptyList(),
    /** The selected list, ticks not sent yet included. */
    val list: ShoppingList? = null,
    /** False until the server, or an earlier run of the app, said which lists there are. */
    val loaded: Boolean = false,
    val loading: Boolean = false,
    /** Why the last contact with the server failed; null after one that worked. */
    val error: Throwable? = null,
    /** Ticks still to send. */
    val pending: Int = 0,
)

/**
 * The shopping list on a device, phone or watch. It shows at once what the
 * device has and works without a connection: ticks apply here first and wait,
 * saved, until the server takes them. The last tick wins over the server's.
 *
 * [peer] is the user's other device: each tells the other its ticks, so both
 * screens follow without waiting for the next refresh.
 *
 * [onPending] is called when ticks could not be sent, to try again later even
 * with the app closed.
 */
class ShoppingRepository(
    private val remote: ShoppingRemote,
    private val storage: ShoppingStorage,
    private val scope: CoroutineScope,
    private val peer: ShoppingPeer? = null,
    private val timeSource: TimeSource = TimeSource.Monotonic,
    private val onPending: () -> Unit = {},
) {
    private val _state = MutableStateFlow(ShoppingState())
    val state: StateFlow<ShoppingState> = _state.asStateFlow()

    /** Guards [snapshot] and its file. */
    private val data = Mutex()
    private var snapshot = ShoppingSnapshot()
    private var restored = false

    /** One sender and one refresh at a time. */
    private val sending = Mutex()
    private val refreshing = Mutex()

    /** Grows when a tick reaches the server: a list asked for before that is already old. */
    private var sent = 0

    /** Ticks made on [peer], which the server may not have yet. Guarded by [data]. */
    private val heard = mutableMapOf<String, Heard>()

    private class Heard(val checked: Boolean, val at: TimeMark)

    /** Tells one tick at a time, in the order they were made. */
    private val telling = Mutex()

    /** Ticks an item: seen at once, here and on [peer], and sent in the background. */
    fun setChecked(itemId: String, checked: Boolean): Job = scope.launch {
        change {
            heard -= itemId
            it.copy(pending = it.pending + (itemId to checked))
        }
        // On its own: neither a slow server nor a peer out of reach may hold up the other.
        launch(start = CoroutineStart.UNDISPATCHED) { tell(ShoppingTick(itemId, checked)) }
        if (!flush()) onPending()
    }

    private suspend fun tell(tick: ShoppingTick) = telling.withLock {
        try {
            peer?.tell(tick)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Not connected: it reads the list from the server.
        }
    }

    /** Follows the ticks made on [peer]; for as long as the list is on screen. */
    suspend fun listen() {
        try {
            peer?.ticks?.collect(::hear)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // No Google Play Services: the regular refresh has to do.
        }
    }

    private suspend fun hear(tick: ShoppingTick) = change { s ->
        heard[tick.itemId] = Heard(tick.checked, timeSource.markNow())
        s.copy(
            // The newer tick wins, also over one made here that is still waiting.
            pending = s.pending - tick.itemId,
            list = s.list?.withChecked(mapOf(tick.itemId to tick.checked)),
        )
    }

    /** The server's list, with the ticks of [peer] that may still be on their way there. */
    private fun ShoppingList.withHeard(): ShoppingList {
        val onServer = listItems.associate { it.id to it.checked }
        heard.entries.removeAll { (id, tick) -> onServer[id] == tick.checked || tick.at.elapsedNow() > HEARD_FOR }
        return withChecked(heard.mapValues { it.value.checked })
    }

    fun select(listId: String): Job = scope.launch {
        change { if (it.selectedId == listId) it else it.copy(selectedId = listId, list = null) }
        refresh()
    }

    /** Sends what is waiting, then reads the lists and the selected one. Failures end up in [state]. */
    suspend fun refresh() {
        restore()
        refreshing.withLock {
            _state.update { it.copy(loading = true) }
            try {
                flush()
                val lists = remote.lists()
                change { s ->
                    val selected = s.selectedId?.takeIf { id -> lists.any { it.id == id } } ?: lists.firstOrNull()?.id
                    s.copy(lists = lists, selectedId = selected, list = s.list?.takeIf { it.id == selected })
                }
                loadSelected()
                _state.update { it.copy(loaded = true, error = null) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(error = e) }
            } finally {
                _state.update { it.copy(loading = false) }
            }
        }
    }

    private suspend fun loadSelected() {
        repeat(MAX_READS) {
            val (id, sentBefore) = data.withLock { snapshot.selectedId to sent }
            if (id == null) return
            val list = remote.list(id)
            // Read while a tick was on its way, or another list was picked: it may be old, read again.
            var current = false
            change { s ->
                current = s.selectedId == id && sent == sentBefore
                if (current) s.copy(list = list.withHeard()) else s
            }
            if (current) return
        }
    }

    /** Sends the ticks that are waiting; false when some are left because the server cannot be reached. */
    suspend fun flush(): Boolean {
        restore()
        sending.withLock {
            while (true) {
                val (itemId, checked) = data.withLock { snapshot.pending.entries.firstOrNull()?.toPair() } ?: return true
                val accepted = try {
                    remote.setChecked(itemId, checked)
                    true
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // The item is gone, or Mealie does not want the change: sending it again would not help.
                    if (!e.isFinal()) {
                        _state.update { it.copy(error = e) }
                        return false
                    }
                    false
                }
                change { s ->
                    sent++
                    // Otherwise ticked again in the meantime, here (it still has to go) or on the peer.
                    if (s.pending[itemId] != checked) return@change s
                    s.copy(
                        pending = s.pending - itemId,
                        list = if (accepted) s.list?.withChecked(mapOf(itemId to checked)) else s.list,
                    )
                }
            }
        }
    }

    private suspend fun restore() = data.withLock { restoreLocked() }

    private suspend fun restoreLocked() {
        if (restored) return
        snapshot = storage.load()
        restored = true
        publish()
    }

    private suspend fun change(transform: (ShoppingSnapshot) -> ShoppingSnapshot) = data.withLock {
        restoreLocked()
        val next = transform(snapshot)
        if (next == snapshot) return@withLock
        snapshot = next
        publish()
        // A full disk must not stop the list from working; it is only not kept.
        try {
            storage.save(next)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    private fun publish() = _state.update {
        it.copy(
            lists = snapshot.lists,
            list = snapshot.list?.withChecked(snapshot.pending),
            loaded = it.loaded || snapshot.lists.isNotEmpty(),
            pending = snapshot.pending.size,
        )
    }

    private fun ShoppingList.withChecked(ticks: Map<String, Boolean>): ShoppingList =
        if (ticks.isEmpty()) this else copy(listItems = listItems.map { item -> ticks[item.id]?.let { item.copy(checked = it) } ?: item })

    /** An answer that will not change by asking again. */
    private fun Exception.isFinal() =
        this is MealieApiException && this !is MealieUnauthorizedException && status in 400..499 && status != 408 && status != 429

    private companion object {
        const val MAX_READS = 3

        /** How long a tick of the peer holds against the server, which may get it later. */
        val HEARD_FOR = 30.seconds
    }
}
