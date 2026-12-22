package com.decoapps.mealieapp.mobile.data

import android.content.Context
import com.decoapps.mealieapp.shared.api.MealieClient
import com.decoapps.mealieapp.mobile.watch.WatchLauncher
import com.decoapps.mealieapp.shared.api.tls.mealieEngine
import com.decoapps.mealieapp.shared.cooking.CookingSync
import com.decoapps.mealieapp.shared.cooking.DataLayerCookingSync

/** Hand-made dependency container: one per process, created by MealieApplication. */
class AppContainer(context: Context) {

    val sessionStore = SessionStore(context)

    val settingsStore = SettingsStore(context)

    /** Cooking progress shared with the watch. */
    val cookingSync: CookingSync = DataLayerCookingSync(context)

    val watchLauncher = WatchLauncher(context)

    private var cached: Pair<Session, MealieClient>? = null

    /** A client for [session], reused while the session does not change (keeps connections open). */
    @Synchronized
    fun client(session: Session): MealieClient {
        cached?.let { (s, client) -> if (s == session) return client else client.close() }
        return MealieClient(session.serverUrl, { session.token }, mealieEngine(session.certificateSha256))
            .also { cached = session to it }
    }
}
