/*
 * Copyright (c) 2026 M.KEMAL (Unsunfield). All Rights Reserved.
 * Source-available for viewing and transparency only.
 * Copying, modification, redistribution, reuse in other projects,
 * or commercial use is strictly prohibited without written permission.
 * See LICENSE in the repository root for full terms.
 */

package com.unsunfield.pixelshift.data

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlin.math.sqrt

import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class StabilityManager @Inject constructor(@ApplicationContext context: Context) {
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    /**
     * Emits a stability value between 0.0 (very shaky) and 1.0 (perfectly stable).
     */
    val stabilityFlow: Flow<Float> = callbackFlow {
        val listener = object : SensorEventListener {
            private var filteredX = 0f
            private var filteredY = 0f
            private var filteredZ = 0f
            private var initialized = false
            private var lastFilteredX = 0f
            private var lastFilteredY = 0f
            private var lastFilteredZ = 0f
            private val alpha = 0.1f
            private val noiseThreshold = 0.05f

            override fun onSensorChanged(event: SensorEvent?) {
                if (event == null) return
                val x = event.values[0]
                val y = event.values[1]
                val z = event.values[2]

                if (!initialized) {
                    filteredX = x; filteredY = y; filteredZ = z
                    lastFilteredX = x; lastFilteredY = y; lastFilteredZ = z
                    initialized = true
                    return
                }

                filteredX = alpha * x + (1 - alpha) * filteredX
                filteredY = alpha * y + (1 - alpha) * filteredY
                filteredZ = alpha * z + (1 - alpha) * filteredZ

                val deltaX = Math.abs(filteredX - lastFilteredX)
                val deltaY = Math.abs(filteredY - lastFilteredY)
                val deltaZ = Math.abs(filteredZ - lastFilteredZ)
                
                var movement = sqrt(deltaX * deltaX + deltaY * deltaY + deltaZ * deltaZ)
                if (movement < noiseThreshold) movement = 0f

                val threshold = 0.5f
                val stability = (1.0f - (movement / threshold)).coerceIn(0.0f, 1.0f)
                trySend(stability)

                lastFilteredX = filteredX; lastFilteredY = filteredY; lastFilteredZ = filteredZ
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        sensorManager.registerListener(listener, accelerometer, SensorManager.SENSOR_DELAY_UI)
        awaitClose { sensorManager.unregisterListener(listener) }
    }
}
