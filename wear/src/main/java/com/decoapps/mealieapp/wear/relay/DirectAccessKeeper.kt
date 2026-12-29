package com.decoapps.mealieapp.wear.relay

import com.decoapps.mealieapp.shared.relay.DirectAccess
import com.decoapps.mealieapp.shared.relay.DirectRoute
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Hybrid mode on the watch: gets the token from the phone when the user turns it
 * on there, and deletes it when they turn it off or sign out.
 *
 * [ask] gets the access for a consent from the phone. [onChange] is called when
 * the route is another one, or none.
 */
class DirectAccessKeeper(
    private val store: DirectAccessStore,
    private val ask: suspend (consent: String) -> DirectAccess,
    private val onChange: () -> Unit,
) {
    /** Guards the store and [route]; never held while waiting for the phone. */
    private val lock = Mutex()
    private var loaded = false
    private var route: DirectRoute? = null

    /** One [follow] at a time, so that the last word of the phone is the one that stays. */
    private val following = Mutex()

    /** The direct route, or null while hybrid mode is off. */
    suspend fun route(): DirectRoute? = lock.withLock {
        if (!loaded) use(withContext(Dispatchers.IO) { store.load() })
        route
    }

    /** [consent] is what the phone says now (WatchSettings.directAccess). Fails if the phone is needed and does not answer. */
    suspend fun follow(consent: String?) = following.withLock {
        val upToDate = locked {
            if (consent != null && consent == store.consent && store.load() != null) return@locked true
            // Before asking for the new one: whatever happens, the old one is not wanted any more.
            store.clear()
            use(null)
            consent == null
        }
        if (upToDate || consent == null) return@withLock
        val access = ask(consent)
        locked {
            store.save(consent, access)
            use(access)
        }
    }

    private suspend fun <T> locked(block: () -> T): T = lock.withLock { withContext(Dispatchers.IO) { block() } }

    private fun use(access: DirectAccess?) {
        loaded = true
        if (access == null && route == null) return
        route?.close()
        route = access?.let { DirectRoute(it) }
        onChange()
    }
}
