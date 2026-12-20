/*
 * Copyright (c) 2026 M.KEMAL (Unsunfield). All Rights Reserved.
 * Source-available for viewing and transparency only.
 * Copying, modification, redistribution, reuse in other projects,
 * or commercial use is strictly prohibited without written permission.
 * See LICENSE in the repository root for full terms.
 */

package com.unsunfield.pixelshift.ui

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class KeyEventViewModel @Inject constructor() : ViewModel() {
    private val _shutterClicks = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val shutterClicks = _shutterClicks.asSharedFlow()

    var hardwareShutterEnabled: Boolean = true

    fun onShutterKeyPress() {
        if (hardwareShutterEnabled) {
            _shutterClicks.tryEmit(Unit)
        }
    }
}
