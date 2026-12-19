package com.unsunfield.pixelshift.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

class RawFrameStackerTest {

    @Test
    fun uniformMultiFrameStackingAveragesLinearBayerWithoutShadowBias() {
        val width = 4
        val height = 4
        val blackLevels = floatArrayOf(64f, 64f, 64f, 64f)
        val stacker = RawFrameStacker(
            width = width,
            height = height,
            blackLevelPattern = blackLevels,
            whiteLevel = 4095
        )

        // Symmetric noise around black level (mean == 64 -> linear 0).
        // Clamping negatives before averaging would erroneously lift shadows above 64.
        val offsets = intArrayOf(-12, 12, -8, 8, -4, 4, -10, 10)
        for (offset in offsets) {
            val frame = IntArray(width * height) { (64 + offset).coerceAtLeast(0) }
            stacker.addRawFrame(frame)
        }

        val result = stacker.finalizeToShortArray()
        assertEquals(8, stacker.frameCount)
        for (i in result.indices) {
            val value = result[i].toInt() and 0xFFFF
            assertEquals("Shadow pixel $i should stay unbiased at black level 64", 64, value)
        }
    }

    @Test
    fun exposureNormalizationCompensatesBurstExposureDrift() {
        val width = 4
        val height = 4
        val blackLevels = floatArrayOf(64f, 64f, 64f, 64f)
        val stacker = RawFrameStacker(
            width = width,
            height = height,
            blackLevelPattern = blackLevels,
            whiteLevel = 16383
        )

        // Frame 0: 10ms, ISO 100 -> true linear signal 100 -> raw 164
        val frame0 = IntArray(width * height) { 164 }
        stacker.addRawFrame(frame0, RawFrameExposure(exposureTimeNs = 10_000_000L, iso = 100))

        // Frame 1: 20ms, ISO 100 (2x exposure) -> linear signal 200 -> raw 264
        val frame1 = IntArray(width * height) { 264 }
        stacker.addRawFrame(frame1, RawFrameExposure(exposureTimeNs = 20_000_000L, iso = 100))

        val result = stacker.finalizeToShortArray()
        for (i in result.indices) {
            val value = result[i].toInt() and 0xFFFF
            assertEquals("Normalized exposure pixel $i should equal Frame 0 level 164", 164, value)
        }
    }

    @Test
    fun hdrBracketingPreservesUnclippedHighlightsAndWeightsCleanShadows() {
        val width = 4
        val height = 4
        val blackLevels = floatArrayOf(100f, 100f, 100f, 100f)
        val whiteLevel = 10000
        val stacker = RawFrameStacker(
            width = width,
            height = height,
            blackLevelPattern = blackLevels,
            whiteLevel = whiteLevel,
            isHdrBracketing = true
        )

        // Frame 0 (-1EV reference): highlight pixel = 8100 (linear 8000, unclipped), shadow pixel = 150 (linear 50)
        val frame0 = IntArray(width * height) { idx -> if (idx == 0) 8100 else 150 }
        stacker.addRawFrame(frame0, RawFrameExposure(exposureTimeNs = 10_000_000L, iso = 100))

        // Frame 1 (+1EV, 2x exposure): highlight pixel clips at whiteLevel (10000 >= 9851.5 -> weight 0),
        // shadow pixel = 220 (linear 120 -> scaled 60, weight = 2.0)
        val frame1 = IntArray(width * height) { idx -> if (idx == 0) whiteLevel else 220 }
        stacker.addRawFrame(frame1, RawFrameExposure(exposureTimeNs = 20_000_000L, iso = 100))

        val result = stacker.finalizeToShortArray()
        val highlight = result[0].toInt() and 0xFFFF
        val shadow = result[1].toInt() and 0xFFFF

        // Clipped highlight from +1EV must be excluded so Frame 0's unclipped 8100 is preserved.
        assertEquals(8100, highlight)
        // Weighted shadow mean: (50*1 + 60*2) / 3 + 100 = 156.67 -> 157 (closer to +1EV's 160 than equal-weight 155).
        assertEquals(157, shadow)
    }

