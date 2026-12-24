package com.quickscan.app.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.ImageAnalysis
import androidx.camera.mlkit.vision.MlKitAnalyzer
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.quickscan.app.R
import com.quickscan.app.model.ScanResult
import com.quickscan.app.scanner.BarcodeParser
import com.quickscan.app.scanner.GalleryBarcodeScanner
import com.quickscan.app.ui.components.CodeDotsOverlay
import com.quickscan.app.ui.components.PositionedCode
import com.quickscan.app.ui.components.ScanResultBottomSheet
import com.quickscan.app.ui.components.ScannerOverlay
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.Executors
import kotlin.math.min

private const val AIM_HOLD_DURATION_MS = 650L
private const val FLICKER_GRACE_MS = 180L

private data class FrozenSession(
    val bitmap: Bitmap?,
    val sourceWidth: Int,
    val sourceHeight: Int,
    val isFitScale: Boolean,
    val codes: List<ScanResult>,
)

@Composable
fun ScannerScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var hasCameraPermission by remember {
        mutableStateOf(context.hasCameraPermission())
    }
    var permissionRequestedOnce by remember { mutableStateOf(false) }

    // Flashlight is OFF by default.
    var isTorchEnabled by remember { mutableStateOf(false) }
    var hasFlashUnit by remember { mutableStateOf(false) }
    var isCameraInitialized by remember { mutableStateOf(false) }

    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }

    var isScanningImage by remember { mutableStateOf(false) }
    var isFreezingFrame by remember { mutableStateOf(false) }
    var frozenSession by remember { mutableStateOf<FrozenSession?>(null) }
    var liveDetectedBounds by remember { mutableStateOf<Rect?>(null) }
    var lockedResult by remember { mutableStateOf<ScanResult?>(null) }
    var activeResult by remember { mutableStateOf<ScanResult?>(null) }

    var stableSinceMs by remember { mutableStateOf(0L) }
    var lastSeenMs by remember { mutableStateOf(0L) }
    var stableCodeKeys by remember { mutableStateOf<Set<String>>(emptySet()) }

    fun resetAimingState() {
        stableSinceMs = 0L
        lastSeenMs = 0L
        stableCodeKeys = emptySet()
    }

    fun clearSession() {
        resetAimingState()
        isFreezingFrame = false
        frozenSession = null
        liveDetectedBounds = null
        lockedResult = null
        activeResult = null
    }

    fun presentFrozenSession(
        bitmap: Bitmap?,
        sourceWidth: Int,
        sourceHeight: Int,
        isFitScale: Boolean,
        codes: List<ScanResult>,
    ) {
        resetAimingState()
        isFreezingFrame = false
        isTorchEnabled = false
        frozenSession = FrozenSession(
            bitmap = bitmap,
            sourceWidth = sourceWidth,
            sourceHeight = sourceHeight,
            isFitScale = isFitScale,
            codes = codes,
        )
        if (codes.size == 1) {
            val single = codes.first()
            liveDetectedBounds = single.boundingBox?.let {
                mapSourceRectToContainer(
                    source = it,
                    sourceWidth = sourceWidth,
                    sourceHeight = sourceHeight,
                    containerSize = containerSize,
                    isFitScale = isFitScale,
                )
            }
            lockedResult = single
        } else {
            liveDetectedBounds = null
            lockedResult = null
            activeResult = null
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    val useFitForCurrentSession = remember(frozenSession, containerSize) {
        val session = frozenSession ?: return@remember false
        if (session.isFitScale) return@remember true
        if (
            session.sourceWidth > 0 &&
            session.sourceHeight > 0 &&
            containerSize.width > 0 &&
            containerSize.height > 0
        ) {
            (session.sourceWidth > session.sourceHeight) != (containerSize.width > containerSize.height)
        } else {
            false
        }
    }

    val positionedCodes = remember(frozenSession, containerSize, useFitForCurrentSession) {
        val session = frozenSession ?: return@remember emptyList()
        if (containerSize.width == 0 || containerSize.height == 0) return@remember emptyList()
        session.codes.mapIndexed { index, code ->
            val rawBounds = code.boundingBox ?: fallbackBox(
                sourceWidth = session.sourceWidth,
                sourceHeight = session.sourceHeight,
                index = index,
                total = session.codes.size,
            )
            PositionedCode(
                result = code,
                mappedBounds = mapSourceRectToContainer(
                    source = rawBounds,
                    sourceWidth = session.sourceWidth,
                    sourceHeight = session.sourceHeight,
                    containerSize = containerSize,
                    isFitScale = useFitForCurrentSession,
                ),
            )
        }
    }

    BackHandler(enabled = frozenSession != null && activeResult == null) {
        clearSession()
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasCameraPermission = granted
        permissionRequestedOnce = true
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        coroutineScope.launch {
            isScanningImage = true
            try {
                val output = GalleryBarcodeScanner.scanUri(context, uri)
                if (output != null) {
                    presentFrozenSession(
                        bitmap = output.bitmap,
                        sourceWidth = output.bitmap.width,
                        sourceHeight = output.bitmap.height,
                        isFitScale = true,
                        codes = output.codes,
                    )
                } else {
                    snackbarHostState.showSnackbar(
                        context.getString(R.string.no_barcode_found_in_image),
                    )
                }
            } catch (_: Exception) {
                snackbarHostState.showSnackbar(
                    context.getString(R.string.image_scan_failed),
                )
            } finally {
                isScanningImage = false
            }
        }
    }

    // Request permission on first launch & sync state if user returns from Settings.
    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    hasCameraPermission = context.hasCameraPermission()
                }
                Lifecycle.Event.ON_STOP -> {
                    isTorchEnabled = false
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Hold the snapped bounding frame briefly so the user sees the lock-in before the sheet opens.
    LaunchedEffect(lockedResult) {
        val pending = lockedResult ?: return@LaunchedEffect
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        delay(220)
        activeResult = pending
        lockedResult = null
    }

    val cameraController = remember(context) {
        LifecycleCameraController(context).apply {
            setEnabledUseCases(CameraController.IMAGE_ANALYSIS)
            isPinchToZoomEnabled = true
            isTapToFocusEnabled = true
            imageAnalysisBackpressureStrategy = ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST
        }
    }

    val analyzerExecutor = remember { Executors.newSingleThreadExecutor() }
    val barcodeScanner = remember {
        val options = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS)
            .build()
        BarcodeScanning.getClient(options)
    }

    DisposableEffect(hasCameraPermission, cameraController, lifecycleOwner) {
        if (hasCameraPermission) {
            val mainExecutor = ContextCompat.getMainExecutor(context)
            cameraController.setImageAnalysisAnalyzer(
                analyzerExecutor,
                MlKitAnalyzer(
                    listOf(barcodeScanner),
                    ImageAnalysis.COORDINATE_SYSTEM_VIEW_REFERENCED,
                    mainExecutor,
                ) { result ->
                    if (
                        frozenSession != null ||
                        activeResult != null ||
                        lockedResult != null ||
                        isScanningImage ||
                        isFreezingFrame
                    ) {
                        return@MlKitAnalyzer
                    }
                    val now = SystemClock.elapsedRealtime()
                    val barcodes = result?.getValue(barcodeScanner).orEmpty()
                    val parsedList = barcodes.mapNotNull { BarcodeParser.parse(it) }
                    if (parsedList.isEmpty()) {
                        if (lastSeenMs != 0L && now - lastSeenMs > FLICKER_GRACE_MS) {
                            resetAimingState()
                            liveDetectedBounds = null
                        }
                        return@MlKitAnalyzer
                    }

                    lastSeenMs = now
                    val currentKeys = parsedList.map { it.rawValue }.toSet()
                    if (currentKeys != stableCodeKeys) {
                        stableCodeKeys = currentKeys
                        stableSinceMs = now
                    }

                    val viewW = previewViewRef?.width?.takeIf { it > 0 } ?: containerSize.width
                    val viewH = previewViewRef?.height?.takeIf { it > 0 } ?: containerSize.height

                    // Track the closest code in real time while the user aims.
                    val closest = BarcodeParser.pickClosestBarcode(
                        barcodes = barcodes,
                        centerX = viewW / 2f,
                        centerY = viewH / 2f,
                    )
                    liveDetectedBounds = closest?.boundingBox?.let {
                        Rect(
                            left = it.left.toFloat(),
                            top = it.top.toFloat(),
                            right = it.right.toFloat(),
                            bottom = it.bottom.toFloat(),
                        )
                    }

                    if (stableSinceMs == 0L || now - stableSinceMs < AIM_HOLD_DURATION_MS) {
                        return@MlKitAnalyzer
                    }

                    // Stabilization window elapsed: freeze frame and detect all codes on the frozen snapshot.
                    resetAimingState()
                    isFreezingFrame = true
                    isTorchEnabled = false
                    val snapshot = previewViewRef?.bitmap

                    if (snapshot != null) {
                        coroutineScope.launch {
                            try {
                                val snapshotCodes = runCatching {
                                    GalleryBarcodeScanner.scanBitmap(snapshot)
                                }.getOrDefault(emptyList())

                                if (snapshotCodes.isNotEmpty()) {
                                    presentFrozenSession(
                                        bitmap = snapshot,
                                        sourceWidth = snapshot.width,
                                        sourceHeight = snapshot.height,
                                        isFitScale = false,
                                        codes = snapshotCodes,
                                    )
                                } else {
                                    presentFrozenSession(
                                        bitmap = snapshot,
                                        sourceWidth = viewW,
                                        sourceHeight = viewH,
                                        isFitScale = false,
                                        codes = parsedList,
                                    )
                                }
                            } finally {
                                isFreezingFrame = false
                            }
                        }
                    } else {
                        presentFrozenSession(
                            bitmap = null,
                            sourceWidth = viewW,
                            sourceHeight = viewH,
                            isFitScale = false,
                            codes = parsedList,
                        )
                    }
                },
            )
            cameraController.bindToLifecycle(lifecycleOwner)
            cameraController.initializationFuture.addListener(
                {
                    isCameraInitialized = true
                    hasFlashUnit = cameraController.cameraInfo?.hasFlashUnit() == true
                    if (hasFlashUnit) {
                        cameraController.enableTorch(isTorchEnabled)
                    }
                },
                mainExecutor,
            )
        }

        onDispose {
            cameraController.clearImageAnalysisAnalyzer()
            cameraController.unbind()
            isCameraInitialized = false
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            barcodeScanner.close()
            analyzerExecutor.shutdown()
        }
    }

    LaunchedEffect(isTorchEnabled, isCameraInitialized, hasFlashUnit) {
        if (isCameraInitialized && hasFlashUnit) {
            cameraController.enableTorch(isTorchEnabled)
        }
    }

    val currentSession = frozenSession
    val isMultiCodeMode = currentSession != null && currentSession.codes.size >= 2

    Scaffold(
        containerColor = Color.Black,
        contentWindowInsets = WindowInsets(0),
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.navigationBarsPadding(),
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .onSizeChanged { containerSize = it },
        ) {
            if (hasCameraPermission) {
                AndroidView(
                    factory = { ctx ->
                        PreviewView(ctx).apply {
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                            implementationMode = PreviewView.ImplementationMode.PERFORMANCE
                            controller = cameraController
                        }.also { previewViewRef = it }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (currentSession == null) {
                CameraPermissionPlaceholder(
                    permissionRequestedOnce = permissionRequestedOnce,
                    onRequestPermission = {
                        permissionLauncher.launch(Manifest.permission.CAMERA)
                    },
                    onOpenSettings = {
                        context.openAppSettings()
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background),
                )
            }

            // Frozen frame (either camera snapshot on scan or picked gallery image)
            val frozenBitmap = currentSession?.bitmap
            if (frozenBitmap != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black),
                ) {
                    Image(
                        bitmap = frozenBitmap.asImageBitmap(),
                        contentDescription = null,
                        contentScale = if (useFitForCurrentSession) {
                            ContentScale.Fit
                        } else {
                            ContentScale.Crop
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            val overlayBounds = if (
                currentSession != null &&
                !isMultiCodeMode &&
                positionedCodes.size == 1 &&
                (lockedResult != null || activeResult != null)
            ) {
                positionedCodes.first().mappedBounds
            } else {
                liveDetectedBounds
            }

            if (hasCameraPermission || currentSession != null) {
                ScannerOverlay(
                    detectedBounds = overlayBounds,
                    isLocked = lockedResult != null || activeResult != null,
                    showRestingFrame = !isMultiCodeMode,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            if (isMultiCodeMode && positionedCodes.isNotEmpty()) {
                CodeDotsOverlay(
                    codes = positionedCodes,
                    selectedResult = activeResult ?: lockedResult,
                    onSelectCode = { item ->
                        if (lockedResult == null && activeResult == null) {
                            liveDetectedBounds = item.mappedBounds
                            lockedResult = item.result
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            // Top status pill
            val topHintText = when {
                isMultiCodeMode && activeResult == null -> stringResource(R.string.multi_code_hint)
                hasCameraPermission && currentSession == null && activeResult == null -> {
                    stringResource(R.string.scan_hint)
                }
                else -> null
            }

            AnimatedVisibility(
                visible = topHintText != null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .displayCutoutPadding()
                    .padding(top = 16.dp, start = 24.dp, end = 24.dp),
            ) {
                if (topHintText != null) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.82f),
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ) {
                        Text(
                            text = topHintText,
                            style = MaterialTheme.typography.labelLarge,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                        )
                    }
                }
            }

            // Bottom floating M3 dock
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f),
                tonalElevation = 6.dp,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .displayCutoutPadding()
                    .padding(bottom = 24.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (isMultiCodeMode) {
                        FilledTonalIconButton(
                            onClick = { clearSession() },
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                            ),
                            modifier = Modifier.size(52.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.close_frozen_view),
                            )
                        }
                    } else if (hasCameraPermission) {
                        FilledTonalIconToggleButton(
                            checked = isTorchEnabled,
                            onCheckedChange = { isTorchEnabled = it },
                            enabled = hasFlashUnit && currentSession == null,
                            colors = IconButtonDefaults.filledTonalIconToggleButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                checkedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                checkedContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                            modifier = Modifier.size(52.dp),
                        ) {
                            Icon(
                                imageVector = if (isTorchEnabled) {
                                    Icons.Rounded.FlashlightOn
                                } else {
                                    Icons.Rounded.FlashlightOff
                                },
                                contentDescription = stringResource(R.string.torch_toggle),
                            )
                        }
                    }

                    FilledTonalIconButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        },
                        enabled = !isScanningImage,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                        modifier = Modifier.size(52.dp),
                    ) {
                        if (isScanningImage) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.5.dp,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.PhotoLibrary,
                                contentDescription = stringResource(R.string.pick_from_gallery),
                            )
                        }
                    }
                }
            }
        }

        val currentResult = activeResult
        if (currentResult != null) {
            ScanResultBottomSheet(
                result = currentResult,
                onDismiss = {
                    if (isMultiCodeMode) {
                        activeResult = null
                        lockedResult = null
                        liveDetectedBounds = null
                    } else {
                        clearSession()
                    }
                },
            )
        }
    }
}

