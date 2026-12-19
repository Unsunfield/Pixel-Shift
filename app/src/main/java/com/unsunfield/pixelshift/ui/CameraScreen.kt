package com.unsunfield.pixelshift.ui

import android.Manifest
import android.annotation.SuppressLint
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.compose.ui.platform.LocalView
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowWidthSizeClass
import kotlin.time.Duration.Companion.milliseconds
import com.unsunfield.pixelshift.ui.theme.PixelShiftTheme
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState

import androidx.camera.core.ImageCapture
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.TotalCaptureResult
import android.graphics.ImageFormat
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Camera
import androidx.compose.material.icons.filled.FlashAuto
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Lock
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.shape.RoundedCornerShape
import coil.compose.AsyncImage
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import kotlinx.coroutines.delay
import androidx.compose.ui.text.style.TextAlign
import java.util.Locale
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.res.stringResource
import com.unsunfield.pixelshift.ui.theme.*
import com.unsunfield.pixelshift.R

import androidx.hilt.navigation.compose.hiltViewModel
import com.unsunfield.pixelshift.domain.*

@OptIn(ExperimentalPermissionsApi::class, ExperimentalMaterial3Api::class)
@Composable
fun CameraScreen(
    onNavigateToSettings: () -> Unit,
    onNavigateToGallery: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: CameraViewModel = hiltViewModel(),
    keyEventViewModel: KeyEventViewModel = hiltViewModel(LocalActivity.current as ComponentActivity)
) {
    val cameraPermissionState = rememberPermissionState(
        Manifest.permission.CAMERA
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    
    val useRawOutput = uiState.captureFormat == CaptureFormat.RAW_DNG && uiState.isRawSupported
    val effectiveAspectRatio = if (useRawOutput) AspectRatio.RATIO_4_3 else uiState.aspectRatio

    @SuppressLint("RestrictedApi")
    val imageCapture = remember(effectiveAspectRatio, useRawOutput, uiState.supportsLensShadingMap) {
        val builder = ImageCapture.Builder()
            .setCaptureMode(
                if (useRawOutput) ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY
                else ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY
            )

        if (useRawOutput) {
            builder.setOutputFormat(ImageCapture.OUTPUT_FORMAT_RAW)
            @OptIn(ExperimentalCamera2Interop::class)
            val extender = Camera2Interop.Extender(builder)
            extender.setCaptureRequestOption(
                CaptureRequest.CONTROL_AE_ANTIBANDING_MODE,
                CaptureRequest.CONTROL_AE_ANTIBANDING_MODE_AUTO
            )
            if (uiState.supportsLensShadingMap) {
                extender.setCaptureRequestOption(
                    CaptureRequest.STATISTICS_LENS_SHADING_MAP_MODE,
                    CaptureRequest.STATISTICS_LENS_SHADING_MAP_MODE_ON
                )
            }
            extender.setSessionCaptureCallback(object : CameraCaptureSession.CaptureCallback() {
                override fun onCaptureCompleted(
                    session: CameraCaptureSession,
                    request: CaptureRequest,
                    result: TotalCaptureResult
                ) {
                    viewModel.onStillCaptureResultReceived(result)
                }
            })
        } else {
            builder
                .setOutputFormat(ImageCapture.OUTPUT_FORMAT_JPEG)
                .setTargetAspectRatio(effectiveAspectRatio.toCameraX())
            // Fix horizontal lines: Enable Antibanding to prevent flicker from artificial light
            @OptIn(ExperimentalCamera2Interop::class)
            Camera2Interop.Extender(builder).setCaptureRequestOption(
                CaptureRequest.CONTROL_AE_ANTIBANDING_MODE,
                CaptureRequest.CONTROL_AE_ANTIBANDING_MODE_AUTO
            )
        }

        builder.build()
    }

    LaunchedEffect(imageCapture, uiState.hardwareShutterEnabled) {
        keyEventViewModel.hardwareShutterEnabled = uiState.hardwareShutterEnabled
        keyEventViewModel.shutterClicks.collect {
            if (!uiState.isCapturing && cameraPermissionState.status.isGranted) {
                viewModel.capture(imageCapture)
            }
        }
    }

    LaunchedEffect(uiState.lastResult) {
        if (uiState.lastResult != null) {
            delay(2500.milliseconds) // Shorter duration
            viewModel.clearLastResult()
        }
    }

    val adaptiveInfo = currentWindowAdaptiveInfo()
    val isExpanded = adaptiveInfo.windowSizeClass.windowWidthSizeClass != WindowWidthSizeClass.COMPACT

    LaunchedEffect(imageCapture, uiState.flashMode) {
        imageCapture.flashMode = uiState.flashMode.mode
    }
    
    val view = LocalView.current
    DisposableEffect(uiState.isCapturing) {
        view.keepScreenOn = uiState.isCapturing
        onDispose {
            view.keepScreenOn = false
        }
    }
    
    val sheetState = rememberModalBottomSheetState()
    var showSheet by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Transparent
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize()) {
            val isPermissionGranted = cameraPermissionState.status.isGranted

            if (isPermissionGranted) {
                Box(modifier = Modifier.fillMaxSize().clipToBounds()) {
                    CameraPreview(
                        modifier = Modifier.fillMaxSize(),
                        imageCapture = imageCapture,
                        aspectRatio = uiState.aspectRatio,
                        isFocusLocked = uiState.isFocusLocked,
                        onMetadataUpdate = viewModel::updateLiveMetadata,
                        onCameraControlUpdate = viewModel::setCameraControl,
                        onFocusTap = viewModel::onFocusTap,
                        onFocusResult = viewModel::onFocusResult,
                        onCameraBound = viewModel::onCameraBound,
                        onRawBindFailed = viewModel::onRawBindFailed
                    )
                    if (uiState.captureFormat == CaptureFormat.JPEG) {
                        AspectRatioOverlay(aspectRatio = uiState.aspectRatio)
                    }

                    uiState.focusPoint?.let { offset ->
                        FocusIndicator(
                            offset = offset,
                            isSuccessful = uiState.focusSuccessful,
                            isLocked = uiState.isFocusLocked
                        )
                    }
                    
                    if (uiState.gridLines) {
                        GridOverlay()
                    }

                    if (uiState.isFocusLocked) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(bottom = 120.dp)
                                .background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
                                .border(1.dp, CameraFocusGreen, RoundedCornerShape(4.dp))
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Default.Lock, null, tint = CameraFocusGreen, modifier = Modifier.size(14.dp))
                                Text(
                                    text = stringResource(R.string.af_ae_locked),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CameraFocusGreen,
                                    letterSpacing = 2.sp
                                )
                            }
                        }
                    }

                    StabilityMeter(
                        stability = uiState.stability,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(start = 16.dp)
                            .padding(top = innerPadding.calculateTopPadding())
                    )

                    FormatBadgeChip(
                        captureFormat = uiState.captureFormat,
                        onClick = {
                            if (!uiState.isCapturing) {
                                val next = if (uiState.captureFormat == CaptureFormat.RAW_DNG) {
                                    CaptureFormat.JPEG
                                } else {
                                    CaptureFormat.RAW_DNG
                                }
                                viewModel.setCaptureFormat(next)
                            }
                        },
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .statusBarsPadding()
                            .padding(top = 8.dp, start = 12.dp)
                    )

                    Text(
                        text = stringResource(R.string.app_name).uppercase(),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .statusBarsPadding()
                            .padding(top = 12.dp),
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = Color.White.copy(alpha = 0.4f),
                            letterSpacing = 4.sp,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                            shadow = Shadow(Color.Black.copy(alpha = 0.5f), Offset(1f, 1f), 4f)
                        )
                    )
                }
            } else {
                Box(
                    modifier = Modifier.fillMaxSize().background(CameraBodyBlack),
                    contentAlignment = Alignment.Center
                ) {
                    // Top Brand Tag
                    Text(
                        text = stringResource(R.string.app_name).uppercase(),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .statusBarsPadding()
                            .padding(top = 12.dp),
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = Color.White.copy(alpha = 0.4f),
                            letterSpacing = 4.sp,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                            shadow = Shadow(Color.Black.copy(alpha = 0.5f), Offset(1f, 1f), 4f)
                        )
                    )

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(24.dp),
                        modifier = Modifier.padding(40.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(120.dp)
                                .drawBehind {
                                    drawCircle(
                                        color = CameraAccentedGrey.copy(alpha = 0.2f),
                                        radius = size.width / 2
                                    )
                                    drawCircle(
                                        color = CameraHighlight.copy(alpha = 0.1f),
                                        radius = size.width / 2.2f,
                                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx())
                                    )
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Camera,
                                contentDescription = null,
                                modifier = Modifier.size(48.dp),
                                tint = CameraTextWhite.copy(alpha = 0.4f)
                            )
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                            text = stringResource(R.string.system_access_required),
                            style = MaterialTheme.typography.labelLarge.copy(
                                color = CameraTextGold,
                                letterSpacing = 2.sp,
                                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                            ),
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = stringResource(R.string.camera_access_rationale),
                            style = MaterialTheme.typography.bodySmall.copy(
                                lineHeight = 18.sp,
                                color = CameraTextWhite.copy(alpha = 0.6f),
                                textAlign = TextAlign.Center
                            )
                        )
                    }

                    MenuItem(
                        selected = true,
                        onClick = { cameraPermissionState.launchPermissionRequest() },
                        label = stringResource(R.string.initialize_camera),
                        modifier = Modifier.width(200.dp)
                    )
                    }
                }
            }

            if (isPermissionGranted) {
                if (isExpanded) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .width(360.dp)
                            .fillMaxHeight()
                            .background(Color.Black.copy(alpha = 0.25f))
                            .drawBehind {
                                drawLine(
                                    color = Color.White.copy(alpha = 0.1f),
                                    start = Offset(0f, 0f),
                                    end = Offset(0f, size.height),
                                    strokeWidth = 1.dp.toPx()
                                )
                            }
                    ) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            // Tech Info Bar for Tablets
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color.Black.copy(alpha = 0.3f))
                                    .padding(horizontal = 24.dp, vertical = 12.dp)
                                    .padding(top = innerPadding.calculateTopPadding()),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                val resLabel = if (uiState.captureFormat == CaptureFormat.RAW_DNG) {
                                    uiState.rawResolutionLabel?.let { "RAW $it" } ?: "RAW"
                                } else {
                                    uiState.resolutionScale.displayName
                                }
                                InfoDisplay(label = "F", value = uiState.aperture, color = CameraTextGold)
                                InfoDisplay(label = "ISO", value = uiState.iso, color = CameraTextGold)
                                InfoDisplay(label = "SHUTTER", value = uiState.shutterSpeed, color = CameraTextGold)
                                InfoDisplay(label = "RES", value = resLabel, color = CameraTextGold)
                            }

                            CameraControls(
                                uiState = uiState,
                                onFrameCountChange = viewModel::setFrameCount,
                                onCaptureClick = { viewModel.capture(imageCapture) },
                                onOpenQuickSettings = { showSheet = true },
                                onNavigateToSettings = onNavigateToSettings,
                                onNavigateToGallery = { _ -> onNavigateToGallery() },
                                onFlashToggle = {
                                    val nextMode = when (uiState.flashMode) {
                                        FlashMode.OFF -> FlashMode.ON
                                        FlashMode.ON -> FlashMode.AUTO
                                        FlashMode.AUTO -> FlashMode.OFF
                                    }
                                    viewModel.setFlashMode(nextMode)
                                },
                                isExpanded = true,
                                modifier = Modifier.padding(24.dp).weight(1f).navigationBarsPadding()
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                    ) {
                        // Tech Info Bar (like Sony camera)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color.Black.copy(alpha = 0.3f))
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            val resLabel = if (uiState.captureFormat == CaptureFormat.RAW_DNG) {
                                uiState.rawResolutionLabel?.let { "RAW $it" } ?: "RAW"
                            } else {
                                uiState.resolutionScale.displayName
                            }
                            InfoDisplay(label = "F", value = uiState.aperture, color = CameraTextGold)
                            InfoDisplay(label = "ISO", value = uiState.iso, color = CameraTextGold)
                            InfoDisplay(label = "SHUTTER", value = uiState.shutterSpeed, color = CameraTextGold)
                            InfoDisplay(label = "RES", value = resLabel, color = CameraTextGold)
                        }
                        
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(260.dp)
                                .background(Color.Black.copy(alpha = 0.3f))
                        ) {
                            CameraControls(
                                uiState = uiState,
                                onFrameCountChange = viewModel::setFrameCount,
                                onCaptureClick = { viewModel.capture(imageCapture) },
                                onOpenQuickSettings = { showSheet = true },
                                onNavigateToSettings = onNavigateToSettings,
                                onNavigateToGallery = { _ -> onNavigateToGallery() },
                                onFlashToggle = {
                                    val nextMode = when (uiState.flashMode) {
                                        FlashMode.OFF -> FlashMode.ON
                                        FlashMode.ON -> FlashMode.AUTO
                                        FlashMode.AUTO -> FlashMode.OFF
                                    }
                                    viewModel.setFlashMode(nextMode)
                                },
                                modifier = Modifier.padding(16.dp).navigationBarsPadding()
                            )
                        }
                    }
                }

                if (uiState.isCapturing) {
                    ProcessingOverlay(
                        status = uiState.processingStatus,
                        progress = uiState.captureProgress,
                        current = uiState.currentFrameCount,
                        total = uiState.totalFrameCount,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            // Subtle Success Notification (Top)
            if (uiState.lastResult != null && uiState.lastResultUri != null) {
                Text(
                    text = uiState.lastResult!!,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 80.dp)
                        .background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = CameraFocusGreen,
                        letterSpacing = 2.sp,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                    )
                )
            }

            // Error Message (Prominent)
            if (uiState.lastResult != null && uiState.lastResultUri == null) {
                Box(
                    modifier = Modifier
                        .padding(16.dp)
                        .align(Alignment.BottomCenter)
                        .padding(bottom = if (isExpanded) 16.dp else 120.dp)
                        .clip(MaterialTheme.shapes.medium)
                        .background(CameraBodyBlack)
                        .border(1.dp, CameraActionRed, MaterialTheme.shapes.medium)
                        .padding(horizontal = 24.dp, vertical = 12.dp)
                ) {
                    Text(
                        text = uiState.lastResult!!,
                        color = CameraActionRed,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                        )
                    )
                }
            }
        }

        if (!uiState.tripodWarningShown) {
            AlertDialog(
                onDismissRequest = { viewModel.dismissTripodWarning() },
                confirmButton = {
                    TextButton(onClick = { viewModel.dismissTripodWarning() }) {
                        Text(stringResource(R.string.i_understand), color = CameraTextGold)
                    }
                },
                title = {
                    Text(
                        stringResource(R.string.professional_capture_advice),
                        style = MaterialTheme.typography.titleMedium,
                        color = CameraTextGold
                    )
                },
                text = {
                    Text(
                        stringResource(R.string.capture_advice_detail),
                        style = MaterialTheme.typography.bodyMedium,
                        color = CameraTextWhite
                    )
                },
                containerColor = CameraBodyBlack,
                shape = RoundedCornerShape(8.dp)
            )
        }

        if (uiState.showUltraResWarning) {
            AlertDialog(
                onDismissRequest = { viewModel.dismissUltraResWarning() },
                confirmButton = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TextButton(
                            onClick = { viewModel.dismissUltraResWarning() },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(R.string.cancel), color = CameraTextWhite.copy(alpha = 0.6f), fontSize = 11.sp)
                        }
                        
                        TextButton(
                            onClick = { viewModel.proceedWithUltraRes(imageCapture) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(R.string.proceed), color = CameraFocusGreen, fontSize = 11.sp)
                        }

                        TextButton(
                            onClick = { 
                                viewModel.disableUltraResWarning()
                                viewModel.proceedWithUltraRes(imageCapture) 
                            },
                            modifier = Modifier.weight(1.2f)
                        ) {
                            Text(stringResource(R.string.dont_show_again), color = CameraTextGold, fontSize = 10.sp, textAlign = TextAlign.Center)
                        }
                    }
                },
                title = {
                    Text(
                        stringResource(R.string.ultra_res_warning_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = CameraTextGold
                    )
                },
                text = {
                    Text(
                        stringResource(R.string.ultra_res_warning_message, uiState.resolutionScale.displayName),
                        style = MaterialTheme.typography.bodyMedium,
                        color = CameraTextWhite
                    )
                },
                containerColor = CameraBodyBlack,
                shape = RoundedCornerShape(8.dp)
            )
        }



        if (showSheet) {
            ModalBottomSheet(
                onDismissRequest = { showSheet = false },
                sheetState = sheetState,
                containerColor = CameraBodyBlack,
                contentColor = CameraTextWhite,
                dragHandle = { BottomSheetDefaults.DragHandle(color = CameraAccentedGrey) }
            ) {
                    QuickSettingsContent(
                        uiState = uiState,
                        onAspectRatioChange = viewModel::setAspectRatio,
                        onResolutionScaleChange = viewModel::setResolutionScale,
                        onFlashModeChange = viewModel::setFlashMode,
                        onCaptureFormatChange = viewModel::setCaptureFormat,
                        modifier = Modifier
                            .fillMaxWidth()
                    )
            }
        }
    }
}

