package com.decoapps.mealieapp.wear.relay

import android.content.Context
import com.decoapps.mealieapp.shared.relay.DirectAccess
import com.decoapps.mealieapp.shared.relay.RelayError
import com.decoapps.mealieapp.shared.relay.RelayException
import com.decoapps.mealieapp.shared.security.Sealed
import com.decoapps.mealieapp.shared.security.SecretCipher
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The token on the watch: there only while the user wants it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 36])
class DirectAccessTest {

    private val context: Context = RuntimeEnvironment.getApplication()

    /** The Android Keystore does not exist here. */
    private object Reversed : SecretCipher {
        override fun encrypt(plain: String) = Sealed(byteArrayOf(1), plain.reversed().encodeToByteArray())
        override fun decrypt(sealed: Sealed) = sealed.data.decodeToString().reversed()
    }

    private val store = DirectAccessStore(context, Reversed)
    private val asked = mutableListOf<String>()
    private var changes = 0
    private var phone: suspend (String) -> DirectAccess = { DirectAccess("https://mealie.test", "secret", "AB") }

    private fun keeper() = DirectAccessKeeper(store, ask = { asked += it; phone(it) }, onChange = { changes++ })

    @Test
    fun `turned on, the token is asked once and kept encrypted`() = runBlocking {
        val keeper = keeper()
        assertNull(keeper.route())
        keeper.follow("first")
        val route = keeper.route()
        assertNotNull(route)
        assertEquals(1, changes)
        val onDisk = context.getSharedPreferences("direct_access", Context.MODE_PRIVATE).all.values.joinToString()
        assertFalse("secret" in onDisk)

        keeper.follow("first")
        assertSame(route, keeper.route())
        // The app starts again, with no phone around.
        val later = keeper()
        assertNotNull(later.route())
        later.follow("first")
        assertEquals(listOf("first"), asked)
        assertEquals("secret", store.load()!!.token)
    }

    @Test
    fun `turned off, nothing is left`() = runBlocking {
        val keeper = keeper()
        keeper.follow("first")
        keeper.follow(null)
        assertNull(keeper.route())
        assertEquals(emptyMap<String, Any>(), context.getSharedPreferences("direct_access", Context.MODE_PRIVATE).all)
    }

    @Test
    fun `a new consent drops the old token even if the phone does not answer`() = runBlocking {
        val keeper = keeper()
        keeper.follow("first")
        phone = { throw RelayException(RelayError.NO_PHONE) }
        assertEquals(RelayError.NO_PHONE, (runCatching { keeper.follow("second") }.exceptionOrNull() as RelayException).error)
        assertNull(keeper.route())
        assertNull(store.load())
    }

    @Test
    fun `requests do not wait for the phone to hand out the token`() = runBlocking {
        val answer = CompletableDeferred<DirectAccess>()
        val waiting = CompletableDeferred<Unit>()
        phone = { waiting.complete(Unit); answer.await() }
        val keeper = keeper()
        val following = launch { keeper.follow("first") }
        waiting.await()
        assertNull(keeper.route())
        answer.complete(DirectAccess("https://mealie.test", "secret"))
        following.join()
        assertNotNull(keeper.route())
    }
}
