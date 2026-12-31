package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Size
import android.view.MotionEvent
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.local.*
import com.example.data.repository.*
import com.example.ui.components.*
import com.example.ui.theme.*
import com.google.zxing.BarcodeFormat
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

/**
 * Modal dialog allowing the seller to scan a previously sold internal ticket's QR code via:
 * 1. Live CameraX viewfinder + offline ZXing QR decoding
 * 2. Zero-permission Android Photo Picker (scanning a WhatsApp/gallery ticket PNG screenshot)
 * 3. Manual / external barcode reader input (QR code `PR1-...` or Folio UUID)
 */
@Composable
fun QrTicketScannerDialog(
    lookupError: String?,
    onClearError: () -> Unit,
    onCodeSubmitted: (String) -> Unit,
    onDismiss: () -> Unit,
    title: String? = null,
    subtitle: String = "Carga boletos vendidos por cualquier usuario interno",
    manualInputLabel: String = "Código QR (PR1-...) o Folio",
    manualDividerLabel: String = "o ingreso por lector / código",
    onQrScanned: ((String) -> Unit)? = null
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionRequested by remember { mutableStateOf(false) }
    var torchEnabled by remember { mutableStateOf(false) }
    var manualCode by remember { mutableStateOf("") }
    var localScanError by remember { mutableStateOf<String?>(null) }
    var isDecodingImage by remember { mutableStateOf(false) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        permissionRequested = true
        if (!granted) {
            localScanError = "Permiso de cámara denegado. Puede escanear desde imagen o ingresar el código manualmente."
        } else {
            localScanError = null
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            isDecodingImage = true
            localScanError = null
            onClearError()
            scope.launch {
                val decodedRes = withContext(Dispatchers.IO) {
                    QrCodeUtility.decodeQrFromUri(context, uri)
                }
                isDecodingImage = false
                decodedRes.onSuccess { raw ->
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (onQrScanned != null) {
                        onQrScanned(raw)
                    } else {
                        manualCode = TicketReplicationEvaluator.extractTicketCodeFromQrPayload(raw)
                        onCodeSubmitted(raw)
                    }
                }.onFailure { err ->
                    localScanError = err.message ?: "No se pudo leer el código QR de la imagen."
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission && !permissionRequested) {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .widthIn(max = 520.dp)
                .testTag("qr_scanner_dialog")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Surface(color = MidnightNavy, modifier = Modifier.fillMaxWidth()) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = ImperialTeal.copy(alpha = 0.28f),
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.QrCodeScanner,
                                            contentDescription = null,
                                            tint = BurnishedGoldLight,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                                Column {
                                    Text(
                                        text = title ?: stringResource(R.string.pos_scan_qr_title),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                    Text(
                                        text = subtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = BurnishedGoldLight
                                    )
                                }
                            }
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("qr_scanner_close_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Cerrar escáner QR",
                                    tint = Color.White
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.dp)
                                .background(BurnishedGold)
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Camera Viewfinder Section
                    if (hasCameraPermission) {
                        QrCameraViewfinderBox(
                            torchEnabled = torchEnabled,
                            onToggleTorch = { torchEnabled = !torchEnabled },
                            resetSignal = lookupError,
                            onQrDetected = { rawQr ->
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                localScanError = null
                                onClearError()
                                if (onQrScanned != null) {
                                    onQrScanned(rawQr)
                                } else {
                                    manualCode = TicketReplicationEvaluator.extractTicketCodeFromQrPayload(rawQr)
                                    onCodeSubmitted(rawQr)
                                }
                            },
                            onCameraError = { errMsg ->
                                localScanError = errMsg
                            }
                        )
                    } else {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MidnightNavy.copy(alpha = 0.92f),
                            border = BorderStroke(1.dp, ImperialTeal),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(168.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CameraAlt,
                                    contentDescription = null,
                                    tint = BurnishedGoldLight,
                                    modifier = Modifier.size(34.dp)
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = "Permiso de cámara requerido para escaneo en vivo",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White
                                )
                                Spacer(Modifier.height(10.dp))
                                Button(
                                    onClick = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
                                    colors = ButtonDefaults.buttonColors(containerColor = ImperialTeal),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("qr_request_camera_btn")
                                ) {
                                    Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Activar Cámara")
                                }
                            }
                        }
                    }

                    // Scan from Gallery / WhatsApp Screenshot (Zero-Permission Photo Picker)
                    FilledTonalButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        enabled = !isDecodingImage,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("qr_scan_from_image_btn")
                    ) {
                        if (isDecodingImage) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("Analizando imagen...")
                        } else {
                            Icon(Icons.Default.ImageSearch, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Escanear QR desde Imagen / Captura")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HorizontalDivider(modifier = Modifier.weight(1f))
                        Text(
                            text = manualDividerLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        HorizontalDivider(modifier = Modifier.weight(1f))
                    }

                    // Manual / Handheld Scanner Input
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = manualCode,
                            onValueChange = {
                                manualCode = it
                                localScanError = null
                                onClearError()
                            },
                            label = { Text(manualInputLabel) },
                            leadingIcon = { Icon(Icons.Default.QrCode, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("qr_manual_code_input")
                        )
                        Button(
                            onClick = {
                                localScanError = null
                                onCodeSubmitted(manualCode)
                            },
                            enabled = manualCode.trim().length >= 4,
                            colors = ButtonDefaults.buttonColors(containerColor = ImperialTeal),
                            modifier = Modifier
                                .heightIn(min = 52.dp)
                                .testTag("qr_manual_lookup_btn")
                        ) {
                            Icon(Icons.Default.Search, contentDescription = "Buscar boleto", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Buscar")
                        }
                    }

                    val activeError = lookupError ?: localScanError
                    if (!activeError.isNullOrBlank()) {
                        Surface(
                            color = RiskRedContainer,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, RiskRed),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("qr_lookup_error_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = RiskRed, modifier = Modifier.size(20.dp))
                                Text(
                                    text = activeError,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = DeepInkText,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QrCameraViewfinderBox(
    torchEnabled: Boolean,
    onToggleTorch: () -> Unit,
    resetSignal: String? = null,
    onQrDetected: (String) -> Unit,
    onCameraError: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnQrDetected by rememberUpdatedState(onQrDetected)
    val currentOnCameraError by rememberUpdatedState(onCameraError)
    val analyzerExecutor = remember { Executors.newSingleThreadExecutor() }
    val scanDispatched = remember { AtomicBoolean(false) }
    val isDisposed = remember { AtomicBoolean(false) }
    val lastScannedCode = remember { AtomicReference<String?>(null) }
    val lastScannedAtMs = remember { AtomicLong(0L) }

    val boundProviderRef = remember { AtomicReference<ProcessCameraProvider?>(null) }
    val boundAnalysisRef = remember { AtomicReference<ImageAnalysis?>(null) }
    val previewViewRef = remember { AtomicReference<PreviewView?>(null) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var focusTriggerNonce by remember { mutableIntStateOf(0) }

    // Allow immediate re-scan when an error banner is dismissed or reset
    LaunchedEffect(resetSignal) {
        if (resetSignal == null) {
            lastScannedCode.set(null)
            lastScannedAtMs.set(0L)
            scanDispatched.set(false)
        }
    }

    LaunchedEffect(torchEnabled, boundCamera) {
        runCatching {
            if (boundCamera?.cameraInfo?.hasFlashUnit() == true) {
                boundCamera?.cameraControl?.enableTorch(torchEnabled)
            }
        }
    }

    // Automatic center autofocus on bind + gentle periodic re-focus when swapping between consecutive tickets
    LaunchedEffect(boundCamera, focusTriggerNonce) {
        val cam = boundCamera ?: return@LaunchedEffect
        while (!isDisposed.get()) {
            runCatching {
                val pv = previewViewRef.get()
                if (pv != null && pv.width > 0 && pv.height > 0) {
                    val centerPoint = pv.meteringPointFactory.createPoint(pv.width / 2f, pv.height / 2f)
                    val action = FocusMeteringAction.Builder(
                        centerPoint,
                        FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE
                    )
                        .setAutoCancelDuration(3, TimeUnit.SECONDS)
                        .build()
                    cam.cameraControl.startFocusAndMetering(action)
                }
            }
            delay(2_400L)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            isDisposed.set(true)
            runCatching {
                boundAnalysisRef.getAndSet(null)?.clearAnalyzer()
            }
            runCatching {
                boundProviderRef.getAndSet(null)?.unbindAll()
            }
            runCatching {
                analyzerExecutor.shutdownNow()
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(236.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color.Black)
            .testTag("qr_camera_preview_box")
    ) {
        AndroidView(
            factory = { ctx ->
                val previewView = PreviewView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    // COMPATIBLE (TextureView) prevents SurfaceView-inside-Dialog black/stale surface bugs
                    // when closing and reopening the scanner quickly for a second ticket.
                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                    setOnTouchListener { view, event ->
                        if (event.action == MotionEvent.ACTION_UP) {
                            runCatching {
                                val cam = boundCamera
                                if (cam != null) {
                                    val pt = meteringPointFactory.createPoint(event.x, event.y)
                                    val action = FocusMeteringAction.Builder(
                                        pt,
                                        FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE
                                    )
                                        .setAutoCancelDuration(3, TimeUnit.SECONDS)
                                        .build()
                                    cam.cameraControl.startFocusAndMetering(action)
                                }
                                // Tap also resets same-code cooldown so user can force immediate re-read
                                lastScannedCode.set(null)
                                lastScannedAtMs.set(0L)
                            }
                            view.performClick()
                        }
                        true
                    }
                }
                previewViewRef.set(previewView)

                val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                cameraProviderFuture.addListener(
                    {
                        if (isDisposed.get()) return@addListener
                        runCatching {
                            val cameraProvider = cameraProviderFuture.get()
                            if (isDisposed.get()) return@addListener
                            boundProviderRef.set(cameraProvider)

                            val preview = Preview.Builder().build().also {
                                it.surfaceProvider = previewView.surfaceProvider
                            }

                            // Dedicated reusable ZXing reader on the single-threaded analyzer executor (zero GC churn)
                            val reusableReader = MultiFormatReader().apply {
                                setHints(
                                    mapOf(
                                        DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
                                        DecodeHintType.TRY_HARDER to true,
                                        DecodeHintType.CHARACTER_SET to "UTF-8"
                                    )
                                )
                            }

                            val resolutionSelector = ResolutionSelector.Builder()
                                .setResolutionStrategy(
                                    ResolutionStrategy(
                                        Size(1280, 720),
                                        ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                                    )
                                )
                                .build()

                            val imageAnalysis = ImageAnalysis.Builder()
                                .setResolutionSelector(resolutionSelector)
                                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                .build()
                                .also { analysis ->
                                    analysis.setAnalyzer(analyzerExecutor) { imageProxy ->
                                        try {
                                            if (isDisposed.get() || scanDispatched.get()) return@setAnalyzer
                                            val plane = imageProxy.planes.firstOrNull() ?: return@setAnalyzer
                                            val buffer = plane.buffer
                                            buffer.rewind()
                                            val bytes = ByteArray(buffer.remaining())
                                            buffer.get(bytes)

                                            val decoded = QrCodeUtility.decodeQrFromYPlane(
                                                yBytes = bytes,
                                                width = imageProxy.width,
                                                height = imageProxy.height,
                                                rowStride = plane.rowStride,
                                                pixelStride = plane.pixelStride,
                                                reusableReader = reusableReader
                                            )?.trim()

                                            if (!decoded.isNullOrBlank()) {
                                                val now = System.currentTimeMillis()
                                                val prevCode = lastScannedCode.get()
                                                val elapsed = now - lastScannedAtMs.get()
                                                // CRITICAL: Accept a DIFFERENT QR code IMMEDIATELY (only 220ms anti-jitter),
                                                // while debouncing the EXACT SAME QR code for 1600ms to prevent spam.
                                                val isDifferentCode = prevCode == null || prevCode != decoded
                                                val allowedByCooldown = if (isDifferentCode) elapsed > 220L else elapsed > 1_600L

                                                if (allowedByCooldown && scanDispatched.compareAndSet(false, true)) {
                                                    lastScannedCode.set(decoded)
                                                    lastScannedAtMs.set(now)
                                                    ContextCompat.getMainExecutor(ctx).execute {
                                                        try {
                                                            if (!isDisposed.get()) {
                                                                currentOnQrDetected(decoded)
                                                            }
                                                        } finally {
                                                            scanDispatched.set(false)
                                                        }
                                                    }
                                                }
                                            }
                                        } finally {
                                            imageProxy.close()
                                        }
                                    }
                                }
                            boundAnalysisRef.set(imageAnalysis)

                            cameraProvider.unbindAll()
                            val cam = cameraProvider.bindToLifecycle(
                                lifecycleOwner,
                                CameraSelector.DEFAULT_BACK_CAMERA,
                                preview,
                                imageAnalysis
                            )
                            boundCamera = cam
                            focusTriggerNonce++
                        }.onFailure { err ->
                            if (!isDisposed.get()) {
                                currentOnCameraError(
                                    "Cámara no disponible en este dispositivo (${err.message ?: "error de hardware"}). Use escaneo desde imagen o ingreso manual."
                                )
                            }
                        }
                    },
                    ContextCompat.getMainExecutor(ctx)
                )
                previewView
            },
            modifier = Modifier.fillMaxSize()
        )

        // Crisp Viewfinder Frame Overlay
        Canvas(modifier = Modifier.fillMaxSize()) {
            val frameSize = minOf(size.width, size.height) * 0.68f
            val left = (size.width - frameSize) / 2f
            val top = (size.height - frameSize) / 2f
            val right = left + frameSize
            val bottom = top + frameSize
            val corner = 28.dp.toPx()
            val stroke = 3.5.dp.toPx()
            val accent = BurnishedGoldLight

            // Top-left
            drawLine(accent, Offset(left, top), Offset(left + corner, top), stroke, StrokeCap.Round)
            drawLine(accent, Offset(left, top), Offset(left, top + corner), stroke, StrokeCap.Round)
            // Top-right
            drawLine(accent, Offset(right, top), Offset(right - corner, top), stroke, StrokeCap.Round)
            drawLine(accent, Offset(right, top), Offset(right, top + corner), stroke, StrokeCap.Round)
            // Bottom-left
            drawLine(accent, Offset(left, bottom), Offset(left + corner, bottom), stroke, StrokeCap.Round)
            drawLine(accent, Offset(left, bottom), Offset(left, bottom - corner), stroke, StrokeCap.Round)
            // Bottom-right
            drawLine(accent, Offset(right, bottom), Offset(right - corner, bottom), stroke, StrokeCap.Round)
            drawLine(accent, Offset(right, bottom), Offset(right, bottom - corner), stroke, StrokeCap.Round)
        }

        // Refocus / Reset Scan Button (Top-Start)
        IconButton(
            onClick = {
                lastScannedCode.set(null)
                lastScannedAtMs.set(0L)
                scanDispatched.set(false)
                focusTriggerNonce++
            },
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp)
                .size(48.dp)
                .testTag("qr_camera_refocus_btn")
        ) {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.55f),
                modifier = Modifier.size(38.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.CenterFocusStrong,
                        contentDescription = "Reenfocar cámara",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // Torch Button (Top-End)
        IconButton(
            onClick = onToggleTorch,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp)
                .size(48.dp)
                .testTag("qr_camera_torch_btn")
        ) {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.55f),
                modifier = Modifier.size(38.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (torchEnabled) Icons.Default.FlashOn else Icons.Default.FlashOff,
                        contentDescription = if (torchEnabled) "Apagar linterna" else "Encender linterna",
                        tint = if (torchEnabled) BurnishedGoldLight else Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        Surface(
            color = Color.Black.copy(alpha = 0.62f),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 10.dp)
        ) {
            Text(
                text = "Enfoca el código QR del boleto",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
            )
        }
    }
}

/**
 * Popup window ("ventana emergente") opened automatically once a scanned QR code matches an internal
 * ticket in the database. Displays full source ticket details, evaluates all active draws of today's
 * date against the seller's active booth configuration, lets the seller select 1 or multiple active
 * draws to replicate the ticket into, and presents the complete charge breakdown before emitting.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReplicatedTicketCheckoutPopup(
    sourceTicket: ScannedInternalTicket,
    booth: BoothEntity,
    currentSelectedDrawId: String,
    tenantDraws: List<DrawEntity>,
    tenantNumberRules: List<NumberRuleEntity>,
    tenantTickets: List<TicketSaleEntity>,
    dailyRegistryEntries: List<DailyDrawRegistryEntity>,
    serverNowMillis: Long,
    timeZone: TimeZone = TimeZone.getDefault(),
    globalOperationsPaused: Boolean,
    isInternetConnected: Boolean = true,
    selectedCustomer: CustomerEntity?,
    initialPaymentMethod: PaymentMethod,
    currentUser: UserEntity? = null,
    tenantBooths: List<BoothEntity> = emptyList(),
    rotatorAssignments: List<RotatorBoothAssignmentEntity> = emptyList(),
    onLoadIntoPosCart: (draw: DrawEntity, normalizedItems: List<CartLineItem>) -> Unit,
    onConfirmMultiDrawSale: (targetSelections: List<DrawDateReplicationTarget>, paymentMethod: PaymentMethod) -> Unit,
    onDismiss: () -> Unit
) {
    val todayStartMillis = remember(serverNowMillis / 60_000L, timeZone.id) {
        DailyDrawRegistryBuilder.startOfDayMillis(serverNowMillis, timeZone)
    }
    val tomorrowStartMillis = remember(todayStartMillis, timeZone.id) {
        Calendar.getInstance(timeZone).apply {
            timeInMillis = todayStartMillis
            add(Calendar.DAY_OF_YEAR, 1)
        }.timeInMillis
    }
    val todayKey = remember(todayStartMillis, timeZone.id) {
        DailyDrawRegistryBuilder.dayKeyOf(todayStartMillis, timeZone)
    }
    val todayDisplay = remember(todayStartMillis, timeZone.id) {
        DailyDrawRegistryBuilder.displayDateOf(todayStartMillis, timeZone)
    }
    val tomorrowKey = remember(tomorrowStartMillis, timeZone.id) {
        DailyDrawRegistryBuilder.dayKeyOf(tomorrowStartMillis, timeZone)
    }
    val tomorrowDisplay = remember(tomorrowStartMillis, timeZone.id) {
        DailyDrawRegistryBuilder.displayDateOf(tomorrowStartMillis, timeZone)
    }

    var activeDateMillis by remember(sourceTicket.folioUuid, booth.id) {
        mutableStateOf(todayStartMillis)
    }
    var customDateMillis by remember(sourceTicket.folioUuid, booth.id) {
        mutableStateOf<Long?>(null)
    }
    var showDatePicker by remember { mutableStateOf(false) }

    val activeDateKey = remember(activeDateMillis, timeZone.id) {
        DailyDrawRegistryBuilder.dayKeyOf(activeDateMillis, timeZone)
    }
    val activeDateDisplay = remember(activeDateMillis, timeZone.id) {
        DailyDrawRegistryBuilder.displayDateOf(activeDateMillis, timeZone)
    }
    val isViewingToday = activeDateKey == todayKey

    val drawsById = remember(tenantDraws) { tenantDraws.associateBy { it.id } }
    val effectiveBooths = remember(tenantBooths, booth) {
        if (tenantBooths.any { it.id == booth.id }) tenantBooths else tenantBooths + booth
    }

    fun applyRotatorAuthorization(
        rawCandidates: List<ActiveDrawReplicationCandidate>
    ): List<ActiveDrawReplicationCandidate> {
        val actor = currentUser ?: return rawCandidates
        return rawCandidates.map { cand ->
            if (!cand.isEligible) return@map cand
            val auth = RotatorAssignmentEngine.authorizeUserSale(
                user = actor,
                preferredBooth = booth,
                draw = cand.draw,
                targetDateKey = cand.drawDateKey,
                tenantBooths = effectiveBooths,
                assignments = rotatorAssignments,
                drawsById = drawsById,
                serverNowMillis = serverNowMillis,
                timeZone = timeZone
            )
            if (auth.authorized) {
                cand
            } else {
                cand.copy(
                    isEligible = false,
                    validationMessage = auth.denialReason
                        ?: "Sorteo asignado a un rotador; venta denegada para vendedor."
                )
            }
        }
    }

    val todayCandidates = remember(
        sourceTicket,
        booth,
        tenantDraws,
        tenantNumberRules,
        tenantTickets,
        dailyRegistryEntries,
        serverNowMillis / 1_000L,
        timeZone.id,
        globalOperationsPaused,
        selectedCustomer?.id,
        currentUser?.id,
        rotatorAssignments
    ) {
        applyRotatorAuthorization(
            TicketReplicationEvaluator.buildAvailableDrawCandidatesForDate(
                booth = booth,
                tenantDraws = tenantDraws,
                items = sourceTicket.items,
                allTenantNumberRules = tenantNumberRules,
                allTenantTickets = tenantTickets,
                dailyRegistryEntries = dailyRegistryEntries,
                serverNowMillis = serverNowMillis,
                targetDateMillis = todayStartMillis,
                globalOperationsPaused = globalOperationsPaused,
                customer = selectedCustomer,
                timeZone = timeZone
            )
        )
    }

    val candidates = remember(
        sourceTicket,
        booth,
        tenantDraws,
        tenantNumberRules,
        tenantTickets,
        dailyRegistryEntries,
        serverNowMillis / 1_000L,
        activeDateMillis,
        timeZone.id,
        globalOperationsPaused,
        selectedCustomer?.id,
        currentUser?.id,
        rotatorAssignments
    ) {
        if (activeDateKey == todayKey) {
            todayCandidates
        } else {
            applyRotatorAuthorization(
                TicketReplicationEvaluator.buildAvailableDrawCandidatesForDate(
                    booth = booth,
                    tenantDraws = tenantDraws,
                    items = sourceTicket.items,
                    allTenantNumberRules = tenantNumberRules,
                    allTenantTickets = tenantTickets,
                    dailyRegistryEntries = dailyRegistryEntries,
                    serverNowMillis = serverNowMillis,
                    targetDateMillis = activeDateMillis,
                    globalOperationsPaused = globalOperationsPaused,
                    customer = selectedCustomer,
                    timeZone = timeZone
                )
            )
        }
    }

    val eligibleCandidates = remember(candidates) { candidates.filter { it.isEligible } }

    // Pre-select the seller's currently selected active draw for today if eligible, else nearest eligible draw today
    var selectedTargetsByKey by remember(sourceTicket.folioUuid, booth.id) {
        val eligibleToday = todayCandidates.filter { it.isEligible }
        val defaultCandidate = eligibleToday.firstOrNull { it.draw.id == currentSelectedDrawId }
            ?: eligibleToday.firstOrNull()
        mutableStateOf(
            if (defaultCandidate != null) mapOf(defaultCandidate.selectionKey to defaultCandidate) else emptyMap()
        )
    }

    // Keep selections on the currently viewed date fresh & prune any draw that closed/became ineligible
    LaunchedEffect(candidates, activeDateKey) {
        val freshEligibleByKey = candidates.filter { it.isEligible }.associateBy { it.selectionKey }
        val updated = LinkedHashMap<String, ActiveDrawReplicationCandidate>()
        selectedTargetsByKey.forEach { (key, existing) ->
            if (existing.drawDateKey == activeDateKey) {
                freshEligibleByKey[key]?.let { updated[key] = it }
            } else {
                updated[key] = existing
            }
        }
        if (updated.keys != selectedTargetsByKey.keys || updated.values.toList() != selectedTargetsByKey.values.toList()) {
            selectedTargetsByKey = updated
        }
    }

    var paymentMethod by remember(sourceTicket.folioUuid) { mutableStateOf(initialPaymentMethod) }

    val selectedCandidates = remember(selectedTargetsByKey) {
        selectedTargetsByKey.values.sortedWith(
            compareBy<ActiveDrawReplicationCandidate> { it.drawDateKey }
                .thenBy { it.cutoffTime }
                .thenBy { it.draw.name }
        )
    }
    val selectedCountToday = remember(selectedTargetsByKey, todayKey) {
        selectedTargetsByKey.values.count { it.drawDateKey == todayKey }
    }
    val selectedCountTomorrow = remember(selectedTargetsByKey, tomorrowKey) {
        selectedTargetsByKey.values.count { it.drawDateKey == tomorrowKey }
    }
    val selectedCountCustom = remember(selectedTargetsByKey, customDateMillis, timeZone.id) {
        val cKey = customDateMillis?.let { DailyDrawRegistryBuilder.dayKeyOf(it, timeZone) }
        if (cKey != null) selectedTargetsByKey.values.count { it.drawDateKey == cKey } else 0
    }
    val selectedOnActiveDateCount = remember(selectedTargetsByKey, activeDateKey) {
        selectedTargetsByKey.values.count { it.drawDateKey == activeDateKey }
    }

    val chargeSummary = remember(sourceTicket, selectedCandidates, booth, serverNowMillis / 60_000L, timeZone.id) {
        TicketReplicationEvaluator.buildChargeSummary(
            sourceTicket = sourceTicket,
            selectedCandidates = selectedCandidates,
            booth = booth,
            serverNowMillis = serverNowMillis,
            timeZone = timeZone
        )
    }

    val regime = booth.salesRegimeEnum
    val regimeColor = when (regime) {
        SalesRegime.CONDITIONAL -> RestrictedPurple
        SalesRegime.FREE_CAPPED -> InfoBlue
        SalesRegime.FREE_UNLIMITED -> RiskGreen
    }
    val allEligibleOnActiveDateSelected =
        eligibleCandidates.isNotEmpty() && selectedOnActiveDateCount == eligibleCandidates.size

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .widthIn(max = 580.dp)
                .heightIn(max = 760.dp)
                .testTag("qr_replicate_popup_dialog")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Top Editorial Header
                Surface(color = MidnightNavy, modifier = Modifier.fillMaxWidth()) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = RiskGreen.copy(alpha = 0.25f),
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.ContentCopy,
                                            contentDescription = null,
                                            tint = BurnishedGoldLight,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                Column {
                                    Text(
                                        text = stringResource(R.string.pos_replicate_popup_title),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                    Text(
                                        text = "Hoy $todayDisplay • QR ${sourceTicket.qrCodeHash}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = BurnishedGoldLight,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("qr_replicate_close_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Cerrar ventana de réplica",
                                    tint = Color.White
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.5.dp)
                                .background(BurnishedGold)
                        )
                    }
                }

                // Scrollable Content
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 1. Source Internal Ticket Metadata & Numbers
                    OutlinedCard(
                        border = BorderStroke(1.dp, ImperialTeal.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("qr_replicate_source_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Verified,
                                        contentDescription = null,
                                        tint = ImperialTeal,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Boleto Encontrado en Base de Datos",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                ClassificationBadge(isExternal = false)
                            }

                            Text(
                                text = "Vendido por: ${sourceTicket.originalSellerName} (${sourceTicket.originalSellerRoleLabel}) • ${sourceTicket.originalBoothName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Sorteo origen: ${sourceTicket.originalDrawName} • ${formatTimestampEs(sourceTicket.originalCreatedAt)} • Folio ${sourceTicket.folioUuid.take(8).uppercase()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            HorizontalDivider()

                            // Replicated Numbers List
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                sourceTicket.items.forEach { line ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                            .padding(horizontal = 10.dp, vertical = 5.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Nº ${line.number.padStart(2, '0')}",
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontWeight = FontWeight.Bold
                                            )
                                        )
                                        Text(
                                            text = formatMoney(line.amount),
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontWeight = FontWeight.SemiBold
                                            ),
                                            color = ImperialTeal
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Valor unitario (${sourceTicket.items.size} líneas)",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = formatMoney(sourceTicket.unitTicketTotal),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.ExtraBold
                                    ),
                                    color = ImperialTeal
                                )
                            }
                        }
                    }

                    // 2. Active Booth Configuration Banner
                    Surface(
                        color = regimeColor.copy(alpha = 0.10f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, regimeColor.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("qr_replicate_booth_config_strip")
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Storefront,
                                        contentDescription = null,
                                        tint = regimeColor,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "Configuración Puesto: ${booth.name}",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = regimeColor
                                    )
                                }
                                Surface(
                                    color = regimeColor.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = booth.capModeEnum.labelEs,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        fontWeight = FontWeight.Bold,
                                        color = regimeColor,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = "Régimen: ${regime.labelEs} • Máx. por Nº/Boleto: ${
                                    if (regime == SalesRegime.FREE_UNLIMITED) "Sin límite local" else formatMoney(booth.salesLimit)
                                }",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // 3. Multi-Draw & Date Selector (Hoy, Mañana, or Custom Date -> 1 independent invoice per draw & date)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Sorteos y Fechas Disponibles",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Fecha vista: $activeDateDisplay (${candidates.size} disponibles, ${eligibleCandidates.size} aptos)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (eligibleCandidates.size > 1) {
                            FilledTonalButton(
                                onClick = {
                                    val nextMap = LinkedHashMap(selectedTargetsByKey)
                                    if (allEligibleOnActiveDateSelected) {
                                        // Keep only 1 draw on this active date
                                        eligibleCandidates.forEach { nextMap.remove(it.selectionKey) }
                                        val keepOne = eligibleCandidates.firstOrNull { it.draw.id == currentSelectedDrawId }
                                            ?: eligibleCandidates.first()
                                        nextMap[keepOne.selectionKey] = keepOne
                                    } else {
                                        eligibleCandidates.forEach { cand ->
                                            nextMap[cand.selectionKey] = cand
                                        }
                                    }
                                    selectedTargetsByKey = nextMap
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .heightIn(min = 40.dp)
                                    .testTag("qr_replicate_select_all_draws_btn")
                            ) {
                                Icon(
                                    imageVector = if (allEligibleOnActiveDateSelected) Icons.Default.Deselect else Icons.Default.DoneAll,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = if (allEligibleOnActiveDateSelected) "Solo 1" else "Todos (${eligibleCandidates.size})",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    // Date Selector Row (Hoy / Mañana / Otra Fecha)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = activeDateKey == todayKey,
                            onClick = { activeDateMillis = todayStartMillis },
                            label = {
                                Text(
                                    text = if (selectedCountToday > 0) "Hoy ($selectedCountToday)" else "Hoy",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("qr_replicate_date_today_chip")
                        )
                        FilterChip(
                            selected = activeDateKey == tomorrowKey,
                            onClick = { activeDateMillis = tomorrowStartMillis },
                            label = {
                                Text(
                                    text = if (selectedCountTomorrow > 0) "Mañana ($selectedCountTomorrow)" else "Mañana",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("qr_replicate_date_tomorrow_chip")
                        )
                        val customLabel = remember(customDateMillis, selectedCountCustom, timeZone.id) {
                            val d = customDateMillis?.let { DailyDrawRegistryBuilder.displayDateOf(it, timeZone).take(5) }
                            when {
                                d != null && selectedCountCustom > 0 -> "$d ($selectedCountCustom)"
                                d != null -> d
                                else -> "Fecha"
                            }
                        }
                        val isCustomActive = customDateMillis != null &&
                            activeDateKey != todayKey &&
                            activeDateKey != tomorrowKey
                        FilterChip(
                            selected = isCustomActive,
                            onClick = { showDatePicker = true },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.CalendarMonth,
                                    contentDescription = "Seleccionar otra fecha",
                                    modifier = Modifier.size(15.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = customLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("qr_replicate_date_custom_chip")
                        )
                    }

                    // Show active selections from other dates so seller never loses sight of multi-date choices
                    val otherDateSelections = remember(selectedCandidates, activeDateKey) {
                        selectedCandidates.filter { it.drawDateKey != activeDateKey }
                    }
                    if (otherDateSelections.isNotEmpty()) {
                        Surface(
                            color = ImperialTeal.copy(alpha = 0.08f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, ImperialTeal.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "Seleccionados en otras fechas (${otherDateSelections.size}):",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = ImperialTeal
                                )
                                otherDateSelections.forEach { sel ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "• ${sel.draw.name} • ${sel.drawDateDisplay}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.weight(1f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        TextButton(
                                            onClick = {
                                                selectedTargetsByKey = selectedTargetsByKey - sel.selectionKey
                                            },
                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                            modifier = Modifier.heightIn(min = 32.dp)
                                        ) {
                                            Text("Quitar", style = MaterialTheme.typography.labelSmall, color = RiskRed)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (candidates.isEmpty()) {
                        Surface(
                            color = RiskRedContainer,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, RiskRed),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.TimerOff, contentDescription = null, tint = RiskRed)
                                Text(
                                    text = "No hay sorteos disponibles habilitados para este puesto en la fecha $activeDateDisplay.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = DeepInkText
                                )
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            candidates.forEach { candidate ->
                                val drawColor = Color(candidate.draw.colorHex)
                                val isChecked = candidate.isEligible && candidate.selectionKey in selectedTargetsByKey
                                val countdownLabel = RestrictedNumberValidator.formatCountdownHms(candidate.remainingMillis)

                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = when {
                                        !candidate.isEligible -> RiskRedContainer.copy(alpha = 0.45f)
                                        isChecked -> drawColor.copy(alpha = 0.14f)
                                        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                    },
                                    border = BorderStroke(
                                        width = if (isChecked) 2.dp else 1.dp,
                                        color = when {
                                            !candidate.isEligible -> RiskRed.copy(alpha = 0.55f)
                                            isChecked -> drawColor
                                            else -> MaterialTheme.colorScheme.outlineVariant
                                        }
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable(enabled = candidate.isEligible) {
                                            selectedTargetsByKey = if (isChecked) {
                                                selectedTargetsByKey - candidate.selectionKey
                                            } else {
                                                selectedTargetsByKey + (candidate.selectionKey to candidate)
                                            }
                                        }
                                        .testTag("qr_replicate_draw_option_${candidate.draw.id}_${candidate.drawDateKey}")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Checkbox(
                                            checked = isChecked,
                                            enabled = candidate.isEligible,
                                            onCheckedChange = { checked ->
                                                selectedTargetsByKey = if (checked) {
                                                    selectedTargetsByKey + (candidate.selectionKey to candidate)
                                                } else {
                                                    selectedTargetsByKey - candidate.selectionKey
                                                }
                                            }
                                        )
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(10.dp)
                                                            .clip(CircleShape)
                                                            .background(drawColor)
                                                    )
                                                    Text(
                                                        text = candidate.draw.name,
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                Surface(
                                                    color = if (candidate.isEligible) {
                                                        if (isViewingToday) CountdownVibrantOrange else ImperialTeal
                                                    } else RiskRed,
                                                    shape = RoundedCornerShape(6.dp)
                                                ) {
                                                    Text(
                                                        text = if (isViewingToday) {
                                                            "${candidate.cutoffTime} • $countdownLabel"
                                                        } else {
                                                            "${candidate.drawDateDisplay.take(5)} • ${candidate.cutoffTime}"
                                                        },
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            fontFamily = JetBrainsMonoFontFamily,
                                                            fontSize = 10.sp,
                                                            fontWeight = FontWeight.Bold
                                                        ),
                                                        color = Color.White,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                            Text(
                                                text = "Fecha: ${candidate.drawDateDisplay} • ID: ${candidate.dailyIdentifier} • Tope Local: ${formatMoney(candidate.localDrawPrizeCap)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(
                                                    imageVector = if (candidate.isEligible) Icons.Default.CheckCircle else Icons.Default.Block,
                                                    contentDescription = null,
                                                    tint = if (candidate.isEligible) RiskGreen else RiskRed,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Text(
                                                    text = candidate.validationMessage,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (candidate.isEligible) RiskGreen else RiskRed,
                                                    fontWeight = FontWeight.Medium
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 4. Complete Charge Information Card ("información completa que debe de cobrar")
                    ElevatedCard(
                        colors = CardDefaults.elevatedCardColors(
                            containerColor = RiskGreenContainer.copy(alpha = 0.65f)
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("qr_replicate_charge_summary_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Payments,
                                    contentDescription = null,
                                    tint = RiskGreen,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = stringResource(R.string.pos_replicate_charge_summary),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = DeepInkText
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Fecha de Venta:", style = MaterialTheme.typography.bodySmall, color = DeepInkText)
                                Text(
                                    chargeSummary.dateDisplay,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                    color = DeepInkText
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Valor por Boleto (${chargeSummary.linesPerTicket} líneas):", style = MaterialTheme.typography.bodySmall, color = DeepInkText)
                                Text(
                                    formatMoney(chargeSummary.unitTicketTotal),
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = DeepInkText
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Sorteos y Fechas Seleccionados:", style = MaterialTheme.typography.bodySmall, color = DeepInkText)
                                Text(
                                    "${chargeSummary.totalDrawsCount} factura(s)",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = DeepInkText
                                )
                            }

                            if (chargeSummary.selectedDraws.isNotEmpty()) {
                                HorizontalDivider(color = RiskGreen.copy(alpha = 0.35f))
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    chargeSummary.selectedDraws.forEach { sel ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "• ${sel.draw.name} • ${sel.drawDateDisplay} (${sel.cutoffTime})",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = DeepInkText,
                                                modifier = Modifier.weight(1f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = formatMoney(chargeSummary.unitTicketTotal),
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    fontWeight = FontWeight.SemiBold
                                                ),
                                                color = DeepInkText
                                            )
                                        }
                                    }
                                }
                            }

                            if (chargeSummary.totalDrawsCount > 1) {
                                Surface(
                                    color = ImperialTeal.copy(alpha = 0.12f),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Print,
                                            contentDescription = null,
                                            tint = ImperialTeal,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "Al cobrar se imprimirán ${chargeSummary.totalDrawsCount} facturas independientes (1 por cada sorteo y fecha seleccionado).",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = DeepInkText
                                        )
                                    }
                                }
                            }

                            HorizontalDivider(color = RiskGreen.copy(alpha = 0.55f))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "TOTAL A COBRAR",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = DeepInkText
                                    )
                                    Text(
                                        text = if (chargeSummary.totalDrawsCount > 1) {
                                            "${chargeSummary.totalDrawsCount} facturas independientes × ${formatMoney(chargeSummary.unitTicketTotal)}"
                                        } else {
                                            "Moneda oficial Córdobas (C$)"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = DeepInkText.copy(alpha = 0.78f)
                                    )
                                }
                                Text(
                                    text = formatMoney(chargeSummary.grandTotalToCharge),
                                    style = MaterialTheme.typography.headlineSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.ExtraBold
                                    ),
                                    color = RiskGreen,
                                    modifier = Modifier.testTag("qr_replicate_grand_total_value")
                                )
                            }

                            // Payment Method Selector inside Popup
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                PaymentMethod.entries.forEach { method ->
                                    FilterChip(
                                        selected = paymentMethod == method,
                                        onClick = { paymentMethod = method },
                                        label = {
                                            Text(
                                                text = method.labelEs,
                                                style = MaterialTheme.typography.labelSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("qr_replicate_pay_${method.name}")
                                    )
                                }
                            }
                        }
                    }
                }

                // Bottom Pinned Action Buttons
                HorizontalDivider()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!isInternetConnected) {
                        Surface(
                            color = RiskRedContainer,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, RiskRed.copy(alpha = 0.55f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.WifiOff,
                                    contentDescription = null,
                                    tint = RiskRed,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = stringResource(R.string.internet_sale_blocked_msg),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = RiskRed
                                )
                            }
                        }
                    }

                    val canEmit = isInternetConnected && selectedCandidates.isNotEmpty()
                    Button(
                        enabled = canEmit,
                        onClick = {
                            onConfirmMultiDrawSale(
                                selectedCandidates.map { it.toTarget(serverNowMillis) },
                                paymentMethod
                            )
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isInternetConnected) RiskGreen else RiskRed
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("qr_replicate_confirm_sale_btn")
                    ) {
                        Icon(
                            imageVector = if (isInternetConnected) Icons.Default.ReceiptLong else Icons.Default.WifiOff,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = when {
                                !isInternetConnected -> "Venta Bloqueada (Sin Internet)"
                                selectedCandidates.size > 1 ->
                                    "Cobrar e Imprimir ${selectedCandidates.size} Facturas (${formatMoney(chargeSummary.grandTotalToCharge)})"
                                else ->
                                    "Cobrar y Emitir (${formatMoney(chargeSummary.grandTotalToCharge)})"
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val loadTarget = selectedCandidates.firstOrNull { it.drawDateKey == todayKey }
                            ?: eligibleCandidates.firstOrNull { it.drawDateKey == todayKey }
                        FilledTonalButton(
                            enabled = loadTarget != null,
                            onClick = {
                                if (loadTarget != null) {
                                    onLoadIntoPosCart(loadTarget.draw, loadTarget.normalizedItems)
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("qr_replicate_load_cart_btn")
                        ) {
                            Icon(Icons.Default.AddShoppingCart, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Cargar al Carrito", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("qr_replicate_cancel_btn")
                        ) {
                            Text("Cancelar")
                        }
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val todayUtcMillis = remember(todayStartMillis) {
            SellerFinishedDrawsEngine.localMillisToUtcPickerMillis(todayStartMillis)
        }
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = SellerFinishedDrawsEngine.localMillisToUtcPickerMillis(
                customDateMillis ?: tomorrowStartMillis
            ),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                    return utcTimeMillis >= todayUtcMillis
                }
            }
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { utcMs ->
                            val pickedLocal = SellerFinishedDrawsEngine.utcPickerMillisToLocalDayStart(utcMs)
                            val pickedKey = DailyDrawRegistryBuilder.dayKeyOf(pickedLocal, timeZone)
                            if (pickedKey >= todayKey) {
                                if (pickedKey != todayKey && pickedKey != tomorrowKey) {
                                    customDateMillis = pickedLocal
                                }
                                activeDateMillis = pickedLocal
                            }
                        }
                        showDatePicker = false
                    },
                    modifier = Modifier.testTag("qr_replicate_date_picker_ok")
                ) {
                    Text("Aceptar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancelar")
                }
            }
        ) {
            DatePicker(
                state = datePickerState,
                title = {
                    Text(
                        "Seleccionar Fecha de Sorteo",
                        modifier = Modifier.padding(16.dp)
                    )
                }
            )
        }
    }
}

/**
 * Multi-draw confirmation receipt modal displayed after successfully replicating and selling
 * independent invoices across 1 or more selected (draw, date) combinations.
 * Strictly read-only: physical print buttons are intentionally omitted so the seller cannot
 * print more than one valid original ticket from this confirmation popup.
 */
@Composable
fun MultiDrawSaleReceiptDialog(
    result: MultiDrawSaleReceiptResult,
    prefs: SystemPreferences,
    liveTickets: List<TicketSaleEntity> = emptyList(),
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .widthIn(max = 560.dp)
                .heightIn(max = 720.dp)
                .testTag("multi_draw_receipt_dialog")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Surface(color = RiskGreen, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (result.receipts.size == 1) {
                                    "Detalle de Venta Emitida (1 Boleto)"
                                } else {
                                    "Venta Multi-Sorteo Emitida (${result.receipts.size} Boletos)"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                            Text(
                                text = "Fecha ${result.dateDisplay} • Total Cobrado: ${formatMoney(result.grandTotalCharged)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.92f)
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("multi_draw_receipt_close_btn")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Cerrar detalle de venta", tint = Color.White)
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (result.sourceQrCode.isNotBlank()) {
                                    "Boleto origen QR: ${result.sourceQrCode}"
                                } else {
                                    "Venta Multi-Sorteo / Fechas (${result.receipts.size} factura(s))"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = formatMoney(result.grandTotalCharged),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = RiskGreen
                            )
                        }
                    }

                    result.receipts.forEachIndexed { idx, receipt ->
                        val liveFolioRow = liveTickets.firstOrNull { it.ticketFolioUuid == receipt.folioUuid }
                        val isOriginalPrintedNow = liveFolioRow?.originalPrinted ?: false
                        val livePrintErr = liveFolioRow?.lastPrintError.orEmpty()
                        val displayDrawDate = receipt.drawDateDisplay.ifBlank { result.dateDisplay }

                        OutlinedCard(
                            border = BorderStroke(1.dp, ImperialTeal.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Factura ${idx + 1}/${result.receipts.size} • ${receipt.drawName}",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = ImperialTeal
                                        )
                                        Text(
                                            text = "Fecha: $displayDrawDate • #Fac ${receipt.folioUuid.take(8).uppercase()} • ${receipt.boothName}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = formatMoney(receipt.totalAmount),
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = RiskGreen
                                    )
                                }

                                Surface(
                                    color = if (isOriginalPrintedNow) RiskGreenContainer else RiskAmberContainer,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = if (isOriginalPrintedNow) Icons.Default.CheckCircle else Icons.Default.PrintDisabled,
                                            contentDescription = null,
                                            tint = if (isOriginalPrintedNow) RiskGreen else DeepInkText,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = if (isOriginalPrintedNow) {
                                                "Factura original impresa (${prefs.printerConfig.displayName})."
                                            } else {
                                                "Original pendiente${if (livePrintErr.isNotBlank()) ": $livePrintErr" else ""} • Guardada en 'No Impresas'."
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = DeepInkText
                                        )
                                    }
                                }

                                QrCodeVerificationBox(
                                    code = receipt.qrVerificationCode
                                )

                                Text(
                                    text = receipt.items.joinToString("  •  ") { "#${it.number.padStart(2, '0')} (${formatMoney(it.amount)})" },
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = stringResource(R.string.ticket_digital_number_id_notice),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                HorizontalDivider()
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(containerColor = MidnightNavy),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("multi_draw_receipt_done_btn")
                    ) {
                        Text("Listo", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
