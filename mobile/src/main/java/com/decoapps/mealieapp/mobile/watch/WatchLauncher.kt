package com.decoapps.mealieapp.mobile.watch

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.wear.remote.interactions.RemoteActivityHelper
import com.decoapps.mealieapp.shared.cooking.CookingProtocol
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Opens a recipe in the watch app ("Send to watch"). */
class WatchLauncher(context: Context) {

    private val appContext = context.applicationContext
    private val capabilityClient = Wearable.getCapabilityClient(appContext)
    private val nodeClient = Wearable.getNodeClient(appContext)
    private val executor = Executors.newSingleThreadExecutor()
    private val remote = RemoteActivityHelper(appContext, executor)

    enum class Result { OPENED, NO_WATCH, APP_MISSING, FAILED }

    /**
     * True when the user has a watch with the Mealie app, even if it is off or far away now.
     * Asks each time it is collected, so a watch added meanwhile is noticed.
     */
    val hasWatch: Flow<Boolean> = flow {
        emit(runCatching { watchNodes(CapabilityClient.FILTER_ALL).isNotEmpty() }.getOrDefault(false))
    }

    /** True when a connected watch has the Mealie app. */
    suspend fun isWatchAvailable(): Boolean = runCatching { watchNodes().isNotEmpty() }.getOrDefault(false)

    /**
     * Starts the watch app on [slug]: the system opens mealieapp://recipe/{slug}
     * on the watch, even when the app there is closed.
     */
    suspend fun openRecipe(slug: String): Result {
        val nodes = try {
            watchNodes()
        } catch (e: Exception) {
            return Result.FAILED
        }
        if (nodes.isEmpty()) {
            val connected = runCatching { nodeClient.connectedNodes.await() }.getOrDefault(emptyList())
            return if (connected.isEmpty()) Result.NO_WATCH else Result.APP_MISSING
        }
        val intent = Intent(Intent.ACTION_VIEW)
            .addCategory(Intent.CATEGORY_BROWSABLE)
            .setData(
                Uri.Builder().scheme(CookingProtocol.SCHEME).authority(CookingProtocol.HOST_RECIPE).appendPath(slug).build(),
            )
        var opened = false
        nodes.forEach { node ->
            if (runCatching { start(intent, node) }.isSuccess) opened = true
        }
        return if (opened) Result.OPENED else Result.FAILED
    }

    private suspend fun watchNodes(filter: Int = CapabilityClient.FILTER_REACHABLE): List<String> =
        capabilityClient.getCapability(CookingProtocol.WATCH_CAPABILITY, filter)
            .await().nodes.sortedByDescending { it.isNearby }.map { it.id }

    private suspend fun start(intent: Intent, node: String) = suspendCancellableCoroutine { cont ->
        val future = remote.startRemoteActivity(intent, node)
        future.addListener({
            try {
                future.get()
                cont.resume(Unit)
            } catch (e: Exception) {
                cont.resumeWithException(e)
            }
        }, executor)
        cont.invokeOnCancellation { future.cancel(false) }
    }
}
