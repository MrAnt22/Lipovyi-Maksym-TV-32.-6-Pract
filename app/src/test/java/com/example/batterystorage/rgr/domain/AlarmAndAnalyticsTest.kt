package com.example.batterystorage.rgr.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlarmAndAnalyticsTest {

    private fun telemetry(id: Int, temp: Double = 30.0, soc: Double = 50.0, cellMax: Double = 3.32, cellMin: Double = 3.30) =
        UnitTelemetry(id, 0L, soc, 790.0, 0.0, 0.0, temp, cellMax, cellMin)

    private fun snapshot(vararg units: UnitTelemetry, load: Double = 200.0, mode: OperatingMode = OperatingMode.PEAK_SHAVING) =
        SystemSnapshot(0L, mode, load, 0.0, units.toList(), units.associate { it.unitId to 200.0 })

    @Test
    fun `temperature thresholds produce warning and critical`() {
        val s = ControlSettings()
        val warn = AlarmEvaluator.evaluate(snapshot(telemetry(1, temp = 41.0)), s)
        assertEquals(Severity.WARNING, warn.single { it.type == AlarmType.OVER_TEMPERATURE }.severity)
        val crit = AlarmEvaluator.evaluate(snapshot(telemetry(1, temp = 51.0)), s)
        assertEquals(Severity.CRITICAL, crit.single { it.type == AlarmType.OVER_TEMPERATURE }.severity)
        assertTrue(AlarmEvaluator.evaluate(snapshot(telemetry(1, temp = 35.0)), s).none { it.type == AlarmType.OVER_TEMPERATURE })
    }

    @Test
    fun `hysteresis keeps an open alarm until value drops below deadband`() {
        val s = ControlSettings()
        val key = "OVER_TEMPERATURE:1"
        // 39 °C: нової тривоги не виникає, але відкрита — утримується (поріг знімання 38 °C)
        assertTrue(AlarmEvaluator.evaluate(snapshot(telemetry(1, temp = 39.0)), s).isEmpty())
        assertEquals(1, AlarmEvaluator.evaluate(snapshot(telemetry(1, temp = 39.0)), s, openKeys = setOf(key)).size)
        assertTrue(AlarmEvaluator.evaluate(snapshot(telemetry(1, temp = 37.5)), s, openKeys = setOf(key)).isEmpty())
    }

    @Test
    fun `cell voltage, imbalance, low SoC and grid peak alarms`() {
        val s = ControlSettings(peakThresholdKw = 300.0)
        val a = AlarmEvaluator.evaluate(
            snapshot(telemetry(1, cellMax = 3.65, cellMin = 3.30), telemetry(2, soc = 11.0, cellMax = 3.20, cellMin = 2.75), load = 400.0),
            s
        )
        val types = a.map { it.type }.toSet()
        assertTrue(AlarmType.CELL_OVERVOLTAGE in types)
        assertTrue(AlarmType.CELL_UNDERVOLTAGE in types)
        assertTrue(AlarmType.CELL_IMBALANCE in types)
        assertTrue(AlarmType.GRID_PEAK in types)
        // середній SoC (50 + 11)/2 = 30,5 % — не низький
        assertTrue(AlarmType.LOW_SOC !in types)
        assertEquals("CELL_OVERVOLTAGE:1", a.first { it.type == AlarmType.CELL_OVERVOLTAGE }.key)
    }

    @Test
    fun `KPI - energy, round trip efficiency, cycles and peak reduction`() {
        val h = 3_600_000L
        // 2 год заряду по 100 кВт, 2 год розряду по 90 кВт, SoC повертається до початкового
        val samples = listOf(
            SystemSample(0, 200.0, 100.0, 300.0, 50.0, 30.0, OperatingMode.CHARGE),
            SystemSample(1 * h, 200.0, 100.0, 300.0, 70.0, 31.0, OperatingMode.CHARGE),
            SystemSample(2 * h, 400.0, -90.0, 310.0, 90.0, 33.0, OperatingMode.DISCHARGE),
            SystemSample(3 * h, 400.0, -90.0, 310.0, 70.0, 34.0, OperatingMode.DISCHARGE),
            SystemSample(4 * h, 200.0, 0.0, 200.0, 50.0, 32.0, OperatingMode.IDLE)
        )
        val k = EssAnalytics.kpi(samples, totalCapacityKwh = 1000.0)
        assertEquals(200.0, k.energyChargedKwh, 1e-9)
        assertEquals(180.0, k.energyDischargedKwh, 1e-9)
        assertEquals(90.0, k.roundTripEfficiency!!, 1e-9)
        assertEquals(0.18, k.equivalentFullCycles, 1e-9)
        assertEquals(400.0, k.peakLoadKw, 1e-9)
        assertEquals(310.0, k.peakGridKw, 1e-9)
        assertEquals(22.5, k.peakReductionPercent, 1e-9)
        assertEquals(34.0, k.maxTemperature, 1e-9)
    }

    @Test
    fun `KPI is empty for too few samples and RTE needs enough throughput`() {
        assertEquals(EssKpi.EMPTY, EssAnalytics.kpi(emptyList(), 100.0))
        val tiny = listOf(
            SystemSample(0, 100.0, 1.0, 101.0, 50.0, 25.0, OperatingMode.CHARGE),
            SystemSample(3_600_000, 100.0, 1.0, 101.0, 50.1, 25.0, OperatingMode.CHARGE)
        )
        assertNull(EssAnalytics.kpi(tiny, 1000.0).roundTripEfficiency)
    }

    @Test
    fun `downsample keeps averages and bucket count`() {
        val samples = (0 until 1000).map { SystemSample(it * 60_000L, it.toDouble(), 0.0, it.toDouble(), 50.0, 25.0, OperatingMode.IDLE) }
        val d = EssAnalytics.downsample(samples, 100)
        assertEquals(100, d.size)
        assertEquals(samples.map { it.loadKw }.average(), d.map { it.loadKw }.average(), 1e-6)
    }

    @Test
    fun `ukrainian plural forms`() {
        val f = { n: Int -> com.example.batterystorage.rgr.ui.components.countUk(n, "запис", "записи", "записів") }
        assertEquals("1 запис", f(1)); assertEquals("4 записи", f(4)); assertEquals("5 записів", f(5))
        assertEquals("11 записів", f(11)); assertEquals("14 записів", f(14)); assertEquals("21 запис", f(21))
        assertEquals("22 записи", f(22)); assertEquals("712 записів", f(712)); assertEquals("0 записів", f(0))
    }

    @Test
    fun `end of life forecast`() {
        assertEquals(0, EssAnalytics.cyclesToEndOfLife(79.0))
        assertEquals(4000.0, EssAnalytics.cyclesToEndOfLife(94.0).toDouble(), 1.0)
    }

    @Test
    fun `settings validation`() {
        assertTrue(SettingsValidator.validate(ControlSettings()).isEmpty())
        val e = SettingsValidator.validate(ControlSettings(manualPowerKw = 0.0, peakThresholdKw = 20.0, socMin = 45.0, socMax = 101.0))
        assertEquals(setOf("manualPowerKw", "peakThresholdKw", "socMin", "socMax"), e.keys)
        val window = SettingsValidator.validate(ControlSettings(socMin = 40.0, socMax = 60.0))
        assertTrue(window.getValue("socMax").contains("30"))
        assertEquals(12.5, SettingsValidator.parse(" 12,5 ")!!, 1e-9)
        assertNull(SettingsValidator.parse("abc"))
    }

    @Test
    fun `simulator - 24 hours of peak shaving keeps grid at threshold and SoC in limits`() {
        val sim = EssSimulator(EssSimulator.DEFAULT_UNITS, initialSoc = EssSimulator.DEFAULT_UNITS.associate { it.id to 80.0 },
            timeZone = java.util.TimeZone.getTimeZone("UTC"))
        val s = ControlSettings(mode = OperatingMode.PEAK_SHAVING, peakThresholdKw = 320.0)
        var maxGrid = 0.0
        repeat(24 * 60) { m ->
            val snap = sim.step(m * 60_000L, 1 / 60.0, s)
            maxGrid = maxOf(maxGrid, snap.gridKw)
            assertTrue(snap.averageSoc in s.socMin - 0.5..s.socMax + 0.5)
        }
        assertTrue("пік мережі $maxGrid", maxGrid <= 320.0 * 1.01)
    }
}
