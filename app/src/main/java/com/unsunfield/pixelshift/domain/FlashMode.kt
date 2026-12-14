package com.unsunfield.pixelshift.domain

import androidx.camera.core.ImageCapture

enum class FlashMode(val mode: Int, val displayName: String) {
    OFF(ImageCapture.FLASH_MODE_OFF, "Off"),
    ON(ImageCapture.FLASH_MODE_ON, "On"),
    AUTO(ImageCapture.FLASH_MODE_AUTO, "Auto")
}