private fun mapSourceRectToContainer(
    source: Rect,
    sourceWidth: Int,
    sourceHeight: Int,
    containerSize: IntSize,
    isFitScale: Boolean,
): Rect {
    if (
        sourceWidth <= 0 ||
        sourceHeight <= 0 ||
        containerSize.width <= 0 ||
        containerSize.height <= 0
    ) {
        return source
    }
    val cw = containerSize.width.toFloat()
    val ch = containerSize.height.toFloat()
    val sw = sourceWidth.toFloat()
    val sh = sourceHeight.toFloat()

    val scale = if (isFitScale) {
        min(cw / sw, ch / sh)
    } else {
        maxOf(cw / sw, ch / sh)
    }
    val offsetX = (cw - sw * scale) / 2f
    val offsetY = (ch - sh * scale) / 2f

    return Rect(
        left = offsetX + source.left * scale,
        top = offsetY + source.top * scale,
        right = offsetX + source.right * scale,
        bottom = offsetY + source.bottom * scale,
    )
}

private fun fallbackBox(
    sourceWidth: Int,
    sourceHeight: Int,
    index: Int,
    total: Int,
): Rect {
    val w = sourceWidth.coerceAtLeast(1).toFloat()
    val h = sourceHeight.coerceAtLeast(1).toFloat()
    val cx = w * ((index + 1f) / (total + 1f))
    val cy = h * 0.5f
    val half = min(w, h) * 0.1f
    return Rect(cx - half, cy - half, cx + half, cy + half)
}

@Composable
private fun CameraPermissionPlaceholder(
    permissionRequestedOnce: Boolean,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val shouldShowRationale = activity != null &&
        ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.CAMERA)
    val permanentlyDenied = permissionRequestedOnce && !shouldShowRationale

    Box(
        modifier = modifier.padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(56.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CameraAlt,
                        contentDescription = null,
                        modifier = Modifier.padding(14.dp),
                    )
                }

                Text(
                    text = stringResource(R.string.camera_permission_title),
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center,
                )

                Text(
                    text = stringResource(R.string.camera_permission_message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )

                Spacer(Modifier.height(4.dp))

                if (permanentlyDenied) {
                    FilledTonalButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(text = stringResource(R.string.open_app_settings))
                    }
                } else {
                    Button(
                        onClick = onRequestPermission,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(text = stringResource(R.string.grant_camera_permission))
                    }
                }
            }
        }
    }
}

private fun Context.hasCameraPermission(): Boolean =
    ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED

private fun Context.openAppSettings() {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", packageName, null),
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    startActivity(intent)
}
