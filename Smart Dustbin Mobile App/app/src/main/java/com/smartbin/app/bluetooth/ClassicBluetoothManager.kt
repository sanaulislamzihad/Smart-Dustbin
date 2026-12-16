package com.smartbin.app.bluetooth

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothSocket
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.smartbin.app.model.BluetoothDeviceUi
import com.smartbin.app.model.BtTransportType
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

sealed class BtLinkState {
    data object Disconnected : BtLinkState()
    data class Connecting(val device: BluetoothDeviceUi) : BtLinkState()
    data class Connected(val device: BluetoothDeviceUi) : BtLinkState()
    data class Error(val message: String) : BtLinkState()
}

class ClassicBluetoothManager(context: Context) {

    private val appContext = context.applicationContext
    private val bluetoothManager = appContext.getSystemService(BluetoothManager::class.java)
    private val adapter: BluetoothAdapter? get() = bluetoothManager?.adapter

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _linkState = MutableStateFlow<BtLinkState>(BtLinkState.Disconnected)
    val linkState: StateFlow<BtLinkState> = _linkState.asStateFlow()

    private val _incomingLines = MutableSharedFlow<String>(extraBufferCapacity = 64)
    val incomingLines: SharedFlow<String> = _incomingLines.asSharedFlow()

    private val _diagnosticLogs = MutableSharedFlow<String>(extraBufferCapacity = 64)
    val diagnosticLogs: SharedFlow<String> = _diagnosticLogs.asSharedFlow()

    private val _pairedDevices = MutableStateFlow<List<BluetoothDeviceUi>>(emptyList())
    val pairedDevices: StateFlow<List<BluetoothDeviceUi>> = _pairedDevices.asStateFlow()

    private val _discoveredDevices = MutableStateFlow<List<BluetoothDeviceUi>>(emptyList())
    val discoveredDevices: StateFlow<List<BluetoothDeviceUi>> = _discoveredDevices.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _isBluetoothEnabled = MutableStateFlow(adapter?.isEnabled == true)
    val isBluetoothEnabled: StateFlow<Boolean> = _isBluetoothEnabled.asStateFlow()

    private var socket: BluetoothSocket? = null
    private var pendingSocket: BluetoothSocket? = null
    private var outputStream: OutputStream? = null
    private var bluetoothGatt: BluetoothGatt? = null
    private var bleWriteCharacteristic: BluetoothGattCharacteristic? = null
    private val bleLineBuilder = StringBuilder()
    private val bleMutex = Mutex()
    private var bleFlushJob: Job? = null

    private var readerJob: Job? = null
    private var connectJob: Job? = null
    private var bleScanStopJob: Job? = null
    private var receiverRegistered = false
    private var bleScanningActive = false

    private var pendingBondAddress: String? = null
    private var pendingBondDeferred: CompletableDeferred<Boolean>? = null
    private var pendingGattDeferred: CompletableDeferred<Boolean>? = null

    private val bleScanCallback = object : ScanCallback() {
        @SuppressLint("MissingPermission")
        override fun onScanResult(callbackType: Int, result: ScanResult?) {
            val device = result?.device ?: return
            val devName = try {
                device.name ?: result.scanRecord?.deviceName
            } catch (_: SecurityException) {
                null
            }
            if (devName.isNullOrBlank()) return
            addDiscoveredDevice(device, devName)
        }
    }

    private val bluetoothReceiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                BluetoothAdapter.ACTION_STATE_CHANGED -> {
                    val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
                    val enabled = state == BluetoothAdapter.STATE_ON
                    _isBluetoothEnabled.value = enabled
                    if (!enabled && _linkState.value is BtLinkState.Connected) {
                        disconnect("Bluetooth was turned off")
                    } else if (enabled) {
                        refreshPairedDevices()
                    }
                }

