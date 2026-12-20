/*
 * Copyright (c) 2026 M.KEMAL (Unsunfield). All Rights Reserved.
 * Source-available for viewing and transparency only.
 * Copying, modification, redistribution, reuse in other projects,
 * or commercial use is strictly prohibited without written permission.
 * See LICENSE in the repository root for full terms.
 */

package com.unsunfield.pixelshift

import android.os.Bundle
import android.view.KeyEvent
import android.content.Intent
import android.content.pm.ActivityInfo
import androidx.activity.viewModels
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.unsunfield.pixelshift.ui.theme.PixelShiftTheme
import com.unsunfield.pixelshift.ui.CameraScreen
import com.unsunfield.pixelshift.ui.SettingsScreen
import com.unsunfield.pixelshift.ui.GalleryScreen
import com.unsunfield.pixelshift.ui.KeyEventViewModel
import com.unsunfield.pixelshift.data.SecurityManager
import androidx.core.net.toUri
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.serialization.Serializable

@Serializable
sealed interface NavRoute : NavKey

@Serializable
data object CameraRoute : NavRoute

@Serializable
data object SettingsRoute : NavRoute

@Serializable
data object GalleryRoute : NavRoute

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val keyEventViewModel: KeyEventViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SecurityManager.verifyIntegrity(this)

        // Set orientation: Landscape for tablets, Portrait for phones
        val isTablet = resources.getBoolean(R.bool.is_tablet)
        requestedOrientation = if (isTablet) {
            ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }

        enableEdgeToEdge()
        setContent {
            PixelShiftTheme {
                val backStack = rememberNavBackStack(CameraRoute)
                
                if (backStack.isNotEmpty()) {
                    NavDisplay(
                        backStack = backStack,
                        modifier = Modifier.fillMaxSize(),
                        onBack = { 
                            if (backStack.size > 1) {
                                backStack.removeAt(backStack.size - 1)
                            }
                        }
                    ) { route ->
                        NavEntry(route) {
                            when (route) {
                                is CameraRoute -> CameraScreen(
                                    onNavigateToSettings = { backStack.add(SettingsRoute) },
                                    onNavigateToGallery = { backStack.add(GalleryRoute) }
                                )
                                is SettingsRoute -> SettingsScreen(
                                    onBackClick = { 
                                        if (backStack.size > 1) {
                                            backStack.removeAt(backStack.size - 1)
                                        }
                                    }
                                )
                                is GalleryRoute -> GalleryScreen(
                                    onBackClick = {
                                        if (backStack.size > 1) {
                                            backStack.removeAt(backStack.size - 1)
                                        }
                                    },
                                    onImageClick = { uriString ->
                                        val uri = uriString.toUri()
                                        val intent = Intent(Intent.ACTION_VIEW).apply {
                                            setDataAndType(uri, "image/*")
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        
                                        try {
                                            // Use chooser to provide a better experience and avoid "No app" errors if multiple exist
                                            val chooser = Intent.createChooser(intent, "View Photo")
                                            startActivity(chooser)
                                        } catch (e: Exception) {
                                            android.util.Log.e("PixelShift", "Error opening gallery with image/*: ${e.message}")
                                            // Fallback: Try with a specific MIME type image/jpeg
                                            try {
                                                val fallbackIntent = Intent(Intent.ACTION_VIEW).apply {
                                                    setDataAndType(uri, "image/jpeg")
                                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                }
                                                startActivity(Intent.createChooser(fallbackIntent, "View Photo"))
                                            } catch (e2: Exception) {
                                                android.util.Log.e("PixelShift", "Final fallback failed: ${e2.message}")
                                            }
                                        }
                                    }
                                )
                                else -> {
                                    CameraScreen(
                                        onNavigateToSettings = { backStack.add(SettingsRoute) },
                                        onNavigateToGallery = { backStack.add(GalleryRoute) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    @Suppress("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val keyCode = event.keyCode
        
        // Block these keys from system intercept if hardware shutter is active
        val isShutterKey = when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP,
            KeyEvent.KEYCODE_VOLUME_DOWN,
            KeyEvent.KEYCODE_CAMERA,
            KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_HEADSETHOOK,
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
            KeyEvent.KEYCODE_MEDIA_NEXT,
            KeyEvent.KEYCODE_MEDIA_PREVIOUS -> true
            else -> false
        }

        if (isShutterKey && keyEventViewModel.hardwareShutterEnabled) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                keyEventViewModel.onShutterKeyPress()
            }
            return true // CRITICAL: Stop system from showing volume bar
        }

        return super.dispatchKeyEvent(event)
    }

    // Explicitly override these to ensure volume keys don't trigger system UI
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyEventViewModel.hardwareShutterEnabled && 
            (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN)) {
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyEventViewModel.hardwareShutterEnabled && 
            (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN)) {
            return true
        }
        return super.onKeyUp(keyCode, event)
    }
}