@Composable
fun StabilityMeter(
    stability: Float,
    modifier: Modifier = Modifier
) {
    val color = when {
        stability > 0.7f -> CameraFocusGreen
        stability > 0.4f -> Color.Yellow
        else -> CameraActionRed
    }

    Column(
        modifier = modifier
            .width(6.dp)
            .height(120.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.5f))
            .border(1.dp, CameraHighlight, CircleShape),
        verticalArrangement = Arrangement.Bottom
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(stability)
                .background(
                    brush = Brush.verticalGradient(
                        colors = listOf(color, color.copy(alpha = 0.5f))
                    )
                )
        )
    }
}

@Composable
fun ProcessingOverlay(
    status: String?,
    progress: Float,
    current: Int,
    total: Int,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .background(Color.Black.copy(alpha = 0.3f)),
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.6f))
                .drawBehind {
                    drawLine(CameraTextGold.copy(alpha = 0.5f), Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx())
                }
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.processing_core),
                    style = MaterialTheme.typography.labelSmall.copy(
                        shadow = Shadow(Color.Black, Offset(1f, 1f), 2f)
                    ),
                    color = CameraTextGold,
                    letterSpacing = 1.sp
                )
                Text(
                    text = "FRM $current/$total",
                    style = MaterialTheme.typography.labelSmall.copy(
                        shadow = Shadow(Color.Black, Offset(1f, 1f), 2f)
                    ),
                    color = CameraFocusGreen,
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                )
            }
            
            // Minimal Progress Bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .background(CameraAccentedGrey)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .fillMaxHeight()
                        .background(CameraFocusGreen)
                )
            }

            status?.let {
                Text(
                    text = it.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = CameraTextWhite.copy(alpha = 0.7f),
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                    fontSize = 10.sp
                )
            }
        }
    }
}

