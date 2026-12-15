package com.unsunfield.pixelshift.domain

import android.content.Context
import android.graphics.Bitmap
import com.unsunfield.pixelshift.data.GpuPixelShiftEngine
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.mockito.Mock
import org.mockito.MockitoAnnotations

class ImageProcessorTest {

    @Mock
    private lateinit var mockContext: Context
    
    @Mock
    private lateinit var mockGpuEngine: GpuPixelShiftEngine

    private lateinit var imageProcessor: ImageProcessor

    @Before
    fun setup() {
        MockitoAnnotations.openMocks(this)
        imageProcessor = ImageProcessor(mockContext, mockGpuEngine)
    }

    @Test
    fun testGenerateUltraPixelShiftOffsets() {
        val counts = listOf(4, 16, 64)
        val scales = listOf(1.0f, 2.0f, 4.0f)

        for (count in counts) {
            for (scale in scales) {
                val offsets = imageProcessor.generateUltraPixelShiftOffsets(count, scale)
                assertEquals(count, offsets.size)
                for (offset in offsets) {
                    assertEquals(0f to 0f, offset)
                }
            }
        }
    }
}
