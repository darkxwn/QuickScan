package com.quickscan.app.ui.components

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.quickscan.app.R
import com.quickscan.app.model.ScanContentType
import com.quickscan.app.model.ScanResult
import com.quickscan.app.model.WifiDetails
import com.quickscan.app.scanner.BarcodeCardExporter
import com.quickscan.app.scanner.BarcodeGenerator
import com.quickscan.app.scanner.WifiConnector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanResultBottomSheet(
    result: ScanResult,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val clipboardManager = LocalClipboardManager.current
    val coroutineScope = rememberCoroutineScope()

    var copied by remember(result) { mutableStateOf(false) }
    var isSavingImage by remember(result) { mutableStateOf(false) }
    var imageSaved by remember(result) { mutableStateOf(false) }

    val typeLabel = contentTypeTitle(result.contentType)
    val isSquareCode = BarcodeGenerator.isSquareSymbology(result.symbology)
    val isWideOrLandscape =
        configuration.orientation == Configuration.ORIENTATION_LANDSCAPE ||
            configuration.screenWidthDp >= 600

    var codeBitmap by remember(result) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(result, isSquareCode) {
        codeBitmap = withContext(Dispatchers.Default) {
            BarcodeGenerator.generateBitmap(
                rawValue = result.rawValue,
                symbology = result.symbology,
                widthPx = if (isSquareCode) 480 else 720,
                heightPx = if (isSquareCode) 480 else 220,
            )
        }
    }

    fun triggerSaveImage() {
        if (isSavingImage) return
        coroutineScope.launch {
            isSavingImage = true
            val saveResult = BarcodeCardExporter.saveToGallery(
                context = context,
                result = result,
                typeLabel = typeLabel,
            )
            isSavingImage = false
            saveResult.onSuccess {
                imageSaved = true
                Toast.makeText(
                    context,
                    context.getString(R.string.image_saved_to_gallery),
                    Toast.LENGTH_SHORT,
                ).show()
            }.onFailure {
                Toast.makeText(
                    context,
                    context.getString(R.string.image_save_failed),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    val storagePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            triggerSaveImage()
        } else {
            Toast.makeText(
                context,
                context.getString(R.string.storage_permission_denied),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    val wifiAddLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { activityResult ->
        val wifi = result.wifiDetails ?: return@rememberLauncherForActivityResult
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && activityResult.resultCode == Activity.RESULT_OK) {
            val codes = activityResult.data?.getIntegerArrayListExtra(Settings.EXTRA_WIFI_NETWORK_RESULT_LIST)
            val firstCode = codes?.firstOrNull()
            when (firstCode) {
                Settings.ADD_WIFI_RESULT_SUCCESS -> {
                    Toast.makeText(
                        context,
                        context.getString(R.string.wifi_connect_success, wifi.ssid),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
                Settings.ADD_WIFI_RESULT_ALREADY_EXISTS -> {
                    Toast.makeText(
                        context,
                        context.getString(R.string.wifi_already_saved, wifi.ssid),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
                else -> WifiConnector.openWifiSettingsFallback(context, wifi)
            }
        }
    }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1600)
            copied = false
        }
    }

    LaunchedEffect(imageSaved) {
        if (imageSaved) {
            delay(1800)
            imageSaved = false
        }
    }

    fun copyPayload() {
        val textToCopy = result.wifiDetails?.password
            ?.takeIf { it.isNotEmpty() }
            ?: result.rawValue
        clipboardManager.setText(AnnotatedString(textToCopy))
        copied = true
    }

    fun shareResult() {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, result.rawValue)
        }
        val chooser = Intent.createChooser(
            sendIntent,
            context.getString(R.string.share_chooser_title),
        )
        context.startActivity(chooser)
    }

    fun saveImageWithPermissionCheck() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            val hasPerm = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE,
            ) == PackageManager.PERMISSION_GRANTED
            if (hasPerm) {
                triggerSaveImage()
            } else {
                storagePermissionLauncher.launch(
                    Manifest.permission.WRITE_EXTERNAL_STORAGE,
                )
            }
        } else {
            triggerSaveImage()
        }
    }

    fun connectToWifi(wifi: WifiDetails) {
        val addIntent = WifiConnector.buildAddNetworkIntent(wifi)
        if (addIntent != null) {
            try {
                wifiAddLauncher.launch(addIntent)
            } catch (_: ActivityNotFoundException) {
                WifiConnector.openWifiSettingsFallback(context, wifi)
            }
        } else {
            WifiConnector.openWifiSettingsFallback(context, wifi)
        }
    }

    fun openActionUri(uri: String) {
        try {
            val openIntent = Intent(Intent.ACTION_VIEW, Uri.parse(uri))
            context.startActivity(openIntent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(
                context,
                context.getString(R.string.no_app_to_open),
                Toast.LENGTH_SHORT,
            ).show()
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val previewBitmap = codeBitmap
            if (isWideOrLandscape && previewBitmap != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BarcodePreviewCard(
                        bitmap = previewBitmap,
                        contentDescription = result.formatLabel,
                        isSquareCode = isSquareCode,
                        compact = true,
                    )

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        SheetHeaderRow(
                            contentType = result.contentType,
                            typeLabel = typeLabel,
                            formatLabel = result.formatLabel,
                        )
                        PayloadCard(
                            result = result,
                            copied = copied,
                            onCopy = ::copyPayload,
                        )
                        BottomActionsRow(
                            result = result,
                            isSavingImage = isSavingImage,
                            imageSaved = imageSaved,
                            onConnectWifi = ::connectToWifi,
                            onOpenUri = ::openActionUri,
                            onShare = ::shareResult,
                            onSaveImage = ::saveImageWithPermissionCheck,
                        )
                    }
                }
            } else {
                SheetHeaderRow(
                    contentType = result.contentType,
                    typeLabel = typeLabel,
                    formatLabel = result.formatLabel,
                )

                if (previewBitmap != null) {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        BarcodePreviewCard(
                            bitmap = previewBitmap,
                            contentDescription = result.formatLabel,
                            isSquareCode = isSquareCode,
                            compact = false,
                        )
                    }
                }

                PayloadCard(
                    result = result,
                    copied = copied,
                    onCopy = ::copyPayload,
                )

                BottomActionsRow(
                    result = result,
                    isSavingImage = isSavingImage,
                    imageSaved = imageSaved,
                    onConnectWifi = ::connectToWifi,
                    onOpenUri = ::openActionUri,
                    onShare = ::shareResult,
                    onSaveImage = ::saveImageWithPermissionCheck,
                )
            }
        }
    }
}

