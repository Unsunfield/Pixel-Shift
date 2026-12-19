package com.unsunfield.pixelshift.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.window.core.layout.WindowWidthSizeClass
import androidx.hilt.navigation.compose.hiltViewModel
import com.unsunfield.pixelshift.domain.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import com.unsunfield.pixelshift.ui.theme.*
import com.unsunfield.pixelshift.R
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBackClick: () -> Unit,
    viewModel: CameraViewModel = hiltViewModel(),
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    
    val adaptiveInfo = currentWindowAdaptiveInfo()
    val isExpanded = adaptiveInfo.windowSizeClass.windowWidthSizeClass != WindowWidthSizeClass.COMPACT
    val backButtonSize = if (isExpanded) 52.dp else 36.dp

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = CameraBodyBlack,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CameraBodyBlack)
                    .statusBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (isExpanded) 72.dp else 56.dp)
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CameraIconButton(
                        onClick = onBackClick,
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        size = backButtonSize
                    )
                    Spacer(modifier = Modifier.width(if (isExpanded) 24.dp else 16.dp))
                    Text(
                        text = stringResource(R.string.camera_menu),
                        style = (if (isExpanded) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium).copy(
                            color = CameraTextWhite,
                            letterSpacing = 1.sp,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                        )
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
                .background(CameraBodyBlack)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            // Group 1
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(R.string.image_quality),
                    style = MaterialTheme.typography.labelSmall,
                    color = CameraTextGold,
                    letterSpacing = 1.sp
                )
                
                SettingToggle(
                    title = stringResource(R.string.hq_reconstruction),
                    description = stringResource(R.string.hq_reconstruction_description),
                    checked = uiState.highQualityMerge,
                    onCheckedChange = viewModel::setHighQualityMerge
                )

                SettingToggle(
                    title = stringResource(R.string.night_shift),
                    description = stringResource(R.string.night_shift_description),
                    checked = uiState.isNightMode,
                    onCheckedChange = viewModel::setNightMode
                )

                SettingToggle(
                    title = stringResource(R.string.light_balance),
                    description = stringResource(R.string.light_balance_description),
                    checked = uiState.isLightBalanceEnabled,
                    onCheckedChange = viewModel::setLightBalanceEnabled
                )
                
                SettingToggle(
                    title = stringResource(R.string.viewfinder_grid),
                    description = stringResource(R.string.viewfinder_grid_description),
                    checked = uiState.gridLines,
                    onCheckedChange = viewModel::setGridLines
                )

                SettingToggle(
                    title = stringResource(R.string.hardware_shutter),
                    description = stringResource(R.string.hardware_shutter_description),
                    checked = uiState.hardwareShutterEnabled,
                    onCheckedChange = viewModel::setHardwareShutterEnabled
                )

                SettingToggle(
                    title = stringResource(R.string.anti_ghosting),
                    description = stringResource(R.string.anti_ghosting_description),
                    checked = uiState.antiGhostingEnabled,
                    onCheckedChange = viewModel::setAntiGhostingEnabled
                )

                SettingToggle(
                    title = stringResource(R.string.raw_dng_mode),
                    description = if (uiState.isRawSupported) {
                        stringResource(R.string.raw_dng_mode_description)
                    } else {
                        stringResource(R.string.raw_not_supported)
                    },
                    checked = uiState.captureFormat == CaptureFormat.RAW_DNG,
                    onCheckedChange = { enabled ->
                        viewModel.setCaptureFormat(if (enabled) CaptureFormat.RAW_DNG else CaptureFormat.JPEG)
                    }
                )
            }


            // Group 3
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(R.string.processing_engine),
                    style = MaterialTheme.typography.labelSmall,
                    color = CameraTextGold,
                    letterSpacing = 1.sp
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ProcessingMode.entries.forEach { mode ->
                        MenuItem(
                            selected = uiState.processingMode == mode,
                            onClick = { viewModel.setProcessingMode(mode) },
                            label = mode.displayName,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SettingToggle(
    title: String,
    description: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Surface(
        onClick = { onCheckedChange(!checked) },
        color = CameraBodyGrey,
        shape = RoundedCornerShape(2.dp),
        border = BorderStroke(0.5.dp, CameraAccentedGrey),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 24.dp)) {
                Text(
                    text = title, 
                    color = CameraTextWhite, 
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                    )
                )
                if (description != null) {
                    Text(
                        text = description,
                        color = CameraTextWhite.copy(alpha = 0.5f),
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = CameraFocusGreen,
                    checkedTrackColor = CameraFocusGreen.copy(alpha = 0.4f),
                    uncheckedThumbColor = CameraAccentedGrey,
                    uncheckedTrackColor = CameraAccentedGrey.copy(alpha = 0.4f)
                )
            )
        }
    }
}
