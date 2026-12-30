package com.decoapps.mealieapp.mobile.ui.recipe

import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.decoapps.mealieapp.mobile.R
import com.decoapps.mealieapp.mobile.ui.common.ErrorMessage
import com.decoapps.mealieapp.mobile.ui.common.UiMessage
import com.decoapps.mealieapp.mobile.ui.mealplan.dayTitle
import com.decoapps.mealieapp.mobile.ui.mealplan.toEpochMillis
import com.decoapps.mealieapp.mobile.ui.mealplan.toLocalDate
import kotlinx.datetime.LocalDate

/** "I cooked it": when, how it went and a photo. Nothing is on the server until it is saved. */
data class MadeForm(
    val today: LocalDate,
    val date: LocalDate = today,
    val comment: String = "",
    /** A JPEG. */
    val photo: ByteArray? = null,
    val readingPhoto: Boolean = false,
    val saving: Boolean = false,
    val error: UiMessage? = null,
    /** Already on the server, but something after it failed: saving again goes on from there. */
    val eventId: String? = null,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MadeSheet(
    form: MadeForm,
    onChange: ((MadeForm) -> MadeForm) -> Unit,
    onPhoto: (read: suspend () -> ByteArray) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    fun use(uri: Uri) = onPhoto { readPhoto(context.applicationContext, uri) }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let(::use) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken -> if (taken) use(cameraUri(context)) }
    val hasCamera = remember { context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        MadeContent(
            form = form,
            onChange = onChange,
            onGallery = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            // Failing here means that no camera app is installed.
            onCamera = if (hasCamera) ({ val _ = runCatching { camera.launch(cameraUri(context)) } }) else null,
            onSave = onSave,
            onDismiss = onDismiss,
        )
    }
}

/** The sheet's content, without the sheet (for tests). The buttons stay in sight above the keyboard. */
@Composable
internal fun MadeContent(
    form: MadeForm,
    onChange: ((MadeForm) -> MadeForm) -> Unit,
    onGallery: () -> Unit,
    onCamera: (() -> Unit)?,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    // Once the event exists, only the photo can still change.
    val open = !form.saving && form.eventId == null
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(stringResource(R.string.made_title), style = MaterialTheme.typography.titleLarge)
            form.error?.let { ErrorMessage(it) }
            DateChip(form, enabled = open) { date -> onChange { it.copy(date = date) } }
            OutlinedTextField(
                value = form.comment,
                onValueChange = { text -> onChange { it.copy(comment = text) } },
                label = { Text(stringResource(R.string.made_comment)) },
                placeholder = { Text(stringResource(R.string.made_comment_hint)) },
                enabled = open,
                minLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )
            if (form.readingPhoto) LinearProgressIndicator(Modifier.fillMaxWidth())
            form.photo?.let { photo ->
                AsyncImage(
                    model = photo,
                    contentDescription = stringResource(R.string.made_photo),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(16.dp)),
                )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val enabled = !form.saving && !form.readingPhoto
                onCamera?.let { PhotoChip(Icons.Outlined.PhotoCamera, R.string.take_photo, enabled, it) }
                PhotoChip(Icons.Outlined.PhotoLibrary, R.string.choose_photo, enabled, onGallery)
                if (form.photo != null) PhotoChip(Icons.Outlined.Delete, R.string.remove_photo, enabled) { onChange { it.copy(photo = null) } }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onDismiss, enabled = !form.saving) { Text(stringResource(R.string.cancel)) }
            Button(onClick = onSave, enabled = !form.saving && !form.readingPhoto) {
                if (form.saving) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text(stringResource(R.string.save))
            }
        }
    }
}

@Composable
private fun PhotoChip(icon: ImageVector, label: Int, enabled: Boolean, onClick: () -> Unit) = AssistChip(
    onClick = onClick,
    enabled = enabled,
    label = { Text(stringResource(label)) },
    leadingIcon = { Icon(icon, null, Modifier.size(AssistChipDefaults.IconSize)) },
)

/** Today unless changed; days to come cannot be chosen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateChip(form: MadeForm, enabled: Boolean, onDate: (LocalDate) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    AssistChip(
        onClick = { picking = true },
        enabled = enabled,
        label = { Text(form.date.dayTitle()) },
        leadingIcon = { Icon(Icons.Outlined.CalendarMonth, null, Modifier.size(AssistChipDefaults.IconSize)) },
    )
    if (!picking) return
    val picker = rememberDatePickerState(
        initialSelectedDateMillis = form.date.toEpochMillis(),
        selectableDates = remember(form.today) {
            object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= form.today.toEpochMillis()
                override fun isSelectableYear(year: Int) = year <= form.today.year
            }
        },
    )
    DatePickerDialog(
        onDismissRequest = { picking = false },
        confirmButton = {
            TextButton(onClick = { picking = false; picker.selectedDateMillis?.let { onDate(it.toLocalDate()) } }) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = { TextButton(onClick = { picking = false }) { Text(stringResource(R.string.cancel)) } },
    ) { DatePicker(picker) }
}
