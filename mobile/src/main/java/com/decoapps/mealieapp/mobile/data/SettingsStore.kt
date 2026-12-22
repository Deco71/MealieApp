package com.decoapps.mealieapp.mobile.data

import android.content.Context
import android.util.Log
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import com.decoapps.mealieapp.shared.settings.DataLayerWatchSettings
import com.decoapps.mealieapp.shared.settings.WatchSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "settings")

/** The app's settings. Those for the watch are also sent to it (Data Layer). */
class SettingsStore(private val context: Context) {

    private val watchSync = DataLayerWatchSettings(context)

    val watch: Flow<WatchSettings> = context.settingsDataStore.data.map { prefs ->
        WatchSettings(stepImages = prefs[WATCH_STEP_IMAGES] ?: false)
    }

    suspend fun setWatchStepImages(enabled: Boolean) {
        context.settingsDataStore.edit { it[WATCH_STEP_IMAGES] = enabled }
        // The Data Layer keeps the item: a watch paired later still gets it.
        runCatching { watchSync.publish(watch.first()) }
            .onFailure { Log.w(TAG, "Watch settings not sent: ${it::class.simpleName}") }
    }

    private companion object {
        const val TAG = "Settings"
        val WATCH_STEP_IMAGES = booleanPreferencesKey("watch_step_images")
    }
}
