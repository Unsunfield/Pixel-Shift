package com.unsunfield.pixelshift.data

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.DngCreator
import android.media.MediaScannerConnection
import android.net.Uri
import android.provider.MediaStore
import android.util.Size
import com.unsunfield.pixelshift.domain.RawFrameStacker
import dagger.hilt.android.qualifiers.ApplicationContext
import java.nio.ByteBuffer
import java.text.SimpleDateFormat
import java.util.*
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Singleton
class MediaRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    suspend fun saveBitmap(
        bitmap: Bitmap, 
        extension: String,
        captureResult: CaptureResult? = null,
        characteristics: CameraCharacteristics? = null
    ): Pair<String, Uri>? {
        return withContext(Dispatchers.IO) {
            val resolver = context.contentResolver
            val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
            val fileName = "PixelShift_SR_$timeStamp.${extension.lowercase()}"
            
            val contentValues = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/PixelShift")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
            }
            
            val collection = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            }
            
            val imageUri = resolver.insert(collection, contentValues) ?: return@withContext null
            
            try {
                resolver.openOutputStream(imageUri)?.use { outputStream ->
                    // Standard high-quality JPEG
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 100, outputStream)
                }
                
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                    contentValues.clear()
                    contentValues.put(MediaStore.MediaColumns.IS_PENDING, 0)
                    resolver.update(imageUri, contentValues, null, null)
                }
                
                val path = getPathFromUri(imageUri)
                if (path != null) {
                    MediaScannerConnection.scanFile(context, arrayOf(path), arrayOf("image/jpeg"), null)
                }
                fileName to imageUri
            } catch (e: Exception) {
                android.util.Log.e("PixelShift", "Save Bitmap Error: ${e.message}")
                resolver.delete(imageUri, null, null)
                null
            }
        }
    }

    suspend fun saveRawDng(
        rawBuffer: ByteBuffer,
        width: Int,
        height: Int,
        characteristics: CameraCharacteristics,
        captureResult: CaptureResult,
        rotationDegrees: Int,
        frameCount: Int,
        thumbnail: Bitmap? = null,
        fallbackCharacteristics: CameraCharacteristics? = null,
        fallbackCaptureResult: CaptureResult? = null
    ): Result<Pair<String, Uri>> {
        return withContext(Dispatchers.IO) {
            val resolver = context.contentResolver
            val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
            val fileName = "PixelShift_RAW_$timeStamp.dng"

            val contentValues = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, "image/x-adobe-dng")
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/PixelShift")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
            }

            val collection = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            }

            val dngUri = resolver.insert(collection, contentValues)
                ?: return@withContext Result.failure(
                    IllegalStateException("Failed to create MediaStore entry for $fileName")
                )

            try {
                try {
                    writeDngToUri(
                        dngUri = dngUri,
                        rawBuffer = rawBuffer,
                        width = width,
                        height = height,
                        characteristics = characteristics,
                        captureResult = captureResult,
                        rotationDegrees = rotationDegrees,
                        frameCount = frameCount,
                        thumbnail = thumbnail,
                        mode = "w"
                    )
                } catch (primaryError: Exception) {
                    val canRetryWithFallback = (primaryError is IllegalArgumentException || primaryError is IllegalStateException) &&
                        fallbackCharacteristics != null &&
                        fallbackCaptureResult != null
                    if (!canRetryWithFallback) {
                        throw primaryError
                    }
                    android.util.Log.w(
                        "PixelShift",
                        "Primary DngCreator metadata failed (${primaryError.message}); retrying with fallback metadata"
                    )
                    writeDngToUri(
                        dngUri = dngUri,
                        rawBuffer = rawBuffer,
                        width = width,
                        height = height,
                        characteristics = fallbackCharacteristics,
                        captureResult = fallbackCaptureResult,
                        rotationDegrees = rotationDegrees,
                        frameCount = frameCount,
                        thumbnail = thumbnail,
                        mode = "wt"
                    )
                }

                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                    contentValues.clear()
                    contentValues.put(MediaStore.MediaColumns.IS_PENDING, 0)
                    resolver.update(dngUri, contentValues, null, null)
                }

                val path = getPathFromUri(dngUri)
                if (path != null) {
                    MediaScannerConnection.scanFile(
                        context,
                        arrayOf(path),
                        arrayOf("image/x-adobe-dng"),
                        null
                    )
                }
                Result.success(fileName to dngUri)
            } catch (e: Exception) {
                android.util.Log.e("PixelShift", "Save RAW DNG Error: ${e.message}", e)
                resolver.delete(dngUri, null, null)
                Result.failure(e)
            }
        }
    }

    private fun writeDngToUri(
        dngUri: Uri,
        rawBuffer: ByteBuffer,
        width: Int,
        height: Int,
        characteristics: CameraCharacteristics,
        captureResult: CaptureResult,
        rotationDegrees: Int,
        frameCount: Int,
        thumbnail: Bitmap?,
        mode: String
    ) {
        val resolver = context.contentResolver
        val outputStream = if (mode == "wt") {
            resolver.openOutputStream(dngUri, "wt") ?: resolver.openOutputStream(dngUri)
        } else {
            resolver.openOutputStream(dngUri)
        } ?: throw IllegalStateException("Failed to open output stream for $dngUri")

        outputStream.use { stream ->
            DngCreator(characteristics, captureResult).use { dngCreator ->
                dngCreator.setOrientation(
                    RawFrameStacker.rotationDegreesToExifOrientation(rotationDegrees)
                )
                dngCreator.setDescription("Pixel Shift RAW ($frameCount frames stacked)")
                if (thumbnail != null &&
                    thumbnail.width <= DngCreator.MAX_THUMBNAIL_DIMENSION &&
                    thumbnail.height <= DngCreator.MAX_THUMBNAIL_DIMENSION
                ) {
                    runCatching { dngCreator.setThumbnail(thumbnail) }
                }
                rawBuffer.rewind()
                dngCreator.writeByteBuffer(stream, Size(width, height), rawBuffer, 0L)
            }
        }
    }

    private fun getPathFromUri(uri: Uri): String? {
        val projection = arrayOf(MediaStore.Images.Media.DATA)
        val cursor = context.contentResolver.query(uri, projection, null, null, null)
        cursor?.use {
            if (it.moveToFirst()) {
                val columnIndex = it.getColumnIndex(MediaStore.Images.Media.DATA)
                if (columnIndex != -1) return it.getString(columnIndex)
            }
        }
        return null
    }
}
