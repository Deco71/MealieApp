package com.decoapps.mealieapp.shared.cooking

import android.content.Context
import android.net.Uri
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataItem
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.json.Json

/**
 * [CookingSync] over the Wearable Data Layer. Each device writes its own data
 * item for a recipe (wear://<its node>/mealie/cooking/<recipe id>); readers take
 * the newest of all of them. The Data Layer delivers items to a device that was
 * out of reach as soon as it is back, so the progress is there when the other
 * app opens the same recipe later.
 */
class DataLayerCookingSync(context: Context) : CookingSync {

    private val dataClient = Wearable.getDataClient(context.applicationContext)
    private val nodeClient = Wearable.getNodeClient(context.applicationContext)
    private val json = Json { ignoreUnknownKeys = true }

    @Volatile private var localNode: String? = null

    private suspend fun localNodeId(): String = localNode ?: nodeClient.localNode.await().id.also { localNode = it }

    override fun observe(recipeId: String): Flow<CookingProgress> = callbackFlow {
        val me = runCatching { localNodeId() }.getOrNull()
        // Listeners take "*" for "any device"; queries leave the host out for the same.
        val anyDevice = Uri.Builder().scheme("wear").authority("*").path(CookingProtocol.path(recipeId)).build()
        val uri = Uri.Builder().scheme("wear").path(CookingProtocol.path(recipeId)).build()
        val listener = DataClient.OnDataChangedListener { events ->
            events.filter { it.type == DataEvent.TYPE_CHANGED && it.dataItem.uri.host != me }
                .mapNotNull { decode(it.dataItem) }
                .maxByOrNull { it.updatedAt }
                ?.let { trySend(it) }
        }
        dataClient.addListener(listener, anyDevice, DataClient.FILTER_LITERAL).await()
        // What was saved before this screen opened, by any device (this one included:
        // it is how progress survives the app being closed).
        runCatching {
            val items = dataClient.getDataItems(uri, DataClient.FILTER_LITERAL).await()
            try {
                items.mapNotNull { decode(it) }.maxByOrNull { it.updatedAt }
            } finally {
                items.release()
            }
        }.getOrNull()
            ?.takeIf { System.currentTimeMillis() - it.updatedAt < CookingProtocol.STALE_AFTER_MS }
            ?.let { trySend(it) }
        awaitClose { dataClient.removeListener(listener) }
    }

    override suspend fun publish(progress: CookingProgress) {
        val request = PutDataMapRequest.create(CookingProtocol.path(progress.recipeId)).apply {
            dataMap.putString(KEY, json.encodeToString(CookingProgress.serializer(), progress))
        }.asPutDataRequest().setUrgent()
        dataClient.putDataItem(request).await()
    }

    private fun decode(item: DataItem): CookingProgress? = runCatching {
        val text = DataMapItem.fromDataItem(item).dataMap.getString(KEY) ?: return null
        json.decodeFromString(CookingProgress.serializer(), text)
    }.getOrNull()

    private companion object {
        const val KEY = "progress"
    }
}
