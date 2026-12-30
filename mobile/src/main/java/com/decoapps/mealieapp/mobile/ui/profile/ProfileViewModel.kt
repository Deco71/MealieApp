package com.decoapps.mealieapp.mobile.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.decoapps.mealieapp.mobile.R
import com.decoapps.mealieapp.mobile.data.Account
import com.decoapps.mealieapp.mobile.data.ProfileForm
import com.decoapps.mealieapp.mobile.data.toForm
import com.decoapps.mealieapp.mobile.ui.common.UiMessage
import com.decoapps.mealieapp.mobile.ui.common.toUiMessage
import com.decoapps.mealieapp.shared.api.MealieApiException
import com.decoapps.mealieapp.shared.api.model.UserSelf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ProfileState(
    /** As saved on the server; null until it is read. */
    val user: UserSelf? = null,
    val form: ProfileForm = ProfileForm(),
    val busy: Boolean = false,
    val loadError: UiMessage? = null,
    val message: UiMessage? = null,
) {
    val changed get() = user != null && form != user.toForm()
    val canSave get() = changed && form.valid && !busy
}

/** The user's own page: picture, names and email. */
class ProfileViewModel(private val account: Account) : ViewModel() {
    private val _state = MutableStateFlow(ProfileState())
    val state: StateFlow<ProfileState> = _state.asStateFlow()

    init {
        account.user.value?.let(::show)
        load()
    }

    fun load() {
        _state.update { it.copy(loadError = null) }
        viewModelScope.launch {
            try {
                show(account.refresh())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loadError = e.toUiMessage()) }
            }
        }
    }

    fun edit(form: ProfileForm) = _state.update { it.copy(form = form) }

    fun save() {
        if (!_state.value.canSave) return
        val sent = _state.value.form
        work(R.string.profile_saved) {
            val user = account.save(sent)
            // As the server took it, unless more was typed meanwhile.
            _state.update { if (it.form == sent) it.copy(form = user.toForm()) else it }
            user
        }
    }

    /** Saved at once: unlike the names there is nothing to finish typing. */
    fun setPhoto(read: suspend () -> ByteArray) {
        if (!_state.value.busy) work(R.string.profile_photo_saved) {
            val jpeg = try {
                read()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                throw UnreadablePhoto()
            }
            account.setImage(jpeg)
        }
    }

    fun imageUrl(user: UserSelf) = account.imageUrl(user)

    fun messageShown() = _state.update { it.copy(message = null) }

    private fun work(done: Int, block: suspend () -> UserSelf) {
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            val message = try {
                show(block())
                UiMessage(done)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                when {
                    e is UnreadablePhoto -> UiMessage(R.string.photo_unreadable)
                    // Mealie says no more than "Failed to update user" when somebody else has that name or email.
                    done == R.string.profile_saved && (e as? MealieApiException)?.status == 400 -> UiMessage(R.string.profile_refused)
                    else -> e.toUiMessage()
                }
            }
            _state.update { it.copy(busy = false, message = message) }
        }
    }

    /** What is being typed stays; fields that nobody touched follow the server. */
    private fun show(user: UserSelf) = _state.update { it.copy(user = user, form = if (it.changed) it.form else user.toForm()) }
}

private class UnreadablePhoto : Exception()
