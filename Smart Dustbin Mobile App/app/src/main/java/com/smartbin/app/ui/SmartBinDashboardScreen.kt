package com.smartbin.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smartbin.app.model.ConnectionStatus
import com.smartbin.app.ui.components.AnimatedSmartBinHero
import com.smartbin.app.ui.components.HumidityCard
import com.smartbin.app.ui.components.LidControlCard
import com.smartbin.app.ui.components.OledBillboardCard
import com.smartbin.app.ui.components.TelemetryTrendCard
import com.smartbin.app.ui.components.TemperatureCard
import com.smartbin.app.ui.theme.LocalSmartBinPalette
import com.smartbin.app.viewmodel.SmartBinUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun SmartBinDashboardScreen(
    state: SmartBinUiState,
    onOpenBluetoothSheet: () -> Unit,
    onOpenSerialSheet: () -> Unit,
    onToggleTheme: () -> Unit,
    onToggleTempUnit: () -> Unit,
    onSetLidOpen: (Boolean) -> Unit,
    onUploadAdText: (String) -> Unit,
    onSyncClock: () -> Unit,
    onDemoLevelChange: (Float) -> Unit,
    onDismissError: () -> Unit
) {
    val palette = LocalSmartBinPalette.current
    val scrollState = rememberScrollState()

    val backgroundBrush = Brush.verticalGradient(
        colors = listOf(palette.backgroundTop, palette.backgroundBottom)
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundBrush)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top App Bar
            DashboardHeader(
                state = state,
                onOpenBluetoothSheet = onOpenBluetoothSheet,
                onOpenSerialSheet = onOpenSerialSheet,
                onToggleTheme = onToggleTheme
            )

            // Connection or Permission Error Banner
            AnimatedVisibility(
                visible = state.errorMessage != null,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                state.errorMessage?.let { msg ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(palette.coral.copy(alpha = 0.14f))
                            .border(1.dp, palette.coral.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                            .clickable(onClick = onOpenSerialSheet)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = palette.coral,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = msg,
                                    color = palette.textPrimary,
                                    fontSize = 12.sp
                                )
                                Text(
                                    text = "Tap to view connection logs",
                                    color = palette.coral,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        IconButton(onClick = onDismissError, modifier = Modifier.size(28.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Dismiss",
                                tint = palette.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            // Full Bin Critical Alert Banner (>= 90% or configured threshold)
            AnimatedVisibility(
                visible = state.telemetry.isFullAlert,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(palette.coral.copy(alpha = 0.18f))
                        .border(1.dp, palette.coral.copy(alpha = 0.60f), RoundedCornerShape(18.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.coral.copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteSweep,
                            contentDescription = null,
                            tint = palette.coral,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Bin Capacity Alert (${state.telemetry.fillLevelPercent.roundToInt()}%)",
                            color = palette.coral,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Threshold ≥ ${state.config.fullThresholdPercent}% reached — ultrasonic locked; enter PIN 1234# to empty.",
                            color = palette.textPrimary,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            // Hero Animated Smart Bin Visualization
            AnimatedSmartBinHero(
                fillLevelPercent = state.telemetry.fillLevelPercent,
                lidStatus = state.telemetry.lidStatus,
                fullThresholdPercent = state.config.fullThresholdPercent
            )

            // Interactive Demo Fill Slider (visible only in Demo Mode)
            AnimatedVisibility(
                visible = state.isDemoMode,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(palette.cardBackground)
                        .border(1.dp, palette.cyan.copy(alpha = 0.30f), RoundedCornerShape(20.dp))
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Science,
                                contentDescription = null,
                                tint = palette.cyan,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Demo Interactive Level",
                                color = palette.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            text = "Drag to preview • Tap Connect for BT",
                            color = palette.textMuted,
                            fontSize = 11.sp
                        )
                    }
                    Slider(
                        value = state.telemetry.fillLevelPercent,
                        onValueChange = onDemoLevelChange,
                        valueRange = 0f..100f,
                        colors = SliderDefaults.colors(
                            thumbColor = palette.cyan,
                            activeTrackColor = palette.cyan,
                            inactiveTrackColor = palette.binInteriorTrack
                        )
                    )
                }
            }

            // Lid Open / Closed Interactive Card
            LidControlCard(
                lidStatus = state.telemetry.lidStatus,
                onSetLidOpen = onSetLidOpen
            )

            // Temperature + Humidity 2-Column Bento Grid
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TemperatureCard(
                    temperatureCelsius = state.telemetry.temperatureCelsius,
                    useFahrenheit = state.config.useFahrenheit,
                    samples = state.history,
                    onToggleUnit = onToggleTempUnit,
                    modifier = Modifier.weight(1f)
                )
                HumidityCard(
                    humidityPercent = state.telemetry.humidityPercent,
                    samples = state.history,
                    modifier = Modifier.weight(1f)
                )
            }

            // OLED Ad Upload & Clock Sync Card
            OledBillboardCard(
                currentAdText = state.adText,
                onUploadAdText = onUploadAdText,
                onSyncClock = onSyncClock
            )

            // Telemetry History Chart Card
            TelemetryTrendCard(
                samples = state.history,
                useFahrenheit = state.config.useFahrenheit
            )

            // Footer Packet Telemetry Strip
            PacketFooterBar(
                rawPacket = state.telemetry.lastRawPacket,
                packetCount = state.telemetry.packetCount,
                lastUpdatedMillis = state.telemetry.lastUpdatedMillis,
                onClick = onOpenSerialSheet
            )

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun DashboardHeader(
    state: SmartBinUiState,
    onOpenBluetoothSheet: () -> Unit,
    onOpenSerialSheet: () -> Unit,
    onToggleTheme: () -> Unit
) {
    val palette = LocalSmartBinPalette.current

    val statusColor by animateColorAsState(
        targetValue = when (state.connectionStatus) {
            ConnectionStatus.CONNECTED -> palette.emerald
            ConnectionStatus.DEMO -> palette.cyan
            ConnectionStatus.CONNECTING -> palette.amber
            ConnectionStatus.ERROR -> palette.coral
            ConnectionStatus.DISCONNECTED -> palette.textMuted
        },
        animationSpec = tween(350),
        label = "connColor"
    )

    val statusLabel = when (state.connectionStatus) {
        ConnectionStatus.CONNECTED -> state.connectedDevice?.name ?: "Connected"
        ConnectionStatus.DEMO -> "Demo Live"
        ConnectionStatus.CONNECTING -> "Connecting..."
        ConnectionStatus.ERROR -> "Retry BT"
        ConnectionStatus.DISCONNECTED -> "Connect BT"
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "SmartBin",
                color = palette.textPrimary,
                fontSize = 24.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.5).sp
            )
            Text(
                text = "IoT Waste & Climate Telemetry",
                color = palette.textSecondary,
                fontSize = 12.sp
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Bluetooth / Connection Pill Button
            Surface(
                shape = RoundedCornerShape(50),
                color = statusColor.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, statusColor.copy(alpha = 0.48f)),
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onOpenBluetoothSheet)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (state.connectionStatus == ConnectionStatus.CONNECTED) {
                            Icons.Rounded.BluetoothConnected
                        } else {
                            Icons.Rounded.Bluetooth
                        },
                        contentDescription = "Bluetooth Connection",
                        tint = statusColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = statusLabel,
                        color = statusColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Serial Console Button
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(palette.cardBackground)
                    .border(1.dp, palette.cardBorder, CircleShape)
                    .clickable(onClick = onOpenSerialSheet),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Terminal,
                    contentDescription = "Serial Monitor & Protocol",
                    tint = palette.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }

            // Dark/Light Theme Toggle Button
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(palette.cardBackground)
                    .border(1.dp, palette.cardBorder, CircleShape)
                    .clickable(onClick = onToggleTheme),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (palette.isDark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                    contentDescription = "Toggle Theme",
                    tint = palette.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun PacketFooterBar(
    rawPacket: String,
    packetCount: Long,
    lastUpdatedMillis: Long,
    onClick: () -> Unit
) {
    val palette = LocalSmartBinPalette.current
    val timeText = if (lastUpdatedMillis > 0L) {
        SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(lastUpdatedMillis))
    } else {
        "--:--:--"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(palette.cardBackground)
            .border(1.dp, palette.cardBorder, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "LAST PACKET • $timeText",
                color = palette.textMuted,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp
            )
            Text(
                text = rawPacket.ifBlank { "Waiting for telemetry..." },
                color = palette.textSecondary,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = palette.cardElevated
        ) {
            Text(
                text = "#$packetCount",
                color = palette.cyan,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}
