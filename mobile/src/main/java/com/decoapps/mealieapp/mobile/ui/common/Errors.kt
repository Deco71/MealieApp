package com.decoapps.mealieapp.mobile.ui.common

import androidx.annotation.StringRes
import com.decoapps.mealieapp.mobile.R
import com.decoapps.mealieapp.shared.api.MealieApiException
import com.decoapps.mealieapp.shared.api.MealieNotFoundException
import com.decoapps.mealieapp.shared.api.MealieUnauthorizedException
import com.decoapps.mealieapp.shared.api.UnsupportedServerException
import com.decoapps.mealieapp.shared.api.tls.pinMismatch
import io.ktor.client.plugins.HttpRequestTimeoutException
import java.io.IOException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/** A message for the user (error or info): a string resource and, optionally, a detail such as the server's own text. */
data class UiMessage(@StringRes val message: Int, val detail: String? = null)

fun Throwable.toUiMessage(): UiMessage = pinMismatch()?.let { UiMessage(R.string.error_certificate_changed, it.actual) } ?: when (this) {
    is UnsupportedServerException -> UiMessage(R.string.error_unsupported_server, version)
    is MealieUnauthorizedException -> UiMessage(R.string.error_unauthorized)
    is MealieNotFoundException -> UiMessage(R.string.error_not_found, message)
    is MealieApiException -> UiMessage(R.string.error_server, message)
    is UnknownHostException -> UiMessage(R.string.error_unknown_host)
    is SSLException -> UiMessage(R.string.error_ssl, message)
    is HttpRequestTimeoutException -> UiMessage(R.string.error_timeout)
    // Ktor's ConnectTimeoutException and SocketTimeoutException are IOExceptions.
    is IOException -> if ("timeout" in (message ?: "").lowercase()) UiMessage(R.string.error_timeout)
        else UiMessage(R.string.error_network, message)
    else -> UiMessage(R.string.error_unexpected, message ?: this::class.simpleName)
}
