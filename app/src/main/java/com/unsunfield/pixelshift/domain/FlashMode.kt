/*
 * Copyright (c) 2026 M.KEMAL (Unsunfield). All Rights Reserved.
 * Source-available for viewing and transparency only.
 * Copying, modification, redistribution, reuse in other projects,
 * or commercial use is strictly prohibited without written permission.
 * See LICENSE in the repository root for full terms.
 */

package com.unsunfield.pixelshift.domain

import androidx.camera.core.ImageCapture

enum class FlashMode(val mode: Int, val displayName: String) {
    OFF(ImageCapture.FLASH_MODE_OFF, "Off"),
    ON(ImageCapture.FLASH_MODE_ON, "On"),
    AUTO(ImageCapture.FLASH_MODE_AUTO, "Auto")
}
