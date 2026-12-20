/*
 * Copyright (c) 2026 M.KEMAL (Unsunfield). All Rights Reserved.
 * Source-available for viewing and transparency only.
 * Copying, modification, redistribution, reuse in other projects,
 * or commercial use is strictly prohibited without written permission.
 * See LICENSE in the repository root for full terms.
 */

package com.unsunfield.pixelshift.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Camera
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.time.Duration.Companion.milliseconds
import com.unsunfield.pixelshift.ui.theme.*

@Composable
fun CameraIconButton(
    onClick: () -> Unit,
    icon: ImageVector,
    label: String? = null,
    size: Dp = 48.dp,
    tint: Color = CameraTextWhite,
    labelColor: Color = CameraTextWhite.copy(alpha = 0.8f),
    selected: Boolean = false,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() }
) {
    val isPressed by interactionSource.collectIsPressedAsState()
    
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            onClick = onClick,
            interactionSource = interactionSource,
            shape = CircleShape,
            color = when {
                isPressed -> Color.Black.copy(alpha = 0.5f)
                selected -> CameraFocusGreen.copy(alpha = 0.3f)
                else -> Color.Black.copy(alpha = 0.25f)
            },
            border = BorderStroke(1.dp, if (selected) CameraFocusGreen else Color.White.copy(alpha = 0.15f)),
            modifier = Modifier
                .size(size)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = tint,
                    modifier = Modifier.size(size * 0.55f)
                )
            }
        }
        if (label != null) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 9.sp,
                    color = labelColor,
                    letterSpacing = 1.sp,
                    shadow = Shadow(
                        color = Color.Black,
                        offset = Offset(1f, 1f),
                        blurRadius = 2f
                    )
                )
            )
        }
    }
}

@Composable
fun ShutterButton(
    onClick: () -> Unit,
    isCapturing: Boolean
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    
    Box(
        modifier = Modifier
            .size(80.dp)
            .drawBehind {
                drawCircle(
                    color = Color.Black.copy(alpha = 0.2f),
                    radius = size.width / 2
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.1f),
                    radius = size.width / 2,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx())
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Surface(
            onClick = onClick,
            interactionSource = interactionSource,
            enabled = !isCapturing,
            shape = CircleShape,
            color = if (isCapturing) Color.DarkGray.copy(alpha = 0.5f) else Color.White.copy(alpha = 0.12f),
            modifier = Modifier
                .size(if (isPressed) 68.dp else 72.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        brush = Brush.radialGradient(
                            colors = listOf(Color.White.copy(alpha = 0.2f), Color.Transparent)
                        )
                    )
                    .border(2.dp, Color.White.copy(alpha = 0.3f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (isCapturing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(32.dp),
                        color = CameraFocusGreen,
                        strokeWidth = 3.dp
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .border(2.dp, CameraActionRed.copy(alpha = 0.8f), CircleShape)
                            .background(CameraActionRed.copy(alpha = 0.2f), CircleShape)
                    )
                }
            }
        }
    }
}

@Composable
fun InfoDisplay(
    label: String,
    value: String,
    unit: String = "",
    color: Color = CameraInfoCyan
) {
    Column(
        modifier = Modifier
            .background(Color.Transparent)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.Start
    ) {
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 8.sp,
                color = CameraTextWhite.copy(alpha = 0.7f),
                shadow = Shadow(Color.Black, Offset(1f, 1f), 2f)
            )
        )
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = value,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    color = color,
                    shadow = Shadow(Color.Black.copy(alpha = 0.5f), Offset(1f, 1f), 3f)
                )
            )
            if (unit.isNotEmpty()) {
                Text(
                    text = unit,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        color = color.copy(alpha = 0.7f),
                        shadow = Shadow(Color.Black, Offset(1f, 1f), 2f)
                    ),
                    modifier = Modifier.padding(start = 2.dp, bottom = 2.dp)
                )
            }
        }
    }
}

