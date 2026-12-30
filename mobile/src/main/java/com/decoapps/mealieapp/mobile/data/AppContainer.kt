package com.decoapps.mealieapp.mobile.data

import android.content.Context
import com.decoapps.mealieapp.shared.api.MealieClient
import com.decoapps.mealieapp.mobile.watch.WatchLauncher
import com.decoapps.mealieapp.shared.api.tls.mealieEngine
import com.decoapps.mealieapp.shared.cooking.CookingSync
import com.decoapps.mealieapp.shared.cooking.DataLayerCookingSync
import com.decoapps.mealieapp.shared.shopping.DataLayerShoppingPeer
import com.decoapps.mealieapp.shared.shopping.FileShoppingStorage
import com.decoapps.mealieapp.shared.shopping.MealieShoppingRemote
import com.decoapps.mealieapp.shared.shopping.ShoppingRepository
import com.decoapps.mealieapp.shared.shopping.ShoppingSyncWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import java.io.File

/** Hand-made dependency container: one per process, created by MealieApplication. */
class AppContainer(private val context: Context) {

    val sessionStore = SessionStore(context)

    val settingsStore = SettingsStore(context)

    /** Cooking progress shared with the watch. */
    val cookingSync: CookingSync = DataLayerCookingSync(context)

    val watchLauncher = WatchLauncher(context)

    /** The local network permission was asked since the app started: once is enough. */
    var localNetworkAsked = false

    @Volatile private var cached: Pair<Session, MealieClient>? = null

    /** Loads images from the server in use, with the certificate approved for it. */
    val imageCalls = ServerImageCalls { cached?.first }

    /** A client for [session], reused while the session does not change (keeps connections open). */
    @Synchronized
    fun client(session: Session): MealieClient {
        cached?.let { (s, client) -> if (s == session) return client else client.close() }
        return MealieClient(session.serverUrl, { session.token }, mealieEngine(session.certificateSha256))
            .also { cached = session to it }
    }

    private var accountFor: Pair<MealieClient, Account>? = null

    /** The user of [client]'s session. */
    @Synchronized
    fun account(client: MealieClient): Account {
        accountFor?.let { (c, account) -> if (c === client) return account }
        return Account(client).also { accountFor = client to it }
    }

    private var shoppingFor: Pair<MealieClient, ShoppingRepository>? = null
    private var shoppingScope: CoroutineScope? = null

    /** The shopping list of [client]'s server, kept on the phone too. */
    @Synchronized
    fun shopping(client: MealieClient): ShoppingRepository {
        shoppingFor?.let { (c, repository) -> if (c === client) return repository }
        shoppingScope?.cancel()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default).also { shoppingScope = it }
        // One file per server: ids of one mean nothing to another.
        val file = File(context.filesDir, "$SHOPPING_FILE${client.baseUrl.hashCode().toUInt()}.json")
        return ShoppingRepository(
            remote = MealieShoppingRemote(client),
            storage = FileShoppingStorage(file),
            scope = scope,
            peer = DataLayerShoppingPeer(context),
            onPending = { ShoppingSyncWorker.schedule(context, needsInternet = true) },
        ).also { shoppingFor = client to it }
    }

    /** Forgets the server and what the phone kept from it. */
    suspend fun signOut() {
        // The watch forgets the token too.
        settingsStore.setWatchDirectAccess(false)
        sessionStore.clear()
        synchronized(this) {
            shoppingScope?.cancel()
            shoppingScope = null
            shoppingFor = null
            accountFor = null
            context.filesDir.listFiles { file -> file.name.startsWith(SHOPPING_FILE) }?.forEach { it.delete() }
        }
    }

    private companion object {
        const val SHOPPING_FILE = "shopping-"
    }
}
