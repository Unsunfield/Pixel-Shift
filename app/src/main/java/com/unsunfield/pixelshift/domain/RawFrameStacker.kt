package com.unsunfield.pixelshift.domain

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.round

data class RawFrameExposure(
    val exposureTimeNs: Long = 0L,
    val iso: Int = 0,
    val postRawSensitivityBoost: Int = 100
) {
    fun effectiveExposure(): Double {
        if (exposureTimeNs <= 0L || iso <= 0) return 0.0
        val boost = if (postRawSensitivityBoost > 0) postRawSensitivityBoost / 100.0 else 1.0
        return exposureTimeNs.toDouble() * iso.toDouble() * boost
    }
}

class RawFrameStacker(
    val width: Int,
    val height: Int,
    blackLevelPattern: FloatArray = floatArrayOf(0f, 0f, 0f, 0f),
    val whiteLevel: Int = 65535,
    val antiGhosting: Boolean = false,
    val isHdrBracketing: Boolean = false
) {
    private val blackLevels: FloatArray
    private val pixelCount: Int
    private val accum: FloatArray
    private val usePerPixelWeights: Boolean
    private val pixelWeightSum: FloatArray?
    private val referenceRaw: ShortArray?
    private var uniformWeightSum: Double = 0.0
    private var referenceExposure: Double = 0.0

    var frameCount: Int = 0
        private set

    init {
        require(width > 0) { "width must be > 0, got $width" }
        require(height > 0) { "height must be > 0, got $height" }
        require(blackLevelPattern.size == 4) { "blackLevelPattern must have 4 entries" }
        require(whiteLevel in 1..65535) { "whiteLevel must be in 1..65535, got $whiteLevel" }

        blackLevels = blackLevelPattern.copyOf()
        pixelCount = width * height
        accum = FloatArray(pixelCount)
        usePerPixelWeights = antiGhosting || isHdrBracketing
        pixelWeightSum = if (usePerPixelWeights) FloatArray(pixelCount) else null
        referenceRaw = if (antiGhosting) ShortArray(pixelCount) else null
    }

    fun addRawSensorBuffer(
        buffer: ByteBuffer,
        rowStride: Int,
        pixelStride: Int,
        exposure: RawFrameExposure = RawFrameExposure()
    ) {
        require(pixelStride >= 2) { "pixelStride must be >= 2 for RAW_SENSOR, got $pixelStride" }
        require(rowStride >= width * pixelStride) {
            "rowStride ($rowStride) must be >= width * pixelStride (${width * pixelStride})"
        }

        val bytesPerRow = (width - 1) * pixelStride + 2
        val requiredBytes = (height - 1) * rowStride + bytesPerRow
        val dup = buffer.duplicate()
        require(dup.limit() >= requiredBytes) {
            "RAW buffer limit (${dup.limit()}) is smaller than required bytes ($requiredBytes)"
        }

        val (exposureScale, frameWeight) = resolveExposureScaling(exposure)
        val rowBytes = ByteArray(bytesPerRow)
        val bl0 = blackLevels[0]
        val bl1 = blackLevels[1]
        val bl2 = blackLevels[2]
        val bl3 = blackLevels[3]
        val isFirstFrame = frameCount == 0

        for (y in 0 until height) {
            dup.position(y * rowStride)
            dup.get(rowBytes, 0, bytesPerRow)

            val rowOffset = y * width
            val isOddRow = (y and 1) == 1
            val blEven = if (isOddRow) bl2 else bl0
            val blOdd = if (isOddRow) bl3 else bl1

            for (x in 0 until width) {
                val off = x * pixelStride
                val raw = (rowBytes[off].toInt() and 0xFF) or
                    ((rowBytes[off + 1].toInt() and 0xFF) shl 8)
                val bl = if ((x and 1) == 0) blEven else blOdd
                accumulatePixel(
                    idx = rowOffset + x,
                    raw = raw,
                    bl = bl,
                    exposureScale = exposureScale,
                    frameWeight = frameWeight,
                    isFirstFrame = isFirstFrame
                )
            }
        }

        if (!usePerPixelWeights) {
            uniformWeightSum += frameWeight.toDouble()
        }
        frameCount++
    }

    fun addRawFrame(
        pixels: IntArray,
        exposure: RawFrameExposure = RawFrameExposure()
    ) {
        require(pixels.size == pixelCount) {
            "pixels.size (${pixels.size}) must equal width * height ($pixelCount)"
        }

        val (exposureScale, frameWeight) = resolveExposureScaling(exposure)
        val bl0 = blackLevels[0]
        val bl1 = blackLevels[1]
        val bl2 = blackLevels[2]
        val bl3 = blackLevels[3]
        val isFirstFrame = frameCount == 0

        for (y in 0 until height) {
            val rowOffset = y * width
            val isOddRow = (y and 1) == 1
            val blEven = if (isOddRow) bl2 else bl0
            val blOdd = if (isOddRow) bl3 else bl1

            for (x in 0 until width) {
                val idx = rowOffset + x
                val raw = pixels[idx] and 0xFFFF
                val bl = if ((x and 1) == 0) blEven else blOdd
                accumulatePixel(
                    idx = idx,
                    raw = raw,
                    bl = bl,
                    exposureScale = exposureScale,
                    frameWeight = frameWeight,
                    isFirstFrame = isFirstFrame
                )
            }
        }

        if (!usePerPixelWeights) {
            uniformWeightSum += frameWeight.toDouble()
        }
        frameCount++
    }

    fun finalizeToShortArray(): ShortArray {
        require(frameCount > 0) { "At least one RAW frame is required to finalize" }

        val out = ShortArray(pixelCount)
        val bl0 = blackLevels[0]
        val bl1 = blackLevels[1]
        val bl2 = blackLevels[2]
        val bl3 = blackLevels[3]
        val wArr = pixelWeightSum
        val uniformW = uniformWeightSum.toFloat()

        for (y in 0 until height) {
            val rowOffset = y * width
            val isOddRow = (y and 1) == 1
            val blEven = if (isOddRow) bl2 else bl0
            val blOdd = if (isOddRow) bl3 else bl1

            for (x in 0 until width) {
                val idx = rowOffset + x
                val bl = if ((x and 1) == 0) blEven else blOdd
                val wSum = if (usePerPixelWeights) wArr!![idx] else uniformW
                val stacked = if (wSum > 0f) {
                    round(accum[idx] / wSum + bl).toInt().coerceIn(0, whiteLevel)
                } else {
                    whiteLevel
                }
                out[idx] = stacked.toShort()
            }
        }

        return out
    }

    fun finalizeToLittleEndianByteBuffer(): ByteBuffer {
        require(frameCount > 0) { "At least one RAW frame is required to finalize" }

        val totalBytes = pixelCount * 2
        val buffer = try {
            ByteBuffer.allocateDirect(totalBytes)
        } catch (_: OutOfMemoryError) {
            ByteBuffer.allocate(totalBytes)
        }
        buffer.order(ByteOrder.LITTLE_ENDIAN)

        val chunk = ByteArray(CHUNK_SHORTS * 2)
        var chunkIdx = 0

        val bl0 = blackLevels[0]
        val bl1 = blackLevels[1]
        val bl2 = blackLevels[2]
        val bl3 = blackLevels[3]
        val wArr = pixelWeightSum
        val uniformW = uniformWeightSum.toFloat()

        for (y in 0 until height) {
            val rowOffset = y * width
            val isOddRow = (y and 1) == 1
            val blEven = if (isOddRow) bl2 else bl0
            val blOdd = if (isOddRow) bl3 else bl1

            for (x in 0 until width) {
                val idx = rowOffset + x
                val bl = if ((x and 1) == 0) blEven else blOdd
                val wSum = if (usePerPixelWeights) wArr!![idx] else uniformW
                val stacked = if (wSum > 0f) {
                    round(accum[idx] / wSum + bl).toInt().coerceIn(0, whiteLevel)
                } else {
                    whiteLevel
                }
                val byteOff = chunkIdx * 2
                chunk[byteOff] = (stacked and 0xFF).toByte()
                chunk[byteOff + 1] = ((stacked ushr 8) and 0xFF).toByte()
                chunkIdx++
                if (chunkIdx == CHUNK_SHORTS) {
                    buffer.put(chunk, 0, chunkIdx * 2)
                    chunkIdx = 0
                }
            }
        }
        if (chunkIdx > 0) {
            buffer.put(chunk, 0, chunkIdx * 2)
        }
        buffer.flip()
        return buffer
    }

    private fun resolveExposureScaling(exposure: RawFrameExposure): Pair<Float, Float> {
        if (frameCount == 0) {
            referenceExposure = exposure.effectiveExposure()
            return 1.0f to 1.0f
        }
        val curExp = exposure.effectiveExposure()
        return if (referenceExposure > 0.0 && curExp > 0.0) {
            val relativeGain = (curExp / referenceExposure).coerceIn(0.0625, 16.0)
            val exposureScale = (1.0 / relativeGain).toFloat()
            val frameWeight = relativeGain.coerceIn(0.25, 4.0).toFloat()
            exposureScale to frameWeight
        } else {
            1.0f to 1.0f
        }
    }

    private fun accumulatePixel(
        idx: Int,
        raw: Int,
        bl: Float,
        exposureScale: Float,
        frameWeight: Float,
        isFirstFrame: Boolean
    ) {
        // Keep signed linear delta relative to black level to avoid shadow lift bias.
        val scaledLinear = (raw - bl) * exposureScale

        if (!usePerPixelWeights) {
            accum[idx] += scaledLinear * frameWeight
            return
        }

        val dynamicRange = (whiteLevel - bl).coerceAtLeast(1f)
        val satThreshold = bl + dynamicRange * 0.985f
        var w = frameWeight

        if (isHdrBracketing && !isFirstFrame && exposureScale < 0.98f && raw >= satThreshold) {
            w = 0f
        }

        if (antiGhosting) {
            val refArr = referenceRaw!!
            if (isFirstFrame) {
                refArr[idx] = raw.toShort()
            } else if (w > 0f) {
                val refVal = refArr[idx].toInt() and 0xFFFF
                val refLinear = refVal - bl
                val diffFrac = abs(scaledLinear - refLinear) / dynamicRange
                val motionWeight = 1f - smoothstep(0.06f, 0.16f, diffFrac)
                w *= motionWeight
            }
        }

        if (w > 0f) {
            accum[idx] += scaledLinear * w
            pixelWeightSum!![idx] += w
        }
    }

    private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    companion object {
        private const val CHUNK_SHORTS = 8192

        fun shortsToLittleEndianByteBuffer(pixels: ShortArray): ByteBuffer {
            val totalBytes = pixels.size * 2
            val buffer = try {
                ByteBuffer.allocateDirect(totalBytes)
            } catch (_: OutOfMemoryError) {
                ByteBuffer.allocate(totalBytes)
            }
            buffer.order(ByteOrder.LITTLE_ENDIAN)

            val chunk = ByteArray(CHUNK_SHORTS * 2)
            var index = 0
            while (index < pixels.size) {
                val count = minOf(CHUNK_SHORTS, pixels.size - index)
                for (i in 0 until count) {
                    val v = pixels[index + i].toInt() and 0xFFFF
                    val byteOff = i * 2
                    chunk[byteOff] = (v and 0xFF).toByte()
                    chunk[byteOff + 1] = ((v ushr 8) and 0xFF).toByte()
                }
                buffer.put(chunk, 0, count * 2)
                index += count
            }
            buffer.flip()
            return buffer
        }

        fun rotationDegreesToExifOrientation(rotationDegrees: Int): Int {
            return when (((rotationDegrees % 360) + 360) % 360) {
                0 -> 1   // ExifInterface.ORIENTATION_NORMAL
                90 -> 6  // ExifInterface.ORIENTATION_ROTATE_90
                180 -> 3 // ExifInterface.ORIENTATION_ROTATE_180
                270 -> 8 // ExifInterface.ORIENTATION_ROTATE_270
                else -> 0 // ExifInterface.ORIENTATION_UNDEFINED
            }
        }
    }
}
