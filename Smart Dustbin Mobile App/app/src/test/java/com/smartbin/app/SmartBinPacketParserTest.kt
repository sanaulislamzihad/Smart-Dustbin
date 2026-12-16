package com.smartbin.app

import com.smartbin.app.data.SmartBinPacketParser
import com.smartbin.app.model.DelimiterOption
import com.smartbin.app.model.LidStatus
import com.smartbin.app.model.ProtocolConfig
import com.smartbin.app.model.SmartBinTelemetry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartBinPacketParserTest {

    private val defaultConfig = ProtocolConfig()
    private val initialTelemetry = SmartBinTelemetry()

    @Test
    fun parsesMitAppInventorThreeFieldCsv() {
        val result = SmartBinPacketParser.parse("82,26.5,61", initialTelemetry, defaultConfig, 1000L)
        assertTrue(result.parsedAnyField)
        assertEquals(82f, result.updatedTelemetry.fillLevelPercent, 0.01f)
        assertEquals(26.5f, result.updatedTelemetry.temperatureCelsius, 0.01f)
        assertEquals(61f, result.updatedTelemetry.humidityPercent, 0.01f)
        assertFalse(result.updatedTelemetry.isFullAlert)
    }

    @Test
    fun triggersFullAlertAtNinetyPercentOrAbove() {
        val result = SmartBinPacketParser.parse("90, 28.0, 68, OPEN", initialTelemetry, defaultConfig, 1000L)
        assertTrue(result.parsedAnyField)
        assertEquals(90f, result.updatedTelemetry.fillLevelPercent, 0.01f)
        assertEquals(LidStatus.OPEN, result.updatedTelemetry.lidStatus)
        assertTrue(result.updatedTelemetry.isFullAlert)
    }

    @Test
    fun parsesFourFieldNumericLidStatusAndUnits() {
        val openRes = SmartBinPacketParser.parse("75%,27.4C,58%,1", initialTelemetry, defaultConfig, 1000L)
        assertTrue(openRes.parsedAnyField)
        assertEquals(75f, openRes.updatedTelemetry.fillLevelPercent, 0.01f)
        assertEquals(27.4f, openRes.updatedTelemetry.temperatureCelsius, 0.01f)
        assertEquals(58f, openRes.updatedTelemetry.humidityPercent, 0.01f)
        assertEquals(LidStatus.OPEN, openRes.updatedTelemetry.lidStatus)

        val closeRes = SmartBinPacketParser.parse("40|24.0|52|0", openRes.updatedTelemetry, defaultConfig, 2000L)
        assertTrue(closeRes.parsedAnyField)
        assertEquals(40f, closeRes.updatedTelemetry.fillLevelPercent, 0.01f)
        assertEquals(LidStatus.CLOSED, closeRes.updatedTelemetry.lidStatus)
    }

    @Test
    fun parsesKeyValuePayload() {
        val result = SmartBinPacketParser.parse(
            "LVL:93,TMP:29.2,HUM:74,LID:OPEN",
            initialTelemetry,
            defaultConfig,
            1000L
        )
        assertTrue(result.parsedAnyField)
        assertEquals(93f, result.updatedTelemetry.fillLevelPercent, 0.01f)
        assertEquals(29.2f, result.updatedTelemetry.temperatureCelsius, 0.01f)
        assertEquals(74f, result.updatedTelemetry.humidityPercent, 0.01f)
        assertEquals(LidStatus.OPEN, result.updatedTelemetry.lidStatus)
        assertTrue(result.updatedTelemetry.isFullAlert)
    }

    @Test
    fun parsesJsonPayload() {
        val result = SmartBinPacketParser.parse(
            """{"level":64,"temp":25.8,"humidity":59,"lid":"open"}""",
            initialTelemetry,
            defaultConfig,
            1000L
        )
        assertTrue(result.parsedAnyField)
        assertEquals(64f, result.updatedTelemetry.fillLevelPercent, 0.01f)
        assertEquals(25.8f, result.updatedTelemetry.temperatureCelsius, 0.01f)
        assertEquals(59f, result.updatedTelemetry.humidityPercent, 0.01f)
        assertEquals(LidStatus.OPEN, result.updatedTelemetry.lidStatus)
    }

    @Test
    fun parsesStandaloneLidCommands() {
        val opened = SmartBinPacketParser.parse("LID_OPEN", initialTelemetry, defaultConfig, 1000L)
        assertTrue(opened.parsedAnyField)
        assertEquals(LidStatus.OPEN, opened.updatedTelemetry.lidStatus)

        val closed = SmartBinPacketParser.parse("CLOSED", opened.updatedTelemetry, defaultConfig, 2000L)
        assertTrue(closed.parsedAnyField)
        assertEquals(LidStatus.CLOSED, closed.updatedTelemetry.lidStatus)
    }

    @Test
    fun convertsUltrasonicDistanceCmWhenEnabled() {
        val cmConfig = defaultConfig.copy(
            delimiter = DelimiterOption.COMMA,
            useDistanceCm = true,
            binHeightCm = 40f
        )
        // 4 cm distance from top of 40 cm bin = 90% full
        val result = SmartBinPacketParser.parse("4,26.0,55,CLOSED", initialTelemetry, cmConfig, 1000L)
        assertTrue(result.parsedAnyField)
        assertEquals(90f, result.updatedTelemetry.fillLevelPercent, 0.01f)
        assertTrue(result.updatedTelemetry.isFullAlert)
    }

    @Test
    fun ignoresEmptyOrMalformedLinesWithoutCorruptingTelemetry() {
        val seeded = SmartBinTelemetry(
            fillLevelPercent = 55f,
            temperatureCelsius = 25f,
            humidityPercent = 50f,
            lidStatus = LidStatus.OPEN,
            packetCount = 3L
        )
        val blank = SmartBinPacketParser.parse("   ", seeded, defaultConfig, 1000L)
        assertFalse(blank.parsedAnyField)
        assertEquals(seeded, blank.updatedTelemetry)

        val noise = SmartBinPacketParser.parse("BOOT_OK", seeded, defaultConfig, 1000L)
        assertFalse(noise.parsedAnyField)
        assertEquals(seeded, noise.updatedTelemetry)
    }
}
