package com.smartbin.app.data

import com.smartbin.app.model.DelimiterOption
import com.smartbin.app.model.LidStatus
import com.smartbin.app.model.ProtocolConfig
import com.smartbin.app.model.SmartBinTelemetry
import com.smartbin.app.model.TelemetryField
import org.json.JSONObject
import kotlin.math.roundToInt

/**
 * Parses incoming Bluetooth serial lines from Arduino / ESP32 / HC-05 / HC-06 Smart Bin nodes.
 *
 * Supports:
 * - MIT App Inventor CSV format: "82,26.5,61" (level, temp, humidity) or "82,26.5,61,OPEN"
 * - Custom delimiter CSV: "82;26.5;61;1" or "82|26.5|61|CLOSED"
 * - Key-value strings: "LVL:82,TMP:26.5,HUM:61,LID:OPEN" or "T=26.5 H=61 L=82 S=OPEN"
 * - JSON objects: {"level":82,"temp":26.5,"humidity":61,"lid":"open"}
 * - Standalone lid status lines: "OPEN", "CLOSED", "LID_OPEN", "LID:1"
 */
object SmartBinPacketParser {

    data class ParseResult(
        val updatedTelemetry: SmartBinTelemetry,
        val parsedAnyField: Boolean
    )

    fun parse(
        rawInput: String,
        current: SmartBinTelemetry,
        config: ProtocolConfig,
        nowMillis: Long = System.currentTimeMillis()
    ): ParseResult {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return ParseResult(current, parsedAnyField = false)
        }

        // 1. JSON format
        if (trimmed.startsWith("{") && trimmed.endsWith("}")) {
            parseJson(trimmed, current, config, nowMillis)?.let { return it }
        }

        // 2. Standalone lid status tokens (e.g. "OPEN", "CLOSED", "LID_OPEN")
        parseStandaloneLid(trimmed)?.let { lid ->
            val updated = current.copy(
                lidStatus = lid,
                lastUpdatedMillis = nowMillis,
                packetCount = current.packetCount + 1,
                lastRawPacket = trimmed
            )
            return ParseResult(updated, parsedAnyField = true)
        }

        // 3. Key-value formatted payload (e.g. "LVL:80,TMP:26.4,HUM:62,LID:OPEN")
        if (looksLikeKeyValue(trimmed)) {
            val kvResult = parseKeyValue(trimmed, current, config, nowMillis)
            if (kvResult.parsedAnyField) return kvResult
        }

        // 4. Delimited positional payload (MIT App Inventor default: level,temp,hum[,lid])
        val tokens = splitTokens(trimmed, config.delimiter)
        if (tokens.size >= 2) {
            return parsePositionalTokens(tokens, trimmed, current, config, nowMillis)
        }

