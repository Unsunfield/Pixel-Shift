/*
 * Copyright (c) 2026 M.KEMAL (Unsunfield). All Rights Reserved.
 * Source-available for viewing and transparency only.
 * Copying, modification, redistribution, reuse in other projects,
 * or commercial use is strictly prohibited without written permission.
 * See LICENSE in the repository root for full terms.
 */

package com.unsunfield.pixelshift.domain

enum class ResolutionScale(val megapixels: Int, val displayName: String) {
    LOW(12, "12MP"),
    MID(50, "50MP"),
    HIGH(100, "100MP"),
    ULTRA_200(200, "200MP"),
    ULTRA_300(300, "300MP"),
    ULTRA_400(400, "400MP"),
    ULTRA_500(500, "500MP"),
    ULTRA_600(600, "600MP")
}
