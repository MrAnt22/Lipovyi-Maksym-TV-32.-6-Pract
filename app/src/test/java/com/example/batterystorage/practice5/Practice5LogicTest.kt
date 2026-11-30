package com.example.batterystorage.practice5

import com.example.batterystorage.practice5.charts.ChartInterval
import com.example.batterystorage.practice5.charts.EnergyPoint
import com.example.batterystorage.practice5.charts.EnergyRepository
import com.example.batterystorage.practice5.charts.SeriesStats
import com.example.batterystorage.practice5.sensors.RangeFilter
import com.example.batterystorage.practice5.sensors.SensorGroup
import com.example.batterystorage.practice5.sensors.SensorKind
import com.example.batterystorage.practice5.sensors.SensorMonitorViewModel
import com.example.batterystorage.practice5.sensors.SensorReading
import com.example.batterystorage.practice5.sensors.SortMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Перевірка логіки практичної №5 без Android-середовища. */
class Practice5LogicTest {

    private val thresholds = SensorKind.entries.associateWith { it.defaultThreshold }

    @Test
    fun validation_rejectsOutOfRangeAndNaN() {
        assertTrue(SensorKind.BATTERY_TEMPERATURE.isValid(31.5f))
        assertFalse(SensorKind.BATTERY_TEMPERATURE.isValid(150f))
        assertFalse(SensorKind.BATTERY_VOLTAGE.isValid(Float.NaN))
        assertFalse(SensorKind.BATTERY_LEVEL.isValid(-1f))
    }

    @Test
    fun thresholds_respectDirection() {
        assertTrue(SensorKind.BATTERY_TEMPERATURE.exceeds(45f, 40f))
        assertFalse(SensorKind.BATTERY_TEMPERATURE.exceeds(35f, 40f))
        assertTrue(SensorKind.BATTERY_LEVEL.exceeds(12f, 20f))      // тривога «нижче порогу»
        assertTrue(SensorKind.BATTERY_CURRENT.exceeds(-2000f, 1500f)) // струм — за модулем
    }

    private val log = listOf(
        SensorReading(SensorKind.BATTERY_TEMPERATURE, 44f, 1_000),
        SensorReading(SensorKind.BATTERY_TEMPERATURE, 30f, 2_000),
        SensorReading(SensorKind.LIGHT, 300f, 3_000),
        SensorReading(SensorKind.BATTERY_LEVEL, 10f, 4_000),
        SensorReading(SensorKind.ACCELERATION, 9.8f, 5_000)
    )

    private fun panel(
        enabled: Set<SensorKind> = SensorKind.entries.toSet(),
        group: SensorGroup? = null,
        range: RangeFilter = RangeFilter.ALL,
        sort: SortMode = SortMode.TIME
    ) = SensorMonitorViewModel.buildPanel(
        SensorKind.entries, enabled, thresholds, emptyMap(), group, range, sort, log
    )

    @Test
    fun panel_filtersByGroupAndRange() {
        assertEquals(3, panel(group = SensorGroup.BATTERY).rows.size)
        val exceeded = panel(range = RangeFilter.EXCEEDED).rows.map { it.reading.value }
        assertEquals(listOf(10f, 44f), exceeded)            // за часом ↓
        assertEquals(3, panel(range = RangeFilter.NORMAL).rows.size)
    }

    @Test
    fun panel_hidesDisabledSensorsAndSorts() {
        val rows = panel(enabled = setOf(SensorKind.LIGHT, SensorKind.ACCELERATION)).rows
        assertEquals(setOf(SensorKind.LIGHT, SensorKind.ACCELERATION), rows.map { it.reading.kind }.toSet())
        val bySeverity = panel(sort = SortMode.VALUE).rows
        assertEquals(SensorKind.BATTERY_LEVEL, bySeverity.first().reading.kind) // 20/10 = 2,0 — найкритичніше
    }

    @Test
    fun stats_peakAverageTotal() {
        val pts = listOf(EnergyPoint(0, 100f), EnergyPoint(1, 300f), EnergyPoint(2, 200f))
        val s = SeriesStats.of(pts)
        assertEquals(600f, s.total, 1e-3f)
        assertEquals(200f, s.average, 1e-3f)
        assertEquals(300f, s.peak!!.value, 1e-3f)
        assertEquals(1.5f, s.peakToAverage, 1e-3f)
    }

    @Test
    fun aggregation_matchesIntervals() {
        assertEquals(24, EnergyRepository.series(ChartInterval.DAY).size)
        assertEquals(28, EnergyRepository.series(ChartInterval.WEEK).size)
        assertEquals(30, EnergyRepository.series(ChartInterval.MONTH).size)
        val hourly = EnergyRepository.hourly(48)
        val daily = EnergyRepository.aggregate(hourly, 24)
        assertEquals(hourly.sumOf { it.value.toDouble() }, daily.sumOf { it.value.toDouble() }, 1e-2)
    }

    @Test
    fun movingAverage_smooths() {
        val pts = listOf(EnergyPoint(0, 0f), EnergyPoint(1, 30f), EnergyPoint(2, 60f))
        assertEquals(listOf(0f, 15f, 30f), EnergyRepository.movingAverage(pts, 3).map { it.value })
    }
}
