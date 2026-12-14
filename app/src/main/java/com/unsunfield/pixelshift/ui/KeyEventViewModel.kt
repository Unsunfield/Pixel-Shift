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
