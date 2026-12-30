package com.decoapps.mealieapp.mobile.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.SubcomposeAsyncImage
import com.decoapps.mealieapp.mobile.R
import com.decoapps.mealieapp.shared.api.model.UserSelf
import kotlinx.coroutines.CancellationException

/**
 * The user's picture at the top of each tab. Its menu is only for the user and the app as a whole:
 * what a tab can do stays in the tab.
 */
@Composable
fun AccountMenu(
    user: UserSelf?,
    imageUrl: String?,
    onProfile: () -> Unit,
    onSettings: (() -> Unit)?,
    onAbout: () -> Unit,
    onLogout: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    @Composable
    fun Item(text: Int, icon: ImageVector, onClick: () -> Unit) = DropdownMenuItem(
        text = { Text(stringResource(text)) },
        leadingIcon = { Icon(icon, null) },
        onClick = { open = false; onClick() },
    )
    // A label of its own: the button only shows a face, or a letter.
    val label = stringResource(R.string.account_menu)
    Box {
        IconButton(onClick = { open = true }) { Avatar(user, imageUrl, 32.dp, label) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (user != null) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(user.displayName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    user.email?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                HorizontalDivider()
            }
            Item(R.string.profile, Icons.Outlined.Person, onProfile)
            if (onSettings != null) Item(R.string.settings, Icons.Outlined.Settings, onSettings)
            Item(R.string.about, Icons.Outlined.Info, onAbout)
            HorizontalDivider()
            Item(R.string.logout, Icons.AutoMirrored.Outlined.Logout, onLogout)
        }
    }
}

val UserSelf.displayName get() = fullName?.ifBlank { null } ?: username.orEmpty()

/** A round picture; the first letter of the name while there is none, and a plain figure while the user is not known. */
@Composable
fun Avatar(user: UserSelf?, imageUrl: String?, size: Dp, description: String?, modifier: Modifier = Modifier) {
    if (user == null) {
        Icon(Icons.Outlined.AccountCircle, description, modifier.size(size))
        return
    }
    val letter = @Composable {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
            Text(user.displayName.take(1).uppercase(), color = MaterialTheme.colorScheme.onPrimaryContainer, fontSize = (size.value * 0.45f).sp)
        }
    }
    SubcomposeAsyncImage(
        model = imageUrl,
        // Coil describes only the loaded picture, not the letter: it is said below for both.
        contentDescription = null,
        contentScale = ContentScale.Crop,
        loading = { letter() },
        error = { letter() },
        modifier = modifier
            .semantics { if (description != null) contentDescription = description }
            .size(size)
            .clip(CircleShape),
    )
}

/** Version of the app and of the server, and whose work it builds on. [serverVersion] may fail: it is left out then. */
@Composable
fun AboutDialog(serverUrl: String, serverVersion: suspend () -> String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }
    val mealie by produceState<String?>(null) {
        value = try {
            serverVersion()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.app_name)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.about_version, version))
                Column {
                    Text(stringResource(R.string.server_url), style = MaterialTheme.typography.labelMedium)
                    Text(serverUrl)
                    mealie?.let { Text(stringResource(R.string.about_mealie_version, it)) }
                }
                Text(stringResource(R.string.about_credits), style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
    )
}
