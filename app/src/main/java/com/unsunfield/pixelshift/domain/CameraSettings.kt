package com.unsunfield.pixelshift.domain

data class CameraSettings(
    val aspectRatio: AspectRatio = AspectRatio.RATIO_4_3,
    val frameCount: Int = 4,
    val highQualityMerge: Boolean = false,
    val gridLines: Boolean = false,
    val flashMode: FlashMode = FlashMode.OFF,
    val resolutionScale: ResolutionScale = ResolutionScale.MID,
    val processingMode: ProcessingMode = ProcessingMode.HYBRID,
    val tripodWarningShown: Boolean = true,
    val isNightMode: Boolean = false,
    val isLightBalanceEnabled: Boolean = false,
    val hardwareShutterEnabled: Boolean = false,
    val antiGhostingEnabled: Boolean = false,
    val ultraResWarningEnabled: Boolean = false,
    val ramOptimizationEnabled: Boolean = true,
    val captureFormat: CaptureFormat = CaptureFormat.JPEG
)
