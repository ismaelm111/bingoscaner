package com.example.bingo.ui

import android.Manifest
import android.annotation.SuppressLint
import android.net.Uri
import android.view.MotionEvent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Camera
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.bingo.R
import com.example.bingo.model.BingoCard
import com.example.bingo.model.Screen
import com.example.bingo.ocr.BingoImagePreprocessor
import com.example.bingo.ocr.BingoOcrParser
import com.example.bingo.viewmodel.BingoViewModel
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Calcula las fracciones de ancho y alto del recuadro guía manteniendo siempre
 * una proporción natural de tabla de Bingo (~0.84 ancho/alto) tanto en celulares
 * verticales como en tablets y modo horizontal.
 */
private fun computeGuideFractions(previewWidth: Int, previewHeight: Int): Pair<Float, Float> {
    if (previewWidth <= 0 || previewHeight <= 0) return 0.86f to 0.56f
    val w = previewWidth.toFloat()
    val h = previewHeight.toFloat()
    val isLandscape = w > h

    val targetAspect = 0.84f // Ligeramente más alto que ancho (B-I-N-G-O + 5x5)
    val maxW = if (isLandscape) w * 0.54f else w * 0.88f
    val maxH = if (isLandscape) h * 0.72f else h * 0.58f

    var frameW = maxW
    var frameH = frameW / targetAspect
    if (frameH > maxH) {
        frameH = maxH
        frameW = frameH * targetAspect
    }
    return (frameW / w).coerceIn(0.32f, 0.90f) to (frameH / h).coerceIn(0.36f, 0.76f)
}

