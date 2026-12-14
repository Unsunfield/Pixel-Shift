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
        val count = 4
        val scale = 2.0f
        val offsets = imageProcessor.generateUltraPixelShiftOffsets(count, scale)
        
        assertEquals(count, offsets.size)
        // Verify base pattern for count < 6
        assertEquals(0f to 0f, offsets[0])
    }
}
