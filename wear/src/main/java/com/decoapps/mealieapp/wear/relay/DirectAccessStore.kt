package com.decoapps.mealieapp.wear.relay

import android.content.Context
import android.util.Base64
import androidx.core.content.edit
import com.decoapps.mealieapp.shared.relay.DirectAccess
import com.decoapps.mealieapp.shared.security.Sealed
import com.decoapps.mealieapp.shared.security.SecretCipher
import com.decoapps.mealieapp.shared.security.TokenCipher

/** Hybrid mode: the server's address and the token, encrypted, on the watch. Empty while it is off. */
class DirectAccessStore(context: Context, private val cipher: SecretCipher = TokenCipher) {

    private val prefs = context.getSharedPreferences("direct_access", Context.MODE_PRIVATE)

    /** The consent [load] was given for. */
    val consent: String? get() = prefs.getString(CONSENT, null)

    /** Null when there is none, or the token can no longer be decrypted. */
    fun load(): DirectAccess? = runCatching {
        DirectAccess(
            serverUrl = prefs.getString(SERVER_URL, null) ?: return null,
            token = cipher.decrypt(Sealed(bytes(TOKEN_IV) ?: return null, bytes(TOKEN_DATA) ?: return null)),
            certificateSha256 = prefs.getString(CERTIFICATE, null),
        )
    }.getOrNull()

    fun save(consent: String, access: DirectAccess) {
        val token = cipher.encrypt(access.token)
        prefs.edit(commit = true) {
            putString(CONSENT, consent)
            putString(SERVER_URL, access.serverUrl)
            putString(TOKEN_IV, Base64.encodeToString(token.iv, Base64.NO_WRAP))
            putString(TOKEN_DATA, Base64.encodeToString(token.data, Base64.NO_WRAP))
            putString(CERTIFICATE, access.certificateSha256)
        }
    }

    fun clear() = prefs.edit(commit = true) { clear() }

    private fun bytes(key: String) = prefs.getString(key, null)?.let { Base64.decode(it, Base64.NO_WRAP) }

    private companion object {
        const val CONSENT = "consent"
        const val SERVER_URL = "server_url"
        const val TOKEN_IV = "token_iv"
        const val TOKEN_DATA = "token_data"
        const val CERTIFICATE = "certificate_sha256"
    }
}