@Composable
fun Stepper(
    value: Int,
    onValueChange: (Int) -> Unit,
    valueRange: IntRange,
    label: String
) {
    val minusInteractionSource = remember { MutableInteractionSource() }
    val plusInteractionSource = remember { MutableInteractionSource() }
    val isMinusPressed by minusInteractionSource.collectIsPressedAsState()
    val isPlusPressed by plusInteractionSource.collectIsPressedAsState()

    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val currentValueState = rememberUpdatedState(value)

    // Handle repeating for Minus
    LaunchedEffect(isMinusPressed) {
        if (isMinusPressed) {
            delay(400)
            var currentDelay = 200L
            while (isMinusPressed) {
                val snapshotValue = currentValueState.value
                if (snapshotValue > valueRange.first) {
                    currentOnValueChange(snapshotValue - 1)
                }
                delay(currentDelay.milliseconds)
                currentDelay = (currentDelay * 0.8f).toLong().coerceAtLeast(50L)
            }
        }
    }

    // Handle repeating for Plus
    LaunchedEffect(isPlusPressed) {
        if (isPlusPressed) {
            delay(400)
            var currentDelay = 200L
            while (isPlusPressed) {
                val snapshotValue = currentValueState.value
                if (snapshotValue < valueRange.last) {
                    currentOnValueChange(snapshotValue + 1)
                }
                delay(currentDelay.milliseconds)
                currentDelay = (currentDelay * 0.8f).toLong().coerceAtLeast(50L)
            }
        }
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                color = CameraTextGold,
                letterSpacing = 1.sp,
                shadow = Shadow(Color.Black, Offset(1f, 1f), 2f)
            )
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Minus Button
            CameraIconButton(
                onClick = { if (value > valueRange.first) onValueChange(value - 1) },
                icon = Icons.Default.Remove,
                size = 44.dp,
                interactionSource = minusInteractionSource
            )

            // Value Display (Digital Screen Look)
            Surface(
                color = Color.Black.copy(alpha = 0.4f),
                shape = RoundedCornerShape(4.dp),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f)),
                modifier = Modifier.width(64.dp).height(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = value.toString(),
                        style = MaterialTheme.typography.titleMedium.copy(
                            color = CameraTextGold,
                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                            shadow = Shadow(Color.Black, Offset(1f, 1f), 4f)
                        )
                    )
                }
            }

            // Plus Button
            CameraIconButton(
                onClick = { if (value < valueRange.last) onValueChange(value + 1) },
                icon = Icons.Default.Add,
                size = 44.dp,
                interactionSource = plusInteractionSource
            )
        }
    }
}

@Composable
fun Dial(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    label: String
) {
    // Calculate rotation angle based on value
    val rotation = ((value - valueRange.start) / (valueRange.endInclusive - valueRange.start) * 240f) - 120f
    
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                color = CameraTextGold,
                letterSpacing = 1.sp
            )
        )
        Spacer(modifier = Modifier.height(8.dp))
        Box(
            modifier = Modifier.size(120.dp),
            contentAlignment = Alignment.Center
        ) {
            // Main Dial Body
            Surface(
                shape = CircleShape,
                color = CameraBodyGrey,
                modifier = Modifier
                    .fillMaxSize()
                    .shadow(12.dp, CircleShape)
                    .border(2.dp, CameraAccentedGrey, CircleShape)
            ) {
                Box {
                    // Physical Ridges (Fixed)
                    repeat(36) { i ->
                        val angleDeg = (i * 10f)
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(2.dp)
                                .drawBehind {
                                    val angleRad = Math.toRadians(angleDeg.toDouble()).toFloat()
                                    val start = Offset(
                                        center.x + (size.width / 2.2f) * Math.cos(angleRad.toDouble()).toFloat(),
                                        center.y + (size.width / 2.2f) * Math.sin(angleRad.toDouble()).toFloat()
                                    )
                                    val end = Offset(
                                        center.x + (size.width / 2.0f) * Math.cos(angleRad.toDouble()).toFloat(),
                                        center.y + (size.width / 2.0f) * Math.sin(angleRad.toDouble()).toFloat()
                                    )
                                    drawLine(Color.Black.copy(alpha = 0.5f), start, end, 3f)
                                }
                        )
                    }
                    
                    // Rotating Pointer Center
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = CameraBodyBlack,
                            modifier = Modifier
                                .size(74.dp)
                                .graphicsLayer(rotationZ = rotation) // THIS MAKES IT ROTATE
                                .border(1.dp, CameraHighlight, CircleShape)
                        ) {
                            Box(contentAlignment = Alignment.TopCenter) {
                                Box(
                                    modifier = Modifier
                                        .padding(top = 8.dp)
                                        .size(6.dp, 14.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(CameraTextGold)
                                )
                            }
                        }
                    }
                }
            }
            
            // Interaction Overlay (Invisible but functional slider)
            Slider(
                value = value,
                onValueChange = onValueChange,
                valueRange = valueRange,
                modifier = Modifier.fillMaxSize(),
                colors = SliderDefaults.colors(
                    thumbColor = Color.Transparent,
                    activeTrackColor = Color.Transparent,
                    inactiveTrackColor = Color.Transparent,
                    activeTickColor = Color.Transparent,
                    inactiveTickColor = Color.Transparent
                )
            )
        }
    }
}

@Composable
fun MenuItem(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(2.dp),
        color = when {
            selected -> CameraTextGold.copy(alpha = 0.8f)
            !enabled -> Color.Black.copy(alpha = 0.1f)
            else -> Color.Black.copy(alpha = 0.3f)
        },
        border = BorderStroke(0.5.dp, if (selected) CameraTextGold else Color.White.copy(alpha = if (enabled) 0.15f else 0.05f)),
        modifier = modifier.height(44.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label.uppercase(),
                modifier = Modifier.padding(horizontal = 8.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                style = MaterialTheme.typography.labelSmall.copy(
                    color = when {
                        selected -> Color.Black
                        !enabled -> CameraTextWhite.copy(alpha = 0.2f)
                        else -> CameraTextWhite
                    },
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                    fontSize = 10.sp,
                    shadow = if (!selected && enabled) Shadow(Color.Black, Offset(1f, 1f), 2f) else null
                )
            )
        }
    }
}