        return ParseResult(current, parsedAnyField = false)
    }

    private fun parseJson(
        raw: String,
        current: SmartBinTelemetry,
        config: ProtocolConfig,
        nowMillis: Long
    ): ParseResult? {
        return try {
            val json = JSONObject(raw)
            var level = current.fillLevelPercent
            var temp = current.temperatureCelsius
            var hum = current.humidityPercent
            var lid = current.lidStatus
            var any = false

            val keys = json.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val lower = key.lowercase()
                val strVal = json.optString(key, "")
                when {
                    lower in setOf("level", "fill", "filllevel", "fill_level", "lvl", "l", "percent", "capacity") -> {
                        parseNumeric(strVal)?.let {
                            level = normalizeFillLevel(it, config)
                            any = true
                        }
                    }
                    lower in setOf("distance", "dist", "cm") -> {
                        parseNumeric(strVal)?.let {
                            level = distanceCmToPercent(it, config.binHeightCm)
                            any = true
                        }
                    }
                    lower in setOf("temp", "temperature", "t", "celsius") -> {
                        parseNumeric(strVal)?.let {
                            temp = it
                            any = true
                        }
                    }
                    lower in setOf("hum", "humidity", "h", "rh", "moisture") -> {
                        parseNumeric(strVal)?.let {
                            hum = it.coerceIn(0f, 100f)
                            any = true
                        }
                    }
                    lower in setOf("lid", "lidstatus", "lid_status", "lidopen", "lid_open", "door", "cover", "state", "status") -> {
                        parseLidToken(strVal)?.let {
                            lid = it
                            any = true
                        }
                    }
                }
            }

            if (!any) return null
            ParseResult(
                updatedTelemetry = finalizeTelemetry(
                    current = current,
                    level = level,
                    temp = temp,
                    hum = hum,
                    lid = lid,
                    raw = raw,
                    config = config,
                    nowMillis = nowMillis
                ),
                parsedAnyField = true
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun parseKeyValue(
        raw: String,
        current: SmartBinTelemetry,
        config: ProtocolConfig,
        nowMillis: Long
    ): ParseResult {
        var level = current.fillLevelPercent
        var temp = current.temperatureCelsius
        var hum = current.humidityPercent
        var lid = current.lidStatus
        var any = false

        val parts = raw.split(Regex("[,;|\\n]+")).flatMap { chunk ->
            // Also split whitespace-separated k=v / k:v pairs if there are multiple in one chunk
            if (Regex("[:=]").findAll(chunk).count() > 1) {
                chunk.trim().split(Regex("\\s+"))
            } else {
                listOf(chunk)
            }
        }

        for (part in parts) {
            val idx = part.indexOfAny(charArrayOf(':', '='))
            if (idx <= 0 || idx >= part.length - 1) continue
            val key = part.substring(0, idx).trim().lowercase()
            val value = part.substring(idx + 1).trim()

            when {
                key.contains("dist") || key == "cm" -> {
                    parseNumeric(value)?.let {
                        level = distanceCmToPercent(it, config.binHeightCm)
                        any = true
                    }
                }
                key.contains("lev") || key.contains("fill") || key == "lvl" || key == "l" || key == "cap" -> {
                    parseNumeric(value)?.let {
                        level = normalizeFillLevel(it, config)
                        any = true
                    }
                }
                key.contains("temp") || key == "tmp" || key == "t" -> {
                    parseNumeric(value)?.let {
                        temp = it
                        any = true
                    }
                }
                key.contains("hum") || key == "rh" || key == "h" -> {
                    parseNumeric(value)?.let {
                        hum = it.coerceIn(0f, 100f)
                        any = true
                    }
                }
                key.contains("lid") || key.contains("door") || key.contains("cover") || key == "s" || key == "status" -> {
                    parseLidToken(value)?.let {
                        lid = it
                        any = true
                    }
                }
            }
        }

        if (!any) return ParseResult(current, parsedAnyField = false)
        return ParseResult(
            updatedTelemetry = finalizeTelemetry(
                current = current,
                level = level,
                temp = temp,
                hum = hum,
                lid = lid,
                raw = raw,
                config = config,
                nowMillis = nowMillis
            ),
            parsedAnyField = true
        )
    }

    private fun parsePositionalTokens(
        tokens: List<String>,
        raw: String,
        current: SmartBinTelemetry,
        config: ProtocolConfig,
        nowMillis: Long
    ): ParseResult {
        var level = current.fillLevelPercent
        var temp = current.temperatureCelsius
        var hum = current.humidityPercent
        var lid = current.lidStatus
        var parsedCount = 0

        val order = config.fieldOrder
        tokens.forEachIndexed { index, token ->
            if (index >= order.size) return@forEachIndexed
            val cleaned = token.trim()
            if (cleaned.isEmpty()) return@forEachIndexed

            when (order[index]) {
                TelemetryField.LEVEL -> {
                    parseNumeric(cleaned)?.let {
                        level = normalizeFillLevel(it, config)
                        parsedCount++
                    }
                }
                TelemetryField.TEMP -> {
                    parseNumeric(cleaned)?.let {
                        temp = it
                        parsedCount++
                    }
                }
                TelemetryField.HUMIDITY -> {
                    parseNumeric(cleaned)?.let {
                        hum = it.coerceIn(0f, 100f)
                        parsedCount++
                    }
                }
                TelemetryField.LID -> {
                    parseLidToken(cleaned)?.let {
                        lid = it
                        parsedCount++
                    }
                }
            }
        }

        // Handle case where user configured 3 fields or swapped order, and a 4th explicit lid token exists
        if (tokens.size >= 4 && TelemetryField.LID !in order.take(3)) {
            parseLidToken(tokens[3])?.let {
                lid = it
                parsedCount++
            }
        }

        if (parsedCount < 2) {
            return ParseResult(current, parsedAnyField = false)
        }

        return ParseResult(
            updatedTelemetry = finalizeTelemetry(
                current = current,
                level = level,
                temp = temp,
                hum = hum,
                lid = lid,
                raw = raw,
                config = config,
                nowMillis = nowMillis
            ),
            parsedAnyField = true
        )
    }

    private fun finalizeTelemetry(
        current: SmartBinTelemetry,
        level: Float,
        temp: Float,
        hum: Float,
        lid: LidStatus,
        raw: String,
        config: ProtocolConfig,
        nowMillis: Long
    ): SmartBinTelemetry {
        val clampedLevel = level.coerceIn(0f, 100f)
        val clampedHum = hum.coerceIn(0f, 100f)
        return current.copy(
            fillLevelPercent = clampedLevel,
            temperatureCelsius = temp,
            humidityPercent = clampedHum,
            lidStatus = lid,
            isFullAlert = clampedLevel.roundToInt() >= config.fullThresholdPercent,
            lastUpdatedMillis = nowMillis,
            packetCount = current.packetCount + 1,
            lastRawPacket = raw
        )
    }

    private fun normalizeFillLevel(value: Float, config: ProtocolConfig): Float {
        return if (config.useDistanceCm) {
            distanceCmToPercent(value, config.binHeightCm)
        } else {
            value.coerceIn(0f, 100f)
        }
    }

    fun distanceCmToPercent(distanceCm: Float, binHeightCm: Float): Float {
        if (binHeightCm <= 0f) return 0f
        val filled = ((binHeightCm - distanceCm) / binHeightCm) * 100f
        return filled.coerceIn(0f, 100f)
    }

    private fun splitTokens(raw: String, delimiter: DelimiterOption): List<String> {
        val sep = delimiter.token ?: detectDelimiter(raw) ?: return emptyList()
        return if (sep == " ") {
            raw.split(Regex("\\s+")).filter { it.isNotBlank() }
        } else {
            raw.split(sep).map { it.trim() }
        }
    }

    private fun detectDelimiter(raw: String): String? {
        return when {
            raw.contains(",") -> ","
            raw.contains(";") -> ";"
            raw.contains("|") -> "|"
            raw.contains("\t") -> "\t"
            raw.trim().contains(" ") -> " "
            else -> null
        }
    }

    private fun looksLikeKeyValue(raw: String): Boolean {
        return Regex("[A-Za-z_]+\\s*[:=]\\s*[^,;|]+").containsMatchIn(raw)
    }

    internal fun parseNumeric(token: String): Float? {
        val match = Regex("-?\\d+(?:\\.\\d+)?").find(token.trim()) ?: return null
        return match.value.toFloatOrNull()
    }

    internal fun parseLidToken(token: String): LidStatus? {
        return when (token.trim().lowercase()) {
            "1", "open", "opened", "opening", "on", "true", "yes", "high", "up" -> LidStatus.OPEN
            "0", "close", "closed", "closing", "off", "false", "no", "low", "down" -> LidStatus.CLOSED
            else -> null
        }
    }

    private fun parseStandaloneLid(raw: String): LidStatus? {
        val normalized = raw.trim().lowercase().replace(Regex("[\\s_-]+"), "")
        return when (normalized) {
            "open", "lidopen", "lidon", "lid1", "dooropen", "opened" -> LidStatus.OPEN
            "close", "closed", "lidclose", "lidclosed", "lidoff", "lid0", "doorclosed" -> LidStatus.CLOSED
            else -> null
        }
    }
}
