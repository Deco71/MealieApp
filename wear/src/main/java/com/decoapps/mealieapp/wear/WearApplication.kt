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
import io.ktor.client.HttpClient

/**
 * The watch talks to Mealie only through the phone (relay mode, the default).
 * The API client and Coil (recipe images) share one Ktor engine that sends
 * every request to the phone; the server address and token stay on the phone.
 */
class WearApplication : Application(), SingletonImageLoader.Factory {

    private val engine by lazy { RelayEngine(PhoneRelay(this)::send) }

    /** Placeholder address: the phone replaces it with the real server. */
    val client by lazy { MealieClient(RELAY_BASE_URL, { "kept-on-phone" }, engine) }

    /** Cooking progress shared with the phone (Data Layer). */
    val cookingSync by lazy { DataLayerCookingSync(this) }

    /** Options set in the phone app (Data Layer). */
    val watchSettings by lazy { DataLayerWatchSettings(this) }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components { add(KtorNetworkFetcherFactory(httpClient = { HttpClient(engine) })) }
            .build()

    private companion object {
        const val RELAY_BASE_URL = "https://mealie.relay"
    }
}
