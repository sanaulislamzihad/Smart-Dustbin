package com.smartbin.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smartbin.app.model.BluetoothDeviceUi
import com.smartbin.app.model.ConnectionStatus
import com.smartbin.app.model.DelimiterOption
import com.smartbin.app.model.ProtocolConfig
import com.smartbin.app.model.SerialDirection
import com.smartbin.app.model.SerialLogEntry
import com.smartbin.app.ui.theme.LocalSmartBinPalette
import com.smartbin.app.viewmodel.SmartBinUiState
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BluetoothConnectSheet(
    state: SmartBinUiState,
    onDismiss: () -> Unit,
    onRequestPermissions: () -> Unit,
    onRequestEnableBluetooth: () -> Unit,
    onRefreshDevices: () -> Unit,
    onScanNearby: () -> Unit,
    onConnectDevice: (BluetoothDeviceUi) -> Unit,
    onDisconnect: () -> Unit,
    onToggleDemoMode: (Boolean) -> Unit
) {
    val palette = LocalSmartBinPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.cardBackground,
        contentColor = palette.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.cyan.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bluetooth,
                            contentDescription = null,
                            tint = palette.cyan
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "SmartBin Bluetooth",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary
                        )
                        Text(
                            text = "Connect HC-05, HC-06, or ESP32 Serial",
                            fontSize = 12.sp,
                            color = palette.textSecondary
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = palette.textSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Demo Simulation Toggle Card
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(palette.cardElevated)
                    .border(1.dp, palette.cardBorder, RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Live Demo Simulation",
                        color = palette.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Preview animations without paired hardware",
                        color = palette.textMuted,
                        fontSize = 12.sp
                    )
                }
                Switch(
                    checked = state.isDemoMode,
                    onCheckedChange = onToggleDemoMode,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = palette.emerald,
                        checkedTrackColor = palette.emerald.copy(alpha = 0.30f)
                    )
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (!state.isBluetoothSupported) {
                StatusActionBanner(
                    title = "Bluetooth Hardware Unavailable",
                    subtitle = "This device or emulator has no Bluetooth adapter. Use Demo Mode to test the UI.",
                    buttonLabel = null,
                    accent = palette.amber,
                    onAction = {}
                )
            } else if (!state.hasConnectPermission) {
                StatusActionBanner(
                    title = "Bluetooth Permission Needed",
                    subtitle = "Allow nearby Bluetooth access so SmartBin can list paired modules and connect.",
                    buttonLabel = "Grant Access",
                    accent = palette.cyan,
                    onAction = onRequestPermissions
                )
            } else if (!state.isBluetoothEnabled) {
                StatusActionBanner(
                    title = "Bluetooth Is Turned Off",
                    subtitle = "Turn on Bluetooth to connect with your SmartBin microcontroller.",
                    buttonLabel = "Turn On",
                    accent = palette.amber,
                    onAction = onRequestEnableBluetooth
                )
            } else {
                // Connected Device Banner
                if (state.connectionStatus == ConnectionStatus.CONNECTED && state.connectedDevice != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(palette.emerald.copy(alpha = 0.14f))
                            .border(1.dp, palette.emerald.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.BluetoothConnected,
                                contentDescription = null,
                                tint = palette.emerald
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "Connected: ${state.connectedDevice.name}",
                                    color = palette.textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = state.connectedDevice.address,
                                    color = palette.textSecondary,
                                    fontSize = 12.sp
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = onDisconnect,
                            border = BorderStroke(1.dp, palette.coral.copy(alpha = 0.6f))
                        ) {
                            Text("Disconnect", color = palette.coral, fontSize = 12.sp)
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }

                // Paired Devices Header & Scan Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "PAIRED DEVICES (${state.pairedDevices.size})",
                        color = palette.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.9.sp
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onRefreshDevices, modifier = Modifier.size(34.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Refresh paired devices",
                                tint = palette.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        OutlinedButton(
                            onClick = onScanNearby,
                            enabled = !state.isScanning,
                            border = BorderStroke(1.dp, palette.cyan.copy(alpha = 0.45f))
                        ) {
                            if (state.isScanning) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp,
                                    color = palette.cyan
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Scanning...", color = palette.cyan, fontSize = 12.sp)
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = palette.cyan,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Scan Nearby", color = palette.cyan, fontSize = 12.sp)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (state.pairedDevices.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(palette.cardElevated)
                                    .padding(16.dp)
                            ) {
                                Text(
                                    text = "No paired Bluetooth devices found. Pair your HC-05 / ESP32 in Android Settings or tap Scan Nearby.",
                                    color = palette.textSecondary,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    } else {
                        items(state.pairedDevices, key = { "paired_${it.address}" }) { device ->
                            BluetoothDeviceRow(
                                device = device,
                                isConnecting = state.connectionStatus == ConnectionStatus.CONNECTING &&
                                    state.connectedDevice?.address == device.address,
                                isConnected = state.connectionStatus == ConnectionStatus.CONNECTED &&
                                    state.connectedDevice?.address == device.address,
                                onClick = {
                                    onConnectDevice(device)
                                    onDismiss()
                                }
                            )
                        }
                    }

                    if (state.discoveredDevices.isNotEmpty()) {
                        item {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "NEARBY DISCOVERED (${state.discoveredDevices.size})",
                                color = palette.textSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.9.sp
                            )
                        }
                        items(state.discoveredDevices, key = { "disc_${it.address}" }) { device ->
                            BluetoothDeviceRow(
                                device = device,
                                isConnecting = false,
                                isConnected = false,
                                onClick = {
                                    onConnectDevice(device)
                                    onDismiss()
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BluetoothDeviceRow(
    device: BluetoothDeviceUi,
    isConnecting: Boolean,
    isConnected: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalSmartBinPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(palette.cardElevated)
            .border(
                width = 1.dp,
                color = if (isConnected) palette.emerald.copy(alpha = 0.6f)
                else if (device.isLikelySmartBin) palette.cyan.copy(alpha = 0.4f)
                else palette.cardBorder,
                shape = RoundedCornerShape(16.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(
                        if (device.isLikelySmartBin) palette.cyan.copy(alpha = 0.16f)
                        else palette.cardBackground
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Memory,
                    contentDescription = null,
                    tint = if (device.isLikelySmartBin) palette.cyan else palette.textSecondary,
                    modifier = Modifier.size(19.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = device.name,
                        color = palette.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (device.isLikelySmartBin) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = palette.cyan.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = "IoT Match",
                                color = palette.cyan,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Text(
                    text = "${device.address} • ${if (device.isPaired) "Paired" else "Unpaired"} • ${device.transport.label}",
                    color = palette.textMuted,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        when {
            isConnecting -> CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            isConnected -> Text("Connected", color = palette.emerald, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            else -> Text("Connect", color = palette.cyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun StatusActionBanner(
    title: String,
    subtitle: String,
    buttonLabel: String?,
    accent: Color,
    onAction: () -> Unit
) {
    val palette = LocalSmartBinPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(accent.copy(alpha = 0.12f))
            .border(1.dp, accent.copy(alpha = 0.40f), RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = title,
                color = palette.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = subtitle,
            color = palette.textSecondary,
            fontSize = 12.sp
        )
        if (buttonLabel != null) {
            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = onAction,
                colors = ButtonDefaults.buttonColors(containerColor = accent)
            ) {
                Text(buttonLabel, color = Color(0xFF061018), fontWeight = FontWeight.Bold)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SerialAndProtocolSheet(
    state: SmartBinUiState,
    onDismiss: () -> Unit,
    onSendCommand: (String) -> Unit,
    onInjectTestPacket: (String) -> Unit,
    onClearLogs: () -> Unit,
    onUpdateConfig: (ProtocolConfig) -> Unit
) {
    val palette = LocalSmartBinPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by remember { mutableIntStateOf(0) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.cardBackground,
        contentColor = palette.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Serial Console & Protocol",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = palette.textSecondary
                    )
                }
            }

            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = palette.cardBackground,
                contentColor = palette.cyan
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Serial Monitor") }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Protocol Setup") }
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (selectedTab == 0) {
                SerialMonitorTab(
                    logs = state.serialLogs,
                    isDemoMode = state.isDemoMode,
                    onSendCommand = onSendCommand,
                    onInjectTestPacket = onInjectTestPacket,
                    onClearLogs = onClearLogs
                )
            } else {
                ProtocolConfigTab(
                    config = state.config,
                    onUpdateConfig = onUpdateConfig
                )
            }
        }
    }
}

@Composable
private fun SerialMonitorTab(
    logs: List<SerialLogEntry>,
    isDemoMode: Boolean,
    onSendCommand: (String) -> Unit,
    onInjectTestPacket: (String) -> Unit,
    onClearLogs: () -> Unit
) {
    val palette = LocalSmartBinPalette.current
    var commandText by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                "OPEN" to { onSendCommand("OPEN") },
                "CLOSE" to { onSendCommand("CLOSE") },
                "94,28.5,67,OPEN" to { onInjectTestPacket("94,28.5,67,OPEN") },
                "28,24.2,54,CLOSED" to { onInjectTestPacket("28,24.2,54,CLOSED") }
            ).forEach { (label, action) ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = palette.cardElevated,
                    border = BorderStroke(1.dp, palette.cardBorder),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { action() }
                ) {
                    Text(
                        text = label,
                        color = palette.cyan,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = commandText,
                onValueChange = { commandText = it },
                placeholder = {
                    Text(
                        text = if (isDemoMode) "Test packet (e.g. 85,27.0,62,OPEN)" else "Send serial command...",
                        fontSize = 13.sp
                    )
                },
                singleLine = true,
                modifier = Modifier.weight(1f),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = palette.cyan,
                    unfocusedBorderColor = palette.cardBorder,
                    focusedTextColor = palette.textPrimary,
                    unfocusedTextColor = palette.textPrimary
                )
            )
            Spacer(modifier = Modifier.width(8.dp))
            IconButton(
                onClick = {
                    if (commandText.isNotBlank()) {
                        if (isDemoMode && (commandText.contains(",") || commandText.contains(":"))) {
                            onInjectTestPacket(commandText)
                        } else {
                            onSendCommand(commandText)
                        }
                        commandText = ""
                    }
                },
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.cyan)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Send,
                    contentDescription = "Send",
                    tint = Color(0xFF04141F)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "STREAM LOG (${logs.size})",
                color = palette.textSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp
            )
            IconButton(onClick = onClearLogs, modifier = Modifier.size(30.dp)) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Clear logs",
                    tint = palette.textMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .height(230.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(palette.backgroundTop)
                .border(1.dp, palette.cardBorder, RoundedCornerShape(16.dp))
                .padding(10.dp),
            reverseLayout = true,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(logs.reversed(), key = { it.id }) { entry ->
                val dirColor = when (entry.direction) {
                    SerialDirection.RX -> palette.emerald
                    SerialDirection.TX -> palette.cyan
                    SerialDirection.SYS -> palette.amber
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${entry.timestamp} [${entry.direction.name}]",
                        color = dirColor,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = entry.text,
                        color = if (entry.parsedOk) palette.textPrimary else palette.coral,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.weight(1f)
                    )
                    if (entry.direction == SerialDirection.RX && entry.parsedOk) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = palette.emerald,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProtocolConfigTab(
    config: ProtocolConfig,
    onUpdateConfig: (ProtocolConfig) -> Unit
) {
    val palette = LocalSmartBinPalette.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 380.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Supported Arduino Format Help Box
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(palette.cardElevated)
                .border(1.dp, palette.cardBorder, RoundedCornerShape(14.dp))
                .padding(12.dp)
        ) {
            Text(
                text = "Compatible Arduino / ESP32 Serial Format",
                color = palette.cyan,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "• MIT App Inventor CSV: 82,26.5,61 (level,temp,hum)\n" +
                    "• With Lid Status: 82,26.5,61,OPEN (or CLOSED / 1 / 0)\n" +
                    "• Key-Value: LVL:82,TMP:26.5,HUM:61,LID:OPEN\n" +
                    "• JSON: {\"level\":82,\"temp\":26.5,\"hum\":61,\"lid\":\"open\"}",
                color = palette.textSecondary,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace
            )
        }

        // Delimiter Chips
        Column {
            Text(
                text = "CSV Delimiter",
                color = palette.textPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DelimiterOption.entries.forEach { option ->
                    FilterChip(
                        selected = config.delimiter == option,
                        onClick = { onUpdateConfig(config.copy(delimiter = option)) },
                        label = { Text(option.label, fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = palette.cyan.copy(alpha = 0.22f),
                            selectedLabelColor = palette.cyan
                        )
                    )
                }
            }
        }

        HorizontalDivider(color = palette.cardBorder)

        // Full Bin Alert Threshold (default 90% matching MIT App Inventor block!)
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Full Bin Alert Threshold",
                    color = palette.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "${config.fullThresholdPercent}%",
                    color = palette.coral,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Slider(
                value = config.fullThresholdPercent.toFloat(),
                onValueChange = { onUpdateConfig(config.copy(fullThresholdPercent = it.roundToInt())) },
                valueRange = 50f..100f,
                colors = SliderDefaults.colors(
                    thumbColor = palette.coral,
                    activeTrackColor = palette.coral
                )
            )
        }

        // Optional Ultrasonic Distance cm -> % conversion
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Convert Raw Distance (cm) to %",
                    color = palette.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Enable only if sensor sends distance cm instead of 0–100%",
                    color = palette.textMuted,
                    fontSize = 11.sp
                )
            }
            Switch(
                checked = config.useDistanceCm,
                onCheckedChange = { onUpdateConfig(config.copy(useDistanceCm = it)) }
            )
        }

        if (config.useDistanceCm) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Bin Interior Height",
                        color = palette.textSecondary,
                        fontSize = 12.sp
                    )
                    Text(
                        text = "${config.binHeightCm.roundToInt()} cm",
                        color = palette.cyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Slider(
                    value = config.binHeightCm,
                    onValueChange = { onUpdateConfig(config.copy(binHeightCm = it)) },
                    valueRange = 15f..150f
                )
            }
        }
    }
}
