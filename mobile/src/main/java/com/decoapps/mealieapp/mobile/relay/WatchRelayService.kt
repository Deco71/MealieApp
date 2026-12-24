package com.decoapps.mealieapp.mobile.relay

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.decoapps.mealieapp.mobile.MealieApplication
import com.decoapps.mealieapp.shared.api.tls.pinMismatch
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
 * Mealie's API on the configured server are relayed.
 */
class WatchRelayService : WearableListenerService() {

    override fun onRequest(nodeId: String, path: String, request: ByteArray): Task<ByteArray>? {
        if (path != RelayProtocol.PATH) return null
        // Wearable callbacks run on a background thread: blocking keeps the service
        // alive until the answer is ready.
        val response = runBlocking { handle(request) }
        val encoded = RelayProtocol.encodeResponse(response)
        val answer = if (encoded.size <= RelayProtocol.MAX_RESPONSE_BYTES) {
            encoded
        } else {
            Log.w(TAG, "Relay answer too large: ${encoded.size} bytes")
            RelayProtocol.encodeResponse(RelayResponse.failure(RelayError.TOO_LARGE, "${encoded.size} bytes"))
        }
        return Tasks.forResult(answer)
    }

    private suspend fun handle(bytes: ByteArray): RelayResponse {
        val request = try {
            RelayProtocol.decodeRequest(bytes)
        } catch (e: Exception) {
            return RelayResponse.failure(RelayError.UNKNOWN, "Bad relay request")
        }
        if (!request.isAllowed()) return RelayResponse.failure(RelayError.NOT_ALLOWED)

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
            val raw = withTimeout(SERVER_TIMEOUT_MS) { container.client(session).getRaw(request.path) }
            fitForWatch(RelayResponse(raw.status, raw.contentType, raw.body))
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
