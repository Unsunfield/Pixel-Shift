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
