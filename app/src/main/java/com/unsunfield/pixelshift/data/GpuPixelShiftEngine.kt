/*
 * Copyright (c) 2026 M.KEMAL (Unsunfield). All Rights Reserved.
 * Source-available for viewing and transparency only.
 * Copying, modification, redistribution, reuse in other projects,
 * or commercial use is strictly prohibited without written permission.
 * See LICENSE in the repository root for full terms.
 */

package com.unsunfield.pixelshift.data

import android.graphics.Bitmap
import android.graphics.Matrix
import android.opengl.*
import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

/**
 * A GPU-accelerated processing engine for Pixel Shift reconstruction using OpenGL ES 3.0.
 * Handles headless EGL context initialization and performs frame blending and sharpening.
 */
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GpuPixelShiftEngine @Inject constructor() {

    private var eglDisplay = EGL14.EGL_NO_DISPLAY
    private var eglContext = EGL14.EGL_NO_CONTEXT
    private var eglSurface = EGL14.EGL_NO_SURFACE
    
    var maxTextureSize: Int = 0
        private set

    private fun initEGL() {
        eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        if (eglDisplay == EGL14.EGL_NO_DISPLAY) {
            throw RuntimeException("Unable to get EGL14 display")
        }

        val version = IntArray(2)
        if (!EGL14.eglInitialize(eglDisplay, version, 0, version, 1)) {
            throw RuntimeException("Unable to initialize EGL14")
        }

        val configAttribs = intArrayOf(
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_NONE
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfigs = IntArray(1)
        EGL14.eglChooseConfig(eglDisplay, configAttribs, 0, configs, 0, 1, numConfigs, 0)
        val eglConfig = configs[0] ?: throw RuntimeException("Unable to find suitable EGL config")

        val contextAttribs = intArrayOf(
            EGL14.EGL_CONTEXT_CLIENT_VERSION, 3,
            EGL14.EGL_NONE
        )
        eglContext = EGL14.eglCreateContext(eglDisplay, eglConfig, EGL14.EGL_NO_CONTEXT, contextAttribs, 0)
        if (eglContext == EGL14.EGL_NO_CONTEXT) {
            throw RuntimeException("Unable to create EGL14 context")
        }

        val pbufferAttribs = intArrayOf(
            EGL14.EGL_WIDTH, 1,
            EGL14.EGL_HEIGHT, 1,
            EGL14.EGL_NONE
        )
        eglSurface = EGL14.eglCreatePbufferSurface(eglDisplay, eglConfig, pbufferAttribs, 0)
        if (eglSurface == EGL14.EGL_NO_SURFACE) {
            throw RuntimeException("Unable to create EGL14 pbuffer surface")
        }

        if (!EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) {
            Log.e("GpuPixelShiftEngine", "eglMakeCurrent failed: " + GLUtils.getEGLErrorString(EGL14.eglGetError()))
            throw RuntimeException("eglMakeCurrent failed")
        }

        // Query max texture size once
        if (maxTextureSize == 0) {
            val maxSize = IntArray(1)
            GLES20.glGetIntegerv(GLES20.GL_MAX_TEXTURE_SIZE, maxSize, 0)
            maxTextureSize = maxSize[0]
            Log.i("GpuPixelShiftEngine", "Detected max GPU texture size: $maxTextureSize")
        }
    }

    private fun releaseEGL() {
        if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
            EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            if (eglSurface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(eglDisplay, eglSurface)
            if (eglContext != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(eglDisplay, eglContext)
            EGL14.eglTerminate(eglDisplay)
        }
        eglDisplay = EGL14.EGL_NO_DISPLAY
        eglContext = EGL14.EGL_NO_CONTEXT
        eglSurface = EGL14.EGL_NO_SURFACE
    }

    /**
     * Processes multiple bitmaps using GPU-accelerated blending and sharpening.
     * 
     * @param bitmaps List of bitmaps to blend.
     * @param scale The resolution scale factor.
     * @param offsets Sub-pixel offsets for each frame.
     * @param isNightMode Whether to apply denoising filter.
     * @param isHdrActive Whether HDR fusion is active.
     * @param frameTypes Optional list of frame types (0: Highlights, 1: Core, 2: Shadows, 3: Mid).
     * @return The reconstructed high-resolution bitmap, or null if processing failed.
     */
    fun processPixelShift(
        bitmaps: List<Bitmap>, 
        scale: Float, 
        offsets: List<Pair<Float, Float>>,
        isNightMode: Boolean = false,
        isHdrActive: Boolean = false,
        isAntiGhosting: Boolean = false,
        frameTypes: List<Int>? = null
    ): Bitmap? {
        if (bitmaps.isEmpty()) return null
        val base = bitmaps[0]
        val width = (base.width * scale).toInt()
        val height = (base.height * scale).toInt()

        // Log.d("GpuPixelShiftEngine", "Starting GPU processing: $width x $height (NightMode: $isNightMode, HDR: $isHdrActive)")

        try {
            initEGL()

            // Check texture size limit
            val maxSize = IntArray(1)
            GLES20.glGetIntegerv(GLES20.GL_MAX_TEXTURE_SIZE, maxSize, 0)
            if ((width > maxSize[0]) || (height > maxSize[0])) {
                Log.e("GpuPixelShiftEngine", "Requested size ${width}x${height} exceeds GPU limit ${maxSize[0]}")
                return null
            }

            // Setup FBO for accumulation
            val fbo = IntArray(1)
            val fboTexture = IntArray(1)
            GLES30.glGenFramebuffers(1, fbo, 0)
            GLES30.glGenTextures(1, fboTexture, 0)
            
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, fboTexture[0])
            GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA16F, width, height, 0, GLES30.GL_RGBA, GLES30.GL_HALF_FLOAT, null)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
            
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo[0])
            GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, fboTexture[0], 0)

            if (GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) != GLES30.GL_FRAMEBUFFER_COMPLETE) {
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, fboTexture[0])
                GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8, width, height, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null)
                GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, fboTexture[0], 0)
                if (GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) != GLES30.GL_FRAMEBUFFER_COMPLETE) {
                    throw RuntimeException("Framebuffer not complete")
                }
            }

            // 1. Accumulation Pass
            val accumulationShader = when {
                isHdrActive -> HDR_FUSION_SHADER
                isAntiGhosting -> ANTI_GHOST_FRAGMENT_SHADER
                else -> BLEND_FRAGMENT_SHADER
            }
            val blendProgram = createProgram(VERTEX_SHADER, accumulationShader)
            GLES30.glUseProgram(blendProgram)

            val vPositionHandle = GLES30.glGetAttribLocation(blendProgram, "vPosition")
            val vTexCoordHandle = GLES30.glGetAttribLocation(blendProgram, "vTexCoord")
            val uTextureHandle = GLES30.glGetUniformLocation(blendProgram, "uTexture")
            val uOffsetHandle = GLES30.glGetUniformLocation(blendProgram, "uOffset")
            val uAlphaHandle = GLES30.glGetUniformLocation(blendProgram, "uAlpha")
            val uFrameTypeHandle = if (isHdrActive) GLES30.glGetUniformLocation(blendProgram, "uFrameType") else -1
            val uTexelSizeBlendHandle = if (isHdrActive) GLES30.glGetUniformLocation(blendProgram, "uTexelSize") else -1
            
            // Anti-Ghosting handles
            val uRefTextureHandle = if (isAntiGhosting) GLES30.glGetUniformLocation(blendProgram, "uRefTexture") else -1

            val vertexBuffer = createFloatBuffer(QUAD_COORDS)
            val texCoordBuffer = createFloatBuffer(TEX_COORDS)

            GLES30.glViewport(0, 0, width, height)
            GLES30.glClearColor(0f, 0f, 0f, 1f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)

            GLES30.glEnable(GLES30.GL_BLEND)
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)

            val inputTextures = IntArray(1)
            GLES30.glGenTextures(1, inputTextures, 0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, inputTextures[0])
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)

            val refTextures = IntArray(1)
            if (isAntiGhosting) {
                GLES30.glGenTextures(1, refTextures, 0)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, refTextures[0])
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
                // Reference frame is the first one
                GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmaps[0], 0)
            }

            bitmaps.forEachIndexed { index, bitmap ->
                GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, inputTextures[0])
                GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0)
                GLES30.glUniform1i(uTextureHandle, 0)

                GLES30.glVertexAttribPointer(vPositionHandle, 2, GLES30.GL_FLOAT, false, 0, vertexBuffer)
                GLES30.glEnableVertexAttribArray(vPositionHandle)
                GLES30.glVertexAttribPointer(vTexCoordHandle, 2, GLES30.GL_FLOAT, false, 0, texCoordBuffer)
                GLES30.glEnableVertexAttribArray(vTexCoordHandle)

                val offset = offsets.getOrElse(index) { 0f to 0f }
                GLES30.glUniform2f(uOffsetHandle, -offset.first / width, -offset.second / height)
                GLES30.glUniform1f(uAlphaHandle, 1.0f / (index + 1))
                
                if (isHdrActive) {
                    val type = frameTypes?.getOrNull(index) ?: (index % 3)
                    GLES30.glUniform1i(uFrameTypeHandle, type)
                    GLES30.glUniform2f(uTexelSizeBlendHandle, 1.0f / width, 1.0f / height)
                }
                
                if (isAntiGhosting) {
                    GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
                    GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, refTextures[0])
                    GLES30.glUniform1i(uRefTextureHandle, 1)
                }

                GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)

                // MEMORY OPTIMIZATION: Recycle input bitmap as soon as it is uploaded to GPU
                if (index > 0 || !isAntiGhosting) {
                    bitmap.recycle()
                }
            }

            // Recycle the first bitmap if it was kept for anti-ghosting
            if (isAntiGhosting && bitmaps.isNotEmpty()) {
                bitmaps[0].recycle()
            }

            // 2. Denoising / Sharpening / Local Contrast Pass (FBO -> Final FBO)
            val finalFbo = IntArray(1)
            val finalFboTexture = IntArray(1)
            GLES30.glGenFramebuffers(1, finalFbo, 0)
            GLES30.glGenTextures(1, finalFboTexture, 0)

            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, finalFboTexture[0])
            GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA, width, height, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)

            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, finalFbo[0])
            GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, finalFboTexture[0], 0)

            if (GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) != GLES30.GL_FRAMEBUFFER_COMPLETE) {
                throw RuntimeException("Final Framebuffer not complete")
            }

            GLES30.glDisable(GLES30.GL_BLEND)
            GLES30.glViewport(0, 0, width, height)

            val finalFragmentShader = when {
                isHdrActive -> HDR_POST_PROCESS_SHADER
                isNightMode -> DENOISE_FRAGMENT_SHADER
                else -> SHARPEN_FRAGMENT_SHADER
            }
            val finalProgram = createProgram(VERTEX_SHADER, finalFragmentShader)
            GLES30.glUseProgram(finalProgram)

            val sPositionHandle = GLES30.glGetAttribLocation(finalProgram, "vPosition")
            val sTexCoordHandle = GLES30.glGetAttribLocation(finalProgram, "vTexCoord")
            val sTextureHandle = GLES30.glGetUniformLocation(finalProgram, "uTexture")
            val uTexelSizeHandle = GLES30.glGetUniformLocation(finalProgram, "uTexelSize")

            GLES30.glVertexAttribPointer(sPositionHandle, 2, GLES30.GL_FLOAT, false, 0, vertexBuffer)
            GLES30.glEnableVertexAttribArray(sPositionHandle)
            GLES30.glVertexAttribPointer(sTexCoordHandle, 2, GLES30.GL_FLOAT, false, 0, texCoordBuffer)
            GLES30.glEnableVertexAttribArray(sTexCoordHandle)

            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, fboTexture[0])
            GLES30.glUniform1i(sTextureHandle, 0)
            GLES30.glUniform2f(uTexelSizeHandle, 1.0f / width, 1.0f / height)

            if (finalFragmentShader == SHARPEN_FRAGMENT_SHADER) {
                val uSharpnessHandle = GLES30.glGetUniformLocation(finalProgram, "uSharpness")
                val uBlurRadiusHandle = GLES30.glGetUniformLocation(finalProgram, "uBlurRadius")
                GLES30.glUniform1f(uSharpnessHandle, 0.25f)
                GLES30.glUniform1f(uBlurRadiusHandle, (scale * 0.5f).coerceIn(1.0f, 2.5f))
            }

            GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)

            // Read output with memory optimization
            System.gc() 
            
            val resultBitmap = try {
                Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            } catch (e: OutOfMemoryError) {
                throw RuntimeException("OOM while creating result bitmap (${width}x${height})")
            }

            val buffer = try {
                ByteBuffer.allocateDirect(width * height * 4).order(ByteOrder.nativeOrder())
            } catch (oom: OutOfMemoryError) {
                resultBitmap.recycle()
                throw RuntimeException("OOM while allocating transfer buffer: ${oom.message}")
            }

            GLES30.glReadPixels(0, 0, width, height, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, buffer)
            buffer.rewind()
            resultBitmap.copyPixelsFromBuffer(buffer)

            // Cleanup GL resources
            GLES30.glDeleteTextures(1, inputTextures, 0)
            if (isAntiGhosting) GLES30.glDeleteTextures(1, refTextures, 0)
            GLES30.glDeleteTextures(1, fboTexture, 0)
            GLES30.glDeleteFramebuffers(1, fbo, 0)
            GLES30.glDeleteTextures(1, finalFboTexture, 0)
            GLES30.glDeleteFramebuffers(1, finalFbo, 0)
            GLES30.glDeleteProgram(blendProgram)
            GLES30.glDeleteProgram(finalProgram)

            return resultBitmap
        } catch (e: Exception) {
            Log.e("GpuPixelShiftEngine", "GPU processing error: ${e.message}", e)
            throw e 
        } catch (oom: OutOfMemoryError) {
            Log.e("GpuPixelShiftEngine", "GPU processing OutOfMemory", oom)
            throw RuntimeException("GPU Processing failed: Insufficient memory for 100MP result")
        } finally {
            releaseEGL()
        }
    }

    private fun createProgram(vertexSource: String, fragmentSource: String): Int {
        val vertexShader = loadShader(GLES30.GL_VERTEX_SHADER, vertexSource)
        val fragmentShader = loadShader(GLES30.GL_FRAGMENT_SHADER, fragmentSource)
        val program = GLES30.glCreateProgram()
        GLES30.glAttachShader(program, vertexShader)
        GLES30.glAttachShader(program, fragmentShader)
        GLES30.glLinkProgram(program)
        val linkStatus = IntArray(1)
        GLES30.glGetProgramiv(program, GLES30.GL_LINK_STATUS, linkStatus, 0)
        if (linkStatus[0] != GLES30.GL_TRUE) {
            Log.e("GpuPixelShiftEngine", "Could not link program: ${GLES30.glGetProgramInfoLog(program)}")
            GLES30.glDeleteProgram(program)
            return 0
        }
        return program
    }

    /**
     * Session-based processing to handle high frame counts without keeping all bitmaps in RAM.
     */
    inner class ProcessingSession(
        val width: Int,
        val height: Int,
        private val isNightMode: Boolean,
        private val isHdrActive: Boolean,
        private val isAntiGhosting: Boolean,
        private val scale: Float = 1.0f
    ) {
        private var fbo = IntArray(1)
        private var fboTexture = IntArray(1)
        private var inputTextures = IntArray(1)
        private var refTextures = IntArray(1)
        private var blendProgram: Int = 0
        private var vertexBuffer = createFloatBuffer(QUAD_COORDS)
        private var texCoordBuffer = createFloatBuffer(TEX_COORDS)
        
        private var vPositionHandle: Int = 0
        private var vTexCoordHandle: Int = 0
        private var uTextureHandle: Int = 0
        private var uOffsetHandle: Int = 0
        private var uAlphaHandle: Int = 0
        private var uFrameTypeHandle: Int = 0
        private var uTexelSizeBlendHandle: Int = 0
        private var uRefTextureHandle: Int = 0
        private var released: Boolean = false

        init {
            initEGL()
            
            GLES30.glGenFramebuffers(1, fbo, 0)
            GLES30.glGenTextures(1, fboTexture, 0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, fboTexture[0])
            GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA16F, width, height, 0, GLES30.GL_RGBA, GLES30.GL_HALF_FLOAT, null)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo[0])
            GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, fboTexture[0], 0)

            if (GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) != GLES30.GL_FRAMEBUFFER_COMPLETE) {
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, fboTexture[0])
                GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8, width, height, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null)
                GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, fboTexture[0], 0)
                if (GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) != GLES30.GL_FRAMEBUFFER_COMPLETE) {
                    throw RuntimeException("Session Framebuffer not complete")
                }
            }

            val accumulationShader = when {
                isHdrActive -> HDR_FUSION_SHADER
                isAntiGhosting -> ANTI_GHOST_FRAGMENT_SHADER
                else -> BLEND_FRAGMENT_SHADER
            }
            blendProgram = createProgram(VERTEX_SHADER, accumulationShader)
            GLES30.glUseProgram(blendProgram)

            vPositionHandle = GLES30.glGetAttribLocation(blendProgram, "vPosition")
            vTexCoordHandle = GLES30.glGetAttribLocation(blendProgram, "vTexCoord")
            uTextureHandle = GLES30.glGetUniformLocation(blendProgram, "uTexture")
            uOffsetHandle = GLES30.glGetUniformLocation(blendProgram, "uOffset")
            uAlphaHandle = GLES30.glGetUniformLocation(blendProgram, "uAlpha")
            uFrameTypeHandle = if (isHdrActive) GLES30.glGetUniformLocation(blendProgram, "uFrameType") else -1
            uTexelSizeBlendHandle = if (isHdrActive) GLES30.glGetUniformLocation(blendProgram, "uTexelSize") else -1
            uRefTextureHandle = if (isAntiGhosting) GLES30.glGetUniformLocation(blendProgram, "uRefTexture") else -1

            GLES30.glViewport(0, 0, width, height)
            GLES30.glClearColor(0f, 0f, 0f, 1f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
            GLES30.glEnable(GLES30.GL_BLEND)
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)

            GLES30.glGenTextures(1, inputTextures, 0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, inputTextures[0])
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)

            if (isAntiGhosting) {
                GLES30.glGenTextures(1, refTextures, 0)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, refTextures[0])
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
            }
        }

        fun addFrame(bitmap: Bitmap, index: Int, offset: Pair<Float, Float>, frameType: Int = 1) {
            if (released) return
            if (!EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) {
                Log.e("GpuPixelShiftEngine", "Session addFrame: eglMakeCurrent failed")
                return
            }
            GLES30.glUseProgram(blendProgram)
            
            if (isAntiGhosting && index == 0) {
                GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, refTextures[0])
                GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0)
            }

            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, inputTextures[0])
            GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0)
            GLES30.glUniform1i(uTextureHandle, 0)

            GLES30.glVertexAttribPointer(vPositionHandle, 2, GLES30.GL_FLOAT, false, 0, vertexBuffer)
            GLES30.glEnableVertexAttribArray(vPositionHandle)
            GLES30.glVertexAttribPointer(vTexCoordHandle, 2, GLES30.GL_FLOAT, false, 0, texCoordBuffer)
            GLES30.glEnableVertexAttribArray(vTexCoordHandle)

            GLES30.glUniform2f(uOffsetHandle, -offset.first / width, -offset.second / height)
            GLES30.glUniform1f(uAlphaHandle, 1.0f / (index + 1))
            
            if (isHdrActive) {
                GLES30.glUniform1i(uFrameTypeHandle, frameType)
                GLES30.glUniform2f(uTexelSizeBlendHandle, 1.0f / width, 1.0f / height)
            }
            
            if (isAntiGhosting) {
                GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, refTextures[0])
                GLES30.glUniform1i(uRefTextureHandle, 1)
            }

            GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        }

        fun finalize(): Bitmap? {
            if (released) return null
            if (!EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) {
                Log.e("GpuPixelShiftEngine", "Session finalize: eglMakeCurrent failed")
                return null
            }
            try {
                // 2. Denoising / Sharpening / Local Contrast Pass (FBO -> Final FBO)
                val finalFbo = IntArray(1)
                val finalFboTexture = IntArray(1)
                GLES30.glGenFramebuffers(1, finalFbo, 0)
                GLES30.glGenTextures(1, finalFboTexture, 0)

                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, finalFboTexture[0])
                GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA, width, height, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null)
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)

                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, finalFbo[0])
                GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, finalFboTexture[0], 0)

                GLES30.glDisable(GLES30.GL_BLEND)
                GLES30.glViewport(0, 0, width, height)

                val finalFragmentShader = when {
                    isHdrActive -> HDR_POST_PROCESS_SHADER
                    isNightMode -> DENOISE_FRAGMENT_SHADER
                    else -> SHARPEN_FRAGMENT_SHADER
                }
                val finalProgram = createProgram(VERTEX_SHADER, finalFragmentShader)
                GLES30.glUseProgram(finalProgram)

                val sPositionHandle = GLES30.glGetAttribLocation(finalProgram, "vPosition")
                val sTexCoordHandle = GLES30.glGetAttribLocation(finalProgram, "vTexCoord")
                val sTextureHandle = GLES30.glGetUniformLocation(finalProgram, "uTexture")
                val uTexelSizeHandle = GLES30.glGetUniformLocation(finalProgram, "uTexelSize")

                GLES30.glVertexAttribPointer(sPositionHandle, 2, GLES30.GL_FLOAT, false, 0, vertexBuffer)
                GLES30.glEnableVertexAttribArray(sPositionHandle)
                GLES30.glVertexAttribPointer(sTexCoordHandle, 2, GLES30.GL_FLOAT, false, 0, texCoordBuffer)
                GLES30.glEnableVertexAttribArray(sTexCoordHandle)

                GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, fboTexture[0])
                GLES30.glUniform1i(sTextureHandle, 0)
                GLES30.glUniform2f(uTexelSizeHandle, 1.0f / width, 1.0f / height)

                if (finalFragmentShader == SHARPEN_FRAGMENT_SHADER) {
                    val uSharpnessHandle = GLES30.glGetUniformLocation(finalProgram, "uSharpness")
                    val uBlurRadiusHandle = GLES30.glGetUniformLocation(finalProgram, "uBlurRadius")
                    GLES30.glUniform1f(uSharpnessHandle, 0.25f)
                    GLES30.glUniform1f(uBlurRadiusHandle, (scale * 0.5f).coerceIn(1.0f, 2.5f))
                }

                GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)

                System.gc() 
                val resultBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                val buffer = ByteBuffer.allocateDirect(width * height * 4).order(ByteOrder.nativeOrder())
                GLES30.glReadPixels(0, 0, width, height, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, buffer)
                buffer.rewind()
                resultBitmap.copyPixelsFromBuffer(buffer)

                // Cleanup
                GLES30.glDeleteTextures(1, inputTextures, 0)
                if (isAntiGhosting) GLES30.glDeleteTextures(1, refTextures, 0)
                GLES30.glDeleteTextures(1, fboTexture, 0)
                GLES30.glDeleteFramebuffers(1, fbo, 0)
                GLES30.glDeleteTextures(1, finalFboTexture, 0)
                GLES30.glDeleteFramebuffers(1, finalFbo, 0)
                GLES30.glDeleteProgram(blendProgram)
                GLES30.glDeleteProgram(finalProgram)
                released = true

                return resultBitmap
            } finally {
                released = true
                releaseEGL()
            }
        }

        fun release() {
            if (released) return
            released = true
            try {
                if (eglDisplay != EGL14.EGL_NO_DISPLAY && eglContext != EGL14.EGL_NO_CONTEXT && eglSurface != EGL14.EGL_NO_SURFACE) {
                    if (EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) {
                        GLES30.glDeleteTextures(1, inputTextures, 0)
                        if (isAntiGhosting) GLES30.glDeleteTextures(1, refTextures, 0)
                        GLES30.glDeleteTextures(1, fboTexture, 0)
                        GLES30.glDeleteFramebuffers(1, fbo, 0)
                        if (blendProgram != 0) GLES30.glDeleteProgram(blendProgram)
                    }
                }
            } catch (e: Exception) {
                Log.w("GpuPixelShiftEngine", "Error releasing session resources: ${e.message}")
            } finally {
                releaseEGL()
            }
        }
    }

    fun createSession(
        width: Int,
        height: Int,
        isNightMode: Boolean,
        isHdrActive: Boolean,
        isAntiGhosting: Boolean,
        scale: Float = 1.0f
    ): ProcessingSession {
        return ProcessingSession(width, height, isNightMode, isHdrActive, isAntiGhosting, scale)
    }

    fun startEnhancementSession() {
        initEGL()
    }

    fun endEnhancementSession() {
        releaseEGL()
    }

    fun enhanceTile(tile: Bitmap, scale: Float, reuseEgl: Boolean = false): Bitmap? {
        val width = tile.width
        val height = tile.height
        
        try {
            if (!reuseEgl) initEGL()
            else if (!EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) {
                 return null
            }
            
            val fbo = IntArray(1)
            val fboTexture = IntArray(1)
            GLES20.glGenFramebuffers(1, fbo, 0)
            GLES20.glGenTextures(1, fboTexture, 0)
            
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, fboTexture[0])
            GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA, width, height, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
            
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo[0])
            GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, fboTexture[0], 0)

            GLES30.glDisable(GLES30.GL_BLEND)

            val program = createProgram(VERTEX_SHADER, SHARPEN_FRAGMENT_SHADER)
            GLES30.glUseProgram(program)
            
            val inputTextures = IntArray(1)
            GLES30.glGenTextures(1, inputTextures, 0)
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, inputTextures[0])
            GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, tile, 0)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)

            val vPositionHandle = GLES30.glGetAttribLocation(program, "vPosition")
            val vTexCoordHandle = GLES30.glGetAttribLocation(program, "vTexCoord")
            val uTextureHandle = GLES30.glGetUniformLocation(program, "uTexture")
            val uTexelSizeHandle = GLES30.glGetUniformLocation(program, "uTexelSize")
            val uSharpnessHandle = GLES30.glGetUniformLocation(program, "uSharpness")
            val uBlurRadiusHandle = GLES30.glGetUniformLocation(program, "uBlurRadius")

            val vertexBuffer = createFloatBuffer(QUAD_COORDS)
            val texCoordBuffer = createFloatBuffer(TEX_COORDS)

            GLES30.glViewport(0, 0, width, height)
            GLES30.glVertexAttribPointer(vPositionHandle, 2, GLES30.GL_FLOAT, false, 0, vertexBuffer)
            GLES30.glEnableVertexAttribArray(vPositionHandle)
            GLES30.glVertexAttribPointer(vTexCoordHandle, 2, GLES30.GL_FLOAT, false, 0, texCoordBuffer)
            GLES30.glEnableVertexAttribArray(vTexCoordHandle)
            
            GLES30.glUniform1i(uTextureHandle, 0)
            GLES30.glUniform2f(uTexelSizeHandle, 1.0f / width, 1.0f / height)
            GLES30.glUniform1f(uSharpnessHandle, 0.25f)
            GLES30.glUniform1f(uBlurRadiusHandle, (scale * 0.5f).coerceIn(1.0f, 2.5f))

            GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
            
            val outBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val buffer = ByteBuffer.allocateDirect(width * height * 4)
            buffer.order(ByteOrder.nativeOrder())
            GLES30.glReadPixels(0, 0, width, height, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, buffer)
            buffer.rewind()
            outBitmap.copyPixelsFromBuffer(buffer)
            
            // Clean up
            GLES30.glDeleteTextures(1, inputTextures, 0)
            GLES30.glDeleteTextures(1, fboTexture, 0)
            GLES30.glDeleteFramebuffers(1, fbo, 0)
            GLES30.glDeleteProgram(program)
            
            return outBitmap
        } catch (e: Exception) {
            return null
        } finally {
            if (!reuseEgl) releaseEGL()
        }
    }

    private fun loadShader(type: Int, shaderCode: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, shaderCode)
        GLES30.glCompileShader(shader)
        val compiled = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, compiled, 0)
        if (compiled[0] == 0) {
            Log.e("GpuPixelShiftEngine", "Could not compile shader $type: ${GLES30.glGetShaderInfoLog(shader)}")
            GLES30.glDeleteShader(shader)
            return 0
        }
        return shader
    }

    private fun createFloatBuffer(coords: FloatArray): FloatBuffer {
        val bb = ByteBuffer.allocateDirect(coords.size * 4)
        bb.order(ByteOrder.nativeOrder())
        val fb = bb.asFloatBuffer()
        fb.put(coords)
        fb.position(0)
        return fb
    }

    companion object {
        private val QUAD_COORDS = floatArrayOf(
            -1.0f,  1.0f,
            -1.0f, -1.0f,
             1.0f,  1.0f,
             1.0f, -1.0f
        )
        private val TEX_COORDS = floatArrayOf(
            0.0f, 1.0f,
            0.0f, 0.0f,
            1.0f, 1.0f,
            1.0f, 0.0f
        )

        private const val CATMULL_ROM_HELPER = """
            vec3 sampleCatmullRom(sampler2D tex, vec2 uv) {
                vec2 texSize = vec2(textureSize(tex, 0));
                vec2 samplePos = uv * texSize;
                vec2 texPos1 = floor(samplePos - 0.5) + 0.5;
                vec2 f = samplePos - texPos1;

                vec2 w0 = f * (-0.5 + f * (1.0 - 0.5 * f));
                vec2 w1 = 1.0 + f * f * (-2.5 + 1.5 * f);
                vec2 w2 = f * (0.5 + f * (2.0 - 1.5 * f));
                vec2 w3 = f * f * (-0.5 + 0.5 * f);

                vec2 w12 = w1 + w2;
                vec2 offset12 = w2 / w12;

                vec2 texPos0 = (texPos1 - 1.0) / texSize;
                vec2 texPos3 = (texPos1 + 2.0) / texSize;
                vec2 texPos12 = (texPos1 + offset12) / texSize;

                vec3 result = vec3(0.0);
                result += texture(tex, vec2(texPos12.x, texPos0.y)).rgb * (w12.x * w0.y);
                result += texture(tex, vec2(texPos0.x, texPos12.y)).rgb * (w0.x * w12.y);
                result += texture(tex, vec2(texPos12.x, texPos12.y)).rgb * (w12.x * w12.y);
                result += texture(tex, vec2(texPos3.x, texPos12.y)).rgb * (w3.x * w12.y);
                result += texture(tex, vec2(texPos12.x, texPos3.y)).rgb * (w12.x * w3.y);

                float weightSum = (w12.x * w0.y) + (w0.x * w12.y) + (w12.x * w12.y) + (w3.x * w12.y) + (w12.x * w3.y);
                return clamp(result / weightSum, 0.0, 1.0);
            }
        """

        internal const val VERTEX_SHADER = """#version 300 es
            precision highp float;
            in vec4 vPosition;
            in vec2 vTexCoord;
            out vec2 texCoord;
            void main() {
                gl_Position = vPosition;
                texCoord = vTexCoord;
            }
        """

        internal const val BLEND_FRAGMENT_SHADER = """#version 300 es
            precision highp float;
            uniform sampler2D uTexture;
            uniform vec2 uOffset;
            uniform float uAlpha;
            in vec2 texCoord;
            out vec4 fragColor;
            $CATMULL_ROM_HELPER
            void main() {
                fragColor = vec4(sampleCatmullRom(uTexture, texCoord + uOffset), uAlpha);
            }
        """

        internal const val ANTI_GHOST_FRAGMENT_SHADER = """#version 300 es
            precision highp float;
            uniform sampler2D uTexture;
            uniform sampler2D uRefTexture;
            uniform vec2 uOffset;
            uniform float uAlpha;
            in vec2 texCoord;
            out vec4 fragColor;
            $CATMULL_ROM_HELPER
            void main() {
                vec3 current = sampleCatmullRom(uTexture, texCoord + uOffset);
                vec3 reference = sampleCatmullRom(uRefTexture, texCoord);
                
                // Calculate luma difference for motion detection
                float currentLuma = dot(current, vec3(0.299, 0.587, 0.114));
                float refLuma = dot(reference, vec3(0.299, 0.587, 0.114));
                
                float diff = abs(currentLuma - refLuma);
                
                // Motion factor: 1.0 if same, 0.0 if significantly different
                // Threshold 0.08 is sensitive enough for cars/moving objects
                float motionFactor = smoothstep(0.18, 0.08, diff);
                
                // If motion is detected, we reduce this frame's alpha,
                // effectively keeping the accumulated (reference) data in the FBO.
                fragColor = vec4(current, uAlpha * motionFactor);
            }
        """

        internal const val HDR_FUSION_SHADER = """#version 300 es
            precision highp float;
            uniform sampler2D uTexture;
            uniform vec2 uOffset;
            uniform float uAlpha;
            uniform int uFrameType;
            uniform vec2 uTexelSize;
            in vec2 texCoord;
            out vec4 fragColor;
            $CATMULL_ROM_HELPER
            float getWeight(vec3 color, int type) {
                float luma = dot(color, vec3(0.299, 0.587, 0.114));
                
                // Gaussian weighting centered on ideal luma for each frame type
                // Type 0: Highlights (-EV), favor bright pixels that are now recoverable
                // Type 1: Core (0EV), favor midtones
                // Type 2: Shadows (+EV), favor dark pixels that are now clean
                
                float target = 0.5;
                if (type == 0) target = 0.8; // High recovery
                if (type == 2) target = 0.2; // Shadow recovery
                
                float w = exp(-pow(luma - target, 2.0) / 0.15);
                return clamp(w, 0.01, 1.0);
            }

            vec3 bilateralDenoise(vec2 uv, vec3 centralColor) {
                float totalWeight = 1.0;
                vec3 sum = centralColor;
                for (float x = -1.5; x <= 1.5; x += 1.5) {
                    for (float y = -1.5; y <= 1.5; y += 1.5) {
                        if (x == 0.0 && y == 0.0) continue;
                        vec2 sampleUv = uv + vec2(x, y) * uTexelSize;
                        vec3 sampleColor = texture(uTexture, sampleUv).rgb;
                        float d = length(centralColor - sampleColor);
                        float w = exp(-d * d / 0.01); 
                        sum += sampleColor * w;
                        totalWeight += w;
                    }
                }
                return sum / totalWeight;
            }

            void main() {
                vec2 uv = texCoord + uOffset;
                vec3 color = sampleCatmullRom(uTexture, uv);
                
                // Denoise shadow frames more aggressively to prevent noise injection
                if (uFrameType == 2 || uFrameType == 0) {
                    color = bilateralDenoise(uv, color);
                }
                
                float weight = getWeight(color, uFrameType);
                
                // Boost weight for detail preservation (Local Contrast)
                vec3 neighbor = texture(uTexture, uv + vec2(uTexelSize.x, 0.0)).rgb;
                float edge = length(color - neighbor);
                weight *= (1.0 + edge * 2.0);
                
                if (uAlpha >= 0.999) {
                    fragColor = vec4(color, 1.0);
                } else {
                    fragColor = vec4(color, clamp(weight * uAlpha, 0.0, 1.0));
                }
            }
        """

        internal const val HDR_POST_PROCESS_SHADER = """#version 300 es
            precision highp float;
            uniform sampler2D uTexture;
            uniform vec2 uTexelSize;
            in vec2 texCoord;
            out vec4 fragColor;

            vec3 ToneMap(vec3 x) {
                return clamp(x, 0.0, 1.0);
            }

            void main() {
                vec3 color = texture(uTexture, texCoord).rgb;
                
                // Local Contrast Enhancement (Unsharp Mask)
                vec3 blurred = vec3(0.0);
                float total = 0.0;
                for (float x = -2.0; x <= 2.0; x += 1.0) {
                    for (float y = -2.0; y <= 2.0; y += 1.0) {
                        blurred += texture(uTexture, texCoord + vec2(x, y) * uTexelSize).rgb;
                        total += 1.0;
                    }
                }
                blurred /= total;
                
                // Subtle contrast boost for natural detail
                vec3 enhanced = color + (color - blurred) * 0.08;
                fragColor = vec4(ToneMap(enhanced), 1.0);
            }
        """

        internal const val DENOISE_FRAGMENT_SHADER = """#version 300 es
            precision highp float;
            uniform sampler2D uTexture;
            uniform vec2 uTexelSize;
            in vec2 texCoord;
            out vec4 fragColor;

            vec3 ToneMap(vec3 x) {
                return clamp(x, 0.0, 1.0);
            }

            void main() {
                vec3 centralColor = texture(uTexture, texCoord).rgb;
                float gaussianWeightTotal = 0.2;
                vec3 sum = centralColor * 0.2;
                
                // Edge-Aware Denoise (Bilateral approximation)
                for (float x = -2.0; x <= 2.0; x += 1.0) {
                    for (float y = -2.0; y <= 2.0; y += 1.0) {
                        if (x == 0.0 && y == 0.0) continue;
                        
                        vec2 offset = vec2(x, y) * uTexelSize;
                        vec3 sampleColor = texture(uTexture, texCoord + offset).rgb;
                        
                        float spatialDist = length(vec2(x, y));
                        float colorDist = length(centralColor - sampleColor);
                        
                        float weight = exp(-(spatialDist * spatialDist) / 4.0 - (colorDist * colorDist) / 0.1);
                        sum += sampleColor * weight;
                        gaussianWeightTotal += weight;
                    }
                }
                
                vec3 denoised = sum / gaussianWeightTotal;
                fragColor = vec4(ToneMap(denoised), 1.0);
            }
        """

        internal const val SHARPEN_FRAGMENT_SHADER = """#version 300 es
            precision highp float;
            uniform sampler2D uTexture;
            uniform vec2 uTexelSize;
            uniform float uSharpness;
            uniform float uBlurRadius;
            in vec2 texCoord;
            out vec4 fragColor;

            vec3 ToneMap(vec3 x) {
                return clamp(x, 0.0, 1.0);
            }

            void main() {
                vec3 c5 = texture(uTexture, texCoord).rgb;

                // Exact 5x5 isotropic Gaussian ([1,4,6,4,1]/16 outer product) via 9 bilinear taps
                float radius = (uBlurRadius > 0.0) ? uBlurRadius : 1.0;
                vec2 blurStep = uTexelSize * (1.2 * radius);

                vec3 blurred = c5 * 0.140625;
                blurred += texture(uTexture, texCoord + vec2(0.0, -blurStep.y)).rgb * 0.1171875;
                blurred += texture(uTexture, texCoord + vec2(0.0,  blurStep.y)).rgb * 0.1171875;
                blurred += texture(uTexture, texCoord + vec2(-blurStep.x, 0.0)).rgb * 0.1171875;
                blurred += texture(uTexture, texCoord + vec2( blurStep.x, 0.0)).rgb * 0.1171875;
                blurred += texture(uTexture, texCoord + vec2(-blurStep.x, -blurStep.y)).rgb * 0.09765625;
                blurred += texture(uTexture, texCoord + vec2( blurStep.x, -blurStep.y)).rgb * 0.09765625;
                blurred += texture(uTexture, texCoord + vec2(-blurStep.x,  blurStep.y)).rgb * 0.09765625;
                blurred += texture(uTexture, texCoord + vec2( blurStep.x,  blurStep.y)).rgb * 0.09765625;

                float centerLuma = dot(c5, vec3(0.299, 0.587, 0.114));
                float blurLuma = dot(blurred, vec3(0.299, 0.587, 0.114));
                float detail = centerLuma - blurLuma;

                // Noise/grid-residual coring suppresses low-amplitude pattern artifacts in flat areas
                float coring = smoothstep(0.012, 0.045, abs(detail));
                float strength = (uSharpness > 0.0) ? uSharpness : 0.25;
                float deltaLuma = clamp(detail * strength * coring, -0.12, 0.12);

                vec3 sharpened = clamp(c5 + vec3(deltaLuma), 0.0, 1.0);

                float outLuma = dot(sharpened, vec3(0.299, 0.587, 0.114));
                vec3 saturated = mix(vec3(outLuma), sharpened, 1.02);

                fragColor = vec4(ToneMap(saturated), 1.0);
            }
        """
    }
}
