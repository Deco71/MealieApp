package com.decoapps.mealieapp.mobile.ui.common

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import com.decoapps.mealieapp.mobile.R

// Android 17+ drops connections to the local network and to VPNs without the
// ACCESS_LOCAL_NETWORK permission. Nothing says so: they just time out.

/** Manifest.permission has it from API 37 only. */
private const val ACCESS_LOCAL_NETWORK = "android.permission.ACCESS_LOCAL_NETWORK"

/** The rule alone, apart from Android so it can be tested. */
fun missesLocalNetwork(sdk: Int, granted: Boolean): Boolean = sdk >= 37 && !granted

fun Context.missesLocalNetwork(): Boolean = missesLocalNetwork(
    sdk = Build.VERSION.SDK_INT,
    granted = Build.VERSION.SDK_INT >= 37 &&
        ContextCompat.checkSelfPermission(this, ACCESS_LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED,
)

/** Returns a function that asks for the permission; [onAnswer] runs whatever the answer. */
@Composable
fun rememberLocalNetworkRequest(onAnswer: () -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { onAnswer() }
    return remember(launcher) { { launcher.launch(ACCESS_LOCAL_NETWORK) } }
}

/**
 * Asks for the permission before showing [content], when [ask] is true at first.
 * The first requests would only time out while the question is open. The app
 * opens whatever the answer: a server on the internet does not need it.
 */
@Composable
fun LocalNetworkGate(ask: Boolean, onAsked: () -> Unit, content: @Composable () -> Unit) {
    var waiting by remember { mutableStateOf(ask) }
    val request = rememberLocalNetworkRequest { waiting = false }
    if (waiting) {
        LaunchedEffect(Unit) {
            onAsked()
            request()
        }
    } else {
        content()
    }
}

/** Errors that a missing permission can cause. */
fun UiMessage.mayBeLocalNetwork(): Boolean =
    message == R.string.error_timeout || message == R.string.error_network || message == R.string.error_unknown_host

/** Says what may be wrong and opens the app's settings: after a final "no" Android does not ask any more. */
@Composable
fun LocalNetworkHint() {
    val context = LocalContext.current
    Column {
        Text(
            stringResource(R.string.local_network_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
        )
        TextButton(
            onClick = {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                )
            },
        ) { Text(stringResource(R.string.local_network_settings), color = MaterialTheme.colorScheme.onErrorContainer) }
    }
}
