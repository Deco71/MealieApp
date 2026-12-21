package com.decoapps.mealieapp.shared.relay

import io.ktor.client.engine.HttpClientEngineBase
import io.ktor.client.engine.HttpClientEngineCapability
import io.ktor.client.engine.HttpClientEngineConfig
import io.ktor.client.engine.callContext
import io.ktor.client.plugins.HttpTimeoutCapability
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpProtocolVersion
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.InternalAPI
import io.ktor.util.date.GMTDate
import io.ktor.utils.io.ByteReadChannel

/**
 * Ktor engine that sends each request through [send] (the watch -> phone relay)
 * instead of the network. With it the watch uses the same MealieClient as the
 * phone, and Coil loads recipe images through the phone too.
 *
 * Only the path and query are sent: the phone adds its own server address and
 * token. Anything but GET fails, because the watch app is read-only.
 */
class RelayEngine(
    private val send: suspend (RelayRequest) -> RelayResponse,
) : HttpClientEngineBase("mealie-relay") {

    override val config = HttpClientEngineConfig()

    // The relay has its own timeout; declaring this keeps the client's HttpTimeout plugin happy.
    override val supportedCapabilities: Set<HttpClientEngineCapability<*>> = setOf(HttpTimeoutCapability)

    @InternalAPI
    override suspend fun execute(data: HttpRequestData): HttpResponseData {
        val callContext = callContext()
        if (data.method != HttpMethod.Get) {
            throw RelayException(RelayError.NOT_ALLOWED, "The watch is read-only: ${data.method.value} not relayed")
        }
        val response = send(RelayRequest("GET", data.url.encodedPathAndQuery))
        response.error?.let { throw RelayException(it, response.message) }

        val headers = response.contentType?.let { headersOf(HttpHeaders.ContentType, it) } ?: Headers.Empty
        return HttpResponseData(
            statusCode = HttpStatusCode.fromValue(response.status),
            requestTime = GMTDate(),
            headers = headers,
            version = HttpProtocolVersion.HTTP_1_1,
            body = ByteReadChannel(response.body),
            callContext = callContext,
        )
    }
}
