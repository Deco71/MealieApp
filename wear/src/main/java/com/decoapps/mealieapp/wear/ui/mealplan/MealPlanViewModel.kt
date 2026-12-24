package com.decoapps.mealieapp.wear.ui.mealplan

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.decoapps.mealieapp.shared.api.MealieApiException
import com.decoapps.mealieapp.shared.api.MealieClient
import com.decoapps.mealieapp.shared.api.MealieUnauthorizedException
import com.decoapps.mealieapp.shared.relay.RelayError
import com.decoapps.mealieapp.shared.relay.RelayException
import com.decoapps.mealieapp.wear.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.decoapps.mealieapp.shared.api.RecipesApi
import com.decoapps.mealieapp.shared.api.model.RecipeSummary

/**
 * Read-only meal plan for the watch. [plan] stays on screen while a refresh runs
 * or fails, so a flaky phone connection never blanks the list.
 */
data class MealPlanState(
    val today: LocalDate,
    val plan: WatchPlan? = null,
    val loading: Boolean = false,
    @StringRes val error: Int? = null,
)

class MealPlanViewModel(
    private val client: MealieClient,
    private val today: () -> LocalDate,
) : ViewModel() {

    private val _state = MutableStateFlow(MealPlanState(today()))
    val state: StateFlow<MealPlanState> = _state.asStateFlow()

    private var loadJob: Job? = null
    private var loadedAt: TimeMark? = null

    /**
     * The small size: the card shows it 40 dp wide, and every byte comes over Bluetooth.
     * Null without a photo; "v" changes with the photo, so a new one is not hidden by the cache.
     */
    fun imageUrl(recipe: RecipeSummary): String? =
        recipe.image?.let { client.recipes.imageUrl(recipe.id, RecipesApi.ImageSize.SMALL) + "?v=$it" }

    fun refresh() {
        loadJob?.cancel()
        val day = today()
        _state.update { it.copy(today = day, loading = true, error = null) }
        loadJob = viewModelScope.launch {
            try {
                // Off the main thread: parsing the answer there would freeze the list.
                val plan = withContext(Dispatchers.Default) {
                    buildWatchPlan(client.mealPlans.listAll(day, lastWatchDay(day)), day)
                }
                _state.update { it.copy(plan = plan, loading = false) }
                loadedAt = TimeSource.Monotonic.markNow()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(error = e.watchMessage(), loading = false) }
            }
            // Not in a finally: a load replaced by a newer one ends late, and must leave the flag alone.
        }
    }

    /** On resume: reload when never loaded, older than a few minutes, or the day changed. */
    fun refreshIfStale() {
        val mark = loadedAt
        if (mark == null || mark.elapsedNow() > STALE_AFTER || _state.value.today != today()) refresh()
    }

    private companion object {
        val STALE_AFTER = 5.minutes
    }
}

@StringRes
fun Throwable.watchMessage(): Int = when (this) {
    is RelayException -> when (error) {
        RelayError.NO_PHONE -> R.string.error_no_phone
        RelayError.PHONE_APP_MISSING -> R.string.error_phone_app_missing
        RelayError.NOT_SIGNED_IN -> R.string.error_not_signed_in
        RelayError.LOCAL_NETWORK_PERMISSION -> R.string.error_local_network
        RelayError.SERVER_UNREACHABLE -> R.string.error_server_unreachable
        RelayError.TIMEOUT -> R.string.error_timeout
        RelayError.TOO_LARGE -> R.string.error_too_large
        RelayError.VERSION_MISMATCH -> R.string.error_version
        RelayError.CERTIFICATE_CHANGED -> R.string.error_certificate_changed
        RelayError.NOT_ALLOWED, RelayError.UNKNOWN -> R.string.error_unknown
    }
    is MealieUnauthorizedException -> R.string.error_token
    is MealieApiException -> R.string.error_server
    else -> R.string.error_unknown
}
