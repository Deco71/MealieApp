package com.decoapps.mealieapp.mobile.ui.setup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GppMaybe
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.decoapps.mealieapp.mobile.R
import com.decoapps.mealieapp.shared.api.tls.CertificateInfo
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.time.Instant
import kotlin.time.toJavaInstant

/** Asks whether to trust a certificate Android does not trust (self-signed server). Stateless. */
@Composable
fun CertificateDialog(
    certificate: CertificateInfo,
    onTrust: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.GppMaybe, contentDescription = null) },
        title = { Text(stringResource(R.string.certificate_title)) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(R.string.certificate_text))
                Field(R.string.certificate_issued_to, certificate.subject.commonName())
                Field(
                    R.string.certificate_issued_by,
                    if (certificate.selfSigned) stringResource(R.string.certificate_self_signed)
                    else certificate.issuer.commonName(),
                )
                Field(
                    R.string.certificate_valid,
                    "${certificate.validFrom.dateText()} – ${certificate.validUntil.dateText()}",
                )
                Column {
                    Text(stringResource(R.string.certificate_fingerprint), style = MaterialTheme.typography.labelMedium)
                    SelectionContainer {
                        Text(
                            certificate.sha256.split(':').chunked(8).joinToString("\n") { it.joinToString(":") },
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                Text(
                    stringResource(R.string.certificate_compare),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { TextButton(onClick = onTrust) { Text(stringResource(R.string.certificate_trust)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun Field(label: Int, value: String) {
    Column {
        Text(stringResource(label), style = MaterialTheme.typography.labelMedium)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

/** "mealie.home" from "CN=mealie.home,O=Home"; the whole name when there is no CN. */
private fun String.commonName(): String =
    split(',').map { it.trim() }.firstOrNull { it.startsWith("CN=", ignoreCase = true) }?.substring(3) ?: this

private fun Instant.dateText(): String =
    DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).format(toJavaInstant().atZone(ZoneId.systemDefault()))
