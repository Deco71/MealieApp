package com.decoapps.mealieapp.wear.relay

import com.decoapps.mealieapp.wear.WearApplication
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.WearableListenerService
import kotlinx.coroutines.runBlocking

/**
 * Started by Google Play Services when the phone changes the watch's settings,
 * so that turning hybrid mode off deletes the token even if the app is closed.
 */
class WatchSettingsService : WearableListenerService() {

    // Runs on a background thread: blocking keeps the service alive until it is done.
    override fun onDataChanged(events: DataEventBuffer) = runBlocking { (application as WearApplication).followDirectAccess() }
}