@Composable
private fun SheetHeaderRow(
    contentType: ScanContentType,
    typeLabel: String,
    formatLabel: String,
) {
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
                imageVector = contentTypeIcon(contentType),
                contentDescription = null,
                modifier = Modifier.padding(10.dp),
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = typeLabel,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = formatLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun BarcodePreviewCard(
    bitmap: Bitmap,
    contentDescription: String,
    isSquareCode: Boolean,
    compact: Boolean,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color.White,
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
        ),
    ) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = when {
                isSquareCode && compact -> Modifier
                    .padding(12.dp)
                    .size(136.dp)
                isSquareCode -> Modifier
                    .padding(14.dp)
                    .size(156.dp)
                compact -> Modifier
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .width(200.dp)
                    .height(80.dp)
                else -> Modifier
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .fillMaxWidth()
                    .height(84.dp)
            },
        )
    }
}

@Composable
private fun PayloadCard(
    result: ScanResult,
    copied: Boolean,
    onCopy: () -> Unit,
) {
    val singleLineText = remember(result.displayValue) {
        result.displayValue.replace(Regex("\\s+"), " ").trim()
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, top = 10.dp, bottom = 10.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val wifi = result.wifiDetails
                if (wifi != null) {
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
                            text = singleLineText,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            IconButton(
                onClick = onCopy,
                colors = IconButtonDefaults.iconButtonColors(
                    contentColor = if (copied) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                ),
            ) {
                Icon(
                    imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                    contentDescription = stringResource(
                        if (copied) R.string.action_copied else R.string.action_copy,
                    ),
                )
            }
        }
    }
}

@Composable
private fun BottomActionsRow(
    result: ScanResult,
    isSavingImage: Boolean,
    imageSaved: Boolean,
    onConnectWifi: (WifiDetails) -> Unit,
    onOpenUri: (String) -> Unit,
    onShare: () -> Unit,
    onSaveImage: () -> Unit,
) {
    val wifi = result.wifiDetails
    val actionUri = result.actionUri

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (wifi != null) {
            Button(
                onClick = { onConnectWifi(wifi) },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Wifi,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.action_connect),
                    maxLines = 1,
                )
            }

            SecondaryIconActions(
                isSavingImage = isSavingImage,
                imageSaved = imageSaved,
                onShare = onShare,
                onSaveImage = onSaveImage,
            )
        } else if (actionUri != null) {
            Button(
                onClick = { onOpenUri(actionUri) },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.action_open),
                    maxLines = 1,
                )
            }

            SecondaryIconActions(
                isSavingImage = isSavingImage,
                imageSaved = imageSaved,
                onShare = onShare,
                onSaveImage = onSaveImage,
            )
        } else {
            FilledTonalButton(
                onClick = onShare,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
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

            FilledTonalButton(
                onClick = onSaveImage,
                enabled = !isSavingImage,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
            ) {
                if (isSavingImage) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                    )
                } else {
                    Icon(
                        imageVector = if (imageSaved) Icons.Rounded.Check else Icons.Rounded.Download,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(
                        if (imageSaved) R.string.action_saved_image else R.string.action_save_image,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun SecondaryIconActions(
    isSavingImage: Boolean,
    imageSaved: Boolean,
    onShare: () -> Unit,
    onSaveImage: () -> Unit,
) {
    FilledTonalIconButton(
        onClick = onShare,
        modifier = Modifier.size(48.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.Share,
            contentDescription = stringResource(R.string.action_share),
        )
    }

    FilledTonalIconButton(
        onClick = onSaveImage,
        enabled = !isSavingImage,
        modifier = Modifier.size(48.dp),
    ) {
        if (isSavingImage) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
            )
        } else {
            Icon(
                imageVector = if (imageSaved) Icons.Rounded.Check else Icons.Rounded.Download,
                contentDescription = stringResource(
                    if (imageSaved) R.string.action_saved_image else R.string.action_save_image,
                ),
            )
        }
    }
}

@Composable
private fun WifiFieldRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "$label:",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        SelectionContainer(modifier = Modifier.weight(1f)) {
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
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
