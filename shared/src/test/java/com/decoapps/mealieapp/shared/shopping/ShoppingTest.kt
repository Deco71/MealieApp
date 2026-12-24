package com.decoapps.mealieapp.shared.shopping

import com.decoapps.mealieapp.shared.api.MealieApiException
import com.decoapps.mealieapp.shared.api.model.ShoppingList
import com.decoapps.mealieapp.shared.api.model.ShoppingListItem
import com.decoapps.mealieapp.shared.api.model.ShoppingListLabel
import com.decoapps.mealieapp.shared.api.model.ShoppingListLabelSetting
import com.decoapps.mealieapp.shared.api.model.ShoppingListSummary
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class ShoppingTest {

    @get:Rule
    val folder = TemporaryFolder()

    /** A server with two lists; [down] makes every call fail. */
    private class Server : ShoppingRemote {
        var down = false
        val checked = mutableMapOf("milk" to false, "bread" to false)
        val calls = mutableListOf<Pair<String, Boolean>>()
        var gone = emptySet<String>()
        var ids = listOf("a", "b")
        var beforeListAnswer: (suspend () -> Unit)? = null

        override suspend fun lists() = reach { ids.map { ShoppingListSummary(it, "List $it") } }

        override suspend fun list(id: String) = reach {
            val answer = ShoppingList(id, "List $id", checked.map { (item, on) -> ShoppingListItem(item, id, on, display = item) })
            beforeListAnswer?.also { beforeListAnswer = null }?.invoke()
            answer
        }

        override suspend fun setChecked(itemId: String, checked: Boolean) = reach {
            if (itemId in gone) throw MealieApiException(404, "Not found.")
            calls += itemId to checked
            this.checked[itemId] = checked
        }

        private suspend fun <T> reach(block: suspend () -> T): T = if (down) throw IOException("no network") else block()
    }

    private class Memory(var saved: ShoppingSnapshot = ShoppingSnapshot()) : ShoppingStorage {
        override suspend fun load() = saved
        override suspend fun save(snapshot: ShoppingSnapshot) { saved = snapshot }
    }

    private fun ShoppingRepository.isChecked(id: String) = state.value.list!!.listItems.first { it.id == id }.checked

    @Test
    fun `opens the first list and ticks reach the server`() = runTest {
        val server = Server()
        val repository = ShoppingRepository(server, Memory(), this)
        repository.refresh()
        assertEquals("a", repository.state.value.list?.id)
        repository.setChecked("milk", true).join()
        assertTrue(repository.isChecked("milk"))
        assertTrue(server.checked["milk"]!!)
        assertEquals(0, repository.state.value.pending)
    }

    @Test
    fun `ticks made offline are kept, survive a restart and are sent once, latest value only`() = runTest {
        val server = Server()
        val memory = Memory()
        var asked = 0
        ShoppingRepository(server, memory, this) { asked++ }.run {
            refresh()
            server.down = true
            setChecked("milk", true).join()
            setChecked("bread", true).join()
            setChecked("bread", false).join()
            assertTrue(isChecked("milk"))
            assertEquals(2, state.value.pending)
            assertNotNull(state.value.error)
            assertEquals("a retry was asked for", 3, asked)
        }
        // The app starts again, still offline: list and ticks are there.
        val again = ShoppingRepository(server, memory, this)
        again.refresh()
        assertTrue(again.state.value.loaded)
        assertTrue(again.isChecked("milk"))
        server.down = false
        assertTrue(again.flush())
        assertEquals(listOf("milk" to true, "bread" to false), server.calls)
        assertEquals(0, again.state.value.pending)
        again.refresh()
        assertNull(again.state.value.error)
        assertTrue(again.isChecked("milk"))
    }

    @Test
    fun `a tick on an item that is gone does not block the others`() = runTest {
        val server = Server().apply { gone = setOf("milk") }
        val repository = ShoppingRepository(server, Memory(), this)
        repository.refresh()
        repository.setChecked("milk", true).join()
        repository.setChecked("bread", true).join()
        assertEquals(listOf("bread" to true), server.calls)
        assertEquals(0, repository.state.value.pending)
    }

    @Test
    fun `an answer older than a tick does not undo it`() = runTest {
        val server = Server()
        val repository = ShoppingRepository(server, Memory(), this)
        repository.refresh()
        val answer = CompletableDeferred<Unit>()
        server.beforeListAnswer = { answer.await() } // read before the tick, delivered after
        launch { repository.refresh() }
        runCurrent()
        repository.setChecked("milk", true).join()
        answer.complete(Unit)
        advanceUntilIdle()
        assertTrue(repository.isChecked("milk"))
    }

    @Test
    fun `selecting a list is remembered, and a deleted one falls back`() = runTest {
        val server = Server()
        val memory = Memory()
        ShoppingRepository(server, memory, this).select("b").join()
        val again = ShoppingRepository(server, memory, this)
        again.refresh()
        assertEquals("b", again.state.value.list?.id)
        server.ids = listOf("a")
        again.refresh()
        assertEquals("a", again.state.value.list?.id)
        server.ids = emptyList()
        again.refresh()
        assertNull(again.state.value.list)
        assertTrue(again.state.value.loaded)
        assertFalse(again.state.value.loading)
    }

    @Test
    fun `file storage gives back what it saved and starts empty from rubbish`() = runTest {
        val file = folder.newFile("shopping.json").apply { writeText("{not json") }
        val storage = FileShoppingStorage(file)
        assertEquals(ShoppingSnapshot(), storage.load())
        val snapshot = ShoppingSnapshot(listOf(ShoppingListSummary("a", "A")), "a", ShoppingList("a", "A"), mapOf("milk" to true))
        storage.save(snapshot)
        assertEquals(snapshot, storage.load())
    }

    @Test
    fun `sections follow the order of the list's labels, unlabelled first`() {
        fun label(id: String) = ShoppingListLabel(id, id)
        fun item(id: String, label: String?, position: Int, checked: Boolean = false) =
            ShoppingListItem(id, "a", checked, position, display = id, label = label?.let(::label))
        val list = ShoppingList(
            "a", "A",
            listOf(item("apple", "fruit", 3), item("milk", "dairy", 1), item("pear", "fruit", 0), item("bags", null, 9), item("eggs", "dairy", 2, checked = true)),
            listOf(ShoppingListLabelSetting("dairy", 0), ShoppingListLabelSetting("fruit", 1)),
        )
        assertEquals(
            listOf(null to listOf("bags"), "dairy" to listOf("milk"), "fruit" to listOf("pear", "apple")),
            list.sections().map { s -> s.label?.id to s.items.map { it.id } },
        )
        assertEquals(listOf("eggs"), list.checkedItems().map { it.id })
    }
}
