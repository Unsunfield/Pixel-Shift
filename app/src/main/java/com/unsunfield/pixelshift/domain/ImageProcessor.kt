package com.unsunfield.pixelshift.domain

import android.app.ActivityManager
import android.content.Context
import android.graphics.*
import android.media.Image
import androidx.camera.core.ImageProxy
import com.unsunfield.pixelshift.data.GpuPixelShiftEngine
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlin.math.sqrt

class ImageProcessor @Inject constructor(
    @ApplicationContext private val context: Context,
    private val gpuEngine: GpuPixelShiftEngine
) {
    fun decodeAndRotateImage(image: ImageProxy): Bitmap? {
        val bitmap = decodeJpeg(image) ?: return null

        val matrix = Matrix().apply {
            postRotate(image.imageInfo.rotationDegrees.toFloat())
        }
        
        return try {
            val rotatedBitmap = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            if (rotatedBitmap != bitmap) bitmap.recycle()
            rotatedBitmap
        } catch (e: OutOfMemoryError) {
            android.util.Log.e("ImageProcessor", "OOM rotating bitmap")
            bitmap
        }
    }

    private fun decodeJpeg(image: ImageProxy): Bitmap? {
        val buffer = image.planes[0].buffer
        val bytes = ByteArray(buffer.remaining())
        buffer.rewind()
        buffer.get(bytes)
        
        return try {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (e: OutOfMemoryError) {
            android.util.Log.e("ImageProcessor", "OOM decoding image proxy")
            null
        }
    }

    fun cropToAspectRatio(bitmap: Bitmap, aspectRatio: AspectRatio): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        
        val targetRatioValue = if (aspectRatio == AspectRatio.FULL_SCREEN) {
            val metrics = context.resources.displayMetrics
            val screenW = metrics.widthPixels.toFloat()
            val screenH = metrics.heightPixels.toFloat()
            if (screenH > screenW) screenW / screenH else screenH / screenW
        } else {
            aspectRatio.ratio
        }

        val isPortrait = height > width
        val targetRatio = if (isPortrait) {
            if (targetRatioValue > 1f) 1f / targetRatioValue else targetRatioValue
        } else {
            if (targetRatioValue < 1f) 1f / targetRatioValue else targetRatioValue
        }
        
        val currentRatio = width.toFloat() / height.toFloat()
        
        var newWidth = width
        var newHeight = height
        var x = 0
        var y = 0
        
        if (currentRatio > targetRatio) {
            newWidth = (height * targetRatio).toInt()
            x = (width - newWidth) / 2
        } else if (currentRatio < targetRatio) {
            newHeight = (width / targetRatio).toInt()
            y = (height - newHeight) / 2
        } else {
            return bitmap
        }
        
        return try {
            Bitmap.createBitmap(bitmap, x, y, newWidth, newHeight)
        } catch (e: Exception) {
            bitmap
        }
    }

    fun processHighResPixelShift(bitmaps: List<Bitmap>, scaleFactor: Float): Bitmap? {
        if (bitmaps.isEmpty()) return null
        val frameCount = bitmaps.size
        val base = bitmaps[0]
        
        val finalWidth = (base.width * scaleFactor).toInt()
        val finalHeight = (base.height * scaleFactor).toInt()

        val result = try {
            Bitmap.createBitmap(finalWidth, finalHeight, Bitmap.Config.ARGB_8888)
        } catch (e: OutOfMemoryError) {
            return null
        }
        
        val canvas = Canvas(result)
        val paint = Paint().apply {
            isAntiAlias = true
            isFilterBitmap = true
            isDither = true
        }
        val matrixPool = Matrix()
        
        val offsets = generateUltraPixelShiftOffsets(frameCount, scaleFactor)

        matrixPool.reset()
        matrixPool.postScale(scaleFactor, scaleFactor)
        matrixPool.postTranslate(offsets[0].first, offsets[0].second)
        
        paint.alpha = 255
        canvas.drawBitmap(bitmaps[0], matrixPool, paint)
        // Memory Optimization: Recycle as soon as it's drawn
        bitmaps[0].recycle()

        if (frameCount > 1) {
            for (i in 1 until frameCount) {
                val weight = 1.0f / (i + 1)
                val adaptiveAlpha = (255 * weight * 1.1f).toInt().coerceIn(0, 255)
                paint.alpha = adaptiveAlpha
                
                matrixPool.reset()
                matrixPool.postScale(scaleFactor, scaleFactor)
                matrixPool.postTranslate(offsets[i].first, offsets[i].second)
                canvas.drawBitmap(bitmaps[i], matrixPool, paint)
                // Memory Optimization: Recycle as soon as it's drawn
                bitmaps[i].recycle()
            }
        }

        val finalBitmap = applyUltraSharpnessEnhancement(result, scaleFactor)
        if (finalBitmap != result) result.recycle()
        return finalBitmap
    }

    fun processHighResPixelShiftGPU(
        bitmaps: List<Bitmap>,
        scaleFactor: Float,
        offsets: List<Pair<Float, Float>>,
        isNightMode: Boolean,
        isHdrActive: Boolean,
        isAntiGhosting: Boolean,
        frameTypes: List<Int>? = null
    ): Bitmap? {
        return gpuEngine.processPixelShift(
            bitmaps = bitmaps,
            scale = scaleFactor,
            offsets = offsets,
            isNightMode = isNightMode,
            isHdrActive = isHdrActive,
            isAntiGhosting = isAntiGhosting,
            frameTypes = frameTypes
        )
    }

    fun createGpuSession(
        width: Int,
        height: Int,
        isNightMode: Boolean,
        isHdrActive: Boolean,
        isAntiGhosting: Boolean
    ): GpuPixelShiftEngine.ProcessingSession {
        return gpuEngine.createSession(width, height, isNightMode, isHdrActive, isAntiGhosting)
    }

    fun calculateScaleFactor(base: Bitmap, resolutionScale: ResolutionScale, aspectRatio: AspectRatio, frameCount: Int = 1, processingMode: ProcessingMode = ProcessingMode.GPU): Float {
        val width = base.width.toDouble()
        val height = base.height.toDouble()
        val currentRatio = width / height

        val targetRatioValue = if (aspectRatio == AspectRatio.FULL_SCREEN) {
            val metrics = context.resources.displayMetrics
            val screenW = metrics.widthPixels.toFloat()
            val screenH = metrics.heightPixels.toFloat()
            if (screenH > screenW) screenW / screenH else screenH / screenW
        } else {
            aspectRatio.ratio
        }

        val isPortrait = height > width
        val targetRatio = if (isPortrait) {
            if (targetRatioValue > 1f) 1f / targetRatioValue else targetRatioValue
        } else {
            if (targetRatioValue < 1f) 1f / targetRatioValue else targetRatioValue
        }

        val cropAreaRatio = when {
            currentRatio > targetRatio -> targetRatio / currentRatio
            currentRatio < targetRatio -> currentRatio / targetRatio
            else -> 1.0
        }

        val originalMP = (width * height) / 1_000_000.0
        val adjustedTargetMP = resolutionScale.megapixels.toDouble() / cropAreaRatio
        val targetMPGoal = adjustedTargetMP.coerceAtMost(700.0)
        
        var scaleFactor = 1.0f
        if (originalMP < targetMPGoal) {
            scaleFactor = sqrt(targetMPGoal / originalMP).toFloat()
        }
        
        if (resolutionScale.megapixels >= 100 && scaleFactor < 2.0f) scaleFactor = 2.0f

        val availableMemory = getAvailableMemory()
        
        // REFINED MEMORY ESTIMATION:
        // 1. Accumulation Buffer / Strips (RGBA8888 = 4 bytes/px in CPU/HYBRID, RGBA16F = 8 bytes/px in GPU)
        val pixelSize = if (processingMode == ProcessingMode.GPU) 8.0 else 4.0
        val accumulationMem = (width * scaleFactor * height * scaleFactor * pixelSize)
        
        // 2. Input Bitmaps (4 bytes/px). Since we recycle iteratively, we only need ~2 at a time.
        val inputMem = (width * height * 4.0 * 2.0)
        
        // In CPU/HYBRID mode, we don't need a separate result bitmap UNTIL stitching.
        // So during the heavy capture phase, we only need accumulationMem + inputMem.
        val estimatedTotalMemory = (accumulationMem + inputMem).toLong()

        // Relaxed check for ULTRA modes (200MP+)
        // We allow using up to 95% of available memory because we really want those megapixels.
        val memoryThreshold = if (resolutionScale.megapixels >= 200) 0.95 else 0.75

        if (estimatedTotalMemory > availableMemory * memoryThreshold) {
            // Recalculate max safe scale factor
            val maxSafeMemory = availableMemory * (memoryThreshold - 0.02) - inputMem
            val maxSafeMP = (maxSafeMemory / pixelSize) / 1_000_000.0
            val safeScale = if (originalMP < maxSafeMP) sqrt(maxSafeMP / originalMP).toFloat() else 1.0f
            
            // Only downscale if we are REALLY out of memory (less than 95% of target)
            if (safeScale < scaleFactor * 0.95f) {
                 scaleFactor = safeScale
            }
        }
        
        // GPU DIMENSION LIMIT check - ONLY apply if using pure GPU mode
        // Hybrid mode is aware of GPU limits for tiles via applyTiledGpuEnhancement, 
        // but the main buffer can exceed it.
        if (processingMode == ProcessingMode.GPU) {
            val maxDimSupported = if (gpuEngine.maxTextureSize > 0) gpuEngine.maxTextureSize.toDouble() else 8192.0
            
            if (width * scaleFactor > maxDimSupported) scaleFactor = (maxDimSupported / width).toFloat()
            if (height * scaleFactor > maxDimSupported) scaleFactor = (maxDimSupported / height).toFloat()
        }
        
        return scaleFactor
    }

    fun applyUltraSharpnessEnhancement(bitmap: Bitmap, scale: Float, useTiledGpu: Boolean = false): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        
        // Automatically use tiled GPU for anything over 100MP
        val effectiveUseTiledGpu = useTiledGpu || (width.toLong() * height > 100_000_000)

        if (effectiveUseTiledGpu) {
            return applyTiledGpuEnhancement(bitmap, scale)
        }

        val result = try {
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        } catch (e: OutOfMemoryError) {
            return bitmap
        }
        val canvas = Canvas(result)
        
        // 1. Draw base image
        val basePaint = Paint().apply {
            isAntiAlias = true
            isFilterBitmap = true
        }
        canvas.drawBitmap(bitmap, 0f, 0f, basePaint)

        // 2. Apply Subtle High-Pass Contrast (Improved to avoid mesh artifacts)
        // Instead of shifting the bitmap (which causes grid patterns), we use a high-pass blend
        val detailPaint = Paint().apply {
            isAntiAlias = true
            isFilterBitmap = true
            // Reduced alpha and removed spatial offset 'd' to prevent "örgü" (mesh) patterns
            alpha = (20 * (1.0f + (scale * 0.02f))).toInt().coerceAtMost(45)
            
            colorFilter = ColorMatrixColorFilter(ColorMatrix().apply {
                val contrast = 1.15f 
                val brightness = -10f
                set(floatArrayOf(
                    contrast, 0f, 0f, 0f, brightness,
                    0f, contrast, 0f, 0f, brightness,
                    0f, 0f, contrast, 0f, brightness,
                    0f, 0f, 0f, 1f, 0f
                ))
            })
            // Use a slight blur to isolate edges without spatial shift
            maskFilter = BlurMaskFilter(0.5f * scale, BlurMaskFilter.Blur.INNER)
        }
        
        canvas.drawBitmap(bitmap, 0f, 0f, detailPaint)
        
        // 3. Final color touchup
        val finalPaint = Paint().apply {
            colorFilter = ColorMatrixColorFilter(ColorMatrix().apply {
                setSaturation(1.03f) 
            })
        }
        val finalResult = try {
            val res = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            Canvas(res).drawBitmap(result, 0f, 0f, finalPaint)
            res
        } catch (e: OutOfMemoryError) {
            result
        }

        if (finalResult != result) result.recycle()
        return finalResult
    }

    private fun applyTiledGpuEnhancement(bitmap: Bitmap, scale: Float): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        
        System.gc()
        
        val result = try {
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        } catch (e: OutOfMemoryError) {
            System.gc()
            try {
                Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            } catch (e2: OutOfMemoryError) {
                return bitmap
            }
        }
        
        val canvas = Canvas(result)
        val paint = Paint().apply { isAntiAlias = true; isFilterBitmap = true }
        
        val baseTileSize = if (gpuEngine.maxTextureSize > 0) gpuEngine.maxTextureSize.coerceAtMost(2048) else 2048
        val tileSize = if (width.toLong() * height > 400_000_000) baseTileSize / 2 else baseTileSize
        val overlap = 16

        // PERFORMANCE OPTIMIZATION: Start one EGL session for all tiles
        gpuEngine.startEnhancementSession()
        try {
            for (y in 0 until height step tileSize) {
                for (x in 0 until width step tileSize) {
                    // Overlapped tiling: Extract a larger area to avoid boundary artifacts
                    val srcLeft = (x - overlap).coerceAtLeast(0)
                    val srcTop = (y - overlap).coerceAtLeast(0)
                    val srcRight = (x + tileSize + overlap).coerceAtMost(width)
                    val srcBottom = (y + tileSize + overlap).coerceAtMost(height)
                    
                    val srcWidth = srcRight - srcLeft
                    val srcHeight = srcBottom - srcTop
                    
                    val tile = try {
                        Bitmap.createBitmap(bitmap, srcLeft, srcTop, srcWidth, srcHeight)
                    } catch (e: OutOfMemoryError) {
                        System.gc()
                        Bitmap.createBitmap(bitmap, srcLeft, srcTop, srcWidth, srcHeight)
                    }
                    
                    // Use reuseEgl = true to avoid repeated init/release
                    val enhancedTile = gpuEngine.enhanceTile(tile, scale, reuseEgl = true) ?: tile
                    
                    // Stitch only the original inner area from the enhanced padded tile
                    val innerLeft = x - srcLeft
                    val innerTop = y - srcTop
                    val innerRight = (x + tileSize).coerceAtMost(width) - srcLeft
                    val innerBottom = (y + tileSize).coerceAtMost(height) - srcTop
                    
                    val srcRect = Rect(innerLeft, innerTop, innerRight, innerBottom)
                    val destRect = Rect(x, y, x + (innerRight - innerLeft), y + (innerBottom - innerTop))
                    
                    canvas.drawBitmap(enhancedTile, srcRect, destRect, paint)
                    
                    if (enhancedTile != tile) enhancedTile.recycle()
                    tile.recycle()
                }
            }
        } finally {
            gpuEngine.endEnhancementSession()
        }
        return result
    }

    fun calculateCropBounds(width: Int, height: Int, aspectRatio: AspectRatio): Rect {
        val targetRatioValue = if (aspectRatio == AspectRatio.FULL_SCREEN) {
            val metrics = context.resources.displayMetrics
            val screenW = metrics.widthPixels.toFloat()
            val screenH = metrics.heightPixels.toFloat()
            if (screenH > screenW) screenW / screenH else screenH / screenW
        } else {
            aspectRatio.ratio
        }

        val isPortrait = height > width
        val targetRatio = if (isPortrait) {
            if (targetRatioValue > 1f) 1f / targetRatioValue else targetRatioValue
        } else {
            if (targetRatioValue < 1f) 1f / targetRatioValue else targetRatioValue
        }
        
        val currentRatio = width.toFloat() / height.toFloat()
        
        var newWidth = width
        var newHeight = height
        var x = 0
        var y = 0
        
        if (currentRatio > targetRatio) {
            newWidth = (height * targetRatio).toInt()
            x = (width - newWidth) / 2
        } else if (currentRatio < targetRatio) {
            newHeight = (width / targetRatio).toInt()
            y = (height - newHeight) / 2
        }
        
        return Rect(x, y, x + newWidth, y + newHeight)
    }

    fun generateUltraPixelShiftOffsets(count: Int, scale: Float): List<Pair<Float, Float>> {
        val baseOffsets = mutableListOf<Pair<Float, Float>>()
        val subShift = 0.25f * scale
        
        // Randomized jitter to break up aliasing patterns (mesh artifacts)
        val random = java.util.Random(42) // Fixed seed for deterministic behavior
        val jitterAmount = 0.05f * scale

        val pattern = listOf(
            0f to 0f, 
            subShift to 0f, 
            0f to subShift, 
            subShift to subShift, 
            -subShift to 0f, 
            0f to -subShift
        )

        for (i in 0 until count) {
            val jitterX = (random.nextFloat() - 0.5f) * jitterAmount
            val jitterY = (random.nextFloat() - 0.5f) * jitterAmount

            if (i < pattern.size) {
                baseOffsets.add((pattern[i].first + jitterX) to (pattern[i].second + jitterY))
            } else {
                val angle = (i * 137.5f)
                val radius = subShift * (i.toFloat() / count)
                val x = radius * Math.cos(Math.toRadians(angle.toDouble())).toFloat()
                val y = radius * Math.sin(Math.toRadians(angle.toDouble())).toFloat()
                baseOffsets.add((x + jitterX) to (y + jitterY))
            }
        }
        return baseOffsets
    }

    fun getAvailableMemory(): Long {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memoryInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memoryInfo)
        return memoryInfo.availMem
    }
}
