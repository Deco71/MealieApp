package com.decoapps.mealieapp.wear

import android.app.Application
import android.net.ConnectivityManager
import android.net.Network
import android.os.SystemClock
import android.util.Log
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.ktor3.KtorNetworkFetcherFactory
import com.decoapps.mealieapp.shared.api.MealieClient
import com.decoapps.mealieapp.shared.cooking.DataLayerCookingSync
import com.decoapps.mealieapp.shared.relay.HybridRoute
import com.decoapps.mealieapp.shared.relay.RelayEngine
import com.decoapps.mealieapp.shared.relay.WatchRoute
import com.decoapps.mealieapp.shared.settings.DataLayerWatchSettings
import com.decoapps.mealieapp.wear.relay.DirectAccessKeeper
import com.decoapps.mealieapp.wear.relay.DirectAccessStore
import com.decoapps.mealieapp.wear.relay.PhoneRelay
import com.decoapps.mealieapp.shared.shopping.DataLayerShoppingPeer
import com.decoapps.mealieapp.shared.shopping.FileShoppingStorage
import com.decoapps.mealieapp.shared.shopping.MealieShoppingRemote
import com.decoapps.mealieapp.shared.shopping.ShoppingHost
import com.decoapps.mealieapp.shared.shopping.ShoppingRepository
import com.decoapps.mealieapp.shared.shopping.ShoppingSyncWorker
import io.ktor.client.HttpClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.time.Duration.Companion.milliseconds

/**
 * The watch talks to Mealie through the phone, where the server address and token
 * stay. Only in hybrid mode, which the user turns on in the phone app, it has them
 * too and also calls the server itself. The API client and Coil (recipe images)
 * share one Ktor engine, which hands every request to [route].
 */
class WearApplication : Application(), SingletonImageLoader.Factory, ShoppingHost {

    private val relay by lazy { PhoneRelay(this) }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val directAccess by lazy { DirectAccessKeeper(DirectAccessStore(this), relay::directAccess, onChange = { route.recheck() }) }
    private val route: HybridRoute by lazy {
        HybridRoute(relay, ::directRoute, scope, sinceBoot = { SystemClock.elapsedRealtime().milliseconds })
    }
    private val engine by lazy { RelayEngine(route::send) }

    /** Placeholder address: the route replaces it with the real server. */
    val client by lazy { MealieClient(RELAY_BASE_URL, { "kept-on-phone" }, engine) }

    /** Cooking progress shared with the phone (Data Layer). */
    val cookingSync by lazy { DataLayerCookingSync(this) }

    /** Options set in the phone app (Data Layer). */
    val watchSettings by lazy { DataLayerWatchSettings(this) }

    /** The shopping list: kept on the watch, ticks sent when the server is in reach. */
    val shopping by lazy {
        ShoppingRepository(
            remote = MealieShoppingRemote(client, route::checkItem),
            storage = FileShoppingStorage(File(filesDir, "shopping.json")),
            scope = scope,
            peer = DataLayerShoppingPeer(this),
            onPending = { ShoppingSyncWorker.schedule(this, needsInternet = false) },
        )
    }

    override suspend fun shoppingRepository() = shopping

    /** Gets or deletes the token, as the phone app's settings say. */
    suspend fun followDirectAccess() {
        try {
            directAccess.follow(watchSettings.saved().directAccess)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // The phone is out of reach, or changed its mind: the next start of the app tries again.
            Log.w(TAG, "Direct access not updated: ${e::class.simpleName}")
        }
    }

    /** Calls [followDirectAccess] without waiting for it. */
    fun updateDirectAccess() {
        scope.launch { followDirectAccess() }
    }

    private suspend fun directRoute(): WatchRoute? = directAccess.route()?.also { if (networkFollowed.compareAndSet(false, true)) followNetwork() }

    private val networkFollowed = AtomicBoolean()

    /** On another network the server may be in reach, or not any more. Followed only in hybrid mode. */
    private fun followNetwork() {
        getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(
            object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) = route.recheck()
            },
        )
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components { add(KtorNetworkFetcherFactory(httpClient = { HttpClient(engine) })) }
            .build()

    private companion object {
        const val TAG = "WearApplication"
        const val RELAY_BASE_URL = "https://mealie.relay"
    }
}
