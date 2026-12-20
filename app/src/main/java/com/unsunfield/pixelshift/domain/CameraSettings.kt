/*
 * Copyright (c) 2026 M.KEMAL (Unsunfield). All Rights Reserved.
 * Source-available for viewing and transparency only.
 * Copying, modification, redistribution, reuse in other projects,
 * or commercial use is strictly prohibited without written permission.
 * See LICENSE in the repository root for full terms.
 */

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
    val ramOptimizationEnabled: Boolean = true
)
