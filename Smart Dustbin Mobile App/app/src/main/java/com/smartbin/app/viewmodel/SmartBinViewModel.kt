package com.smartbin.app.viewmodel

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.smartbin.app.bluetooth.BtLinkState
import com.smartbin.app.bluetooth.ClassicBluetoothManager
import com.smartbin.app.data.SmartBinPacketParser
import com.smartbin.app.model.BluetoothDeviceUi
import com.smartbin.app.model.ConnectionStatus
import com.smartbin.app.model.DelimiterOption
import com.smartbin.app.model.LidStatus
import com.smartbin.app.model.ProtocolConfig
import com.smartbin.app.model.SerialDirection
import com.smartbin.app.model.SerialLogEntry
import com.smartbin.app.model.SmartBinTelemetry
import com.smartbin.app.model.TelemetryField
import com.smartbin.app.model.TelemetrySample
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.sin

data class SmartBinUiState(
    val telemetry: SmartBinTelemetry = SmartBinTelemetry(
        fillLevelPercent = 42f,
        temperatureCelsius = 25.4f,
        humidityPercent = 58f,
        lidStatus = LidStatus.CLOSED,
        isFullAlert = false
    ),
    val history: List<TelemetrySample> = emptyList(),
    val connectionStatus: ConnectionStatus = ConnectionStatus.DEMO,
    val connectedDevice: BluetoothDeviceUi? = null,
    val pairedDevices: List<BluetoothDeviceUi> = emptyList(),
    val discoveredDevices: List<BluetoothDeviceUi> = emptyList(),
    val isScanning: Boolean = false,
    val isBluetoothEnabled: Boolean = false,
    val isBluetoothSupported: Boolean = true,
    val hasConnectPermission: Boolean = false,
    val hasScanPermission: Boolean = false,
    val isDemoMode: Boolean = true,
    val config: ProtocolConfig = ProtocolConfig(),
    val serialLogs: List<SerialLogEntry> = emptyList(),
    val errorMessage: String? = null,
    val isDarkTheme: Boolean = true,
    val adText: String = "KEEP CLEAN!"
)

class SmartBinViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = application.getSharedPreferences("smartbin_prefs", Context.MODE_PRIVATE)
    private val bluetoothManager = ClassicBluetoothManager(application)
    private val _uiState = MutableStateFlow(
        SmartBinUiState(
            isBluetoothSupported = bluetoothManager.isBluetoothSupported(),
            isBluetoothEnabled = bluetoothManager.isBluetoothEnabled.value,
            hasConnectPermission = bluetoothManager.hasConnectPermission(),
            hasScanPermission = bluetoothManager.hasScanPermission(),
            adText = prefs.getString("ad_text", "KEEP CLEAN!") ?: "KEEP CLEAN!"
        )
    )
    val uiState: StateFlow<SmartBinUiState> = _uiState.asStateFlow()

    private var demoJob: Job? = null
    private var logCounter = 0L
    private var pendingLidTarget: LidStatus? = null
    private var pendingLidUntilMillis: Long = 0L
    private val timeFormatter = SimpleDateFormat("HH:mm:ss", Locale.US)

    init {
        observeBluetooth()
        startDemoSimulation()
    }

    private fun observeBluetooth() {
        viewModelScope.launch {
            bluetoothManager.linkState.collect { link ->
                when (link) {
                    BtLinkState.Disconnected -> {
                        if (!_uiState.value.isDemoMode) {
                            _uiState.update {
                                it.copy(
                                    connectionStatus = ConnectionStatus.DISCONNECTED,
                                    connectedDevice = null,
                                    errorMessage = null
                                )
                            }
                            appendLog(SerialDirection.SYS, "Disconnected from SmartBin")
                        }
                    }

                    is BtLinkState.Connecting -> {
                        stopDemoSimulation()
                        _uiState.update {
                            it.copy(
                                isDemoMode = false,
                                connectionStatus = ConnectionStatus.CONNECTING,
                                connectedDevice = link.device,
                                errorMessage = null
                            )
                        }
                        appendLog(SerialDirection.SYS, "Connecting to ${link.device.name} (${link.device.address})...")
                    }

                    is BtLinkState.Connected -> {
                        stopDemoSimulation()
                        pendingLidTarget = null
                        _uiState.update {
                            it.copy(
                                isDemoMode = false,
                                connectionStatus = ConnectionStatus.CONNECTED,
                                connectedDevice = link.device,
                                history = emptyList(),
                                telemetry = SmartBinTelemetry(),
                                errorMessage = null
                            )
                        }
                        appendLog(SerialDirection.SYS, "Connected to ${link.device.name}")
                        viewModelScope.launch {
                            delay(120L)
                            if (bluetoothManager.sendCommand("BT_CONN")) {
                                appendLog(SerialDirection.TX, "BT_CONN")
                            }
                            delay(80L)
                            val syncCmd = "SYNC:${timeFormatter.format(Date())}"
                            if (bluetoothManager.sendCommand(syncCmd)) {
                                appendLog(SerialDirection.TX, syncCmd)
                            }
                            val savedAd = _uiState.value.adText.trim()
                            if (savedAd.isNotEmpty()) {
                                delay(80L)
                                val adCmd = "AD:$savedAd"
                                if (bluetoothManager.sendCommand(adCmd)) {
                                    appendLog(SerialDirection.TX, adCmd)
                                }
                            }
                        }
                    }

                    is BtLinkState.Error -> {
                        if (!_uiState.value.isDemoMode) {
                            _uiState.update {
                                it.copy(
                                    connectionStatus = ConnectionStatus.ERROR,
                                    connectedDevice = null,
                                    errorMessage = link.message
                                )
                            }
                            appendLog(SerialDirection.SYS, "Error: ${link.message}", parsedOk = false)
                        }
                    }
                }
            }
        }

        viewModelScope.launch {
            bluetoothManager.incomingLines.collect { line ->
                if (!_uiState.value.isDemoMode) {
                    handleIncomingPacket(line)
                }
            }
        }

        viewModelScope.launch {
            bluetoothManager.diagnosticLogs.collect { log ->
                appendLog(SerialDirection.SYS, log)
            }
        }

        viewModelScope.launch {
            bluetoothManager.pairedDevices.collect { devices ->
                _uiState.update { it.copy(pairedDevices = devices) }
            }
        }

        viewModelScope.launch {
            bluetoothManager.discoveredDevices.collect { devices ->
                _uiState.update { it.copy(discoveredDevices = devices) }
            }
        }

        viewModelScope.launch {
            bluetoothManager.isScanning.collect { scanning ->
                _uiState.update { it.copy(isScanning = scanning) }
            }
        }

        viewModelScope.launch {
            bluetoothManager.isBluetoothEnabled.collect { enabled ->
                _uiState.update { it.copy(isBluetoothEnabled = enabled) }
            }
        }
    }

    fun refreshPermissionsAndDevices() {
        val hasConnect = bluetoothManager.hasConnectPermission()
        val hasScan = bluetoothManager.hasScanPermission()
        bluetoothManager.refreshPairedDevices()
        _uiState.update {
            it.copy(
                hasConnectPermission = hasConnect,
                hasScanPermission = hasScan,
                isBluetoothEnabled = bluetoothManager.isBluetoothEnabled.value
            )
        }
    }

    fun requiredBluetoothPermissions(): Array<String> = bluetoothManager.requiredPermissions()

    fun startDiscovery() {
        refreshPermissionsAndDevices()
        bluetoothManager.startDiscovery()
    }

    fun stopDiscovery() {
        bluetoothManager.stopDiscovery()
    }

    fun connectToDevice(device: BluetoothDeviceUi) {
        stopDemoSimulation()
        bluetoothManager.connect(device)
    }

    fun disconnectDevice() {
        viewModelScope.launch {
            bluetoothManager.sendCommand("BT_DISC")
            delay(50L)
            bluetoothManager.disconnect()
            _uiState.update {
                it.copy(
                    isDemoMode = false,
                    connectionStatus = ConnectionStatus.DISCONNECTED,
                    connectedDevice = null
                )
            }
        }
    }

    fun toggleDemoMode(enabled: Boolean) {
        if (enabled) {
            bluetoothManager.disconnect()
            startDemoSimulation()
        } else {
            stopDemoSimulation()
            _uiState.update {
                it.copy(
                    isDemoMode = false,
                    connectionStatus = ConnectionStatus.DISCONNECTED,
                    connectedDevice = null
                )
            }
        }
    }

    fun toggleTheme() {
        _uiState.update { it.copy(isDarkTheme = !it.isDarkTheme) }
    }

    fun toggleTemperatureUnit() {
        _uiState.update {
            it.copy(config = it.config.copy(useFahrenheit = !it.config.useFahrenheit))
        }
    }

    fun setLidOpen(open: Boolean) {
        val targetStatus = if (open) LidStatus.OPEN else LidStatus.CLOSED
        val command = if (open) _uiState.value.config.openLidCommand else _uiState.value.config.closeLidCommand
        if (_uiState.value.isDemoMode) {
            _uiState.update { state ->
                state.copy(
                    telemetry = state.telemetry.copy(
                        lidStatus = targetStatus,
                        lastUpdatedMillis = System.currentTimeMillis()
                    )
                )
            }
            appendLog(SerialDirection.TX, command)
            return
        }

        viewModelScope.launch {
            pendingLidTarget = targetStatus
            pendingLidUntilMillis = System.currentTimeMillis() + 1400L
            val sent = bluetoothManager.sendCommand(command)
            if (sent) {
                appendLog(SerialDirection.TX, command)
                _uiState.update { state ->
                    state.copy(
                        telemetry = state.telemetry.copy(lidStatus = targetStatus)
                    )
                }
            } else {
                pendingLidTarget = null
                _uiState.update { it.copy(errorMessage = "Not connected to SmartBin Bluetooth") }
            }
        }
    }

    fun uploadAdText(rawAd: String) {
        val cleaned = rawAd
            .replace("\r", " ")
            .replace("\n", " ")
            .trim()
            .take(44)
        val finalAd = cleaned.ifBlank { "KEEP CLEAN!" }
        prefs.edit().putString("ad_text", finalAd).apply()
        _uiState.update { it.copy(adText = finalAd) }

        val adCommand = "AD:$finalAd"
        if (_uiState.value.isDemoMode) {
            appendLog(SerialDirection.TX, adCommand)
            return
        }
        viewModelScope.launch {
            val sent = bluetoothManager.sendCommand(adCommand)
            appendLog(SerialDirection.TX, adCommand, parsedOk = sent)
            if (!sent) {
                _uiState.update { it.copy(errorMessage = "Connect Bluetooth first to upload ad to SmartBin") }
            }
        }
    }

    fun syncClockNow() {
        val syncCmd = "SYNC:${timeFormatter.format(Date())}"
        if (_uiState.value.isDemoMode) {
            appendLog(SerialDirection.TX, syncCmd)
            return
        }
        viewModelScope.launch {
            val sent = bluetoothManager.sendCommand(syncCmd)
            appendLog(SerialDirection.TX, syncCmd, parsedOk = sent)
            if (!sent) {
                _uiState.update { it.copy(errorMessage = "Connect Bluetooth first to sync clock") }
            }
        }
    }

    fun sendRawCommand(command: String) {
        val trimmed = command.trim()
        if (trimmed.isEmpty()) return
        if (_uiState.value.isDemoMode) {
            appendLog(SerialDirection.TX, trimmed)
            // Also parse locally if user sends a test packet in Demo Mode
            if (trimmed.equals("OPEN", ignoreCase = true) || trimmed.equals("CLOSE", ignoreCase = true) ||
                trimmed.equals("CLOSED", ignoreCase = true) || trimmed.contains(",") || trimmed.contains(":")
            ) {
                handleIncomingPacket(trimmed)
            }
            return
        }

        viewModelScope.launch {
            val sent = bluetoothManager.sendCommand(trimmed)
            appendLog(
                SerialDirection.TX,
                trimmed,
                parsedOk = sent
            )
            if (!sent) {
                _uiState.update { it.copy(errorMessage = "Failed to send command: Bluetooth not connected") }
            }
        }
    }

    fun injectSimulatedPacket(rawLine: String) {
        handleIncomingPacket(rawLine)
    }

    fun setDemoFillLevel(level: Float) {
        if (!_uiState.value.isDemoMode) return
        val clamped = level.coerceIn(0f, 100f)
        val t = _uiState.value.telemetry
        val synthetic = "${clamped.roundToInt()},${String.format(Locale.US, "%.1f", t.temperatureCelsius)},${t.humidityPercent.roundToInt()},${if (t.lidStatus == LidStatus.OPEN) "OPEN" else "CLOSED"}"
        handleIncomingPacket(synthetic)
    }

    fun updateConfig(
        delimiter: DelimiterOption = _uiState.value.config.delimiter,
        fullThresholdPercent: Int = _uiState.value.config.fullThresholdPercent,
        useDistanceCm: Boolean = _uiState.value.config.useDistanceCm,
        binHeightCm: Float = _uiState.value.config.binHeightCm,
        useFahrenheit: Boolean = _uiState.value.config.useFahrenheit,
        openLidCommand: String = _uiState.value.config.openLidCommand,
        closeLidCommand: String = _uiState.value.config.closeLidCommand,
        fieldOrder: List<TelemetryField> = _uiState.value.config.fieldOrder
    ) {
        _uiState.update { state ->
            val updatedConfig = state.config.copy(
                delimiter = delimiter,
                fullThresholdPercent = fullThresholdPercent.coerceIn(50, 100),
                useDistanceCm = useDistanceCm,
                binHeightCm = binHeightCm.coerceIn(10f, 300f),
                useFahrenheit = useFahrenheit,
                openLidCommand = openLidCommand.ifBlank { "OPEN" },
                closeLidCommand = closeLidCommand.ifBlank { "CLOSE" },
                fieldOrder = fieldOrder
            )
            val updatedTelemetry = state.telemetry.copy(
                isFullAlert = state.telemetry.fillLevelPercent.roundToInt() >= updatedConfig.fullThresholdPercent
            )
            state.copy(config = updatedConfig, telemetry = updatedTelemetry)
        }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun clearLogs() {
        _uiState.update { it.copy(serialLogs = emptyList()) }
    }

    private fun handleIncomingPacket(rawLine: String) {
        val state = _uiState.value
        val result = SmartBinPacketParser.parse(
            rawInput = rawLine,
            current = state.telemetry,
            config = state.config
        )
        appendLog(SerialDirection.RX, rawLine, parsedOk = result.parsedAnyField)

        if (result.parsedAnyField) {
            var updated = result.updatedTelemetry
            val now = System.currentTimeMillis()
            val target = pendingLidTarget
            if (target != null) {
                if (updated.lidStatus == target) {
                    // Hardware confirmed the requested lid transition
                    pendingLidTarget = null
                } else if (now < pendingLidUntilMillis) {
                    // Ignore stale in-flight opposite state while servo is moving
                    updated = updated.copy(lidStatus = target)
                } else {
                    pendingLidTarget = null
                }
            }
            val newSample = TelemetrySample(
                timestampMillis = updated.lastUpdatedMillis,
                fillLevel = updated.fillLevelPercent,
                tempCelsius = updated.temperatureCelsius,
                humidity = updated.humidityPercent
            )
            _uiState.update { current ->
                current.copy(
                    telemetry = updated,
                    history = (current.history + newSample).takeLast(32)
                )
            }
        }
    }

    private fun startDemoSimulation() {
        demoJob?.cancel()
        _uiState.update {
            it.copy(
                isDemoMode = true,
                connectionStatus = ConnectionStatus.DEMO,
                connectedDevice = null,
                errorMessage = null
            )
        }
        appendLog(SerialDirection.SYS, "Live Demo Mode active — streaming simulated SmartBin telemetry")

        demoJob = viewModelScope.launch {
            var tick = 0
            var level = 36f
            while (isActive) {
                // Smoothly showcase filling up past 90% full alert, then emptying
                level = when {
                    tick % 24 < 18 -> (level + 3.4f).coerceAtMost(96f)
                    tick % 24 == 18 -> 96f
                    tick % 24 == 19 -> 18f
                    else -> (level + 4f).coerceAtMost(36f)
                }
                val lidOpen = (tick % 6 in 1..2)
                val temp = 25.6f + sin(tick * 0.35f) * 2.1f
                val hum = 57f + sin(tick * 0.25f + 1.1f) * 8.5f
                val lidStr = if (lidOpen) "OPEN" else "CLOSED"
                val simulatedPacket = String.format(
                    Locale.US,
                    "%d,%.1f,%d,%s",
                    level.roundToInt(),
                    temp,
                    hum.roundToInt(),
                    lidStr
                )
                handleIncomingPacket(simulatedPacket)
                tick++
                delay(1800L)
            }
        }
    }

    private fun stopDemoSimulation() {
        demoJob?.cancel()
        demoJob = null
    }

    private fun appendLog(direction: SerialDirection, text: String, parsedOk: Boolean = true) {
        val entry = SerialLogEntry(
            id = ++logCounter,
            timestamp = timeFormatter.format(Date()),
            direction = direction,
            text = text,
            parsedOk = parsedOk
        )
        _uiState.update { state ->
            state.copy(serialLogs = (state.serialLogs + entry).takeLast(80))
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopDemoSimulation()
        bluetoothManager.dispose()
    }
}
