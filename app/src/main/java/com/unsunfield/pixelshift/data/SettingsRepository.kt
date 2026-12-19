package com.unsunfield.pixelshift.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.unsunfield.pixelshift.domain.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

@Singleton
class SettingsRepository @Inject constructor(@ApplicationContext private val context: Context) {

    private object PreferencesKeys {
        val ASPECT_RATIO = stringPreferencesKey("aspect_ratio")
        val FRAME_COUNT = intPreferencesKey("frame_count")
        val HIGH_QUALITY_MERGE = booleanPreferencesKey("high_quality_merge")
        val GRID_LINES = booleanPreferencesKey("grid_lines")
        val FLASH_MODE = stringPreferencesKey("flash_mode")
        val RESOLUTION_SCALE = stringPreferencesKey("resolution_scale")
        val PROCESSING_MODE = stringPreferencesKey("processing_mode")
        val TRIPOD_WARNING_SHOWN = booleanPreferencesKey("tripod_warning_shown")
        val NIGHT_MODE = booleanPreferencesKey("night_mode")
        val LIGHT_BALANCE_ENABLED = booleanPreferencesKey("light_balance_enabled")
        val HARDWARE_SHUTTER_ENABLED = booleanPreferencesKey("hardware_shutter_enabled")
        val ANTI_GHOSTING_ENABLED = booleanPreferencesKey("anti_ghosting_enabled")
        val ULTRA_RES_WARNING_ENABLED = booleanPreferencesKey("ultra_res_warning_enabled")
        val RAM_OPTIMIZATION_ENABLED = booleanPreferencesKey("ram_optimization_enabled")
        val CAPTURE_FORMAT = stringPreferencesKey("capture_format")
    }

    val settingsFlow: Flow<CameraSettings> = context.dataStore.data.map { preferences ->
        CameraSettings(
            aspectRatio = try {
                AspectRatio.valueOf(preferences[PreferencesKeys.ASPECT_RATIO] ?: AspectRatio.RATIO_4_3.name)
            } catch (e: Exception) {
                AspectRatio.RATIO_4_3
            },
            frameCount = preferences[PreferencesKeys.FRAME_COUNT] ?: 4,
            highQualityMerge = preferences[PreferencesKeys.HIGH_QUALITY_MERGE] ?: false,
            gridLines = preferences[PreferencesKeys.GRID_LINES] ?: false,
            flashMode = try {
                FlashMode.valueOf(preferences[PreferencesKeys.FLASH_MODE] ?: FlashMode.OFF.name)
            } catch (e: Exception) {
                FlashMode.OFF
            },
            resolutionScale = try {
                ResolutionScale.valueOf(preferences[PreferencesKeys.RESOLUTION_SCALE] ?: ResolutionScale.MID.name)
            } catch (e: Exception) {
                ResolutionScale.MID
            },
            processingMode = try {
                ProcessingMode.valueOf(preferences[PreferencesKeys.PROCESSING_MODE] ?: ProcessingMode.HYBRID.name)
            } catch (e: Exception) {
                ProcessingMode.HYBRID
            },
            tripodWarningShown = true, // Always true to never show the warning
            isNightMode = preferences[PreferencesKeys.NIGHT_MODE] ?: false,
            isLightBalanceEnabled = preferences[PreferencesKeys.LIGHT_BALANCE_ENABLED] ?: false,
            hardwareShutterEnabled = preferences[PreferencesKeys.HARDWARE_SHUTTER_ENABLED] ?: false,
            antiGhostingEnabled = preferences[PreferencesKeys.ANTI_GHOSTING_ENABLED] ?: false,
            ultraResWarningEnabled = preferences[PreferencesKeys.ULTRA_RES_WARNING_ENABLED] ?: false,
            ramOptimizationEnabled = true, // Always true and cannot be disabled
            captureFormat = try {
                CaptureFormat.valueOf(preferences[PreferencesKeys.CAPTURE_FORMAT] ?: CaptureFormat.JPEG.name)
            } catch (e: Exception) {
                CaptureFormat.JPEG
            }
        )
    }

    suspend fun updateAspectRatio(ratio: AspectRatio) {
        context.dataStore.edit { it[PreferencesKeys.ASPECT_RATIO] = ratio.name }
    }

    suspend fun updateFrameCount(count: Int) {
        context.dataStore.edit { it[PreferencesKeys.FRAME_COUNT] = count }
    }

    suspend fun updateHighQualityMerge(enabled: Boolean) {
        context.dataStore.edit { it[PreferencesKeys.HIGH_QUALITY_MERGE] = enabled }
    }

    suspend fun updateGridLines(enabled: Boolean) {
        context.dataStore.edit { it[PreferencesKeys.GRID_LINES] = enabled }
    }

    suspend fun updateFlashMode(mode: FlashMode) {
        context.dataStore.edit { it[PreferencesKeys.FLASH_MODE] = mode.name }
    }

    suspend fun updateResolutionScale(scale: ResolutionScale) {
        context.dataStore.edit { it[PreferencesKeys.RESOLUTION_SCALE] = scale.name }
    }

    suspend fun updateProcessingMode(mode: ProcessingMode) {
        context.dataStore.edit { it[PreferencesKeys.PROCESSING_MODE] = mode.name }
    }

    suspend fun updateTripodWarningShown(shown: Boolean) {
        context.dataStore.edit { it[PreferencesKeys.TRIPOD_WARNING_SHOWN] = shown }
    }

    suspend fun updateNightMode(enabled: Boolean) {
        context.dataStore.edit { it[PreferencesKeys.NIGHT_MODE] = enabled }
    }

    suspend fun updateLightBalanceEnabled(enabled: Boolean) {
        context.dataStore.edit { it[PreferencesKeys.LIGHT_BALANCE_ENABLED] = enabled }
    }

    suspend fun updateHardwareShutterEnabled(enabled: Boolean) {
        context.dataStore.edit { it[PreferencesKeys.HARDWARE_SHUTTER_ENABLED] = enabled }
    }

    suspend fun updateAntiGhostingEnabled(enabled: Boolean) {
        context.dataStore.edit { it[PreferencesKeys.ANTI_GHOSTING_ENABLED] = enabled }
    }

    suspend fun updateUltraResWarningEnabled(enabled: Boolean) {
        context.dataStore.edit { it[PreferencesKeys.ULTRA_RES_WARNING_ENABLED] = enabled }
    }

    suspend fun updateRamOptimizationEnabled(enabled: Boolean) {
        context.dataStore.edit { it[PreferencesKeys.RAM_OPTIMIZATION_ENABLED] = enabled }
    }

    suspend fun updateCaptureFormat(format: CaptureFormat) {
        context.dataStore.edit { it[PreferencesKeys.CAPTURE_FORMAT] = format.name }
    }


}
