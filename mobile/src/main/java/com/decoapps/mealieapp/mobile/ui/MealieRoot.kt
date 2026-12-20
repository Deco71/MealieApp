package com.decoapps.mealieapp.mobile.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.decoapps.mealieapp.mobile.data.AppContainer
import com.decoapps.mealieapp.mobile.data.Session
import com.decoapps.mealieapp.mobile.ui.mealplan.MealPlannerScreen
import com.decoapps.mealieapp.mobile.ui.mealplan.MealPlannerViewModel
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
                MealPlannerScreen(
                    // Keyed by server, so switching server starts from a fresh state.
                    viewModel = viewModel(key = current.serverUrl) { MealPlannerViewModel(client, today) },
                    onLogout = { scope.launch { container.sessionStore.clear() } },
                )
            }
        }
    }
}

private sealed interface SessionState {
    data object Loading : SessionState
    data class Loaded(val session: Session?) : SessionState
}
