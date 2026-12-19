package com.unsunfield.pixelshift.ui

import android.app.Application
import android.content.ContentValues
import com.unsunfield.pixelshift.R
import android.provider.MediaStore
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.asCoroutineDispatcher
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.media.MediaScannerConnection
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import java.text.SimpleDateFormat
import java.util.*
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import android.annotation.SuppressLint
import android.os.Build
import android.util.Range
import androidx.annotation.OptIn
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.TotalCaptureResult
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.DngCreator
import android.hardware.camera2.CameraManager
import android.media.Image
import androidx.camera.camera2.interop.Camera2CameraInfo
import android.graphics.ImageFormat
import kotlin.math.sqrt
import androidx.core.net.toUri
import androidx.camera.core.CameraControl
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import android.hardware.camera2.CaptureRequest
import java.io.File
import androidx.compose.ui.geometry.Offset
import com.unsunfield.pixelshift.domain.*
import com.unsunfield.pixelshift.data.*
import com.unsunfield.pixelshift.utils.*
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject

data class CameraUiState(
    val aspectRatio: AspectRatio = AspectRatio.RATIO_4_3,
    val frameCount: Int = 4,
    val isCapturing: Boolean = false,
    val currentFrameCount: Int = 0,
    val totalFrameCount: Int = 0,
    val captureProgress: Float = 0f,
    val processingStatus: String? = null,
    val lastResult: String? = null,
    val lastResultUri: String? = null,
    val lastThumbnailUri: Uri? = null,
    val aperture: String = "1.8",
    val iso: String = "100",
    val shutterSpeed: String = "1/125",
    val resolutionScale: ResolutionScale = ResolutionScale.MID,
    val highQualityMerge: Boolean = false,
    val flashMode: FlashMode = FlashMode.OFF,
    val stability: Float = 1.0f,
    val gridLines: Boolean = false,
    val processingMode: ProcessingMode = ProcessingMode.HYBRID,
    val tripodWarningShown: Boolean = true,
    val isNightMode: Boolean = false,
    val isLightBalanceEnabled: Boolean = false,
    val hardwareShutterEnabled: Boolean = false,
    val antiGhostingEnabled: Boolean = false,
    val isFocusLocked: Boolean = false,
    val focusPoint: Offset? = null,
    val isFocusing: Boolean = false,
    val focusSuccessful: Boolean = false,
    val showUltraResWarning: Boolean = false,
    val ultraResWarningEnabled: Boolean = false,
    val showRamWarning: Boolean = false,
    val ramOptimizationEnabled: Boolean = true,
    val captureFormat: CaptureFormat = CaptureFormat.JPEG,
    val isRawSupported: Boolean = false,
    val rawResolutionLabel: String? = null,
    val supportsLensShadingMap: Boolean = true,
    val lastThumbnailBitmap: Bitmap? = null
)

