package com.decoapps.mealieapp.mobile.data

import android.content.Context
import android.util.Log
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.decoapps.mealieapp.shared.settings.DataLayerWatchSettings
import com.decoapps.mealieapp.shared.settings.WatchSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.UUID

private val Context.settingsDataStore by preferencesDataStore(name = "settings")

/** The app's settings. Those for the watch are also sent to it (Data Layer). */
class SettingsStore(private val context: Context) {

    private val watchSync = DataLayerWatchSettings(context)

    val watch: Flow<WatchSettings> = context.settingsDataStore.data.map { prefs ->
        WatchSettings(stepImages = prefs[WATCH_STEP_IMAGES] ?: false, directAccess = prefs[WATCH_DIRECT_ACCESS])
    }

    suspend fun setWatchStepImages(enabled: Boolean) = change { it[WATCH_STEP_IMAGES] = enabled }

    /** Every time it is turned on counts as a new consent, with its own id. */
    suspend fun setWatchDirectAccess(enabled: Boolean) = change {
        if (enabled) it[WATCH_DIRECT_ACCESS] = UUID.randomUUID().toString() else it.remove(WATCH_DIRECT_ACCESS)
    }

    private suspend fun change(edit: (MutablePreferences) -> Unit) {
        context.settingsDataStore.edit { edit(it) }
        sendToWatch()
    }

    /** Also done when the app opens: a "no" to the direct access must not get lost. */
    suspend fun sendToWatch() {
        // The Data Layer keeps the item: a watch paired later still gets it.
        runCatching { watchSync.publish(watch.first()) }
            .onFailure { Log.w(TAG, "Watch settings not sent: ${it::class.simpleName}") }
    }

    private companion object {
        const val TAG = "Settings"
        val WATCH_STEP_IMAGES = booleanPreferencesKey("watch_step_images")
        val WATCH_DIRECT_ACCESS = stringPreferencesKey("watch_direct_access")
    }
}
