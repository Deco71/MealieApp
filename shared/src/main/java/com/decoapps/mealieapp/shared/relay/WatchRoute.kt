package com.decoapps.mealieapp.shared.relay

import com.decoapps.mealieapp.shared.api.MealieClient
import com.decoapps.mealieapp.shared.api.tls.mealieEngine
import io.ktor.client.engine.HttpClientEngine
import kotlin.time.Duration.Companion.seconds

/** A way from the watch to Mealie: through the phone, direct, or the better of the two ([HybridRoute]). */
interface WatchRoute {
    /** Failures are thrown, or come as [RelayResponse.error]. */
    suspend fun send(request: RelayRequest): RelayResponse

    /** Ticks or unticks a shopping list item: the one change the watch can make. */
    suspend fun checkItem(itemId: String, checked: Boolean)
}

/**
 * The watch calls the server itself, on whatever network it has. Gives up early:
 * a server that is out of reach, behind a VPN for example, only shows as silence.
 */
class DirectRoute(
    access: DirectAccess,
    engine: HttpClientEngine = mealieEngine(access.certificateSha256),
) : WatchRoute, AutoCloseable {

    private val client = MealieClient(access.serverUrl, { access.token }, engine, connectTimeout = 3.seconds, requestTimeout = 10.seconds)

    override suspend fun send(request: RelayRequest): RelayResponse =
        client.getRaw(request.path).let { RelayResponse(it.status, it.contentType, it.body) }

    override suspend fun checkItem(itemId: String, checked: Boolean) {
        client.shoppingLists.setChecked(itemId, checked)
    }

    override fun close() = client.close()
}