@androidx.annotation.OptIn(ExperimentalGetImage::class)
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CameraScreen(
    viewModel: BingoViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val style = viewModel.bingoStyle
    val metrics = rememberResponsiveMetrics()

    var hasCameraPermission by remember { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            hasCameraPermission = granted
            if (!granted) {
                Toast.makeText(context, context.getString(R.string.camera_permission_needed), Toast.LENGTH_LONG).show()
                onBack()
            }
        }
    )

    LaunchedEffect(Unit) {
        permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var cameraControl by remember { mutableStateOf<Camera?>(null) }
    var isTorchOn by remember { mutableStateOf(false) }
    var isProcessing by remember { mutableStateOf(false) }
    var previewSize by remember { mutableStateOf(IntSize.Zero) }

    val (guideWFrac, guideHFrac) = remember(previewSize) {
        computeGuideFractions(previewSize.width, previewSize.height)
    }

    var liveBestResult by remember { mutableStateOf<BingoOcrParser.OcrParseResult?>(null) }
    val liveHistoryBuffer = remember { mutableListOf<BingoOcrParser.OcrParseResult>() }

    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    val processingExecutor = remember { Executors.newSingleThreadExecutor() }
    val recognizer = remember { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    val isAnalyzingFrame = remember { AtomicBoolean(false) }
    val lastAnalysisTimeMs = remember { AtomicLong(0L) }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null && !isProcessing) {
            isProcessing = true
            processingExecutor.execute {
                try {
                    val bitmap = BingoImagePreprocessor.loadRotatedBitmap(context, uri)
                    if (bitmap == null) {
                        ContextCompat.getMainExecutor(context).execute {
                            isProcessing = false
                            Toast.makeText(context, context.getString(R.string.camera_open_error), Toast.LENGTH_SHORT).show()
                        }
                        return@execute
                    }
                    BingoImagePreprocessor.runMultiPassOcr(
                        baseBitmap = bitmap,
                        recognizer = recognizer,
                        style = style
                    ) { result ->
                        bitmap.recycle()
                        ContextCompat.getMainExecutor(context).execute {
                            viewModel.setTempOcrGrid(result.grid, result.detectedCount)
                            isProcessing = false
                            viewModel.navigateTo(Screen.Verify)
                        }
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                    ContextCompat.getMainExecutor(context).execute {
                        isProcessing = false
                        Toast.makeText(context, context.getString(R.string.camera_process_error), Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            try {
                cameraControl?.cameraControl?.enableTorch(false)
            } catch (_: Exception) {
            }
            recognizer.close()
            cameraExecutor.shutdown()
            processingExecutor.shutdown()
        }
    }

    fun triggerHighResCapture() {
        val capture = imageCapture ?: return
        isProcessing = true

        val photoFile = File.createTempFile("bingo_ocr_", ".jpg", context.cacheDir)
        val outputOptions = ImageCapture.OutputFileOptions.Builder(photoFile).build()
        val currentPreviewW = previewSize.width
        val currentPreviewH = previewSize.height
        val (curWFrac, curHFrac) = computeGuideFractions(currentPreviewW, currentPreviewH)
        val priorFrames = synchronized(liveHistoryBuffer) { liveHistoryBuffer.toList() }

        capture.takePicture(
            outputOptions,
            processingExecutor,
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    try {
                        val fullBitmap = BingoImagePreprocessor.loadRotatedBitmap(photoFile)
                        photoFile.delete()

                        if (fullBitmap == null) {
                            ContextCompat.getMainExecutor(context).execute {
                                Toast.makeText(context, context.getString(R.string.camera_read_error), Toast.LENGTH_SHORT).show()
                                viewModel.setTempOcrGrid(BingoCard.createEmpty().grid, 0)
                                isProcessing = false
                                viewModel.navigateTo(Screen.Verify)
                            }
                            return
                        }

                        val cropped = BingoImagePreprocessor.cropToGuideFrame(
                            source = fullBitmap,
                            guideWidthFraction = curWFrac,
                            guideHeightFraction = curHFrac,
                            previewWidth = currentPreviewW,
                            previewHeight = currentPreviewH
                        )
                        if (cropped != fullBitmap) fullBitmap.recycle()

                        BingoImagePreprocessor.runMultiPassOcr(
                            baseBitmap = cropped,
                            recognizer = recognizer,
                            style = style,
                            priorResults = priorFrames
                        ) { mergedResult ->
                            cropped.recycle()
                            ContextCompat.getMainExecutor(context).execute {
                                viewModel.setTempOcrGrid(mergedResult.grid, mergedResult.detectedCount)
                                isProcessing = false
                                viewModel.navigateTo(Screen.Verify)
                            }
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                        photoFile.delete()
                        ContextCompat.getMainExecutor(context).execute {
                            Toast.makeText(context, context.getString(R.string.camera_ocr_error), Toast.LENGTH_SHORT).show()
                            viewModel.setTempOcrGrid(BingoCard.createEmpty().grid, 0)
                            isProcessing = false
                            viewModel.navigateTo(Screen.Verify)
                        }
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    exception.printStackTrace()
                    photoFile.delete()
                    ContextCompat.getMainExecutor(context).execute {
                        Toast.makeText(context, context.getString(R.string.camera_capture_error), Toast.LENGTH_SHORT).show()
                        isProcessing = false
                    }
                }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(stringResource(R.string.camera_title), fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text(
                            text = style.localizedName(),
                            color = Color(0xFFD4AF37),
                            fontSize = 11.sp
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = {
                    IconButton(
                        onClick = { galleryLauncher.launch("image/*") },
                        enabled = !isProcessing
                    ) {
                        Icon(
                            Icons.Default.PhotoLibrary,
                            contentDescription = stringResource(R.string.camera_gallery),
                            tint = Color.White
                        )
                    }
                    if (cameraControl?.cameraInfo?.hasFlashUnit() == true) {
                        IconButton(
                            onClick = {
                                val next = !isTorchOn
                                isTorchOn = next
                                cameraControl?.cameraControl?.enableTorch(next)
                            }
                        ) {
                            Icon(
                                imageVector = if (isTorchOn) Icons.Default.FlashOn else Icons.Default.FlashOff,
                                contentDescription = if (isTorchOn) stringResource(R.string.camera_torch_off) else stringResource(R.string.camera_torch_on),
                                tint = if (isTorchOn) Color(0xFFD4AF37) else Color.White
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFF1E1B2E),
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White
                )
            )
        },
        containerColor = Color(0xFF12101F)
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .onSizeChanged { previewSize = it },
            contentAlignment = Alignment.Center
        ) {
            if (hasCameraPermission) {
                AndroidView(
                    factory = { ctx ->
                        val previewView = PreviewView(ctx).apply {
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                        }

                        @SuppressLint("ClickableViewAccessibility")
                        previewView.setOnTouchListener { _, event ->
                            if (event.action == MotionEvent.ACTION_UP) {
                                val cam = cameraControl
                                if (cam != null) {
                                    val point = previewView.meteringPointFactory.createPoint(event.x, event.y)
                                    val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF)
                                        .setAutoCancelDuration(3, TimeUnit.SECONDS)
                                        .build()
                                    cam.cameraControl.startFocusAndMetering(action)
                                }
                            }
                            true
                        }

                        val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                        cameraProviderFuture.addListener({
                            val cameraProvider = cameraProviderFuture.get()
                            val preview = Preview.Builder().build().also {
                                it.setSurfaceProvider(previewView.surfaceProvider)
                            }

                            val capture = ImageCapture.Builder()
                                .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                                .build()

                            val analysis = ImageAnalysis.Builder()
                                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                .build()

                            analysis.setAnalyzer(cameraExecutor) { imageProxy ->
                                val now = System.currentTimeMillis()
                                if (isProcessing || now - lastAnalysisTimeMs.get() < 450L || !isAnalyzingFrame.compareAndSet(false, true)) {
                                    imageProxy.close()
                                    return@setAnalyzer
                                }
                                lastAnalysisTimeMs.set(now)

                                val mediaImage = imageProxy.image
                                if (mediaImage == null) {
                                    isAnalyzingFrame.set(false)
                                    imageProxy.close()
                                    return@setAnalyzer
                                }

                                val rotation = imageProxy.imageInfo.rotationDegrees
                                val uprightW = if (rotation == 90 || rotation == 270) imageProxy.height else imageProxy.width
                                val uprightH = if (rotation == 90 || rotation == 270) imageProxy.width else imageProxy.height
                                val inputImage = InputImage.fromMediaImage(mediaImage, rotation)
                                val pW = previewSize.width
                                val pH = previewSize.height
                                val (curWFrac, curHFrac) = computeGuideFractions(pW, pH)

                                recognizer.process(inputImage)
                                    .addOnSuccessListener { visionText ->
                                        val croppedTokens = extractTokensInsideGuide(
                                            visionText = visionText,
                                            imageW = uprightW,
                                            imageH = uprightH,
                                            previewW = pW,
                                            previewH = pH,
                                            guideWFrac = curWFrac,
                                            guideHFrac = curHFrac
                                        )
                                        val parsed = BingoOcrParser.parseTokensToBingoResult(croppedTokens, style)
                                        if (parsed.detectedCount >= 6) {
                                            synchronized(liveHistoryBuffer) {
                                                liveHistoryBuffer.add(parsed)
                                                if (liveHistoryBuffer.size > 5) {
                                                    liveHistoryBuffer.removeAt(0)
                                                }
                                                val consensus = BingoOcrParser.mergeResults(liveHistoryBuffer.toList(), style)
                                                ContextCompat.getMainExecutor(ctx).execute {
                                                    liveBestResult = consensus
                                                }
                                            }
                                        }
                                    }
                                    .addOnCompleteListener {
                                        isAnalyzingFrame.set(false)
                                        imageProxy.close()
                                    }
                            }

                            imageCapture = capture

                            try {
                                cameraProvider.unbindAll()
                                val boundCamera = cameraProvider.bindToLifecycle(
                                    lifecycleOwner,
                                    CameraSelector.DEFAULT_BACK_CAMERA,
                                    preview,
                                    capture,
                                    analysis
                                )
                                cameraControl = boundCamera
                            } catch (e: Exception) {
                                e.printStackTrace()
                            }
                        }, ContextCompat.getMainExecutor(ctx))

                        previewView
                    },
                    modifier = Modifier.fillMaxSize()
                )

                val detectedLive = liveBestResult?.detectedCount ?: 0
                val isHighConfidenceLive = detectedLive >= 22
                val frameColor = when {
                    isHighConfidenceLive -> Color(0xFF00E676)
                    detectedLive >= 14 -> Color(0xFFFFD54F)
                    else -> Color(0xFFD4AF37)
                }

                // Máscara oscura exterior + cuadrícula guía 5x5 con proporción correcta en cualquier pantalla
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val frameW = size.width * guideWFrac
                    val frameH = size.height * guideHFrac
                    val left = (size.width - frameW) / 2f
                    val top = (size.height - frameH) / 2f
                    val right = left + frameW
                    val bottom = top + frameH

                    val scrim = Color.Black.copy(alpha = 0.55f)
                    drawRect(scrim, Offset(0f, 0f), Size(size.width, top))
                    drawRect(scrim, Offset(0f, bottom), Size(size.width, size.height - bottom))
                    drawRect(scrim, Offset(0f, top), Size(left, frameH))
                    drawRect(scrim, Offset(right, top), Size(size.width - right, frameH))

                    drawRoundRect(
                        color = frameColor,
                        topLeft = Offset(left, top),
                        size = Size(frameW, frameH),
                        cornerRadius = CornerRadius(24f, 24f),
                        style = Stroke(width = 6f)
                    )

                    val headerH = frameH * 0.14f
                    val gridTop = top + headerH
                    val gridH = frameH - headerH
                    val colW = frameW / 5f
                    val rowH = gridH / 5f
                    val guideLineColor = Color.White.copy(alpha = 0.24f)

                    drawLine(
                        color = frameColor.copy(alpha = 0.5f),
                        start = Offset(left + 8f, gridTop),
                        end = Offset(right - 8f, gridTop),
                        strokeWidth = 2f
                    )
                    for (c in 1..4) {
                        val x = left + colW * c
                        drawLine(
                            color = guideLineColor,
                            start = Offset(x, gridTop),
                            end = Offset(x, bottom - 8f),
                            strokeWidth = 1.5f
                        )
                    }
                    for (r in 1..4) {
                        val y = gridTop + rowH * r
                        drawLine(
                            color = guideLineColor,
                            start = Offset(left + 8f, y),
                            end = Offset(right - 8f, y),
                            strokeWidth = 1.5f
                        )
                    }
                }

                // Indicador superior de estado en vivo
                Column(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 12.dp, start = 16.dp, end = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, frameColor.copy(alpha = 0.7f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (isHighConfidenceLive) {
                                Icon(
                                    Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = Color(0xFF00E676),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Text(
                                text = when {
                                    detectedLive >= 24 -> stringResource(R.string.camera_live_complete)
                                    detectedLive >= 20 -> stringResource(R.string.camera_live_almost, detectedLive)
                                    detectedLive > 0 -> stringResource(R.string.camera_live_detecting, detectedLive)
                                    else -> stringResource(R.string.camera_live_hint)
                                },
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    if (!metrics.isLandscape) {
                        Text(
                            text = stringResource(R.string.camera_focus_tip),
                            color = Color.White.copy(alpha = 0.8f),
                            fontSize = 11.sp
                        )
                    }
                }

                // Controles de captura: en horizontal van al costado derecho para no tapar el recuadro
                val controlsAlignment = if (metrics.isLandscape) Alignment.CenterEnd else Alignment.BottomCenter
                val controlsModifier = if (metrics.isLandscape) {
                    Modifier
                        .align(controlsAlignment)
                        .padding(end = 24.dp)
                } else {
                    Modifier
                        .fillMaxWidth()
                        .align(controlsAlignment)
                        .padding(bottom = 24.dp, start = 20.dp, end = 20.dp)
                }

                Column(
                    modifier = controlsModifier,
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (isProcessing) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color.Black.copy(alpha = 0.85f)),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                CircularProgressIndicator(color = Color(0xFF8A2BE2), modifier = Modifier.size(26.dp))
                                Column {
                                    Text(
                                        text = stringResource(R.string.camera_analyzing),
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp
                                    )
                                    Text(
                                        text = stringResource(R.string.camera_multipass),
                                        color = Color.LightGray,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    } else {
                        val snapshotLive = liveBestResult
                        if (snapshotLive != null && snapshotLive.detectedCount >= 20) {
                            Button(
                                onClick = {
                                    viewModel.setTempOcrGrid(snapshotLive.grid, snapshotLive.detectedCount)
                                    viewModel.navigateTo(Screen.Verify)
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF00C853),
                                    contentColor = Color.Black
                                ),
                                shape = RoundedCornerShape(24.dp),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (metrics.isLandscape) {
                                        stringResource(R.string.camera_use_short, snapshotLive.detectedCount)
                                    } else {
                                        stringResource(R.string.camera_use_fast, snapshotLive.detectedCount)
                                    },
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                            }
                        }

                        Button(
                            onClick = { triggerHighResCapture() },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8A2BE2)),
                            modifier = Modifier
                                .size(76.dp)
                                .clip(CircleShape)
                                .border(3.dp, Color.White, CircleShape),
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            Icon(
                                Icons.Default.Camera,
                                contentDescription = stringResource(R.string.camera_capture),
                                tint = Color.White,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }
                }
            } else {
                Text(
                    text = stringResource(R.string.camera_permission_waiting),
                    color = Color.LightGray,
                    fontSize = 18.sp
                )
            }
        }
    }
}

private fun extractTokensInsideGuide(
    visionText: Text,
    imageW: Int,
    imageH: Int,
    previewW: Int,
    previewH: Int,
    guideWFrac: Float,
    guideHFrac: Float
): List<BingoOcrParser.OcrToken> {
    if (imageW <= 0 || imageH <= 0) return emptyList()

    val imgW = imageW.toFloat()
    val imgH = imageH.toFloat()
    val visibleLeft: Float
    val visibleTop: Float
    val visibleW: Float
    val visibleH: Float

    if (previewW > 0 && previewH > 0) {
        val previewRatio = previewW.toFloat() / previewH.toFloat()
        val imgRatio = imgW / imgH
        if (imgRatio > previewRatio) {
            visibleH = imgH
            visibleW = imgH * previewRatio
            visibleLeft = (imgW - visibleW) / 2f
            visibleTop = 0f
        } else {
            visibleW = imgW
            visibleH = imgW / previewRatio
            visibleLeft = 0f
            visibleTop = (imgH - visibleH) / 2f
        }
    } else {
        visibleLeft = 0f
        visibleTop = 0f
        visibleW = imgW
        visibleH = imgH
    }

    val margin = 0.05f
    val effW = visibleW * (guideWFrac + margin * 2f).coerceAtMost(1f)
    val effH = visibleH * (guideHFrac + margin * 2f).coerceAtMost(1f)
    val minX = visibleLeft + (visibleW - effW) / 2f
    val maxX = minX + effW
    val minY = visibleTop + (visibleH - effH) / 2f
    val maxY = minY + effH

    val tokens = mutableListOf<BingoOcrParser.OcrToken>()
    for (block in visionText.textBlocks) {
        for (line in block.lines) {
            for (element in line.elements) {
                val rect = element.boundingBox ?: continue
                val cx = (rect.left + rect.right) / 2f
                val cy = (rect.top + rect.bottom) / 2f
                if (cx in minX..maxX && cy in minY..maxY) {
                    val trimmed = element.text.trim()
                    if (trimmed.isNotEmpty()) {
                        tokens.add(
                            BingoOcrParser.OcrToken(
                                text = trimmed,
                                left = rect.left.toFloat(),
                                top = rect.top.toFloat(),
                                right = rect.right.toFloat(),
                                bottom = rect.bottom.toFloat()
                            )
                        )
                    }
                }
            }
        }
    }
    return tokens
}
