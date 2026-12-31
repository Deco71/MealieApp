package com.decoapps.mealieapp.mobile.ui.profile

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.decoapps.mealieapp.mobile.R
import com.decoapps.mealieapp.mobile.data.ProfileForm
import com.decoapps.mealieapp.mobile.ui.common.ErrorMessage
import com.decoapps.mealieapp.mobile.ui.recipe.readPhoto

@Composable
fun ProfileScreen(viewModel: ProfileViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val resources = LocalResources.current
    val context = LocalContext.current.applicationContext
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.setPhoto { readPhoto(context, uri) }
    }
    LaunchedEffect(state.message) {
        state.message?.let { message ->
            viewModel.messageShown()
            snackbar.showSnackbar(resources.getString(message.message) + (message.detail?.let { ": $it" } ?: ""))
        }
    }
    ProfileContent(
        state = state,
        imageUrl = state.user?.let(viewModel::imageUrl),
        snackbar = snackbar,
        onEdit = viewModel::edit,
        onPhoto = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        onSave = viewModel::save,
        onRetry = viewModel::load,
        onBack = onBack,
    )
}

/** Stateless: used by the screen and the tests. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileContent(
    state: ProfileState,
    imageUrl: String?,
    snackbar: SnackbarHostState,
    onEdit: (ProfileForm) -> Unit,
    onPhoto: () -> Unit,
    onSave: () -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.profile)) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back)) }
                },
                actions = { TextButton(onClick = onSave, enabled = state.canSave) { Text(stringResource(R.string.save)) } },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val user = state.user
            if (state.busy || (user == null && state.loadError == null)) LinearProgressIndicator(Modifier.fillMaxWidth())
            state.loadError?.let {
                ErrorMessage(it)
                TextButton(onClick = onRetry) { Text(stringResource(R.string.retry)) }
            }
            if (user != null) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Avatar(user, imageUrl, 120.dp, description = null)
                    TextButton(onClick = onPhoto, enabled = !state.busy) { Text(stringResource(R.string.profile_change_photo)) }
                }
                val form = state.form
                Field(R.string.profile_full_name, form.fullName, KeyboardType.Text, KeyboardCapitalization.Words) { onEdit(form.copy(fullName = it)) }
                Field(R.string.profile_username, form.username, KeyboardType.Ascii) { onEdit(form.copy(username = it)) }
                Field(R.string.profile_email, form.email, KeyboardType.Email, last = true) { onEdit(form.copy(email = it)) }
            }
        }
    }
}

@Composable
private fun Field(
    label: Int,
    value: String,
    keyboard: KeyboardType,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.None,
    last: Boolean = false,
    onChange: (String) -> Unit,
) = OutlinedTextField(
    value = value,
    onValueChange = onChange,
    label = { Text(stringResource(label)) },
    singleLine = true,
    keyboardOptions = KeyboardOptions(
        capitalization = capitalization,
        autoCorrectEnabled = false,
        keyboardType = keyboard,
        imeAction = if (last) ImeAction.Done else ImeAction.Next,
    ),
    modifier = Modifier.fillMaxWidth(),
)
