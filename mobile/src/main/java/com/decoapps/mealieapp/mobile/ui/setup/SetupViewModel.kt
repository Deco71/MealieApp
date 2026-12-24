package com.decoapps.mealieapp.mobile.ui.setup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.decoapps.mealieapp.mobile.data.AppContainer
import com.decoapps.mealieapp.mobile.data.Session
import com.decoapps.mealieapp.mobile.ui.common.UiMessage
import com.decoapps.mealieapp.mobile.ui.common.toUiMessage
import com.decoapps.mealieapp.shared.api.MealieClient
import com.decoapps.mealieapp.shared.api.tls.CertificateInfo
import com.decoapps.mealieapp.shared.api.tls.fetchServerCertificate
import com.decoapps.mealieapp.shared.api.tls.isUntrustedCertificate
import com.decoapps.mealieapp.shared.api.tls.mealieEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SetupState(
    val url: String = "",
    val token: String = "",
    val connecting: Boolean = false,
    /** Plain http:// address: the user must accept the risk first. */
    val confirmInsecure: Boolean = false,
    /** HTTPS server with a certificate Android does not trust: the user may trust this one (TOFU). */
    val untrustedCertificate: CertificateInfo? = null,
    val error: UiMessage? = null,
)

class SetupViewModel(
    private val container: AppContainer,
    /** A parameter for the tests, which have no Android Keystore to encrypt the token with. */
    private val save: suspend (Session) -> Unit = container.sessionStore::save,
) : ViewModel() {

    private val _state = MutableStateFlow(SetupState())
    val state: StateFlow<SetupState> = _state

    private var insecureAccepted = false
    /** Fingerprint of the certificate the user trusted for the current address. */
    private var trustedCertificate: String? = null

    fun onUrlChange(url: String) {
        insecureAccepted = false
        trustedCertificate = null
        _state.update { it.copy(url = url, error = null) }
    }

    fun onTokenChange(token: String) = _state.update { it.copy(token = token, error = null) }

    val canConnect get() = _state.value.let { it.url.isNotBlank() && it.token.isNotBlank() && !it.connecting }

    fun localNetworkAsked() {
        container.localNetworkAsked = true
    }

    /** Checks the server and the token, then saves the session (which opens the app). */
    fun connect() {
        val url = MealieClient.normalizeBaseUrl(_state.value.url)
        if (url.startsWith("http://", ignoreCase = true) && !insecureAccepted) {
            _state.update { it.copy(confirmInsecure = true) }
            return
        }
        val token = _state.value.token.trim()
        _state.update { it.copy(connecting = true, error = null) }
        val certificate = trustedCertificate
        viewModelScope.launch {
            val client = MealieClient(url, { token }, mealieEngine(certificate))
            try {
                client.app.checkServer()
                client.users.self()
                save(Session(url, token, certificate))
                // This view model outlives the connection. After a disconnection the token must be
                // typed again and the certificate, which may have changed, approved again.
                trustedCertificate = null
                insecureAccepted = false
                _state.update { SetupState(url = it.url) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val untrusted = if (certificate == null && e.isUntrustedCertificate()) {
                    // Show the certificate so the user can decide; if it cannot be read, show the error.
                    runCatching { fetchServerCertificate(url) }.getOrNull()
                } else {
                    null
                }
                _state.update {
                    if (untrusted != null) it.copy(untrustedCertificate = untrusted) else it.copy(error = e.toUiMessage())
                }
            } finally {
                client.close()
                _state.update { it.copy(connecting = false) }
            }
        }
    }

    fun acceptInsecure() {
        insecureAccepted = true
        _state.update { it.copy(confirmInsecure = false) }
        connect()
    }

    fun dismissInsecure() = _state.update { it.copy(confirmInsecure = false) }

    /** Trusts exactly the certificate shown, for this address, and connects again. */
    fun trustCertificate() {
        val certificate = _state.value.untrustedCertificate ?: return
        trustedCertificate = certificate.sha256
        _state.update { it.copy(untrustedCertificate = null) }
        connect()
    }

    fun dismissCertificate() = _state.update { it.copy(untrustedCertificate = null) }
}