                BluetoothDevice.ACTION_FOUND -> {
                    val device: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                    }
                    device?.let { btDevice ->
                        addDiscoveredDevice(btDevice, null)
                    }
                }

                BluetoothDevice.ACTION_BOND_STATE_CHANGED -> {
                    val device: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                    }
                    val bondState = intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.BOND_NONE)
                    if (bondState == BluetoothDevice.BOND_BONDED) {
                        refreshPairedDevices()
                    }
                    if (device != null && device.address == pendingBondAddress) {
                        when (bondState) {
                            BluetoothDevice.BOND_BONDED -> pendingBondDeferred?.complete(true)
                            BluetoothDevice.BOND_NONE -> pendingBondDeferred?.complete(false)
                        }
                    }
                }

                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                    if (!bleScanningActive) {
                        _isScanning.value = false
                    }
                }
            }
        }
    }

    init {
        registerReceivers()
        refreshPairedDevices()
    }

    private fun registerReceivers() {
        if (receiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
        }
        ContextCompat.registerReceiver(
            appContext,
            bluetoothReceiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED
        )
        receiverRegistered = true
    }

    fun hasConnectPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.BLUETOOTH
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun hasScanPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.BLUETOOTH_SCAN
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun requiredPermissions(): Array<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.BLUETOOTH_SCAN
            )
        } else {
            arrayOf(
                Manifest.permission.BLUETOOTH,
                Manifest.permission.BLUETOOTH_ADMIN,
                Manifest.permission.ACCESS_FINE_LOCATION
            )
        }
    }

    fun isBluetoothSupported(): Boolean = adapter != null

    fun refreshBluetoothState() {
        _isBluetoothEnabled.value = adapter?.isEnabled == true
    }

    @SuppressLint("MissingPermission")
    fun refreshPairedDevices() {
        refreshBluetoothState()
        val btAdapter = adapter ?: return
        if (!hasConnectPermission() || !btAdapter.isEnabled) {
            _pairedDevices.value = emptyList()
            return
        }
        val list = try {
            btAdapter.bondedDevices
                ?.map { it.toUiModel(isPaired = true) }
                ?.sortedWith(compareByDescending<BluetoothDeviceUi> { it.isLikelySmartBin }.thenBy { it.name })
                ?: emptyList()
        } catch (_: SecurityException) {
            emptyList()
        }
        _pairedDevices.value = list
    }

    @SuppressLint("MissingPermission")
    fun startDiscovery() {
        val btAdapter = adapter ?: return
        if (!hasScanPermission() || !btAdapter.isEnabled) return
        try {
            stopDiscovery()
            _discoveredDevices.value = emptyList()
            val classicStarted = btAdapter.startDiscovery()
            val bleScanner = btAdapter.bluetoothLeScanner
            if (bleScanner != null) {
                val settings = ScanSettings.Builder()
                    .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                    .build()
                bleScanner.startScan(null, settings, bleScanCallback)
                bleScanningActive = true
                bleScanStopJob?.cancel()
                bleScanStopJob = scope.launch {
                    delay(12_000L)
                    stopBleScan()
                    if (!btAdapter.isDiscovering) {
                        _isScanning.value = false
                    }
                }
            }
            _isScanning.value = classicStarted || bleScanningActive
        } catch (_: SecurityException) {
            _isScanning.value = false
        }
    }

    @SuppressLint("MissingPermission")
    fun stopDiscovery() {
        val btAdapter = adapter ?: return
        if (!hasScanPermission()) return
        try {
            if (btAdapter.isDiscovering) {
                btAdapter.cancelDiscovery()
            }
        } catch (_: SecurityException) {
            // Ignore when permission is revoked
        }
        stopBleScan()
        _isScanning.value = false
    }

    @SuppressLint("MissingPermission")
    private fun stopBleScan() {
        bleScanStopJob?.cancel()
        bleScanStopJob = null
        if (!bleScanningActive) return
        bleScanningActive = false
        if (!hasScanPermission()) return
        try {
            adapter?.bluetoothLeScanner?.stopScan(bleScanCallback)
        } catch (_: Exception) {
        }
    }

    @SuppressLint("MissingPermission")
    private fun addDiscoveredDevice(btDevice: BluetoothDevice, overrideName: String?) {
        val ui = btDevice.toUiModel(
            isPaired = btDevice.bondState == BluetoothDevice.BOND_BONDED,
            overrideName = overrideName
        )
        if (ui.isPaired) return
        val current = _discoveredDevices.value
        val existingIdx = current.indexOfFirst { it.address == ui.address }
        if (existingIdx == -1) {
            _discoveredDevices.value = (current + ui).sortedByDescending { it.isLikelySmartBin }
        } else if (current[existingIdx].name == "Unknown Device" && ui.name != "Unknown Device") {
            val updated = current.toMutableList()
            updated[existingIdx] = ui
            _discoveredDevices.value = updated.sortedByDescending { it.isLikelySmartBin }
        }
    }

    @SuppressLint("MissingPermission")
    fun connect(deviceUi: BluetoothDeviceUi) {
        val btAdapter = adapter
        if (btAdapter == null) {
            _linkState.value = BtLinkState.Error("Bluetooth is not supported on this device")
            return
        }
        if (!hasConnectPermission()) {
            _linkState.value = BtLinkState.Error("Bluetooth permission required")
            return
        }
        if (!btAdapter.isEnabled) {
            _linkState.value = BtLinkState.Error("Turn on Bluetooth first")
            return
        }

        connectJob?.cancel()
        readerJob?.cancel()
        closeAllConnectionsQuietly()

        _linkState.value = BtLinkState.Connecting(deviceUi)

        connectJob = scope.launch {
            stopDiscovery()
            // Allow the Bluetooth radio stack a brief pause to exit inquiry scan cleanly
            delay(250L)

            try {
                val remoteDevice = btAdapter.getRemoteDevice(deviceUi.address)
                val deviceType = safeDeviceType(remoteDevice)
                emitDiagnostic(
                    "Connecting to ${deviceUi.name} [${deviceUi.address}] " +
                        "(type=${typeLabel(deviceType)}, bonded=${remoteDevice.bondState == BluetoothDevice.BOND_BONDED})"
                )

                // If BLE-only device, go straight to GATT UART
                if (deviceType == BluetoothDevice.DEVICE_TYPE_LE) {
                    val bleOk = connectViaBleGatt(remoteDevice, deviceUi)
                    if (!bleOk) {
                        _linkState.value = BtLinkState.Error(
                            "Could not open BLE serial service on ${deviceUi.name}."
                        )
                    }
                    return@launch
                }

                // If Classic/Unknown and not yet bonded, initiate pairing first (HC-05 PIN is usually 1234 or 0000)
                if (remoteDevice.bondState == BluetoothDevice.BOND_NONE) {
                    emitDiagnostic("Device not paired yet — requesting pairing (HC-05 PIN is usually 1234 or 0000)...")
                    val paired = requestBondAndWait(remoteDevice)
                    emitDiagnostic(if (paired) "Pairing completed." else "Pairing incomplete; trying insecure RFCOMM anyway...")
                    delay(300L)
                }

                // Try Classic SPP RFCOMM strategies (Insecure first for HC-05 compatibility!)
                val rfcommOutcome = openRfcommSocketWithStrategies(remoteDevice)
                if (rfcommOutcome.socket != null) {
                    val connectedSocket = rfcommOutcome.socket
                    socket = connectedSocket
                    outputStream = connectedSocket.outputStream
                    _linkState.value = BtLinkState.Connected(deviceUi)
                    emitDiagnostic("Connected via ${rfcommOutcome.strategyName}")
                    startReadingLoop(connectedSocket.inputStream)
                    return@launch
                }

                // Fallback to BLE GATT if dual-mode or unknown chip type
                if (deviceType == BluetoothDevice.DEVICE_TYPE_DUAL || deviceType == BluetoothDevice.DEVICE_TYPE_UNKNOWN) {
                    emitDiagnostic("Classic SPP failed; trying BLE GATT UART fallback...")
                    val bleOk = connectViaBleGatt(remoteDevice, deviceUi)
                    if (bleOk) return@launch
                }

                val detail = rfcommOutcome.lastError?.message ?: "Connection refused or timed out"
                _linkState.value = BtLinkState.Error(
                    "Could not connect to ${deviceUi.name} ($detail). " +
                        "Check that HC-05 is powered on, paired (PIN 1234/0000), and not linked to another phone."
                )
            } catch (e: SecurityException) {
                closeAllConnectionsQuietly()
                _linkState.value = BtLinkState.Error("Permission denied: ${e.message ?: "Bluetooth"}")
            } catch (e: Exception) {
                closeAllConnectionsQuietly()
                _linkState.value = BtLinkState.Error(
                    "Connection failed: ${e.message ?: "Unknown Bluetooth error"}"
                )
            }
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestBondAndWait(device: BluetoothDevice): Boolean {
        val deferred = CompletableDeferred<Boolean>()
        pendingBondAddress = device.address
        pendingBondDeferred = deferred
        val started = try {
            device.createBond()
        } catch (_: Exception) {
            false
        }
        if (!started) {
            pendingBondDeferred = null
            pendingBondAddress = null
            return device.bondState == BluetoothDevice.BOND_BONDED
        }
        val result = withTimeoutOrNull(20_000L) { deferred.await() } ?: false
        pendingBondDeferred = null
        pendingBondAddress = null
        return result || device.bondState == BluetoothDevice.BOND_BONDED
    }

    private data class RfcommOutcome(
        val socket: BluetoothSocket?,
        val strategyName: String = "",
        val lastError: Throwable? = null
    )

    @SuppressLint("MissingPermission")
    private fun openRfcommSocketWithStrategies(device: BluetoothDevice): RfcommOutcome {
        val strategies: List<Pair<String, () -> BluetoothSocket>> = listOf(
            "Insecure SPP UUID" to {
                device.createInsecureRfcommSocketToServiceRecord(SPP_UUID)
            },
            "Secure SPP UUID" to {
                device.createRfcommSocketToServiceRecord(SPP_UUID)
            },
            "Insecure RFCOMM Ch 1" to {
                val m = device.javaClass.getMethod("createInsecureRfcommSocket", Int::class.javaPrimitiveType)
                m.invoke(device, 1) as BluetoothSocket
            },
            "Secure RFCOMM Ch 1" to {
                val m = device.javaClass.getMethod("createRfcommSocket", Int::class.javaPrimitiveType)
                m.invoke(device, 1) as BluetoothSocket
            },
            "Insecure RFCOMM Ch 2" to {
                val m = device.javaClass.getMethod("createInsecureRfcommSocket", Int::class.javaPrimitiveType)
                m.invoke(device, 2) as BluetoothSocket
            }
        )

        var lastError: Throwable? = null
        for ((name, factory) in strategies) {
            var attemptSocket: BluetoothSocket? = null
            try {
                emitDiagnostic("Trying $name...")
                attemptSocket = factory()
                pendingSocket = attemptSocket
                attemptSocket.connect()
                pendingSocket = null
                return RfcommOutcome(socket = attemptSocket, strategyName = name)
            } catch (e: Throwable) {
                lastError = e
                emitDiagnostic("$name failed: ${e.message ?: e.javaClass.simpleName}")
                // CRITICAL: Always close a failed BluetoothSocket before trying the next fallback!
                try {
                    attemptSocket?.close()
                } catch (_: Exception) {
                }
                pendingSocket = null
            }
        }
        return RfcommOutcome(socket = null, lastError = lastError)
    }

    @SuppressLint("MissingPermission")
    private suspend fun connectViaBleGatt(
        device: BluetoothDevice,
        deviceUi: BluetoothDeviceUi
    ): Boolean {
        val deferred = CompletableDeferred<Boolean>()
        pendingGattDeferred = deferred
        bleLineBuilder.setLength(0)

        val gattCallback = object : BluetoothGattCallback() {
            override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                    emitDiagnostic("BLE connected — discovering UART services...")
                    gatt.discoverServices()
                } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                    if (!deferred.isCompleted) {
                        deferred.complete(false)
                    } else if (_linkState.value is BtLinkState.Connected) {
                        _linkState.value = BtLinkState.Error("BLE connection lost (status $status)")
                    }
                    closeBleGattQuietly()
                }
            }

            override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    deferred.complete(false)
                    return
                }
                val uartPair = findBleUartCharacteristics(gatt)
                if (uartPair == null) {
                    emitDiagnostic("No UART notify characteristic found on BLE device")
                    deferred.complete(false)
                    return
                }
                val (notifyChar, writeChar) = uartPair
                bleWriteCharacteristic = writeChar
                gatt.setCharacteristicNotification(notifyChar, true)
                val cccd = notifyChar.getDescriptor(CCCD_UUID)
                if (cccd != null) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        gatt.writeDescriptor(cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
                    } else {
                        @Suppress("DEPRECATION")
                        cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                        @Suppress("DEPRECATION")
                        gatt.writeDescriptor(cccd)
                    }
                }
                _linkState.value = BtLinkState.Connected(deviceUi)
                emitDiagnostic("Connected via BLE GATT UART")
                deferred.complete(true)
            }

            @Deprecated("Deprecated in API 33")
            override fun onCharacteristicChanged(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic
            ) {
                @Suppress("DEPRECATION")
                val bytes = characteristic.value ?: return
                handleIncomingBleChunk(bytes)
            }

            override fun onCharacteristicChanged(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                value: ByteArray
            ) {
                handleIncomingBleChunk(value)
            }
        }

        val gatt = device.connectGatt(appContext, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
        bluetoothGatt = gatt
        val ok = withTimeoutOrNull(12_000L) { deferred.await() } ?: false
        pendingGattDeferred = null
        if (!ok) {
            closeBleGattQuietly()
        }
        return ok
    }

    private fun handleIncomingBleChunk(bytes: ByteArray) {
        val text = String(bytes, Charsets.UTF_8)
        scope.launch {
            bleMutex.withLock {
                bleFlushJob?.cancel()
                for (ch in text) {
                    if (ch == '\n' || ch == '\r') {
                        flushLine(bleLineBuilder)
                    } else {
                        bleLineBuilder.append(ch)
                    }
                }
                if (bleLineBuilder.isNotEmpty()) {
                    bleFlushJob = scope.launch {
                        delay(140L)
                        bleMutex.withLock {
                            flushLine(bleLineBuilder)
                        }
                    }
                }
            }
        }
    }

    private fun findBleUartCharacteristics(
        gatt: BluetoothGatt
    ): Pair<BluetoothGattCharacteristic, BluetoothGattCharacteristic?>? {
        // 1. HM-10 / HC-05 BLE / JDY-08 / AT-09 (FFE0 / FFE1)
        gatt.getService(HM10_SERVICE_UUID)?.getCharacteristic(HM10_CHAR_UUID)?.let { char ->
            return char to char
        }
        // 2. Nordic UART Service (ESP32 BLE)
        gatt.getService(NUS_SERVICE_UUID)?.let { nus ->
            val tx = nus.getCharacteristic(NUS_TX_CHAR_UUID)
            val rx = nus.getCharacteristic(NUS_RX_CHAR_UUID)
            if (tx != null) return tx to rx
        }
        // 3. Generic fallback: first notifiable characteristic + writable characteristic
        var notifyChar: BluetoothGattCharacteristic? = null
        var writeChar: BluetoothGattCharacteristic? = null
        for (service in gatt.services) {
            for (ch in service.characteristics) {
                val props = ch.properties
                if (notifyChar == null &&
                    (props and (BluetoothGattCharacteristic.PROPERTY_NOTIFY or BluetoothGattCharacteristic.PROPERTY_INDICATE)) != 0
                ) {
                    notifyChar = ch
                }
                if (writeChar == null &&
                    (props and (BluetoothGattCharacteristic.PROPERTY_WRITE or BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE)) != 0
                ) {
                    writeChar = ch
                }
            }
        }
        return notifyChar?.let { it to writeChar }
    }

    private fun startReadingLoop(inputStream: InputStream) {
        readerJob?.cancel()
        readerJob = scope.launch {
            val buffer = ByteArray(1024)
            val lineBuilder = StringBuilder()
            val lineMutex = Mutex()
            var flushJob: Job? = null

            try {
                while (isActive) {
                    // Blocking read wakes immediately when bytes arrive on all Android Bluetooth stacks
                    val readCount = inputStream.read(buffer)
                    if (readCount == -1) break
                    if (readCount > 0) {
                        val chunk = String(buffer, 0, readCount, Charsets.UTF_8)
                        lineMutex.withLock {
                            flushJob?.cancel()
                            for (ch in chunk) {
                                if (ch == '\n' || ch == '\r') {
                                    flushLine(lineBuilder)
                                } else {
                                    lineBuilder.append(ch)
                                }
                            }
                            if (lineBuilder.isNotEmpty()) {
                                flushJob = scope.launch {
                                    delay(140L)
                                    lineMutex.withLock {
                                        flushLine(lineBuilder)
                                    }
                                }
                            }
                        }
                    }
                }
            } catch (_: IOException) {
                if (isActive && _linkState.value is BtLinkState.Connected) {
                    _linkState.value = BtLinkState.Error("Connection lost with SmartBin")
                }
            } finally {
                flushJob?.cancel()
                closeClassicSocketQuietly()
            }
        }
    }

    private suspend fun flushLine(builder: StringBuilder) {
        if (builder.isEmpty()) return
        val text = builder.toString().trim()
        builder.setLength(0)
        if (text.isNotEmpty()) {
            _incomingLines.emit(text)
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun sendCommand(command: String): Boolean = withContext(Dispatchers.IO) {
        val payload = if (command.endsWith("\n")) command else "$command\n"
        val bytes = payload.toByteArray(Charsets.UTF_8)

        val stream = outputStream
        if (stream != null) {
            return@withContext try {
                stream.write(bytes)
                stream.flush()
                true
            } catch (_: IOException) {
                false
            }
        }

        val gatt = bluetoothGatt
        val writeChar = bleWriteCharacteristic
        if (gatt != null && writeChar != null) {
            val writeType = if ((writeChar.properties and BluetoothGattCharacteristic.PROPERTY_WRITE) != 0) {
                BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            } else {
                BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
            }
            return@withContext try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val status = gatt.writeCharacteristic(
                        writeChar,
                        bytes,
                        writeType
                    )
                    status == android.bluetooth.BluetoothStatusCodes.SUCCESS
                } else {
                    @Suppress("DEPRECATION")
                    writeChar.writeType = writeType
                    @Suppress("DEPRECATION")
                    writeChar.value = bytes
                    @Suppress("DEPRECATION")
                    gatt.writeCharacteristic(writeChar)
                }
            } catch (_: Exception) {
                false
            }
        }

        false
    }

    fun disconnect(reason: String? = null) {
        connectJob?.cancel()
        readerJob?.cancel()
        closeAllConnectionsQuietly()
        _linkState.value = if (reason != null) {
            BtLinkState.Error(reason)
        } else {
            BtLinkState.Disconnected
        }
    }

    private fun closeAllConnectionsQuietly() {
        closeClassicSocketQuietly()
        closeBleGattQuietly()
    }

    private fun closeClassicSocketQuietly() {
        try {
            pendingSocket?.close()
        } catch (_: Exception) {
        } finally {
            pendingSocket = null
        }
        try {
            outputStream?.close()
        } catch (_: Exception) {
        } finally {
            outputStream = null
        }
        try {
            socket?.close()
        } catch (_: Exception) {
        } finally {
            socket = null
        }
    }

    @SuppressLint("MissingPermission")
    private fun closeBleGattQuietly() {
        bleFlushJob?.cancel()
        bleFlushJob = null
        pendingGattDeferred?.let {
            if (!it.isCompleted) it.complete(false)
        }
        pendingGattDeferred = null
        bleWriteCharacteristic = null
        try {
            bluetoothGatt?.disconnect()
            bluetoothGatt?.close()
        } catch (_: Exception) {
        } finally {
            bluetoothGatt = null
        }
    }

    fun dispose() {
        disconnect()
        stopDiscovery()
        if (receiverRegistered) {
            try {
                appContext.unregisterReceiver(bluetoothReceiver)
            } catch (_: Exception) {
            }
            receiverRegistered = false
        }
        scope.cancel()
    }

    private fun emitDiagnostic(message: String) {
        scope.launch {
            _diagnosticLogs.emit(message)
        }
    }

    @SuppressLint("MissingPermission")
    private fun safeDeviceType(device: BluetoothDevice): Int {
        return try {
            device.type
        } catch (_: SecurityException) {
            BluetoothDevice.DEVICE_TYPE_UNKNOWN
        }
    }

    private fun typeLabel(type: Int): String = when (type) {
        BluetoothDevice.DEVICE_TYPE_CLASSIC -> "Classic"
        BluetoothDevice.DEVICE_TYPE_LE -> "BLE"
        BluetoothDevice.DEVICE_TYPE_DUAL -> "Dual"
        else -> "Unknown"
    }

    @SuppressLint("MissingPermission")
    private fun BluetoothDevice.toUiModel(
        isPaired: Boolean,
        overrideName: String? = null
    ): BluetoothDeviceUi {
        val deviceName = overrideName?.takeIf { it.isNotBlank() } ?: try {
            name?.takeIf { it.isNotBlank() } ?: "Unknown Device"
        } catch (_: SecurityException) {
            "Bluetooth Device"
        }
        val lower = deviceName.lowercase()
        val likely = SMART_BIN_HINTS.any { lower.contains(it) }
        val transport = when (safeDeviceType(this)) {
            BluetoothDevice.DEVICE_TYPE_CLASSIC -> BtTransportType.CLASSIC
            BluetoothDevice.DEVICE_TYPE_LE -> BtTransportType.BLE
            BluetoothDevice.DEVICE_TYPE_DUAL -> BtTransportType.DUAL
            else -> BtTransportType.UNKNOWN
        }
        return BluetoothDeviceUi(
            name = deviceName,
            address = address ?: "",
            isPaired = isPaired,
            isLikelySmartBin = likely,
            transport = transport
        )
    }

    companion object {
        private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
        private val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805F9B34FB")
        private val HM10_SERVICE_UUID: UUID = UUID.fromString("0000FFE0-0000-1000-8000-00805F9B34FB")
        private val HM10_CHAR_UUID: UUID = UUID.fromString("0000FFE1-0000-1000-8000-00805F9B34FB")
        private val NUS_SERVICE_UUID: UUID = UUID.fromString("6E400001-B5A3-F393-E0A9-E50E24DCCA9E")
        private val NUS_RX_CHAR_UUID: UUID = UUID.fromString("6E400002-B5A3-F393-E0A9-E50E24DCCA9E")
        private val NUS_TX_CHAR_UUID: UUID = UUID.fromString("6E400003-B5A3-F393-E0A9-E50E24DCCA9E")

        private val SMART_BIN_HINTS = listOf(
            "hc-05", "hc-06", "hc05", "hc06", "esp32", "smartbin", "smart bin",
            "dustbin", "bin", "arduino", "jdy", "hm-10", "bt05", "spp"
        )
    }
}
