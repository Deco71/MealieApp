package com.decoapps.mealieapp.mobile.ui.setup

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.decoapps.mealieapp.mobile.R
import com.decoapps.mealieapp.mobile.theme.AppTheme
import com.decoapps.mealieapp.mobile.ui.common.ErrorMessage

@Composable
fun SetupScreen(viewModel: SetupViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // Android 17+: without this permission, servers on the local network or VPN time out.
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { viewModel.connect() }
    val connect = {
        val needsPermission = Build.VERSION.SDK_INT >= 37 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_LOCAL_NETWORK) !=
            PackageManager.PERMISSION_GRANTED
        if (needsPermission) permissionLauncher.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
        else viewModel.connect()
    }

    SetupContent(
        state = state,
        canConnect = viewModel.canConnect,
        onUrlChange = viewModel::onUrlChange,
        onTokenChange = viewModel::onTokenChange,
        onConnect = connect,
    )

    state.untrustedCertificate?.let { certificate ->
        CertificateDialog(certificate, onTrust = viewModel::trustCertificate, onDismiss = viewModel::dismissCertificate)
    }

    if (state.confirmInsecure) {
        AlertDialog(
            onDismissRequest = viewModel::dismissInsecure,
            icon = { Icon(Icons.Outlined.Warning, contentDescription = null) },
            title = { Text(stringResource(R.string.insecure_title)) },
            text = { Text(stringResource(R.string.insecure_text)) },
            confirmButton = {
                TextButton(onClick = viewModel::acceptInsecure) { Text(stringResource(R.string.insecure_accept)) }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissInsecure) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

/** Stateless: everything comes in as parameters, so it can be previewed and reused. */
@Composable
fun SetupContent(
    state: SetupState,
    canConnect: Boolean,
    onUrlChange: (String) -> Unit,
    onTokenChange: (String) -> Unit,
    onConnect: () -> Unit,
) {
    Scaffold { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Spacer(Modifier.height(32.dp))
            Text(stringResource(R.string.setup_title), style = MaterialTheme.typography.headlineMedium)
            Text(
                stringResource(R.string.setup_intro),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = state.url,
                onValueChange = onUrlChange,
                label = { Text(stringResource(R.string.server_url)) },
                placeholder = { Text("https://mealie.example.lan") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )
            // Secure field: hidden text, no copy, no keyboard learning.
            val tokenState = rememberTextFieldState(state.token)
            LaunchedEffect(tokenState) {
                snapshotFlow { tokenState.text.toString() }.collect(onTokenChange)
            }
            OutlinedSecureTextField(
                state = tokenState,
                label = { Text(stringResource(R.string.api_token)) },
                supportingText = { Text(stringResource(R.string.api_token_hint)) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                onKeyboardAction = { if (canConnect) onConnect() },
                modifier = Modifier.fillMaxWidth(),
            )
            state.error?.let { ErrorMessage(it) }
            Button(onClick = onConnect, enabled = canConnect, modifier = Modifier.fillMaxWidth()) {
                if (state.connecting) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Text(stringResource(R.string.connect))
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun SetupPreview() {
    AppTheme {
        SetupContent(SetupState(url = "mealie.lan"), canConnect = false, {}, {}, {})
    }
}
