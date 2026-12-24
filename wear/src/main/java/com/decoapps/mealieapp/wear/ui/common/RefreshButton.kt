package com.decoapps.mealieapp.wear.ui.common

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.CompactButton
import androidx.wear.compose.material3.Icon
import com.decoapps.mealieapp.wear.R

/** Last line of a home page. Not an edge button: the page dots sit where that would be. */
@Composable
fun RefreshButton(onClick: () -> Unit, enabled: Boolean, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
        CompactButton(
            onClick = onClick,
            enabled = enabled,
            colors = ButtonDefaults.filledTonalButtonColors(),
            icon = { Icon(Icons.Outlined.Refresh, stringResource(R.string.refresh), Modifier.size(ButtonDefaults.SmallIconSize)) },
        )
    }
}
