package com.unsunfield.pixelshift.domain

import android.graphics.Bitmap
import android.graphics.Matrix
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.DngCreator
import android.util.Rational
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.pow

data class RawThumbnails(
    val sensorOriented: Bitmap,
    val displayOriented: Bitmap
)

object RawThumbnailGenerator {
    fun generate(
        pixels: ShortArray,
        width: Int,
        height: Int,
        cfaArrangement: Int,
        blackLevelPattern: FloatArray,
        whiteLevel: Int,
        neutralColorPoint: Array<Rational>?,
        rotationDegrees: Int,
        maxDim: Int = DngCreator.MAX_THUMBNAIL_DIMENSION
    ): RawThumbnails {
        return generateInternal(
            width = width,
            height = height,
            cfaArrangement = cfaArrangement,
            blackLevelPattern = blackLevelPattern,
            whiteLevel = whiteLevel,
            neutralColorPoint = neutralColorPoint,
            rotationDegrees = rotationDegrees,
            maxDim = maxDim
        ) { index -> pixels[index].toInt() and 0xFFFF }
    }

    fun generateFromLittleEndianBuffer(
        buffer: ByteBuffer,
        width: Int,
        height: Int,
        cfaArrangement: Int,
        blackLevelPattern: FloatArray,
        whiteLevel: Int,
        neutralColorPoint: Array<Rational>?,
        rotationDegrees: Int,
        maxDim: Int = DngCreator.MAX_THUMBNAIL_DIMENSION
    ): RawThumbnails {
        val dup = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        return generateInternal(
            width = width,
            height = height,
            cfaArrangement = cfaArrangement,
            blackLevelPattern = blackLevelPattern,
            whiteLevel = whiteLevel,
            neutralColorPoint = neutralColorPoint,
            rotationDegrees = rotationDegrees,
            maxDim = maxDim
        ) { index -> dup.getShort(index * 2).toInt() and 0xFFFF }
    }

