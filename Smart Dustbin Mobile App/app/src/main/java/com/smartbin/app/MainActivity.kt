package com.smartbin.app

import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.smartbin.app.ui.SmartBinDashboardScreen
import com.smartbin.app.ui.components.BluetoothConnectSheet
import com.smartbin.app.ui.components.SerialAndProtocolSheet
import com.smartbin.app.ui.theme.SmartBinTheme
import com.smartbin.app.viewmodel.SmartBinViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val viewModel: SmartBinViewModel = viewModel()
            val state by viewModel.uiState.collectAsStateWithLifecycle()

            LaunchedEffect(state.isDarkTheme) {
                if (state.isDarkTheme) {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
                        navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    )
                } else {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        ),
                        navigationBarStyle = SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        )
                    )
                }
            }

            var showBluetoothSheet by remember { mutableStateOf(false) }
            var showSerialSheet by remember { mutableStateOf(false) }

            val permissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestMultiplePermissions()
            ) {
                viewModel.refreshPermissionsAndDevices()
            }

            val enableBluetoothLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartActivityForResult()
            ) {
                viewModel.refreshPermissionsAndDevices()
            }

            SmartBinTheme(darkTheme = state.isDarkTheme) {
                SmartBinDashboardScreen(
                    state = state,
                    onOpenBluetoothSheet = {
                        viewModel.refreshPermissionsAndDevices()
                        showBluetoothSheet = true
                    },
                    onOpenSerialSheet = { showSerialSheet = true },
                    onToggleTheme = { viewModel.toggleTheme() },
                    onToggleTempUnit = { viewModel.toggleTemperatureUnit() },
                    onSetLidOpen = { open -> viewModel.setLidOpen(open) },
                    onUploadAdText = { ad -> viewModel.uploadAdText(ad) },
                    onSyncClock = { viewModel.syncClockNow() },
                    onDemoLevelChange = { level -> viewModel.setDemoFillLevel(level) },
                    onDismissError = { viewModel.dismissError() }
                )

                if (showBluetoothSheet) {
                    BluetoothConnectSheet(
                        state = state,
                        onDismiss = {
                            viewModel.stopDiscovery()
                            showBluetoothSheet = false
                        },
                        onRequestPermissions = {
                            permissionLauncher.launch(viewModel.requiredBluetoothPermissions())
                        },
                        onRequestEnableBluetooth = {
                            val intent = Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)
                            enableBluetoothLauncher.launch(intent)
                        },
                        onRefreshDevices = { viewModel.refreshPermissionsAndDevices() },
                        onScanNearby = {
                            if (!state.hasScanPermission) {
                                permissionLauncher.launch(viewModel.requiredBluetoothPermissions())
                            } else {
                                viewModel.startDiscovery()
                            }
                        },
                        onConnectDevice = { device -> viewModel.connectToDevice(device) },
                        onDisconnect = { viewModel.disconnectDevice() },
                        onToggleDemoMode = { enabled -> viewModel.toggleDemoMode(enabled) }
                    )
                }

                if (showSerialSheet) {
                    SerialAndProtocolSheet(
                        state = state,
                        onDismiss = { showSerialSheet = false },
                        onSendCommand = { cmd -> viewModel.sendRawCommand(cmd) },
                        onInjectTestPacket = { pkt -> viewModel.injectSimulatedPacket(pkt) },
                        onClearLogs = { viewModel.clearLogs() },
                        onUpdateConfig = { updated ->
                            viewModel.updateConfig(
                                delimiter = updated.delimiter,
                                fullThresholdPercent = updated.fullThresholdPercent,
                                useDistanceCm = updated.useDistanceCm,
                                binHeightCm = updated.binHeightCm,
                                useFahrenheit = updated.useFahrenheit,
                                openLidCommand = updated.openLidCommand,
                                closeLidCommand = updated.closeLidCommand,
                                fieldOrder = updated.fieldOrder
                            )
                        }
                    )
                }
            }
        }
    }
}
