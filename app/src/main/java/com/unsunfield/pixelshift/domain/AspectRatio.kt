package com.unsunfield.pixelshift.domain

import androidx.camera.core.AspectRatio as CameraXAspectRatio

enum class AspectRatio(val ratio: Float, val displayName: String) {
    RATIO_4_3(4f / 3f, "4:3"),
    RATIO_1_1(1f / 1f, "1:1"),
    RATIO_16_9(16f / 9f, "16:9"),
    FULL_SCREEN(0f, "Full Screen");

    fun toCameraX(): Int {
        return when (this) {
            RATIO_16_9, FULL_SCREEN -> CameraXAspectRatio.RATIO_16_9
            else -> CameraXAspectRatio.RATIO_4_3
        }
    }
}

