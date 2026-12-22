package com.decoapps.mealieapp.shared.settings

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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Watch options the user sets in the phone app's settings. */
@Serializable
data class WatchSettings(
    /** Show the images written in recipe steps (Markdown or HTML). Off: the watch hides them. */
    val stepImages: Boolean = false,
)

/**
 * [WatchSettings] over the Wearable Data Layer: the phone writes one data item,
 * the watch reads it. The Data Layer keeps it, so a watch out of reach gets it
 * once back, and the watch has it even when the phone app is closed.
 */
class DataLayerWatchSettings(context: Context) {

    private val dataClient = Wearable.getDataClient(context.applicationContext)
    private val json = Json { ignoreUnknownKeys = true }

    fun observe(): Flow<WatchSettings> = callbackFlow {
        val listener = DataClient.OnDataChangedListener { events ->
            events.lastOrNull { it.type == DataEvent.TYPE_CHANGED }?.let { decode(it.dataItem) }?.let { trySend(it) }
        }
        val anyDevice = Uri.Builder().scheme("wear").authority("*").path(PATH).build()
        dataClient.addListener(listener, anyDevice, DataClient.FILTER_LITERAL).await()
        val saved = runCatching {
            val items = dataClient.getDataItems(Uri.Builder().scheme("wear").path(PATH).build(), DataClient.FILTER_LITERAL).await()
            try {
                items.firstNotNullOfOrNull { decode(it) }
            } finally {
                items.release()
            }
        }.getOrNull()
        trySend(saved ?: WatchSettings())
        awaitClose { dataClient.removeListener(listener) }
    }.distinctUntilChanged()

    suspend fun publish(settings: WatchSettings) {
        val request = PutDataMapRequest.create(PATH).apply {
            dataMap.putString(KEY, json.encodeToString(WatchSettings.serializer(), settings))
        }.asPutDataRequest().setUrgent()
        dataClient.putDataItem(request).await()
    }

    private fun decode(item: DataItem): WatchSettings? = runCatching {
        val text = DataMapItem.fromDataItem(item).dataMap.getString(KEY) ?: return null
        json.decodeFromString(WatchSettings.serializer(), text)
    }.getOrNull()

    private companion object {
        const val PATH = "/mealie/settings/watch"
        const val KEY = "settings"
    }
}
