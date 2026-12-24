package com.decoapps.mealieapp.mobile.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import com.decoapps.mealieapp.mobile.data.AppContainer
import com.decoapps.mealieapp.mobile.data.Session
import com.decoapps.mealieapp.mobile.ui.common.LocalNetworkGate
import com.decoapps.mealieapp.mobile.ui.common.missesLocalNetwork
import com.decoapps.mealieapp.mobile.ui.setup.SetupScreen
import com.decoapps.mealieapp.mobile.ui.setup.SetupViewModel
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.todayIn
import kotlin.time.Clock

/** Setup until a server is configured, then the app. */
@Composable
fun MealieRoot(container: AppContainer) {
    // Loading = the stored session has not been read yet.
    val session by produceState<SessionState>(SessionState.Loading, container) {
        container.sessionStore.session.collect { value = SessionState.Loaded(it) }
    }
    val scope = rememberCoroutineScope()

    when (val s = session) {
        SessionState.Loading -> Unit
        is SessionState.Loaded -> {
            val current = s.session
            if (current == null) {
                SetupScreen(viewModel { SetupViewModel(container) })
            } else {
                val client = container.client(current)
                val today = Clock.System.todayIn(TimeZoneContext.System.currentTimeZone())
                // Keyed by server, so switching server starts from a fresh state.
                key(current.serverUrl) {
                    // Setup asks for it, but it can be missing later: revoked, or the phone moved to Android 17.
                    val context = LocalContext.current
                    LocalNetworkGate(
                        ask = !container.localNetworkAsked && context.missesLocalNetwork(),
                        onAsked = { container.localNetworkAsked = true },
                    ) {
                        MainNavigation(client, container, today, onLogout = { scope.launch { container.sessionStore.clear() } })
                    }
                }
            }
        }
    }
}

private sealed interface SessionState {
    data object Loading : SessionState
    data class Loaded(val session: Session?) : SessionState
}
