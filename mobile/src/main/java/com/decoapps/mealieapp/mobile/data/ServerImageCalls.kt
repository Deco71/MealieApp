package com.decoapps.mealieapp.mobile.data

import com.decoapps.mealieapp.shared.api.tls.trustCertificate
import okhttp3.Call
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Network calls for images. Those to the user's server trust the certificate the
 * user approved, like the API client; those to other sites (images in recipe
 * texts) only what Android trusts.
 *
 * [session] is asked at every call, so signing in elsewhere, or approving another
 * certificate, counts from the next image on. No token is sent: Mealie serves
 * images without one.
 */
class ServerImageCalls(private val session: () -> Session?) : Call.Factory {

    private val plain = OkHttpClient()
    private var pinned: Pair<String, OkHttpClient>? = null

    override fun newCall(request: Request): Call = clientFor(request.url).newCall(request)

    @Synchronized
    private fun clientFor(url: HttpUrl): OkHttpClient {
        val session = session() ?: return plain
        val pin = session.certificateSha256 ?: return plain
        val server = session.serverUrl.toHttpUrlOrNull() ?: return plain
        if (url.host != server.host || url.port != server.port) return plain
        pinned?.let { (sha256, client) -> if (sha256 == pin) return client }
        // Its own connection pool: a connection made under another certificate must not be reused.
        return OkHttpClient.Builder().trustCertificate(pin).build().also { pinned = pin to it }
    }
}
