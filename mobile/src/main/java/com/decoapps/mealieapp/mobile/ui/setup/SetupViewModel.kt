package com.decoapps.mealieapp.mobile.ui.setup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.decoapps.mealieapp.mobile.data.AppContainer
import com.decoapps.mealieapp.mobile.data.Session
import com.decoapps.mealieapp.mobile.ui.common.UiMessage
import com.decoapps.mealieapp.mobile.ui.common.toUiMessage
import com.decoapps.mealieapp.shared.api.MealieClient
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
    val error: UiMessage? = null,
)

class SetupViewModel(private val container: AppContainer) : ViewModel() {

    private val _state = MutableStateFlow(SetupState())
    val state: StateFlow<SetupState> = _state

    private var insecureAccepted = false

    fun onUrlChange(url: String) {
        insecureAccepted = false
        _state.update { it.copy(url = url, error = null) }
    }

    fun onTokenChange(token: String) = _state.update { it.copy(token = token, error = null) }

    val canConnect get() = _state.value.let { it.url.isNotBlank() && it.token.isNotBlank() && !it.connecting }

    /** Checks the server and the token, then saves the session (which opens the app). */
    fun connect() {
        val url = MealieClient.normalizeBaseUrl(_state.value.url)
        if (url.startsWith("http://", ignoreCase = true) && !insecureAccepted) {
            _state.update { it.copy(confirmInsecure = true) }
            return
        }
        val token = _state.value.token.trim()
        _state.update { it.copy(connecting = true, error = null) }
        viewModelScope.launch {
            val client = MealieClient(url, { token })
            try {
                client.app.checkServer()
                client.users.self()
                container.sessionStore.save(Session(url, token))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(error = e.toUiMessage()) }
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
}
