package com.decoapps.mealieapp.mobile.data

import android.content.Context
import android.util.Base64
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.decoapps.mealieapp.shared.security.Sealed
import com.decoapps.mealieapp.shared.security.TokenCipher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * The server the app is connected to. [certificateSha256] is the fingerprint of a
 * certificate the user chose to trust (self-signed server), or null.
 */
data class Session(val serverUrl: String, val token: String, val certificateSha256: String? = null)

private val Context.sessionDataStore by preferencesDataStore(name = "session")

/** Keeps the server URL and the (encrypted) API token. */
class SessionStore(private val context: Context) {

    /** The current session, or null when the app is not set up (or the token can no longer be decrypted). */
    val session: Flow<Session?> = context.sessionDataStore.data.map { prefs ->
        val url = prefs[SERVER_URL] ?: return@map null
        val iv = prefs[TOKEN_IV] ?: return@map null
        val data = prefs[TOKEN_DATA] ?: return@map null
        runCatching {
            Session(url, TokenCipher.decrypt(Sealed(iv.decode(), data.decode())), prefs[CERTIFICATE])
        }.getOrNull()
    }

    suspend fun save(session: Session) {
        val sealed = TokenCipher.encrypt(session.token)
        context.sessionDataStore.edit { prefs ->
            prefs[SERVER_URL] = session.serverUrl
            prefs[TOKEN_IV] = sealed.iv.encode()
            prefs[TOKEN_DATA] = sealed.data.encode()
            // Not a secret: a public certificate's fingerprint.
            if (session.certificateSha256 != null) prefs[CERTIFICATE] = session.certificateSha256 else prefs.remove(CERTIFICATE)
        }
    }

    suspend fun clear() {
        context.sessionDataStore.edit { it.clear() }
    }

    private fun ByteArray.encode() = Base64.encodeToString(this, Base64.NO_WRAP)
    private fun String.decode() = Base64.decode(this, Base64.NO_WRAP)

    private companion object {
        val SERVER_URL = stringPreferencesKey("server_url")
        val TOKEN_IV = stringPreferencesKey("token_iv")
        val TOKEN_DATA = stringPreferencesKey("token_data")
        val CERTIFICATE = stringPreferencesKey("certificate_sha256")
    }
}