    private inline fun generateInternal(
        width: Int,
        height: Int,
        cfaArrangement: Int,
        blackLevelPattern: FloatArray,
        whiteLevel: Int,
        neutralColorPoint: Array<Rational>?,
        rotationDegrees: Int,
        maxDim: Int,
        readPixel: (index: Int) -> Int
    ): RawThumbnails {
        val safeMaxDim = maxDim.coerceAtLeast(1)
        val quadStep = max(1, ceil(max(width, height).toFloat() / (2f * safeMaxDim)).toInt())
        val thumbW = (width / (2 * quadStep)).coerceIn(1, safeMaxDim)
        val thumbH = (height / (2 * quadStep)).coerceIn(1, safeMaxDim)

        val bl0 = blackLevelPattern.getOrElse(0) { 0f }
        val bl1 = blackLevelPattern.getOrElse(1) { 0f }
        val bl2 = blackLevelPattern.getOrElse(2) { 0f }
        val bl3 = blackLevelPattern.getOrElse(3) { 0f }

        val r0 = (whiteLevel - bl0).coerceAtLeast(1f)
        val r1 = (whiteLevel - bl1).coerceAtLeast(1f)
        val r2 = (whiteLevel - bl2).coerceAtLeast(1f)
        val r3 = (whiteLevel - bl3).coerceAtLeast(1f)

        val (rGain, gGain, bGain) = computeWhiteBalanceGains(neutralColorPoint)

        val argb = IntArray(thumbW * thumbH)
        val invGamma = 1.0 / 2.2

        for (qy in 0 until thumbH) {
            val srcY = (qy * 2 * quadStep).coerceAtMost((height - 2).coerceAtLeast(0))
            val row0 = srcY * width
            val row1 = (srcY + 1).coerceAtMost(height - 1) * width
            val dstRow = qy * thumbW

            for (qx in 0 until thumbW) {
                val srcX = (qx * 2 * quadStep).coerceAtMost((width - 2).coerceAtLeast(0))
                val x1 = (srcX + 1).coerceAtMost(width - 1)

                val p0 = readPixel(row0 + srcX)
                val p1 = readPixel(row0 + x1)
                val p2 = readPixel(row1 + srcX)
                val p3 = readPixel(row1 + x1)

                val c0 = ((p0 - bl0) / r0).coerceIn(0f, 1f)
                val c1 = ((p1 - bl1) / r1).coerceIn(0f, 1f)
                val c2 = ((p2 - bl2) / r2).coerceIn(0f, 1f)
                val c3 = ((p3 - bl3) / r3).coerceIn(0f, 1f)

                val rawR: Float
                val rawG: Float
                val rawB: Float
                when (cfaArrangement) {
                    CameraCharacteristics.SENSOR_INFO_COLOR_FILTER_ARRANGEMENT_GRBG -> {
                        rawR = c1
                        rawG = (c0 + c3) * 0.5f
                        rawB = c2
                    }
                    CameraCharacteristics.SENSOR_INFO_COLOR_FILTER_ARRANGEMENT_GBRG -> {
                        rawR = c2
                        rawG = (c0 + c3) * 0.5f
                        rawB = c1
                    }
                    CameraCharacteristics.SENSOR_INFO_COLOR_FILTER_ARRANGEMENT_BGGR -> {
                        rawR = c3
                        rawG = (c1 + c2) * 0.5f
                        rawB = c0
                    }
                    else -> { // RGGB
                        rawR = c0
                        rawG = (c1 + c2) * 0.5f
                        rawB = c3
                    }
                }

                val rLin = (rawR * rGain).coerceIn(0f, 1f)
                val gLin = (rawG * gGain).coerceIn(0f, 1f)
                val bLin = (rawB * bGain).coerceIn(0f, 1f)

                val r8 = (rLin.toDouble().pow(invGamma) * 255.0).toInt().coerceIn(0, 255)
                val g8 = (gLin.toDouble().pow(invGamma) * 255.0).toInt().coerceIn(0, 255)
                val b8 = (bLin.toDouble().pow(invGamma) * 255.0).toInt().coerceIn(0, 255)

                argb[dstRow + qx] = (0xFF shl 24) or (r8 shl 16) or (g8 shl 8) or b8
            }
        }

        val sensorOriented = Bitmap.createBitmap(argb, thumbW, thumbH, Bitmap.Config.ARGB_8888)
        val normalizedRot = ((rotationDegrees % 360) + 360) % 360
        val displayOriented = if (normalizedRot != 0) {
            val matrix = Matrix().apply { postRotate(normalizedRot.toFloat()) }
            Bitmap.createBitmap(sensorOriented, 0, 0, thumbW, thumbH, matrix, true)
        } else {
            sensorOriented.copy(Bitmap.Config.ARGB_8888, false)
        }

        return RawThumbnails(
            sensorOriented = sensorOriented,
            displayOriented = displayOriented
        )
    }

    private fun computeWhiteBalanceGains(neutralColorPoint: Array<Rational>?): Triple<Float, Float, Float> {
        if (neutralColorPoint == null || neutralColorPoint.size < 3) {
            return Triple(1f, 1f, 1f)
        }
        val nR = neutralColorPoint[0]
        val nG = neutralColorPoint[1]
        val nB = neutralColorPoint[2]
        if (nR.numerator == 0 || nR.denominator == 0 ||
            nG.numerator == 0 || nG.denominator == 0 ||
            nB.numerator == 0 || nB.denominator == 0
        ) {
            return Triple(1f, 1f, 1f)
        }

        val invR = 1.0 / nR.toDouble()
        val invG = 1.0 / nG.toDouble()
        val invB = 1.0 / nB.toDouble()
        if (invG == 0.0 || !invR.isFinite() || !invG.isFinite() || !invB.isFinite()) {
            return Triple(1f, 1f, 1f)
        }

        val rGain = (invR / invG).toFloat().coerceIn(0.5f, 4.0f)
        val bGain = (invB / invG).toFloat().coerceIn(0.5f, 4.0f)
        return Triple(rGain, 1.0f, bGain)
    }
}
