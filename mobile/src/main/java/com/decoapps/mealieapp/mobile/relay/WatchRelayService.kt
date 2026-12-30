package com.decoapps.mealieapp.mobile.relay

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.decoapps.mealieapp.mobile.MealieApplication
import com.decoapps.mealieapp.shared.api.MealieApiException
import com.decoapps.mealieapp.shared.api.MealieClient
import com.decoapps.mealieapp.shared.api.tls.pinMismatch
import com.decoapps.mealieapp.shared.relay.DirectAccess
import com.decoapps.mealieapp.shared.relay.RelayError
import com.decoapps.mealieapp.shared.relay.RelayProtocol
import com.decoapps.mealieapp.shared.relay.RelayRequest
import com.decoapps.mealieapp.shared.relay.RelayResponse
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.WearableListenerService
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

/**
 * Answers the watch's relay requests (see RelayProtocol). Google Play Services
 * starts it on demand, so the phone app does not need to be open.
 *
 * Mealie is called with the phone's own server address, encrypted token and
 * network (VPN included). It is never an open proxy: only GET requests to
 * Mealie's API on the configured server are relayed, and the only change it
 * makes for the watch is ticking a shopping list item. The token leaves the phone
 * only in hybrid mode, for the watch the user turned it on for.
 */
class WatchRelayService : WearableListenerService() {

    override fun onRequest(nodeId: String, path: String, request: ByteArray): Task<ByteArray>? {
        // Wearable callbacks run on a background thread: blocking keeps the service
        // alive until the answer is ready.
        val response = when (path) {
            RelayProtocol.PATH -> runBlocking { read(request) }
            RelayProtocol.CHECK_PATH -> runBlocking { checkItem(request) }
            RelayProtocol.ACCESS_PATH -> runBlocking { directAccess(request) }
            else -> return null
        }
        val encoded = RelayProtocol.encodeResponse(response)
        val answer = if (encoded.size <= RelayProtocol.MAX_RESPONSE_BYTES) {
            encoded
        } else {
            Log.w(TAG, "Relay answer too large: ${encoded.size} bytes")
            RelayProtocol.encodeResponse(RelayResponse.failure(RelayError.TOO_LARGE, "${encoded.size} bytes"))
        }
        return Tasks.forResult(answer)
    }

    private suspend fun read(bytes: ByteArray): RelayResponse {
        val request = try {
            RelayProtocol.decodeRequest(bytes)
        } catch (e: Exception) {
            return RelayResponse.failure(RelayError.UNKNOWN, "Bad relay request")
        }
        if (!request.isAllowed()) return RelayResponse.failure(RelayError.NOT_ALLOWED)
        return withMealie { client ->
            val raw = client.getRaw(request.path)
            fitForWatch(RelayResponse(raw.status, raw.contentType, raw.body))
        }
    }

    private suspend fun checkItem(bytes: ByteArray): RelayResponse {
        val request = try {
            RelayProtocol.decodeCheckItem(bytes)
        } catch (e: Exception) {
            return RelayResponse.failure(RelayError.UNKNOWN, "Bad relay request")
        }
        // The id becomes part of the address: nothing but an id may pass.
        if (!ITEM_ID.matches(request.itemId)) return RelayResponse.failure(RelayError.NOT_ALLOWED)
        return withMealie { client ->
            try {
                client.shoppingLists.setChecked(request.itemId, request.checked)
                RelayResponse(200, null, ByteArray(0))
            } catch (e: MealieApiException) {
                RelayResponse(e.status, null, ByteArray(0), message = e.message)
            }
        }
    }

    /** Hybrid mode: what the watch needs to call the server itself, if the user said so and still does. */
    private suspend fun directAccess(consent: ByteArray): RelayResponse {
        val container = (application as MealieApplication).container
        val allowed = container.settingsStore.watch.first().directAccess
        if (allowed == null || allowed != consent.decodeToString()) return RelayResponse.failure(RelayError.NOT_ALLOWED)
        val session = container.sessionStore.session.first() ?: return RelayResponse.failure(RelayError.NOT_SIGNED_IN)
        val access = DirectAccess(session.serverUrl, session.token, session.certificateSha256)
        return RelayResponse(200, "application/json", RelayProtocol.encodeAccess(access))
    }

    /** Runs [ask] with the user's server, or says why it cannot. */
    private suspend fun withMealie(ask: suspend (MealieClient) -> RelayResponse): RelayResponse {
        val container = (application as MealieApplication).container
        val session = container.sessionStore.session.first()
            ?: return RelayResponse.failure(RelayError.NOT_SIGNED_IN)
        if (Build.VERSION.SDK_INT >= 37 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_LOCAL_NETWORK) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return RelayResponse.failure(RelayError.LOCAL_NETWORK_PERMISSION)
        }

        return try {
            // Shorter than the watch's own timeout, so the watch gets a real reason.
            withTimeout(SERVER_TIMEOUT_MS) { ask(container.client(session)) }
        } catch (e: TimeoutCancellationException) {
            RelayResponse.failure(RelayError.SERVER_UNREACHABLE, "Timeout")
        } catch (e: Exception) {
            if (e.pinMismatch() != null) return RelayResponse.failure(RelayError.CERTIFICATE_CHANGED)
            // Never log the URL or token: only the kind of failure.
            Log.w(TAG, "Relay request failed: ${e::class.simpleName}")
            RelayResponse.failure(RelayError.SERVER_UNREACHABLE, e::class.simpleName)
        }
    }

    /**
     * Images too large for one answer (photos in recipe steps, original recipe
     * images) are shrunk to watch size here, so the watch can load them one by one.
     */
    private fun fitForWatch(response: RelayResponse): RelayResponse {
        val isImage = response.contentType?.startsWith("image/") == true
        if (!isImage || response.body.size <= SHRINK_ABOVE_BYTES) return response
        val small = ImageShrinker.shrink(response.body, SHRINK_ABOVE_BYTES) ?: return response
        return RelayResponse(response.status, ImageShrinker.CONTENT_TYPE, small)
    }

    private companion object {
        const val TAG = "WatchRelay"
        const val SERVER_TIMEOUT_MS = 15_000L
        val ITEM_ID = Regex("[0-9a-fA-F-]{32,36}")

        /** Room left in an answer for its header. */
        const val SHRINK_ABOVE_BYTES = RelayProtocol.MAX_RESPONSE_BYTES - 2 * 1024
    }
}

/**
 * Only reads, and only below /api/ on the user's server. The address is resolved
 * later, by the network client, which also understands encoded dots and skips
 * control characters: so dots, slashes and backslashes may not come encoded, and
 * no control character may come at all.
 */
internal fun RelayRequest.isAllowed(): Boolean =
    method == "GET" &&
        path.startsWith("/api/") &&
        ".." !in path &&
        "://" !in path &&
        '\\' !in path &&
        path.none { it <= ' ' } &&
        !ENCODED_PATH_SIGN.containsMatchIn(path.substringBefore('?'))

/** "." "/" and "\\" in percent encoding. The watch never sends them so. */
private val ENCODED_PATH_SIGN = Regex("%(2e|2f|5c)", RegexOption.IGNORE_CASE)
