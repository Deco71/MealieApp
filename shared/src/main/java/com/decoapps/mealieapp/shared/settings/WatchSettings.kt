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
    /**
     * Hybrid mode: the watch may also call the server itself. Null while it is off, else an id
     * made when the user turned it on. The watch shows it to get the token; the token is never here.
     */
    val directAccess: String? = null,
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
        trySend(runCatching { saved() }.getOrDefault(WatchSettings()))
        awaitClose { dataClient.removeListener(listener) }
    }.distinctUntilChanged()

    /** What the phone last sent, or the defaults if it never did. Fails when the Data Layer cannot be read. */
    suspend fun saved(): WatchSettings {
        val items = dataClient.getDataItems(Uri.Builder().scheme("wear").path(PATH).build(), DataClient.FILTER_LITERAL).await()
        return try {
            items.firstNotNullOfOrNull { decode(it) } ?: WatchSettings()
        } finally {
            items.release()
        }
    }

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