@HiltViewModel
class CameraViewModel @Inject constructor(
    application: Application,
    private val settingsRepository: SettingsRepository,
    private val stabilityManager: StabilityManager,
    private val imageProcessor: ImageProcessor,
    private val mediaRepository: MediaRepository,
    private val ramManager: RamManager
) : AndroidViewModel(application) {
    private val _uiState = MutableStateFlow(CameraUiState())
    private var activeCameraCharacteristics: CameraCharacteristics? = null
    private var rawCapabilityChecked: Boolean = false
    private val stillCaptureResultsByTimestamp = ConcurrentHashMap<Long, TotalCaptureResult>()
    private var lastStillCaptureResult: TotalCaptureResult? = null
    private var exposureCompensationRange: Range<Int> = Range(-12, 12)

    init {
        probeBackCameraRawCapability()
        viewModelScope.launch {
            settingsRepository.settingsFlow.collect { settings ->
                val effectiveFormat = if (rawCapabilityChecked && !_uiState.value.isRawSupported) {
                    CaptureFormat.JPEG
                } else {
                    settings.captureFormat
                }
                _uiState.value = _uiState.value.copy(
                    aspectRatio = settings.aspectRatio,
                    frameCount = settings.frameCount,
                    resolutionScale = settings.resolutionScale,
                    highQualityMerge = settings.highQualityMerge,
                    flashMode = settings.flashMode,
                    gridLines = settings.gridLines,
                    processingMode = settings.processingMode,
                    tripodWarningShown = settings.tripodWarningShown,
                    isNightMode = settings.isNightMode,
                    isLightBalanceEnabled = settings.isLightBalanceEnabled,
                    hardwareShutterEnabled = settings.hardwareShutterEnabled,
                    antiGhostingEnabled = settings.antiGhostingEnabled,
                    ultraResWarningEnabled = settings.ultraResWarningEnabled,
                    ramOptimizationEnabled = settings.ramOptimizationEnabled,
                    captureFormat = effectiveFormat
                )
            }
        }
    }
    
    private var cameraControl: CameraControl? = null
    private var focusTimerJob: kotlinx.coroutines.Job? = null
    
    fun setCameraControl(control: CameraControl) {
        this.cameraControl = control
    }

    private fun checkLensShadingMapSupport(chars: CameraCharacteristics): Boolean {
        val modes = chars.get(CameraCharacteristics.STATISTICS_INFO_AVAILABLE_LENS_SHADING_MAP_MODES)
        return modes?.contains(CameraCharacteristics.STATISTICS_LENS_SHADING_MAP_MODE_ON) ?: true
    }

    private fun probeBackCameraRawCapability() {
        val chars = findBackCameraCharacteristics() ?: return
        activeCameraCharacteristics = chars
        val caps = chars.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
        val hasRawCap = caps?.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW) == true
        val rawSizes = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            ?.getOutputSizes(ImageFormat.RAW_SENSOR)
        val rawSupported = hasRawCap && rawSizes?.isNotEmpty() == true
        rawCapabilityChecked = true
        _uiState.value = _uiState.value.copy(
            isRawSupported = rawSupported,
            rawResolutionLabel = if (rawSupported) computeRawResolutionLabel(chars) else null,
            supportsLensShadingMap = checkLensShadingMapSupport(chars)
        )
    }

    private fun findBackCameraCharacteristics(): CameraCharacteristics? {
        return try {
            val cameraManager = getApplication<Application>().getSystemService(Context.CAMERA_SERVICE) as CameraManager
            for (id in cameraManager.cameraIdList) {
                val chars = cameraManager.getCameraCharacteristics(id)
                if (chars.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK) {
                    return chars
                }
            }
            cameraManager.cameraIdList.firstOrNull()?.let { cameraManager.getCameraCharacteristics(it) }
        } catch (e: Exception) {
            android.util.Log.w("PixelShift", "Failed to probe camera characteristics: ${e.message}")
            null
        }
    }

    private fun computeRawResolutionLabel(chars: CameraCharacteristics): String? {
        val map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP) ?: return null
        val sizes = map.getOutputSizes(ImageFormat.RAW_SENSOR) ?: return null
        val maxSize = sizes.maxByOrNull { it.width.toLong() * it.height.toLong() } ?: return null
        val mp = ((maxSize.width.toLong() * maxSize.height.toLong()) / 1_000_000.0).toInt()
        return if (mp > 0) "${mp}MP" else "${maxSize.width}x${maxSize.height}"
    }

    fun onFocusTap(offset: Offset, isLongPress: Boolean = false) {
        focusTimerJob?.cancel()
        
        _uiState.value = _uiState.value.copy(
            focusPoint = offset,
            isFocusing = true,
            focusSuccessful = false
        )

        // If it's a long press, we toggle focus lock which might keep the square
        if (isLongPress) {
            toggleFocusLock()
        }

        focusTimerJob = viewModelScope.launch {
            // Give some time for AF to actually work before clearing if not locked
            if (!isLongPress && !_uiState.value.isFocusLocked) {
                delay(3000)
                _uiState.value = _uiState.value.copy(focusPoint = null)
            }
        }
    }

    fun onFocusResult(success: Boolean) {
        _uiState.value = _uiState.value.copy(
            isFocusing = false,
            focusSuccessful = success
        )
        
        // If focus was successful and we are NOT locked, we start the 3s countdown now
        // If we are locked, we keep it green.
        if (!_uiState.value.isFocusLocked) {
            focusTimerJob?.cancel()
            focusTimerJob = viewModelScope.launch {
                delay(3000)
                _uiState.value = _uiState.value.copy(focusPoint = null)
            }
        }
    }

    fun toggleFocusLock() {
        val newState = !_uiState.value.isFocusLocked
        _uiState.value = _uiState.value.copy(isFocusLocked = newState)
        
        cameraControl?.let { control ->
            if (newState) {
                // Locked
            } else {
                // Unlock: Reset to auto and start timer to hide square
                control.cancelFocusAndMetering()
                focusTimerJob?.cancel()
                focusTimerJob = viewModelScope.launch {
                    delay(3000)
                    _uiState.value = _uiState.value.copy(focusPoint = null)
                }
            }
        }
    }

    val uiState: StateFlow<CameraUiState> = combine(
        settingsRepository.settingsFlow,
        _uiState,
        stabilityManager.stabilityFlow
    ) { persisted: CameraSettings, transient: CameraUiState, stability: Float ->
        transient.copy(
            aspectRatio = persisted.aspectRatio,
            frameCount = persisted.frameCount,
            highQualityMerge = persisted.highQualityMerge,
            gridLines = persisted.gridLines,
            flashMode = persisted.flashMode,
            resolutionScale = persisted.resolutionScale,
            processingMode = persisted.processingMode,
            tripodWarningShown = persisted.tripodWarningShown,
            isNightMode = persisted.isNightMode,
            isLightBalanceEnabled = persisted.isLightBalanceEnabled,
            hardwareShutterEnabled = persisted.hardwareShutterEnabled,
            antiGhostingEnabled = persisted.antiGhostingEnabled,
            ultraResWarningEnabled = persisted.ultraResWarningEnabled,
            ramOptimizationEnabled = persisted.ramOptimizationEnabled,
            captureFormat = if (rawCapabilityChecked && !transient.isRawSupported) {
                CaptureFormat.JPEG
            } else {
                persisted.captureFormat
            },
            stability = stability
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = CameraUiState()
    )

    private val cameraExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private val gpuDispatcher = Executors.newSingleThreadExecutor().asCoroutineDispatcher()

    fun setAspectRatio(ratio: AspectRatio) {
        _uiState.value = _uiState.value.copy(aspectRatio = ratio)
        viewModelScope.launch {
            settingsRepository.updateAspectRatio(ratio)
        }
    }

    fun setFrameCount(count: Int) {
        val validatedCount = count.coerceIn(4, 256)
        _uiState.value = _uiState.value.copy(frameCount = validatedCount)
        viewModelScope.launch {
            settingsRepository.updateFrameCount(validatedCount)
        }
    }

    fun setHighQualityMerge(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(highQualityMerge = enabled)
        viewModelScope.launch {
            settingsRepository.updateHighQualityMerge(enabled)
        }
    }

    fun setNightMode(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(isNightMode = enabled)
        viewModelScope.launch {
            settingsRepository.updateNightMode(enabled)
            // If night mode is enabled, increase default frame count for better stacking
            if (enabled && uiState.value.frameCount < 8) {
                setFrameCount(8)
            }
        }
    }

    fun setLightBalanceEnabled(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(isLightBalanceEnabled = enabled)
        viewModelScope.launch {
            settingsRepository.updateLightBalanceEnabled(enabled)
            // Light Balance works best with more frames
            if (enabled && uiState.value.frameCount < 12) {
                setFrameCount(12)
            }
        }
    }

    fun setHardwareShutterEnabled(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(hardwareShutterEnabled = enabled)
        viewModelScope.launch {
            settingsRepository.updateHardwareShutterEnabled(enabled)
        }
    }

    fun setAntiGhostingEnabled(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(antiGhostingEnabled = enabled)
        viewModelScope.launch {
            settingsRepository.updateAntiGhostingEnabled(enabled)
        }
    }

    fun setGridLines(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(gridLines = enabled)
        viewModelScope.launch {
            settingsRepository.updateGridLines(enabled)
        }
    }

    fun setFlashMode(mode: FlashMode) {
        _uiState.value = _uiState.value.copy(flashMode = mode)
        viewModelScope.launch {
            settingsRepository.updateFlashMode(mode)
        }
    }

    fun setResolutionScale(scale: ResolutionScale) {
        _uiState.value = _uiState.value.copy(resolutionScale = scale)
        viewModelScope.launch {
            settingsRepository.updateResolutionScale(scale)
        }
    }

    fun setProcessingMode(mode: ProcessingMode) {
        _uiState.value = _uiState.value.copy(processingMode = mode)
        viewModelScope.launch {
            settingsRepository.updateProcessingMode(mode)
        }
    }


    fun dismissTripodWarning() {
        _uiState.value = _uiState.value.copy(tripodWarningShown = true)
        viewModelScope.launch {
            settingsRepository.updateTripodWarningShown(true)
        }
    }


    fun setRamOptimizationEnabled(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(ramOptimizationEnabled = enabled)
        viewModelScope.launch {
            settingsRepository.updateRamOptimizationEnabled(enabled)
        }
    }

    fun setCaptureFormat(format: CaptureFormat) {
        if (format == CaptureFormat.RAW_DNG && !_uiState.value.isRawSupported) {
            _uiState.value = _uiState.value.copy(
                lastResult = getApplication<Application>().getString(R.string.raw_not_supported)
            )
            return
        }
        _uiState.value = _uiState.value.copy(captureFormat = format)
        viewModelScope.launch {
            settingsRepository.updateCaptureFormat(format)
        }
    }

    fun onCameraBound(
        characteristics: CameraCharacteristics,
        isRawSupported: Boolean,
        evRange: Range<Int>
    ) {
        activeCameraCharacteristics = characteristics
        exposureCompensationRange = evRange
        rawCapabilityChecked = true
        val rawLabel = if (isRawSupported) computeRawResolutionLabel(characteristics) else null
        val currentFormat = _uiState.value.captureFormat
        val nextFormat = if (!isRawSupported && currentFormat == CaptureFormat.RAW_DNG) {
            CaptureFormat.JPEG
        } else {
            currentFormat
        }
        _uiState.value = _uiState.value.copy(
            isRawSupported = isRawSupported,
            rawResolutionLabel = rawLabel,
            supportsLensShadingMap = checkLensShadingMapSupport(characteristics),
            captureFormat = nextFormat
        )
        if (!isRawSupported && currentFormat == CaptureFormat.RAW_DNG) {
            viewModelScope.launch {
                settingsRepository.updateCaptureFormat(CaptureFormat.JPEG)
            }
        }
    }

    fun onRawBindFailed() {
        _uiState.value = _uiState.value.copy(
            captureFormat = CaptureFormat.JPEG,
            isRawSupported = false,
            rawResolutionLabel = null,
            lastResult = getApplication<Application>().getString(R.string.raw_not_supported)
        )
        viewModelScope.launch {
            settingsRepository.updateCaptureFormat(CaptureFormat.JPEG)
        }
    }

    private var lastCaptureResult: TotalCaptureResult? = null

    fun onStillCaptureResultReceived(result: TotalCaptureResult) {
        val timestamp = result.get(CaptureResult.SENSOR_TIMESTAMP)
        if (timestamp != null) {
            stillCaptureResultsByTimestamp[timestamp] = result
            if (stillCaptureResultsByTimestamp.size > 64) {
                val oldestKey = stillCaptureResultsByTimestamp.keys.minOrNull()
                if (oldestKey != null) {
                    stillCaptureResultsByTimestamp.remove(oldestKey)
                }
            }
        }
        lastStillCaptureResult = result
        lastCaptureResult = result
        updateLiveMetadata(
            aperture = result.get(CaptureResult.LENS_APERTURE),
            iso = result.get(CaptureResult.SENSOR_SENSITIVITY),
            shutterSpeed = result.get(CaptureResult.SENSOR_EXPOSURE_TIME),
            result = result
        )
    }

    fun updateLiveMetadata(aperture: Float?, iso: Int?, shutterSpeed: Long?, result: TotalCaptureResult?) {
        lastCaptureResult = result
        if (result != null &&
            result.get(CaptureResult.CONTROL_CAPTURE_INTENT) == CaptureRequest.CONTROL_CAPTURE_INTENT_STILL_CAPTURE
        ) {
            val timestamp = result.get(CaptureResult.SENSOR_TIMESTAMP)
            if (timestamp != null) {
                stillCaptureResultsByTimestamp[timestamp] = result
                if (stillCaptureResultsByTimestamp.size > 64) {
                    val oldestKey = stillCaptureResultsByTimestamp.keys.minOrNull()
                    if (oldestKey != null) {
                        stillCaptureResultsByTimestamp.remove(oldestKey)
                    }
                }
            }
            lastStillCaptureResult = result
        }

        val newAperture = aperture?.let { "%.1f".format(it) } ?: "1.8"
        val newIso = iso?.toString() ?: "100"
        val newShutter = shutterSpeed?.let {
            val ss = 1.0 / (it / 1_000_000_000.0)
            if (ss >= 1.0) "1/${ss.toInt()}" else "%.1f\"".format(1.0 / ss)
        } ?: "1/125"

        val current = _uiState.value
        if (current.aperture != newAperture || current.iso != newIso || current.shutterSpeed != newShutter) {
            _uiState.value = current.copy(
                aperture = newAperture,
                iso = newIso,
                shutterSpeed = newShutter
            )
        }
    }

    fun clearLastResult() {
        _uiState.value = _uiState.value.copy(lastResult = null, lastResultUri = null)
    }

    fun capture(imageCapture: ImageCapture) {
        val state = uiState.value
        if (state.isCapturing) return
        
        // 1. RAM Optimization
        if (state.ramOptimizationEnabled) {
            ramManager.killBackgroundProcesses()
        }

        // True RAW (DNG) path: native sensor resolution, never JPEG upscaling or ultra-res warning
        if (state.captureFormat == CaptureFormat.RAW_DNG) {
            startRawCaptureSequence(imageCapture)
            return
        }

        // 2. Ultra Resolution Warning Check (Show on first click)
        if (state.ultraResWarningEnabled && state.resolutionScale.megapixels >= 200 && !state.showUltraResWarning) {
            if (state.stability < 0.35f) {
                _uiState.value = _uiState.value.copy(
                    lastResult = getApplication<Application>().getString(R.string.device_unstable)
                )
                return
            }
            _uiState.value = _uiState.value.copy(showUltraResWarning = true)
            return
        }

        // 2. Handle second click as Proceed if warning is already shown
        if (state.showUltraResWarning) {
            proceedWithUltraRes(imageCapture)
            return
        }

        // 3. Proceed to Capture
        startCaptureSequence(imageCapture)
    }

    fun dismissUltraResWarning() {
        _uiState.value = _uiState.value.copy(showUltraResWarning = false)
    }

    fun proceedWithUltraRes(imageCapture: ImageCapture) {
        _uiState.value = _uiState.value.copy(showUltraResWarning = false)
        startCaptureSequence(imageCapture)
    }

    fun disableUltraResWarning() {
        _uiState.value = _uiState.value.copy(showUltraResWarning = false, ultraResWarningEnabled = false)
        viewModelScope.launch {
            settingsRepository.updateUltraResWarningEnabled(false)
        }
    }


    private fun startCaptureSequence(imageCapture: ImageCapture) {
        val state = uiState.value

        // 1. Stability Check for actual capture - slightly more lenient for hardware button clicks
        if (state.stability < 0.3f) {
            _uiState.value = _uiState.value.copy(
                lastResult = getApplication<Application>().getString(R.string.device_unstable),
                showUltraResWarning = false
            )
            return
        }

        // 2. Minimum Frame Check for High Resolution
        val minFrames = when (state.resolutionScale) {
            ResolutionScale.ULTRA_600 -> 64
            ResolutionScale.ULTRA_500 -> 48
            ResolutionScale.ULTRA_400 -> 32
            ResolutionScale.ULTRA_300 -> 24
            ResolutionScale.ULTRA_200 -> 16
            ResolutionScale.HIGH -> 8
            else -> 4
        }

        if (state.frameCount < minFrames) {
            _uiState.value = _uiState.value.copy(
                lastResult = getApplication<Application>().getString(
                    R.string.min_frames_required, 
                    minFrames, 
                    state.resolutionScale.displayName
                )
            )
            return
        }

        val totalFrames = state.frameCount

        _uiState.value = _uiState.value.copy(
            isCapturing = true,
            captureProgress = 0f,
            currentFrameCount = 0,
            totalFrameCount = totalFrames,
            processingStatus = getApplication<Application>().getString(R.string.initializing_pixel_shift),
            lastResult = null,
            showUltraResWarning = false // Hide warning if it was shown
        )

        viewModelScope.launch {
            var gpuSession: GpuPixelShiftEngine.ProcessingSession? = null
            var cpuStrips: List<Bitmap>? = null
            var cpuCanvases: List<Canvas>? = null
            
            val frameTypes = mutableListOf<Int>()
            var captureSuccessCount = 0
            var scaleFactor = 1.0f
            var offsets: List<Pair<Float, Float>> = emptyList()
            var finalWidth = 0
            var finalHeight = 0
            
            val state = uiState.value
            val lightBalanceEnabled = state.isLightBalanceEnabled

            try {
                for (i in 0 until totalFrames) {
                    updateStatus(getApplication<Application>().getString(R.string.capturing_frame, i + 1, totalFrames))
                    
                    // 1. Exposure Adjustment
                    val (evIndex, type) = if (lightBalanceEnabled && cameraControl != null) {
                        when {
                            i < totalFrames * 0.2 -> -12 to 0
                            i < totalFrames * 0.4 -> -6 to 3
                            i > totalFrames * 0.8 -> 4 to 2
                            else -> 0 to 1
                        }
                    } else {
                        0 to 1
                    }
                    
                    frameTypes.add(type)
                    if (lightBalanceEnabled) {
                        cameraControl?.setExposureCompensationIndex(evIndex.coerceIn(-12, 12))
                        delay(if (evIndex != 0) 80.milliseconds else 40.milliseconds)
                    }

                    // 2. Capture and Decode
                    val image = takeSingleCapture(imageCapture)
                    val bitmap = withContext(Dispatchers.Default) {
                        imageProcessor.decodeAndRotateImage(image)
                    }
                    image.close()
                    
                    if (bitmap == null) {
                        throw Exception("Failed to decode frame ${i + 1}")
                    }

                    // 3. Initialize Session (on First Frame)
                    if (i == 0) {
                        // Determine optimal scale and processing mode
                        val gpuScale = imageProcessor.calculateScaleFactor(bitmap, state.resolutionScale, state.aspectRatio, totalFrames, ProcessingMode.GPU)
                        val cpuScale = imageProcessor.calculateScaleFactor(bitmap, state.resolutionScale, state.aspectRatio, totalFrames, ProcessingMode.CPU)
                        
                        // HYBRID / SMART ENGINE LOGIC
                        val forceCpu = when (state.processingMode) {
                            ProcessingMode.CPU -> true
                            ProcessingMode.GPU -> (gpuScale < cpuScale * 0.8f) // Fallback only if GPU clips too much
                            ProcessingMode.HYBRID -> {
                                // Hybrid is smarter: Use CPU for very high resolutions to ensure 1:1 detail, 
                                // or if frame count is extreme (>128) to maintain stability.
                                state.resolutionScale.megapixels >= 200 || totalFrames > 128 || (gpuScale < cpuScale * 0.95f)
                            }
                        }
                        
                        scaleFactor = if (forceCpu) cpuScale else gpuScale
                        offsets = imageProcessor.generateUltraPixelShiftOffsets(totalFrames, scaleFactor)
                        
                        finalWidth = (bitmap.width * scaleFactor).toInt()
                        finalHeight = (bitmap.height * scaleFactor).toInt()

                        if (!forceCpu) {
                            try {
                                gpuSession = withContext(gpuDispatcher) {
                                    imageProcessor.createGpuSession(
                                        width = finalWidth,
                                        height = finalHeight,
                                        isNightMode = state.isNightMode,
                                        isHdrActive = state.isLightBalanceEnabled,
                                        isAntiGhosting = state.antiGhostingEnabled,
                                        scale = scaleFactor
                                    )
                                }
                            } catch (e: Exception) {
                                android.util.Log.w("PixelShift", "GPU Session init failed: ${e.message}")
                            }
                        }

                        if (gpuSession == null) {
                            // Parallel CPU Fallback init: Split into vertical strips for multi-core processing
                            val numCores = Runtime.getRuntime().availableProcessors().coerceIn(2, 8)
                            val stripWidth = finalWidth / numCores
                            
                            cpuStrips = (0 until numCores).map { stripIndex ->
                                val w = if (stripIndex == numCores - 1) finalWidth - (stripIndex * stripWidth) else stripWidth
                                Bitmap.createBitmap(w, finalHeight, Bitmap.Config.ARGB_8888)
                            }
                            cpuCanvases = cpuStrips.map { Canvas(it) }
                        }
                    }

                    // 4. Process Frame
                    if (gpuSession != null) {
                        withContext(gpuDispatcher) {
                            gpuSession.addFrame(bitmap, i, offsets[i], type)
                        }
                    } else if (cpuCanvases != null) {
                        // MULTI-THREADED CPU BLENDING
                        val alpha = Math.round(255f / (i + 1)).coerceIn(1, 255)
                        val stripWidth = finalWidth / cpuCanvases.size
                        
                        // Process all strips in parallel with thread-local Paint (no AA/dither seams)
                        cpuCanvases.indices.map { index ->
                            async(Dispatchers.Default) {
                                val canvas = cpuCanvases[index]
                                val stripPaint = Paint().apply {
                                    isAntiAlias = false
                                    isFilterBitmap = true
                                    isDither = false
                                    this.alpha = alpha
                                }
                                val matrix = Matrix()
                                matrix.postScale(scaleFactor, scaleFactor)
                                matrix.postTranslate(offsets[i].first - (index * stripWidth), offsets[i].second)
                                canvas.drawBitmap(bitmap, matrix, stripPaint)
                            }
                        }.awaitAll()
                    }

                    bitmap.recycle() // MEMORY SAFETY: Recycle immediately!
                    captureSuccessCount++

                    withContext(Dispatchers.Main) {
                        _uiState.value = _uiState.value.copy(
                            captureProgress = (captureSuccessCount.toFloat() / totalFrames) * 0.5f,
                            currentFrameCount = captureSuccessCount
                        )
                    }
                    
                    if (i < (totalFrames - 1)) {
                        delay(30.milliseconds) 
                    }
                }

                // 5. Finalize and Save
                val actualMP = (finalWidth.toDouble() * finalHeight.toDouble() / 1_000_000.0).toInt()
                updateStatus(getApplication<Application>().getString(R.string.reconstructing_details, "${actualMP}MP"))
                
                val cropRect = imageProcessor.calculateCropBounds(finalWidth, finalHeight, state.aspectRatio)
                val targetWidth = cropRect.width()
                val targetHeight = cropRect.height()
                
                System.gc() // Aggressive GC before allocating the giant result bitmap

                var finalBitmap = if (gpuSession != null) {
                    val fullBitmap = withContext(gpuDispatcher) { gpuSession.finalize() }
                    if (fullBitmap != null) {
                        val cropped = Bitmap.createBitmap(fullBitmap, cropRect.left, cropRect.top, targetWidth, targetHeight)
                        if (cropped != fullBitmap) fullBitmap.recycle()
                        cropped
                    } else null
                } else if (cpuStrips != null) {
                    // Stitch strips together into the target cropped size from the start
                    val stitched = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
                    val canvas = Canvas(stitched)
                    var currentFullX = 0f
                    cpuStrips.forEach { strip ->
                        // Adjust translation to account for the crop offset
                        canvas.drawBitmap(strip, currentFullX - cropRect.left, -cropRect.top.toFloat(), null)
                        currentFullX += strip.width
                        strip.recycle() // Recycle immediately after stitching
                    }
                    stitched
                } else {
                    null
                }
                
                if (finalBitmap != null) {
                    withContext(Dispatchers.Default) {
                        // Only run post-enhancement when CPU path was used; GPU session already ran final shader pass.
                        if (gpuSession == null) {
                            val useTiledGpuEnhancement = state.processingMode != ProcessingMode.CPU
                            val enhanced = imageProcessor.applyUltraSharpnessEnhancement(
                                finalBitmap,
                                scaleFactor,
                                useTiledGpu = useTiledGpuEnhancement
                            )
                            if (enhanced != finalBitmap) {
                                finalBitmap.recycle()
                                finalBitmap = enhanced
                            }
                        }
                        
                        // Get characteristics for DNG if needed
                        val cameraManager = getApplication<Application>().getSystemService(Context.CAMERA_SERVICE) as CameraManager
                        val characteristics = lastCaptureResult?.let { 
                            // This is a bit of a hack to get the ID, but lastCaptureResult should have it or we can assume "0"
                            cameraManager.getCameraCharacteristics("0") 
                        }

                        val result = mediaRepository.saveBitmap(
                            finalBitmap, 
                            "JPG",
                            lastCaptureResult,
                            characteristics
                        )
                        finalBitmap.recycle() // Recycle after saving

                        withContext(Dispatchers.Main) {
                            val resMsg = if (result != null) {
                                getApplication<Application>().getString(R.string.pixel_shift_saved)
                            } else {
                                getApplication<Application>().getString(R.string.capture_failed)
                            }
                            _uiState.value = _uiState.value.copy(
                                lastResult = resMsg,
                                lastResultUri = result?.second?.toString(),
                                lastThumbnailUri = result?.second,
                                lastThumbnailBitmap = null,
                                captureProgress = 1.0f,
                                isCapturing = false,
                                processingStatus = null
                            )
                        }
                    }
                } else {
                    throw Exception("Failed to finalize high-res image (GPU may have crashed)")
                }
            } catch (e: Exception) {
                android.util.Log.e("PixelShift", "Streaming capture error: ${e.message}")
                withContext(Dispatchers.Main) {
                    _uiState.value = _uiState.value.copy(
                        lastResult = "Error: ${e.message}",
                        isCapturing = false,
                        processingStatus = null
                    )
                }
                cpuStrips?.forEach { it.recycle() }
            } finally {
                withContext(gpuDispatcher) {
                    gpuSession?.release()
                }
                withContext(Dispatchers.Main) {
                    if (_uiState.value.isCapturing) {
                        _uiState.value = _uiState.value.copy(isCapturing = false, processingStatus = null)
                    }
                }
            }
        }
    }

    private fun startRawCaptureSequence(imageCapture: ImageCapture) {
        val state = uiState.value

        if (state.stability < 0.3f) {
            _uiState.value = _uiState.value.copy(
                lastResult = getApplication<Application>().getString(R.string.device_unstable),
                showUltraResWarning = false
            )
            return
        }

        if (!state.isRawSupported || imageCapture.outputFormat != ImageCapture.OUTPUT_FORMAT_RAW) {
            _uiState.value = _uiState.value.copy(
                lastResult = getApplication<Application>().getString(R.string.raw_not_supported),
                showUltraResWarning = false
            )
            return
        }

        val characteristics = activeCameraCharacteristics ?: findBackCameraCharacteristics()
        if (characteristics == null) {
            _uiState.value = _uiState.value.copy(
                lastResult = getApplication<Application>().getString(R.string.raw_not_supported),
                showUltraResWarning = false
            )
            return
        }

        val totalFrames = state.frameCount.coerceAtLeast(1)
        val lightBalanceEnabled = state.isLightBalanceEnabled
        val antiGhostingEnabled = state.antiGhostingEnabled

        _uiState.value = _uiState.value.copy(
            isCapturing = true,
            captureProgress = 0f,
            currentFrameCount = 0,
            totalFrameCount = totalFrames,
            processingStatus = getApplication<Application>().getString(R.string.capturing_raw_frame, 1, totalFrames),
            lastResult = null,
            showUltraResWarning = false
        )

        viewModelScope.launch {
            var rawStacker: RawFrameStacker? = null
            var referenceResult: TotalCaptureResult? = null
            var referenceBlackLevels: FloatArray? = null
            var referenceWhiteLevel = 65535
            var rotationDegrees = 0

            try {
                for (i in 0 until totalFrames) {
                    updateStatus(
                        getApplication<Application>().getString(
                            R.string.capturing_raw_frame,
                            i + 1,
                            totalFrames
                        )
                    )

                    if (lightBalanceEnabled && cameraControl != null) {
                        val evIndex = when {
                            i == 0 -> -6
                            i < totalFrames * 0.25 -> -6
                            i > totalFrames * 0.75 -> 4
                            else -> 0
                        }
                        cameraControl?.setExposureCompensationIndex(
                            evIndex.coerceIn(exposureCompensationRange.lower, exposureCompensationRange.upper)
                        )
                        delay(80.milliseconds)
                    }

                    val image = takeSingleCapture(imageCapture)
                    try {
                        // Hard assertion: every frame in RAW mode must be genuine sensor RAW_SENSOR.
                        if (image.format != ImageFormat.RAW_SENSOR) {
                            throw IllegalStateException(
                                "Expected RAW_SENSOR frame, got format ${image.format}"
                            )
                        }

                        val frameRotation = image.imageInfo.rotationDegrees
                        val frameTimestamp = image.imageInfo.timestamp
                        val frameResult = awaitCaptureResultForTimestamp(frameTimestamp)

                        if (i == 0) {
                            val refRes = frameResult
                                ?: throw IllegalStateException("Missing Camera2 CaptureResult metadata for DNG")
                            val blackLevels = extractBlackLevelPattern(characteristics, refRes)
                            val whiteLevel = (characteristics.get(CameraCharacteristics.SENSOR_INFO_WHITE_LEVEL) ?: 65535)
                                .coerceIn(1, 65535)
                            referenceResult = refRes
                            referenceBlackLevels = blackLevels
                            referenceWhiteLevel = whiteLevel
                            rotationDegrees = frameRotation
                            rawStacker = RawFrameStacker(
                                width = image.width,
                                height = image.height,
                                blackLevelPattern = blackLevels,
                                whiteLevel = whiteLevel,
                                antiGhosting = antiGhostingEnabled,
                                isHdrBracketing = lightBalanceEnabled
                            )
                        }

                        val stacker = rawStacker
                            ?: throw IllegalStateException("RAW stacker was not initialized")
                        if (image.width != stacker.width || image.height != stacker.height) {
                            throw IllegalStateException(
                                "Mismatched RAW frame dimensions: ${image.width}x${image.height} vs ${stacker.width}x${stacker.height}"
                            )
                        }

                        val exposure = extractExposure(frameResult)
                        withContext(Dispatchers.Default) {
                            val plane = image.planes[0]
                            stacker.addRawSensorBuffer(
                                buffer = plane.buffer,
                                rowStride = plane.rowStride,
                                pixelStride = plane.pixelStride,
                                exposure = exposure
                            )
                        }
                    } finally {
                        image.close()
                    }

                    withContext(Dispatchers.Main) {
                        _uiState.value = _uiState.value.copy(
                            captureProgress = ((i + 1).toFloat() / totalFrames) * 0.75f,
                            currentFrameCount = i + 1
                        )
                    }

                    if (i < totalFrames - 1) {
                        delay(30.milliseconds)
                    }
                }

                val stacker = rawStacker
                    ?: throw IllegalStateException("No RAW frames captured")
                val refResult = referenceResult
                    ?: throw IllegalStateException("Missing Camera2 CaptureResult metadata for DNG")
                val blackLevels = referenceBlackLevels ?: floatArrayOf(0f, 0f, 0f, 0f)
                val rawWidth = stacker.width
                val rawHeight = stacker.height

                updateStatus(
                    getApplication<Application>().getString(R.string.stacking_raw_dng, totalFrames)
                )

                val (resolvedChars, resolvedResult) = resolveDngMetadata(
                    logicalChars = characteristics,
                    totalResult = refResult,
                    rawWidth = rawWidth,
                    rawHeight = rawHeight
                )
                val hasDistinctFallback = resolvedChars !== characteristics || resolvedResult !== refResult

                val (rawBuffer, thumbnails) = withContext(Dispatchers.Default) {
                    val buffer = stacker.finalizeToLittleEndianByteBuffer()
                    rawStacker = null
                    val cfa = resolvedChars.get(CameraCharacteristics.SENSOR_INFO_COLOR_FILTER_ARRANGEMENT)
                        ?: characteristics.get(CameraCharacteristics.SENSOR_INFO_COLOR_FILTER_ARRANGEMENT)
                        ?: CameraCharacteristics.SENSOR_INFO_COLOR_FILTER_ARRANGEMENT_RGGB
                    val neutralColorPoint = resolvedResult.get(CaptureResult.SENSOR_NEUTRAL_COLOR_POINT)
                        ?: refResult.get(CaptureResult.SENSOR_NEUTRAL_COLOR_POINT)
                    val generatedThumbs = RawThumbnailGenerator.generateFromLittleEndianBuffer(
                        buffer = buffer,
                        width = rawWidth,
                        height = rawHeight,
                        cfaArrangement = cfa,
                        blackLevelPattern = blackLevels,
                        whiteLevel = referenceWhiteLevel,
                        neutralColorPoint = neutralColorPoint,
                        rotationDegrees = rotationDegrees
                    )
                    buffer to generatedThumbs
                }

                updateStatus(getApplication<Application>().getString(R.string.finalizing_saving))

                val saveResult = try {
                    mediaRepository.saveRawDng(
                        rawBuffer = rawBuffer,
                        width = rawWidth,
                        height = rawHeight,
                        characteristics = resolvedChars,
                        captureResult = resolvedResult,
                        rotationDegrees = rotationDegrees,
                        frameCount = totalFrames,
                        thumbnail = thumbnails.sensorOriented,
                        fallbackCharacteristics = if (hasDistinctFallback) characteristics else null,
                        fallbackCaptureResult = if (hasDistinctFallback) refResult else null
                    )
                } finally {
                    thumbnails.sensorOriented.recycle()
                }

                val saved = saveResult.getOrNull()
                val saveError = saveResult.exceptionOrNull()

                withContext(Dispatchers.Main) {
                    val resMsg = if (saved != null) {
                        getApplication<Application>().getString(R.string.raw_dng_saved)
                    } else {
                        thumbnails.displayOriented.recycle()
                        "Error: ${saveError?.message ?: "DNG save failed"}"
                    }
                    _uiState.value = _uiState.value.copy(
                        lastResult = resMsg,
                        lastResultUri = saved?.second?.toString(),
                        lastThumbnailUri = saved?.second,
                        lastThumbnailBitmap = if (saved != null) thumbnails.displayOriented else _uiState.value.lastThumbnailBitmap,
                        captureProgress = 1.0f,
                        isCapturing = false,
                        processingStatus = null
                    )
                }
            } catch (e: Exception) {
                android.util.Log.e("PixelShift", "RAW DNG capture error: ${e.message}", e)
                withContext(Dispatchers.Main) {
                    _uiState.value = _uiState.value.copy(
                        lastResult = "Error: ${e.message}",
                        isCapturing = false,
                        processingStatus = null
                    )
                }
            } finally {
                if (lightBalanceEnabled) {
                    cameraControl?.setExposureCompensationIndex(0)
                }
                withContext(Dispatchers.Main) {
                    if (_uiState.value.isCapturing) {
                        _uiState.value = _uiState.value.copy(isCapturing = false, processingStatus = null)
                    }
                }
            }
        }
    }

    private fun characteristicsMatchRawSize(
        chars: CameraCharacteristics,
        rawWidth: Int,
        rawHeight: Int
    ): Boolean {
        val preCorr = chars.get(CameraCharacteristics.SENSOR_INFO_PRE_CORRECTION_ACTIVE_ARRAY_SIZE)
        if (preCorr != null && preCorr.width() == rawWidth && preCorr.height() == rawHeight) {
            return true
        }
        val pixelArray = chars.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)
        if (pixelArray != null && pixelArray.width == rawWidth && pixelArray.height == rawHeight) {
            return true
        }
        return false
    }

    private fun resolveDngMetadata(
        logicalChars: CameraCharacteristics,
        totalResult: TotalCaptureResult,
        rawWidth: Int,
        rawHeight: Int
    ): Pair<CameraCharacteristics, CaptureResult> {
        val logicalHasColor = logicalChars.get(CameraCharacteristics.SENSOR_COLOR_TRANSFORM1) != null
        val logicalMatches = characteristicsMatchRawSize(logicalChars, rawWidth, rawHeight) && logicalHasColor

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val activePhysicalId = totalResult.get(CaptureResult.LOGICAL_MULTI_CAMERA_ACTIVE_PHYSICAL_ID)
            if (!activePhysicalId.isNullOrEmpty()) {
                val cameraManager = getApplication<Application>().getSystemService(Context.CAMERA_SERVICE) as CameraManager
                val physicalChars = runCatching {
                    cameraManager.getCameraCharacteristics(activePhysicalId)
                }.getOrNull()
                if (physicalChars != null) {
                    val physicalHasColor = physicalChars.get(CameraCharacteristics.SENSOR_COLOR_TRANSFORM1) != null
                    val physicalMatches = characteristicsMatchRawSize(physicalChars, rawWidth, rawHeight) && physicalHasColor
                    if ((!logicalMatches && physicalMatches) || (!logicalHasColor && physicalHasColor)) {
                        val physicalResult: CaptureResult? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            totalResult.physicalCameraTotalResults[activePhysicalId]
                                ?: totalResult.physicalCameraResults[activePhysicalId]
                        } else {
                            @Suppress("DEPRECATION")
                            totalResult.physicalCameraResults[activePhysicalId]
                        }
                        return physicalChars to (physicalResult ?: totalResult)
                    }
                }
            }
        }
        return logicalChars to totalResult
    }

    private suspend fun awaitCaptureResultForTimestamp(timestampNs: Long): TotalCaptureResult? {
        if (timestampNs > 0L) {
            repeat(60) {
                stillCaptureResultsByTimestamp[timestampNs]?.let { return it }
                delay(10.milliseconds)
            }
        }
        return lastStillCaptureResult ?: lastCaptureResult
    }

    private fun extractBlackLevelPattern(
        characteristics: CameraCharacteristics,
        captureResult: TotalCaptureResult?
    ): FloatArray {
        val dynamic = captureResult?.get(CaptureResult.SENSOR_DYNAMIC_BLACK_LEVEL)
        if (dynamic != null && dynamic.size == 4) {
            return dynamic.copyOf()
        }
        val staticPattern = characteristics.get(CameraCharacteristics.SENSOR_BLACK_LEVEL_PATTERN)
        if (staticPattern != null) {
            val intLevels = IntArray(4)
            staticPattern.copyTo(intLevels, 0)
            return FloatArray(4) { i -> intLevels[i].toFloat() }
        }
        return floatArrayOf(0f, 0f, 0f, 0f)
    }

    private fun extractExposure(result: TotalCaptureResult?): RawFrameExposure {
        if (result == null) return RawFrameExposure()
        val expNs = result.get(CaptureResult.SENSOR_EXPOSURE_TIME) ?: 0L
        val iso = result.get(CaptureResult.SENSOR_SENSITIVITY) ?: 0
        val boost = result.get(CaptureResult.CONTROL_POST_RAW_SENSITIVITY_BOOST) ?: 100
        return RawFrameExposure(
            exposureTimeNs = expNs,
            iso = iso,
            postRawSensitivityBoost = boost
        )
    }

    private suspend fun takeSingleCapture(imageCapture: ImageCapture): ImageProxy {
        var retryCount = 0
        val maxRetries = 3
        
        while (true) {
            try {
                return suspendCancellableCoroutine { continuation ->
                    try {
                        imageCapture.takePicture(
                            cameraExecutor,
                            object : ImageCapture.OnImageCapturedCallback() {
                                override fun onCaptureSuccess(image: ImageProxy) {
                                    if (continuation.isActive) {
                                        continuation.resume(image)
                                    } else {
                                        image.close()
                                    }
                                }

                                override fun onError(exception: ImageCaptureException) {
                                    if (continuation.isActive) {
                                        continuation.resumeWith(Result.failure(exception))
                                    }
                                }
                            }
                        )
                    } catch (e: Exception) {
                        // Immediate exception from takePicture (like "Not bound to a valid camera")
                        if (continuation.isActive) {
                            continuation.resumeWith(Result.failure(e))
                        }
                    }
                }
            } catch (e: Exception) {
                val isNotBoundError = e.message?.contains("Not bound", ignoreCase = true) == true
                if (isNotBoundError && retryCount < maxRetries) {
                    retryCount++
                    android.util.Log.w("PixelShift", "Camera not bound, retrying ($retryCount/$maxRetries)...")
                    delay(200.milliseconds) // Wait for binding to settle
                    continue
                }
                throw e
            }
        }
    }

    private suspend fun updateStatus(status: String) {
        withContext(Dispatchers.Main) {
            _uiState.value = _uiState.value.copy(processingStatus = status)
        }
    }

    override fun onCleared() {
        cameraExecutor.shutdown()
        gpuDispatcher.close()
    }
}
