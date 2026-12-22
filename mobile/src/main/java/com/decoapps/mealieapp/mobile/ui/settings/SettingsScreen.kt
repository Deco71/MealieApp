package com.decoapps.mealieapp.mobile.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.decoapps.mealieapp.mobile.R
import com.decoapps.mealieapp.mobile.data.SettingsStore
import com.decoapps.mealieapp.shared.settings.WatchSettings
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(store: SettingsStore, onBack: () -> Unit) {
    val watch by store.watch.collectAsStateWithLifecycle(WatchSettings())
    val scope = rememberCoroutineScope()
    SettingsContent(watch, onBack, onWatchStepImages = { scope.launch { store.setWatchStepImages(it) } })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsContent(watch: WatchSettings, onBack: () -> Unit, onWatchStepImages: (Boolean) -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings)) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back)) }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
            Text(
                stringResource(R.string.settings_watch),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp),
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_watch_step_images)) },
                supportingContent = { Text(stringResource(R.string.settings_watch_step_images_detail)) },
                leadingContent = { Icon(Icons.Outlined.Image, null) },
                trailingContent = { Switch(checked = watch.stepImages, onCheckedChange = onWatchStepImages) },
                modifier = Modifier.clickable { onWatchStepImages(!watch.stepImages) },
            )
        }
    }
}