@Composable
fun AspectRatioOverlay(
    aspectRatio: AspectRatio,
    modifier: Modifier = Modifier
) {
    if (aspectRatio == AspectRatio.FULL_SCREEN) return

    Canvas(modifier = modifier.fillMaxSize()) {
        val canvasWidth = size.width
        val canvasHeight = size.height
        
        if (aspectRatio == AspectRatio.FULL_SCREEN) return@Canvas

        val isPortrait = canvasHeight > canvasWidth
        val targetRatio = if (isPortrait) {
            1f / aspectRatio.ratio
        } else {
            aspectRatio.ratio
        }
        
        val rectWidth: Float
        val rectHeight: Float
        
        if ((canvasWidth / canvasHeight) > targetRatio) {
            rectHeight = canvasHeight
            rectWidth = canvasHeight * targetRatio
        } else {
            rectWidth = canvasWidth
            rectHeight = canvasWidth / targetRatio
        }
        
        val left = (canvasWidth - rectWidth) / 2
        val top = (canvasHeight - rectHeight) / 2
        
        val path = Path().apply {
            addRect(Rect(0f, 0f, canvasWidth, canvasHeight))
            addRect(Rect(left, top, left + rectWidth, top + rectHeight))
            fillType = PathFillType.EvenOdd
        }
        
        drawPath(path, color = Color.Black.copy(alpha = 0.6f))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CameraControls(
    uiState: CameraUiState,
    onFrameCountChange: (Int) -> Unit,
    onCaptureClick: () -> Unit,
    onOpenQuickSettings: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToGallery: (String?) -> Unit,
    onFlashToggle: () -> Unit,
    isExpanded: Boolean = false,
    modifier: Modifier = Modifier
) {
    val controlSize = if (isExpanded) 64.dp else 48.dp
    val utilitySize = if (isExpanded) 64.dp else 52.dp

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Stepper(
                value = uiState.frameCount,
                onValueChange = onFrameCountChange,
                valueRange = 4..256,
                label = stringResource(R.string.frame_count_label)
            )

            ShutterButton(
                onClick = { if (!uiState.isCapturing) onCaptureClick() },
                isCapturing = uiState.isCapturing
            )

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CameraIconButton(
                    onClick = onOpenQuickSettings,
                    icon = Icons.Default.MoreVert,
                    label = stringResource(R.string.set_label),
                    size = controlSize
                )
                
                Box(modifier = Modifier.height(20.dp), contentAlignment = Alignment.Center) {
                    if (uiState.isCapturing) {
                        CircularProgressIndicator(
                            progress = { uiState.captureProgress },
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = CameraFocusGreen
                        )
                    } else {
                       Text(
                           text = "F:${uiState.frameCount}",
                           style = MaterialTheme.typography.labelSmall.copy(
                               color = CameraFocusGreen,
                               fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                               fontSize = if (isExpanded) 12.sp else 10.sp
                           )
                       )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.weight(1f)) // Dynamic spacing to fill height

        // Professional Bottom Utility Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val flashIcon = when (uiState.flashMode) {
                FlashMode.ON -> Icons.Default.FlashOn
                FlashMode.OFF -> Icons.Default.FlashOff
                FlashMode.AUTO -> Icons.Default.FlashAuto
            }

            CameraIconButton(
                onClick = onFlashToggle,
                icon = flashIcon,
                label = stringResource(R.string.flash_label),
                size = utilitySize
            )


            // Last Photo Thumbnail
            Surface(
                onClick = { onNavigateToGallery(uiState.lastResultUri) },
                shape = RoundedCornerShape(4.dp),
                color = CameraBodyBlack,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f)),
                modifier = Modifier.size(utilitySize)
            ) {
                val thumbModel: Any? = uiState.lastThumbnailBitmap ?: uiState.lastThumbnailUri
                if (thumbModel != null) {
                    AsyncImage(
                        model = thumbModel,
                        contentDescription = stringResource(R.string.gallery_desc),
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.Camera,
                            contentDescription = stringResource(R.string.gallery_desc),
                            tint = CameraTextWhite.copy(alpha = 0.3f)
                        )
                    }
                }
            }

            CameraIconButton(
                onClick = onNavigateToSettings,
                icon = Icons.Default.Settings,
                label = stringResource(R.string.menu_label),
                size = utilitySize
            )
        }
        Spacer(modifier = Modifier.height(if (isExpanded) 16.dp else 8.dp))
    }
}

