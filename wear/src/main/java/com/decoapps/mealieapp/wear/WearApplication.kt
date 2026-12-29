package com.decoapps.mealieapp.wear

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.ktor3.KtorNetworkFetcherFactory
import com.decoapps.mealieapp.shared.api.MealieClient
import com.decoapps.mealieapp.shared.cooking.DataLayerCookingSync
import com.decoapps.mealieapp.shared.relay.RelayEngine
import com.decoapps.mealieapp.shared.settings.DataLayerWatchSettings
import com.decoapps.mealieapp.wear.relay.PhoneRelay
import com.decoapps.mealieapp.shared.shopping.DataLayerShoppingPeer
import com.decoapps.mealieapp.shared.shopping.FileShoppingStorage
import com.decoapps.mealieapp.shared.shopping.MealieShoppingRemote
import com.decoapps.mealieapp.shared.shopping.ShoppingHost
import com.decoapps.mealieapp.shared.shopping.ShoppingRepository
import com.decoapps.mealieapp.shared.shopping.ShoppingSyncWorker
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File

/**
 * The watch talks to Mealie only through the phone (relay mode, the default).
 * The API client and Coil (recipe images) share one Ktor engine that sends
 * every request to the phone; the server address and token stay on the phone.
 */
class WearApplication : Application(), SingletonImageLoader.Factory, ShoppingHost {

    private val relay by lazy { PhoneRelay(this) }
    private val engine by lazy { RelayEngine(relay::send) }

    /** Placeholder address: the phone replaces it with the real server. */
    val client by lazy { MealieClient(RELAY_BASE_URL, { "kept-on-phone" }, engine) }

    /** Cooking progress shared with the phone (Data Layer). */
    val cookingSync by lazy { DataLayerCookingSync(this) }

    /** Options set in the phone app (Data Layer). */
    val watchSettings by lazy { DataLayerWatchSettings(this) }

    /** The shopping list: kept on the watch, ticks sent through the phone when it is in reach. */
    val shopping by lazy {
        ShoppingRepository(
            remote = MealieShoppingRemote(client, relay::checkItem),
            storage = FileShoppingStorage(File(filesDir, "shopping.json")),
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
            peer = DataLayerShoppingPeer(this),
            onPending = { ShoppingSyncWorker.schedule(this, needsInternet = false) },
        )
    }

    override suspend fun shoppingRepository() = shopping

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components { add(KtorNetworkFetcherFactory(httpClient = { HttpClient(engine) })) }
            .build()

    private companion object {
        const val RELAY_BASE_URL = "https://mealie.relay"
    }
}
