package com.unsunfield.pixelshift.ui

import androidx.camera.core.CameraControl
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.Preview
import androidx.camera.view.PreviewView
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.hardware.camera2.CameraCaptureSession
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.SurfaceOrientedMeteringPointFactory
import androidx.compose.ui.geometry.Offset
import java.util.concurrent.TimeUnit
import android.graphics.Color
import java.util.concurrent.Executors
import com.unsunfield.pixelshift.domain.AspectRatio

@Composable
fun CameraPreview(
    modifier: Modifier = Modifier,
    imageCapture: ImageCapture,
    aspectRatio: AspectRatio,
    onMetadataUpdate: (Float?, Int?, Long?, TotalCaptureResult?) -> Unit = { _, _, _, _ -> },
    onCameraControlUpdate: (CameraControl) -> Unit = {},
    onFocusTap: (Offset, Boolean) -> Unit = { _, _ -> },
    onFocusResult: (Boolean) -> Unit = {},
    isFocusLocked: Boolean = false,
    scaleType: PreviewView.ScaleType = PreviewView.ScaleType.FILL_CENTER,
    onCameraBound: (CameraCharacteristics, Boolean, android.util.Range<Int>) -> Unit = { _, _, _ -> },
    onRawBindFailed: () -> Unit = {}
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current
    val cameraProviderFuture = remember { ProcessCameraProvider.getInstance(context) }
    
    // PreviewView'ı remember ile sabit tutuyoruz
    val previewView = remember { 
        PreviewView(context).apply { 
            this.scaleType = scaleType
        } 
    }

    var cameraControlInternal by remember { mutableStateOf<CameraControl?>(null) }

    // Kamera kurulumunu LaunchedEffect ile sadece gerekli durumlarda yapıyoruz
    LaunchedEffect(imageCapture, aspectRatio, lifecycleOwner) {
        val cameraProvider = cameraProviderFuture.get()
        val isRawMode = imageCapture.outputFormat == ImageCapture.OUTPUT_FORMAT_RAW
        val previewAspectRatio = if (isRawMode) {
            androidx.camera.core.AspectRatio.RATIO_4_3
        } else {
            aspectRatio.toCameraX()
        }

        val preview = Preview.Builder()
            .setTargetAspectRatio(previewAspectRatio)
            .also { builder ->
                @OptIn(ExperimentalCamera2Interop::class)
                val extender = Camera2Interop.Extender(builder)
                
                // Fix horizontal lines: Enable Antibanding in preview
                extender.setCaptureRequestOption(
                    CaptureRequest.CONTROL_AE_ANTIBANDING_MODE,
                    CaptureRequest.CONTROL_AE_ANTIBANDING_MODE_AUTO
                )

                if (isRawMode) {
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
                        onMetadataUpdate(
                            result.get(CaptureResult.LENS_APERTURE),
                            result.get(CaptureResult.SENSOR_SENSITIVITY),
                            result.get(CaptureResult.SENSOR_EXPOSURE_TIME),
                            result
                        )
                    }
                })
            }
            .build()

        try {
            // Only unbind and rebind if absolutely necessary to prevent "Not bound to valid camera"
            // during rapid UI updates or remote interactions.
            cameraProvider.unbindAll()
            
            val camera = cameraProvider.bindToLifecycle(
                lifecycleOwner,
                CameraSelector.DEFAULT_BACK_CAMERA,
                preview,
                imageCapture
            )
            
            preview.setSurfaceProvider(previewView.surfaceProvider)
            onCameraControlUpdate(camera.cameraControl)
            cameraControlInternal = camera.cameraControl
            camera.cameraControl.setExposureCompensationIndex(0) // Reset to 0 to avoid forcing high shutter speeds

            @OptIn(ExperimentalCamera2Interop::class)
            val characteristics = Camera2CameraInfo.extractCameraCharacteristics(camera.cameraInfo)
            val capabilities = ImageCapture.getImageCaptureCapabilities(camera.cameraInfo)
            val rawCaps = characteristics.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
            val rawSupported = capabilities.supportedOutputFormats.contains(ImageCapture.OUTPUT_FORMAT_RAW) &&
                (rawCaps?.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW) == true)
            onCameraBound(characteristics, rawSupported, camera.cameraInfo.exposureState.exposureCompensationRange)
            
        } catch (e: Exception) {
            android.util.Log.e("PixelShift", "Camera binding failed: ${e.message}")
            if (isRawMode) {
                onRawBindFailed()
            }
        }
    }

    AndroidView(
        factory = { previewView },
        modifier = modifier.pointerInput(isFocusLocked) {
            detectTapGestures(
                onTap = { offset ->
                    if (!isFocusLocked) {
                        onFocusTap(offset, false)
                        val factory = SurfaceOrientedMeteringPointFactory(
                            size.width.toFloat(),
                            size.height.toFloat()
                        )
                        val point = factory.createPoint(offset.x, offset.y)
                        val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE)
                            .setAutoCancelDuration(3, TimeUnit.SECONDS)
                            .build()
                        val result = cameraControlInternal?.startFocusAndMetering(action)
                        result?.addListener({
                            try {
                                val focusResult = result.get()
                                onFocusResult(focusResult.isFocusSuccessful)
                            } catch (e: Exception) {
                                onFocusResult(false)
                            }
                        }, Executors.newSingleThreadExecutor())
                    }
                },
                onLongPress = { offset ->
                    onFocusTap(offset, true)
                    
                    val factory = SurfaceOrientedMeteringPointFactory(
                        size.width.toFloat(),
                        size.height.toFloat()
                    )
                    val point = factory.createPoint(offset.x, offset.y)
                    val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE)
                        .disableAutoCancel() // Lock it
                        .build()
                    val result = cameraControlInternal?.startFocusAndMetering(action)
                    result?.addListener({
                        try {
                            val focusResult = result.get()
                            onFocusResult(focusResult.isFocusSuccessful)
                        } catch (e: Exception) {
                            onFocusResult(false)
                        }
                    }, Executors.newSingleThreadExecutor())
                }
            )
        }
    )
}