    @Test
    fun antiGhostingSuppressesMovingPatchInLinearBayerSpace() {
        val width = 4
        val height = 4
        val blackLevels = floatArrayOf(0f, 0f, 0f, 0f)
        val stacker = RawFrameStacker(
            width = width,
            height = height,
            blackLevelPattern = blackLevels,
            whiteLevel = 10000,
            antiGhosting = true
        )

        val staticVal = 1000
        val movingVal = 6000

        // Frame 0: uniform static background
        stacker.addRawFrame(IntArray(width * height) { staticVal })

        // Frames 1 & 2: moving bright patch at pixel 5, slightly brighter static background (1030) elsewhere
        for (f in 1..2) {
            val frame = IntArray(width * height) { idx -> if (idx == 5) movingVal else 1030 }
            stacker.addRawFrame(frame)
        }

        val result = stacker.finalizeToShortArray()
        val movingPixel = result[5].toInt() and 0xFFFF
        val staticPixel = result[0].toInt() and 0xFFFF

        assertEquals("Moving patch should be rejected back to Frame 0 value", staticVal, movingPixel)
        // Static area average: (1000 + 1030 + 1030) / 3 = 1020
        assertTrue(
            "Static pixel should average normally near 1020, got $staticPixel",
            abs(staticPixel - 1020) <= 1
        )
    }

    @Test
    fun rawSensorBufferHandlesRowStrideAndUnpaddedLastRow() {
        val width = 4
        val height = 4
        val pixelStride = 2
        val rowStride = 12 // 4 bytes of padding per row
        val bytesPerRow = (width - 1) * pixelStride + 2 // 8 bytes (no trailing padding on last row)
        val totalBytes = (height - 1) * rowStride + bytesPerRow // 3 * 12 + 8 = 44 bytes

        val expected = IntArray(width * height) { idx -> 200 + idx * 17 }
        val buf = ByteBuffer.allocateDirect(totalBytes).order(ByteOrder.LITTLE_ENDIAN)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val v = expected[y * width + x]
                val pos = y * rowStride + x * pixelStride
                buf.put(pos, (v and 0xFF).toByte())
                buf.put(pos + 1, ((v ushr 8) and 0xFF).toByte())
            }
        }

        val stacker = RawFrameStacker(width = width, height = height, whiteLevel = 65535)
        stacker.addRawSensorBuffer(buf, rowStride = rowStride, pixelStride = pixelStride)

        val shorts = stacker.finalizeToShortArray()
        for (i in expected.indices) {
            assertEquals("Pixel mismatch at index $i", expected[i], shorts[i].toInt() and 0xFFFF)
        }

        val leBuffer = RawFrameStacker.shortsToLittleEndianByteBuffer(shorts)
        assertEquals(ByteOrder.LITTLE_ENDIAN, leBuffer.order())
        assertEquals(0, leBuffer.position())
        assertEquals(expected.size * 2, leBuffer.remaining())
        for (i in expected.indices) {
            val roundTripped = leBuffer.short.toInt() and 0xFFFF
            assertEquals("Round-trip mismatch at index $i", expected[i], roundTripped)
        }
    }

    @Test
    fun rotationDegreesToExifOrientationMapsStandardAngles() {
        assertEquals(1, RawFrameStacker.rotationDegreesToExifOrientation(0))
        assertEquals(6, RawFrameStacker.rotationDegreesToExifOrientation(90))
        assertEquals(3, RawFrameStacker.rotationDegreesToExifOrientation(180))
        assertEquals(8, RawFrameStacker.rotationDegreesToExifOrientation(270))
    }

    @Test
    fun finalizeToLittleEndianByteBufferMatchesShortArrayOutput() {
        val width = 6
        val height = 4
        val blackLevels = floatArrayOf(64f, 65f, 66f, 67f)
        val stackerA = RawFrameStacker(width, height, blackLevels, whiteLevel = 16383)
        val stackerB = RawFrameStacker(width, height, blackLevels, whiteLevel = 16383)

        for (f in 0 until 3) {
            val frame = IntArray(width * height) { idx -> 120 + idx * 31 + f * 7 }
            stackerA.addRawFrame(frame)
            stackerB.addRawFrame(frame)
        }

        val expectedBuf = RawFrameStacker.shortsToLittleEndianByteBuffer(stackerA.finalizeToShortArray())
        val actualBuf = stackerB.finalizeToLittleEndianByteBuffer()

        assertEquals(ByteOrder.LITTLE_ENDIAN, actualBuf.order())
        assertEquals(0, actualBuf.position())
        assertEquals(expectedBuf.remaining(), actualBuf.remaining())

        val expectedBytes = ByteArray(expectedBuf.remaining())
        val actualBytes = ByteArray(actualBuf.remaining())
        expectedBuf.get(expectedBytes)
        actualBuf.get(actualBytes)
        assertTrue("Direct ByteBuffer output must match ShortArray conversion byte-for-byte", expectedBytes.contentEquals(actualBytes))
    }
}
