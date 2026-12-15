package com.unsunfield.pixelshift.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GpuPixelShiftEngineShaderTest {

    private val allShaders = listOf(
        "VERTEX_SHADER" to GpuPixelShiftEngine.VERTEX_SHADER,
        "BLEND_FRAGMENT_SHADER" to GpuPixelShiftEngine.BLEND_FRAGMENT_SHADER,
        "ANTI_GHOST_FRAGMENT_SHADER" to GpuPixelShiftEngine.ANTI_GHOST_FRAGMENT_SHADER,
        "HDR_FUSION_SHADER" to GpuPixelShiftEngine.HDR_FUSION_SHADER,
        "HDR_POST_PROCESS_SHADER" to GpuPixelShiftEngine.HDR_POST_PROCESS_SHADER,
        "DENOISE_FRAGMENT_SHADER" to GpuPixelShiftEngine.DENOISE_FRAGMENT_SHADER,
        "SHARPEN_FRAGMENT_SHADER" to GpuPixelShiftEngine.SHARPEN_FRAGMENT_SHADER
    )

    @Test
    fun allShadersUseHighPrecisionFloat() {
        for ((name, shader) in allShaders) {
            assertTrue("$name must declare precision highp float;", shader.contains("precision highp float;"))
            assertFalse("$name must not contain precision mediump float;", shader.contains("precision mediump float;"))
        }
    }

    @Test
    fun accumulationShadersUseCatmullRomSampling() {
        val accumulationShaders = listOf(
            "BLEND_FRAGMENT_SHADER" to GpuPixelShiftEngine.BLEND_FRAGMENT_SHADER,
            "ANTI_GHOST_FRAGMENT_SHADER" to GpuPixelShiftEngine.ANTI_GHOST_FRAGMENT_SHADER,
            "HDR_FUSION_SHADER" to GpuPixelShiftEngine.HDR_FUSION_SHADER
        )
        for ((name, shader) in accumulationShaders) {
            assertTrue("$name must use sampleCatmullRom", shader.contains("sampleCatmullRom"))
        }
    }

    @Test
    fun sharpenShaderUsesIsotropicGaussianAndNoiseCoring() {
        val sharpen = GpuPixelShiftEngine.SHARPEN_FRAGMENT_SHADER
        assertTrue(sharpen.contains("0.140625"))
        assertTrue(sharpen.contains("0.1171875"))
        assertTrue(sharpen.contains("0.09765625"))
        assertTrue(sharpen.contains("uBlurRadius"))
        assertTrue(sharpen.contains("smoothstep"))
        assertFalse(sharpen.contains("(c2 + c4 + c6 + c8) * 0.25"))
    }
}
