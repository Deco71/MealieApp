package com.decoapps.mealieapp.shared.relay

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * Watch -> phone relay over the Wearable Data Layer (MessageClient.sendRequest).
 *
 * The watch asks for a Mealie API path; the phone calls its own server with its
 * own token and network (VPN included) and sends back the raw answer. Only GET
 * requests are relayed. The one thing the watch may change, ticking an item of
 * a shopping list, has a message of its own ([CHECK_PATH]) that can do nothing
 * else.
 *
 * The request is small JSON. The response is binary so recipe images fit too:
 * version, status, error, content type, then the body, gzip-compressed unless
 * it is already compressed (images).
 */
object RelayProtocol {
    /** Message path; the version lets phone and watch notice a mismatch after an update. */
    const val PATH = "/mealie/relay/v1"

    /** Ticks or unticks a shopping list item: a [CheckItemRequest], answered like a relayed request (no body). */
    const val CHECK_PATH = "/mealie/relay/v1/check-item"

    /**
     * Asks for a [DirectAccess]. The body is the id of the user's consent
     * ([com.decoapps.mealieapp.shared.settings.WatchSettings.directAccess]): with any other the phone refuses.
     */
    const val ACCESS_PATH = "/mealie/relay/v1/direct-access"

    /** Capability the phone app declares (res/values/wear.xml), so the watch finds the right node. */
    const val PHONE_CAPABILITY = "mealie_relay_v1"

    /** Data Layer messages are kept well under their ~100 KB limit. */
    const val MAX_RESPONSE_BYTES = 90 * 1024

    private const val VERSION: Byte = 1
    private val json = Json { ignoreUnknownKeys = true }

    fun encodeRequest(request: RelayRequest): ByteArray = json.encodeToString(request).encodeToByteArray()

    fun decodeRequest(bytes: ByteArray): RelayRequest = json.decodeFromString(bytes.decodeToString())

    fun encodeCheckItem(request: CheckItemRequest): ByteArray = json.encodeToString(request).encodeToByteArray()

    fun decodeCheckItem(bytes: ByteArray): CheckItemRequest = json.decodeFromString(bytes.decodeToString())

    fun encodeAccess(access: DirectAccess): ByteArray = json.encodeToString(access).encodeToByteArray()

    fun decodeAccess(bytes: ByteArray): DirectAccess = json.decodeFromString(bytes.decodeToString())

    fun encodeResponse(response: RelayResponse): ByteArray {
        val compress = response.body.isNotEmpty() && !isCompressed(response.contentType)
        val body = if (compress) gzip(response.body) else response.body
        val out = ByteArrayOutputStream(body.size + 64)
        DataOutputStream(out).use {
            it.writeByte(VERSION.toInt())
            it.writeInt(response.status)
            it.writeByte(response.error?.ordinal ?: -1)
            it.writeUTF(response.message.orEmpty().take(500))
            it.writeUTF(response.contentType.orEmpty())
            it.writeBoolean(compress)
            it.write(body)
        }
        return out.toByteArray()
    }

    fun decodeResponse(bytes: ByteArray): RelayResponse = DataInputStream(ByteArrayInputStream(bytes)).use {
        val version = it.readByte()
        if (version != VERSION) {
            return RelayResponse.failure(RelayError.VERSION_MISMATCH, "Relay version $version")
        }
        val status = it.readInt()
        val error = it.readByte().toInt().let { index -> RelayError.entries.getOrNull(index) }
        val message = it.readUTF().ifEmpty { null }
        val contentType = it.readUTF().ifEmpty { null }
        val compressed = it.readBoolean()
        val body = it.readBytes()
        RelayResponse(status, contentType, if (compressed) gunzip(body) else body, error, message)
    }

    private fun isCompressed(contentType: String?) =
        contentType != null && (contentType.startsWith("image/") || contentType.contains("zip"))

    private fun gzip(bytes: ByteArray): ByteArray =
        ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(bytes) } }.toByteArray()

    private fun gunzip(bytes: ByteArray): ByteArray = GZIPInputStream(ByteArrayInputStream(bytes)).use { it.readBytes() }
}

/** [path] is relative to the server, with query: e.g. "/api/households/mealplans?page=1". */
@Serializable
data class RelayRequest(val method: String, val path: String)

@Serializable
data class CheckItemRequest(val itemId: String, val checked: Boolean)

/** What the watch needs to call the server by itself. Given only in hybrid mode. */
@Serializable
class DirectAccess(val serverUrl: String, val token: String, val certificateSha256: String? = null)

/** Mealie's answer as the phone got it, or an [error] when the phone could not ask at all. */
class RelayResponse(
    val status: Int,
    val contentType: String?,
    val body: ByteArray,
    val error: RelayError? = null,
    val message: String? = null,
) {
    companion object {
        fun failure(error: RelayError, message: String? = null) = RelayResponse(0, null, ByteArray(0), error, message)
    }
}

/** Why a relayed request did not reach Mealie. New values go at the end (sent as ordinals). */
enum class RelayError {
    /** No phone is connected to the watch. */
    NO_PHONE,
    /** A phone is connected but the Mealie app is not installed on it. */
    PHONE_APP_MISSING,
    /** The phone app has no server configured. */
    NOT_SIGNED_IN,
    /** Android 17+: the phone app has no local network permission yet. */
    LOCAL_NETWORK_PERMISSION,
    /** The phone could not reach the Mealie server. */
    SERVER_UNREACHABLE,
    /** The request is not allowed (not a GET to Mealie's API). */
    NOT_ALLOWED,
    /** The answer is larger than a Data Layer message can carry. */
    TOO_LARGE,
    /** The phone did not answer in time. */
    TIMEOUT,
    /** Phone and watch apps speak different relay versions: one needs an update. */
    VERSION_MISMATCH,
    /** Anything else. */
    UNKNOWN,
    /** The server's certificate is not the one the user trusted on the phone. */
    CERTIFICATE_CHANGED,
}

class RelayException(val error: RelayError, message: String? = null) : Exception(message ?: error.name)
