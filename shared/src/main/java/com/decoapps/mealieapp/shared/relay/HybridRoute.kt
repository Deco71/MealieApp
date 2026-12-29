package com.decoapps.mealieapp.shared.relay

import com.decoapps.mealieapp.shared.api.MealieApiException
import io.ktor.client.network.sockets.ConnectTimeoutException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.UnknownHostException
import javax.net.ssl.SSLHandshakeException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * The phone's relay, and the direct route whenever that works.
 *
 * Reads go out on both when the direct route is due for a check. If it answers,
 * everything goes there until its first failure; that request is then repeated
 * through the phone, so the user sees no error. The next check comes with a
 * request at least [RECHECK_AFTER] later, or after [recheck]: never by itself.
 * If the phone is out of reach, reads try the direct route anyway.
 *
 * Changes never go out on both. See "Policy" and "Writes" in docs/ARCHITECTURE.md.
 *
 * [direct] is null while hybrid mode is off. [sinceBoot] must go on while the
 * watch sleeps. [scope] finishes a check when the phone was faster.
 */
class HybridRoute(
    private val relay: WatchRoute,
    private val direct: suspend () -> WatchRoute?,
    private val scope: CoroutineScope,
    private val sinceBoot: () -> Duration,
) : WatchRoute {

    /** The direct route while it is the one in use. */
    private var active: WatchRoute? = null
    private var checkedAt: Duration? = null

    /** The watch's network, or the server, changed: check at the next request. */
    @Synchronized
    fun recheck() {
        active = null
        checkedAt = null
    }

    override suspend fun send(request: RelayRequest): RelayResponse {
        val direct = direct() ?: return relay.send(request)
        return when (next(direct)) {
            Next.RELAY -> {
                val answer = attempt { relay.send(request) }
                if (answer.response != null) return answer.get()
                // Without the phone there is nothing to lose: do not wait for the next check.
                best(attempt { direct.send(request) }.also { if (it.isGood) works(direct) }, answer).get()
            }
            Next.CHECK -> onBoth(direct, request)
            Next.DIRECT -> {
                val answer = attempt { direct.send(request) }
                if (answer.isGood) return answer.get()
                val second = attempt { relay.send(request) }
                // The same refusal on both, such as a deleted recipe, or no phone to compare with: not the route's fault.
                val sameAnswer = second.response == null || second.response.status == answer.response?.status
                if (answer.response == null || !sameAnswer) failed(direct)
                best(answer, second).get()
            }
        }
    }

    private suspend fun onBoth(direct: WatchRoute, request: RelayRequest): RelayResponse {
        // Not a child of the request: it also has to say which route to use from now on.
        val viaDirect = scope.async { attempt { direct.send(request) }.also { if (it.isGood) works(direct) } }
        return coroutineScope {
            val viaPhone = async { attempt { relay.send(request) } }
            val first = select {
                viaDirect.onAwait { it }
                viaPhone.onAwait { it }
            }
            if (first.isGood) {
                viaPhone.cancel()
                return@coroutineScope first.get()
            }
            best(viaDirect.await(), viaPhone.await()).get()
        }
    }

    override suspend fun checkItem(itemId: String, checked: Boolean) {
        val direct = direct() ?: return relay.checkItem(itemId, checked)
        val useDirect = when (next(direct)) {
            Next.RELAY -> false
            Next.DIRECT -> true
            // A harmless read tells whether the route and the token work.
            Next.CHECK -> withTimeoutOrNull(PROBE_TIMEOUT) { attempt { direct.send(PROBE) } }?.isGood == true && works(direct)
        }
        if (!useDirect) return relay.checkItem(itemId, checked)
        try {
            direct.checkItem(itemId, checked)
        } catch (e: Exception) {
            currentCoroutineContext().ensureActive()
            failed(direct)
            // It may have worked, with only the answer lost: look before doing it again.
            if (e.mayHaveArrived() && isChecked(itemId) == checked) return
            relay.checkItem(itemId, checked)
        }
    }

    /** As the server has it now, asked through the phone. Null if the answer does not say. */
    private suspend fun isChecked(itemId: String): Boolean? {
        val item = relay.send(RelayRequest("GET", "/api/households/shopping/items/$itemId"))
        item.error?.let { throw RelayException(it, item.message) }
        return runCatching {
            Json.parseToJsonElement(item.body.decodeToString()).jsonObject["checked"]?.jsonPrimitive?.booleanOrNull
        }.getOrNull()
    }

    private enum class Next { RELAY, DIRECT, CHECK }

    /** Only one request gets [Next.CHECK]; those that come meanwhile go through the phone. */
    @Synchronized
    private fun next(direct: WatchRoute): Next {
        if (active === direct) return Next.DIRECT
        val now = sinceBoot()
        if (checkedAt?.let { now - it < RECHECK_AFTER } == true) return Next.RELAY
        checkedAt = now
        return Next.CHECK
    }

    @Synchronized
    private fun works(direct: WatchRoute): Boolean {
        active = direct
        return true
    }

    @Synchronized
    private fun failed(direct: WatchRoute) {
        if (active !== direct) return
        active = null
        checkedAt = sinceBoot()
    }

    /** What one route gave: an answer of the server, or why there is none. */
    private class Outcome(private val result: Result<RelayResponse>) {
        /** Null when the server was not reached. */
        val response: RelayResponse? = result.getOrNull()?.takeIf { it.error == null }

        /**
         * Only a success counts. Anything else may come from something in between:
         * the login page of a hotel's Wi-Fi, or a proxy that lets only the VPN in.
         */
        val isGood = response != null && response.status in 200..299 && response.contentType?.startsWith("text/html") != true

        fun get(): RelayResponse = result.getOrThrow()
    }

    private suspend fun attempt(send: suspend () -> RelayResponse): Outcome = try {
        Outcome(Result.success(send()))
    } catch (e: Exception) {
        // A route closed meanwhile also ends in a CancellationException: that is only a failure.
        currentCoroutineContext().ensureActive()
        Outcome(Result.failure(e))
    }

    /** The phone's word counts more, unless it did not reach the server and the watch did. */
    private fun best(viaDirect: Outcome, viaPhone: Outcome) = when {
        viaDirect.isGood -> viaDirect
        viaPhone.response == null && viaDirect.response != null -> viaDirect
        else -> viaPhone
    }

    private fun Exception.mayHaveArrived() = when (this) {
        is MealieApiException -> status >= 500
        is ConnectTimeoutException, is ConnectException, is NoRouteToHostException, is UnknownHostException, is SSLHandshakeException -> false
        else -> true
    }

    companion object {
        val RECHECK_AFTER = 60.seconds
        private val PROBE_TIMEOUT = 3.seconds
        private val PROBE = RelayRequest("GET", "/api/users/self")
    }
}
