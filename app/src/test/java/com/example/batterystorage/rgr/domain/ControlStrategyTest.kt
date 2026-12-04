package com.example.batterystorage.rgr.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ControlStrategyTest {

    private val base = ControlSettings()
    private val units = EssSimulator.DEFAULT_UNITS

    @Test
    fun `peak shaving discharges exactly the excess over threshold`() {
        val s = base.copy(mode = OperatingMode.PEAK_SHAVING, peakThresholdKw = 300.0)
        assertEquals(-80.0, ControlStrategy.requestedPower(s, loadKw = 380.0, hour = 19.0), 1e-9)
        assertEquals(0.0, ControlStrategy.requestedPower(s, loadKw = 260.0, hour = 12.0), 1e-9)
        // глибоко нижче порогу — підзаряд до 80 % порогу
        assertEquals(240.0 - 150.0, ControlStrategy.requestedPower(s, loadKw = 150.0, hour = 3.0), 1e-9)
    }

    @Test
    fun `time of use charges at night and discharges at peak hours`() {
        val s = base.copy(mode = OperatingMode.TIME_OF_USE)
        assertTrue(ControlStrategy.requestedPower(s, 200.0, hour = 2.0) > 0)
        assertTrue(ControlStrategy.requestedPower(s, 200.0, hour = 23.5) > 0)
        assertEquals(-200.0, ControlStrategy.requestedPower(s, 200.0, hour = 19.0), 1e-9) // не більше за навантаження
        assertEquals(0.0, ControlStrategy.requestedPower(s, 200.0, hour = 14.0), 1e-9)
    }

    @Test
    fun `manual and idle modes`() {
        assertEquals(150.0, ControlStrategy.requestedPower(base.copy(mode = OperatingMode.CHARGE), 0.0, 0.0), 1e-9)
        assertEquals(-150.0, ControlStrategy.requestedPower(base.copy(mode = OperatingMode.DISCHARGE), 0.0, 0.0), 1e-9)
        assertEquals(0.0, ControlStrategy.requestedPower(base.copy(mode = OperatingMode.IDLE), 500.0, 19.0), 1e-9)
    }

    @Test
    fun `limits stop charging at SoCmax and discharging at SoCmin with soft taper`() {
        assertEquals(0.0, ControlStrategy.applyLimits(200.0, base, averageSoc = 95.0, maxTemperature = 25.0), 1e-9)
        assertEquals(0.0, ControlStrategy.applyLimits(-200.0, base, averageSoc = 10.0, maxTemperature = 25.0), 1e-9)
        // за 2,5 п. п. до межі — половина потужності
        assertEquals(100.0, ControlStrategy.applyLimits(200.0, base, averageSoc = 92.5, maxTemperature = 25.0), 1e-9)
        // обмеження перетворювачем
        assertEquals(400.0, ControlStrategy.applyLimits(900.0, base, averageSoc = 50.0, maxTemperature = 25.0), 1e-9)
    }

    @Test
    fun `temperature derating is linear between start and max`() {
        assertEquals(1.0, ControlStrategy.temperatureDerating(35.0, base), 1e-9)
        assertEquals(0.5, ControlStrategy.temperatureDerating(45.0, base), 1e-9)
        assertEquals(0.0, ControlStrategy.temperatureDerating(55.0, base), 1e-9)
        assertEquals(-100.0, ControlStrategy.applyLimits(-200.0, base, 50.0, 45.0), 1e-9)
    }

    @Test
    fun `distribution is proportional to usable capacity and skips disabled units`() {
        val socs = units.associate { it.id to 50.0 }
        val shares = ControlStrategy.distribute(-300.0, units, socs, base)
        assertEquals(-300.0, shares.values.sum(), 1e-6)
        assertTrue("стійка 3 (менший SoH) отримує меншу частку", shares.getValue(3) > shares.getValue(1))

        val withOff = units.map { if (it.id == 2) it.copy(enabled = false) else it }
        val shares2 = ControlStrategy.distribute(-300.0, withOff, socs, base)
        assertEquals(0.0, shares2.getValue(2), 1e-9)
        assertEquals(-300.0, shares2.values.sum(), 1e-6)
    }

    @Test
    fun `per-unit power never exceeds unit limit`() {
        val socs = units.associate { it.id to 50.0 }
        ControlStrategy.distribute(1000.0, units, socs, base).forEach { (id, p) ->
            assertTrue(p <= units.first { it.id == id }.maxPowerKw + 1e-9)
        }
    }

    @Test
    fun `load profile has morning and evening peaks`() {
        val night = LoadProfile.loadKw(3.0)
        assertTrue(LoadProfile.loadKw(9.0) > night + 100)
        assertTrue(LoadProfile.loadKw(19.0) > night + 150)
    }
}
