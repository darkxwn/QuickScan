package com.quickscan.app.ui.components

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.quickscan.app.R
import com.quickscan.app.model.ScanContentType
import com.quickscan.app.model.ScanResult
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanResultBottomSheet(
    result: ScanResult,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    var copied by remember(result) { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1600)
            copied = false
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Header: Content type icon + title + barcode format badge
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(44.dp),
                ) {
                    Icon(
                        imageVector = contentTypeIcon(result.contentType),
                        contentDescription = null,
                        modifier = Modifier.padding(10.dp),
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = contentTypeTitle(result.contentType),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = result.formatLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Scanned payload card
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 240.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (result.wifiDetails != null) {
                        val wifi = result.wifiDetails
                        WifiFieldRow(
                            label = stringResource(R.string.wifi_network_label),
                            value = wifi.ssid,
                        )
                        WifiFieldRow(
                            label = stringResource(R.string.wifi_security_label),
                            value = wifi.securityLabel ?: stringResource(R.string.wifi_security_open),
                        )
                        if (!wifi.password.isNullOrEmpty()) {
                            WifiFieldRow(
                                label = stringResource(R.string.wifi_password_label),
                                value = wifi.password,
                            )
                        }
                    } else {
                        SelectionContainer {
                            Text(
                                text = result.displayValue,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }

            // Action buttons row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FilledTonalButton(
                    onClick = {
                        val textToCopy = result.wifiDetails?.password
                            ?.takeIf { it.isNotEmpty() }
                            ?: result.rawValue
                        clipboardManager.setText(AnnotatedString(textToCopy))
                        copied = true
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(
                            if (copied) R.string.action_copied else R.string.action_copy,
                        ),
                        maxLines = 1,
                    )
                }

                FilledTonalButton(
                    onClick = {
                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, result.rawValue)
                        }
                        val chooser = Intent.createChooser(
                            sendIntent,
                            context.getString(R.string.share_chooser_title),
                        )
                        context.startActivity(chooser)
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.action_share),
                        maxLines = 1,
                    )
                }
            }

            val actionUri = result.actionUri
            if (actionUri != null) {
                Button(
                    onClick = {
                        try {
                            val openIntent = Intent(Intent.ACTION_VIEW, Uri.parse(actionUri))
                            context.startActivity(openIntent)
                        } catch (_: ActivityNotFoundException) {
                            Toast.makeText(
                                context,
                                context.getString(R.string.no_app_to_open),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(text = stringResource(R.string.action_open))
                }
            }
        }
    }
}

@Composable
private fun WifiFieldRow(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SelectionContainer {
            Text(
                text = value,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

private fun contentTypeIcon(type: ScanContentType): ImageVector = when (type) {
    ScanContentType.URL -> Icons.Rounded.Link
    ScanContentType.WIFI -> Icons.Rounded.Wifi
    ScanContentType.EMAIL -> Icons.Rounded.Email
    ScanContentType.PHONE -> Icons.Rounded.Phone
    ScanContentType.SMS -> Icons.Rounded.Sms
    ScanContentType.GEO -> Icons.Rounded.LocationOn
    ScanContentType.CONTACT -> Icons.Rounded.Person
    ScanContentType.PRODUCT -> Icons.Rounded.QrCode2
    ScanContentType.TEXT -> Icons.Rounded.Description
}

@Composable
private fun contentTypeTitle(type: ScanContentType): String = when (type) {
    ScanContentType.URL -> stringResource(R.string.content_type_url)
    ScanContentType.WIFI -> stringResource(R.string.content_type_wifi)
    ScanContentType.EMAIL -> stringResource(R.string.content_type_email)
    ScanContentType.PHONE -> stringResource(R.string.content_type_phone)
    ScanContentType.SMS -> stringResource(R.string.content_type_sms)
    ScanContentType.GEO -> stringResource(R.string.content_type_geo)
    ScanContentType.CONTACT -> stringResource(R.string.content_type_contact)
    ScanContentType.PRODUCT -> stringResource(R.string.content_type_product)
    ScanContentType.TEXT -> stringResource(R.string.content_type_text)
}
