package com.smartbin.app.model

enum class LidStatus {
    OPEN,
    CLOSED,
    UNKNOWN
}

enum class ConnectionStatus {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    DEMO,
    ERROR
}

enum class DelimiterOption(val label: String, val token: String?) {
    AUTO("Auto", null),
    COMMA("Comma (,)", ","),
    SEMICOLON("Semicolon (;)", ";"),
    PIPE("Pipe (|)", "|"),
    SPACE("Space", " ")
}

enum class TelemetryField(val displayName: String) {
    LEVEL("Fill Level"),
    TEMP("Temperature"),
    HUMIDITY("Humidity"),
    LID("Lid Status")
}

data class ProtocolConfig(
    val delimiter: DelimiterOption = DelimiterOption.AUTO,
    val fullThresholdPercent: Int = 90,
    val useDistanceCm: Boolean = false,
    val binHeightCm: Float = 20.32f,
    val useFahrenheit: Boolean = false,
    val openLidCommand: String = "OPEN",
    val closeLidCommand: String = "CLOSE",
    val fieldOrder: List<TelemetryField> = listOf(
        TelemetryField.LEVEL,
        TelemetryField.TEMP,
        TelemetryField.HUMIDITY,
        TelemetryField.LID
    )
)

data class SmartBinTelemetry(
    val fillLevelPercent: Float = 0f,
    val temperatureCelsius: Float = 0f,
    val humidityPercent: Float = 0f,
    val lidStatus: LidStatus = LidStatus.CLOSED,
    val isFullAlert: Boolean = false,
    val lastUpdatedMillis: Long = 0L,
    val packetCount: Long = 0L,
    val lastRawPacket: String = ""
)

data class TelemetrySample(
    val timestampMillis: Long,
    val fillLevel: Float,
    val tempCelsius: Float,
    val humidity: Float
)

enum class BtTransportType(val label: String) {
    CLASSIC("Classic SPP"),
    BLE("BLE UART"),
    DUAL("Dual BT"),
    UNKNOWN("Bluetooth")
}

data class BluetoothDeviceUi(
    val name: String,
    val address: String,
    val isPaired: Boolean,
    val isLikelySmartBin: Boolean,
    val transport: BtTransportType = BtTransportType.CLASSIC
)

enum class SerialDirection {
    RX,
    TX,
    SYS
}

data class SerialLogEntry(
    val id: Long,
    val timestamp: String,
    val direction: SerialDirection,
    val text: String,
    val parsedOk: Boolean = true
)