@Composable
fun FormatBadgeChip(
    captureFormat: CaptureFormat,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isRaw = captureFormat == CaptureFormat.RAW_DNG
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (isRaw) CameraTextGold.copy(alpha = 0.2f) else Color.Black.copy(alpha = 0.45f),
        border = BorderStroke(
            width = 1.dp,
            color = if (isRaw) CameraTextGold else Color.White.copy(alpha = 0.25f)
        ),
        modifier = modifier
    ) {
        Text(
            text = if (isRaw) "${stringResource(R.string.raw_short)} · DNG" else stringResource(R.string.jpeg_short),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            style = MaterialTheme.typography.labelSmall.copy(
                color = if (isRaw) CameraTextGold else CameraTextWhite.copy(alpha = 0.85f),
                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                fontSize = 10.sp,
                letterSpacing = 1.sp
            )
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickSettingsContent(
    uiState: CameraUiState,
    onAspectRatioChange: (AspectRatio) -> Unit,
    onResolutionScaleChange: (ResolutionScale) -> Unit,
    onFlashModeChange: (FlashMode) -> Unit,
    onCaptureFormatChange: (CaptureFormat) -> Unit = {},
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .background(CameraBodyBlack)
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        Text(
            text = stringResource(R.string.quick_configuration),
            style = MaterialTheme.typography.labelSmall.copy(
                color = CameraTextGold,
                letterSpacing = 1.sp,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
            )
        )

        // Output Format (JPEG vs True RAW DNG)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(R.string.output_format_label), color = CameraTextWhite.copy(alpha = 0.5f), fontSize = 10.sp)
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center
            ) {
                MenuItem(
                    selected = uiState.captureFormat == CaptureFormat.JPEG,
                    onClick = { onCaptureFormatChange(CaptureFormat.JPEG) },
                    label = stringResource(R.string.jpeg_short),
                    modifier = Modifier.weight(1f).padding(horizontal = 4.dp)
                )
                MenuItem(
                    selected = uiState.captureFormat == CaptureFormat.RAW_DNG,
                    onClick = { onCaptureFormatChange(CaptureFormat.RAW_DNG) },
                    label = "${stringResource(R.string.raw_short)} (DNG)",
                    modifier = Modifier.weight(1f).padding(horizontal = 4.dp)
                )
            }
            if (uiState.captureFormat == CaptureFormat.RAW_DNG) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.raw_native_sensor_note),
                    color = CameraTextGold.copy(alpha = 0.85f),
                    fontSize = 10.sp,
                    textAlign = TextAlign.Center
                )
            } else if (!uiState.isRawSupported) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.raw_not_supported),
                    color = CameraTextWhite.copy(alpha = 0.45f),
                    fontSize = 10.sp,
                    textAlign = TextAlign.Center
                )
            }
        }

        // Resolution Scale (New Hardware Option)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(R.string.hardware_resolution), color = CameraTextWhite.copy(alpha = 0.5f), fontSize = 10.sp)
            Spacer(modifier = Modifier.height(8.dp))
            
            val resolutions = ResolutionScale.entries
            val chunkedResolutions = resolutions.chunked(4)
            
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                chunkedResolutions.forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        rowItems.forEach { scale ->
                            MenuItem(
                                selected = uiState.resolutionScale == scale,
                                onClick = { onResolutionScaleChange(scale) },
                                label = scale.displayName,
                                modifier = Modifier.weight(1f).padding(horizontal = 4.dp)
                            )
                        }
                        // Add empty spacers if row is not full to maintain alignment
                        if (rowItems.size < 4) {
                            repeat(4 - rowItems.size) {
                                Spacer(modifier = Modifier.weight(1f).padding(horizontal = 4.dp))
                            }
                        }
                    }
                }
            }
        }

        // Aspect Ratio
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(R.string.aspect_ratio_label), color = CameraTextWhite.copy(alpha = 0.5f), fontSize = 10.sp)
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center
            ) {
                AspectRatio.entries.forEach { ratio ->
                    MenuItem(
                        selected = uiState.aspectRatio == ratio,
                        onClick = { onAspectRatioChange(ratio) },
                        label = ratio.displayName,
                        modifier = Modifier.weight(1f).padding(horizontal = 4.dp)
                    )
                }
            }
        }

        // Flash Mode
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(R.string.exposure_flash), color = CameraTextWhite.copy(alpha = 0.5f), fontSize = 10.sp)
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center
            ) {
                FlashMode.entries.forEach { mode ->
                    MenuItem(
                        selected = uiState.flashMode == mode,
                        onClick = { onFlashModeChange(mode) },
                        label = mode.displayName,
                        modifier = Modifier.weight(1f).padding(horizontal = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun FocusIndicator(
    offset: Offset,
    isSuccessful: Boolean,
    isLocked: Boolean,
    modifier: Modifier = Modifier
) {
    val size = 70.dp
    val color = if (isSuccessful || isLocked) CameraFocusGreen else Color.White
    
    Box(
        modifier = modifier
            .offset(
                x = with(androidx.compose.ui.platform.LocalDensity.current) { offset.x.toDp() } - size / 2,
                y = with(androidx.compose.ui.platform.LocalDensity.current) { offset.y.toDp() } - size / 2
            )
            .size(size)
            .border(2.dp, color, RoundedCornerShape(2.dp))
    )
}

@Composable
fun GridOverlay(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val width = size.width
        val height = size.height
        
        val strokeWidth = 1.dp.toPx()
        val color = Color.White.copy(alpha = 0.5f)
        
        // Vertical lines
        drawLine(color, Offset(width / 3, 0f), Offset(width / 3, height), strokeWidth)
        drawLine(color, Offset(2 * width / 3, 0f), Offset(2 * width / 3, height), strokeWidth)
        
        // Horizontal lines
        drawLine(color, Offset(0f, height / 3), Offset(width, height / 3), strokeWidth)
        drawLine(color, Offset(0f, 2 * height / 3), Offset(width, 2 * height / 3), strokeWidth)
    }
}

@Preview(showBackground = true)
@Composable
fun CameraScreenPreview() {
    PixelShiftTheme {
        CameraScreen(onNavigateToSettings = {}, onNavigateToGallery = {})
    }
}
