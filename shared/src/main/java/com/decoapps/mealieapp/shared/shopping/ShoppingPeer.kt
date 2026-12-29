package com.decoapps.mealieapp.shared.shopping

import android.content.Context
import android.net.Uri
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** An item that was just ticked, or unticked, on one of the user's devices. */
@Serializable
data class ShoppingTick(val itemId: String, val checked: Boolean)

/**
 * The same list on the user's other device. It is only told, so that its screen
 * follows at once: whoever made the tick is the one that sends it to the server.
 */
interface ShoppingPeer {
    /** Ticks made there, while collected. */
    val ticks: Flow<ShoppingTick>

    suspend fun tell(tick: ShoppingTick)
}

/**
 * [ShoppingPeer] over Wearable messages. A message reaches only a device that is
 * connected and has the list on screen; any other reads the list when it opens it.
 */
class DataLayerShoppingPeer(context: Context) : ShoppingPeer {

    private val messageClient = Wearable.getMessageClient(context.applicationContext)
    private val nodeClient = Wearable.getNodeClient(context.applicationContext)

    override val ticks: Flow<ShoppingTick> = callbackFlow {
        val listener = MessageClient.OnMessageReceivedListener { message -> decode(message.data)?.let { trySend(it) } }
        val anyDevice = Uri.Builder().scheme("wear").authority("*").path(PATH).build()
        messageClient.addListener(listener, anyDevice, MessageClient.FILTER_LITERAL).await()
        awaitClose { messageClient.removeListener(listener) }
    }

    override suspend fun tell(tick: ShoppingTick) {
        val message = json.encodeToString(ShoppingTick.serializer(), tick).encodeToByteArray()
        nodeClient.connectedNodes.await().forEach { messageClient.sendMessage(it.id, PATH, message).await() }
    }

    private fun decode(message: ByteArray): ShoppingTick? =
        runCatching { json.decodeFromString(ShoppingTick.serializer(), message.decodeToString()) }.getOrNull()

    private companion object {
        /** Outside the relay's prefix, so that a tick never starts the phone's relay service. */
        const val PATH = "/mealie/shopping/tick"
        val json = Json { ignoreUnknownKeys = true }
    }
}
