package com.decoapps.mealieapp.wear.relay

import android.content.Context
import com.decoapps.mealieapp.shared.relay.RelayError
import com.decoapps.mealieapp.shared.relay.RelayException
import com.decoapps.mealieapp.shared.relay.RelayProtocol
import com.decoapps.mealieapp.shared.relay.RelayRequest
import com.decoapps.mealieapp.shared.relay.RelayResponse
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

/**
 * Sends relay requests to the Mealie app on the paired phone, which calls the
 * server for the watch (see RelayProtocol and the phone's WatchRelayService).
 */
class PhoneRelay(context: Context) {

    private val capabilityClient = Wearable.getCapabilityClient(context)
    private val nodeClient = Wearable.getNodeClient(context)
    private val messageClient = Wearable.getMessageClient(context)

    @Volatile private var phoneNodeId: String? = null

    suspend fun send(request: RelayRequest): RelayResponse {
        val node = phoneNodeId ?: findPhone().also { phoneNodeId = it }
        val answer = try {
            withTimeout(TIMEOUT_MS) {
                messageClient.sendRequest(node, RelayProtocol.PATH, RelayProtocol.encodeRequest(request)).await()
            }
        } catch (e: TimeoutCancellationException) {
            throw RelayException(RelayError.TIMEOUT)
        } catch (e: ApiException) {
            // The phone went away (or changed): look it up again next time.
            phoneNodeId = null
            throw RelayException(RelayError.NO_PHONE, "Data Layer status ${e.statusCode}")
        }
        return RelayProtocol.decodeResponse(answer)
    }

    /** The nearest connected phone with the Mealie app, or a [RelayException] saying what is missing. */
    private suspend fun findPhone(): String {
        val withApp = capabilityClient
            .getCapability(RelayProtocol.PHONE_CAPABILITY, CapabilityClient.FILTER_REACHABLE)
            .await()
            .nodes
        withApp.firstOrNull { it.isNearby }?.let { return it.id }
        withApp.firstOrNull()?.let { return it.id }
        val connected = nodeClient.connectedNodes.await()
        throw RelayException(if (connected.isEmpty()) RelayError.NO_PHONE else RelayError.PHONE_APP_MISSING)
    }

    private companion object {
        /** Longer than the phone's own server timeout (15 s), so the phone can report the real reason. */
        const val TIMEOUT_MS = 20_000L
    }
}
