package com.example.batterystorage.rgr.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryPhysicsTest {

    private val unit = EssSimulator.DEFAULT_UNITS.first()

    @Test
    fun `OCV is monotonic and matches table points`() {
        assertEquals(3.29, BatteryPhysics.cellOcv(40.0), 1e-9)
        assertEquals(3.30, BatteryPhysics.cellOcv(50.0), 1e-9) // середина між 40 і 60 %
        var prev = 0.0
        for (s in 0..100) {
            val v = BatteryPhysics.cellOcv(s.toDouble())
            assertTrue("OCV має зростати: SoC=$s", v >= prev)
            prev = v
        }
        assertEquals(BatteryPhysics.cellOcv(0.0), BatteryPhysics.cellOcv(-5.0), 1e-9)
    }

    @Test
    fun `current satisfies power balance including resistive drop`() {
        val soc = 50.0
        for (p in listOf(100.0, -100.0, 25.0)) {
            val i = BatteryPhysics.currentForPower(p, unit, soc)
            val u = BatteryPhysics.terminalVoltage(unit, soc, i)
            assertEquals("P = U·I для $p кВт", p, u * i / 1000.0, 1e-6)
        }
        // при заряді напруга на клемах вища за OCV, при розряді — нижча
        val ocv = unit.cellsInSeries * BatteryPhysics.cellOcv(soc)
        assertTrue(BatteryPhysics.terminalVoltage(unit, soc, 100.0) > ocv)
        assertTrue(BatteryPhysics.terminalVoltage(unit, soc, -100.0) < ocv)
    }

    @Test
    fun `coulomb counting - one hour at 0_5C changes SoC by about 50 percent`() {
        val i = unit.usableCapacityAh * 0.5
        val charged = BatteryPhysics.nextSoc(20.0, i, 1.0, unit)
        assertEquals(20.0 + 50.0 * BatteryPhysics.COULOMBIC_EFFICIENCY, charged, 1e-6)
        val discharged = BatteryPhysics.nextSoc(80.0, -i, 1.0, unit)
        assertEquals(30.0, discharged, 1e-6)
        assertEquals(100.0, BatteryPhysics.nextSoc(99.0, i, 1.0, unit), 1e-9) // обмеження зверху
        assertEquals(0.0, BatteryPhysics.nextSoc(1.0, -i, 1.0, unit), 1e-9)   // обмеження знизу
    }

    @Test
    fun `temperature rises under load and relaxes to ambient at rest`() {
        val loaded = BatteryPhysics.nextTemperature(30.0, 150.0, 0.5, unit, ambient = 25.0)
        val rest = BatteryPhysics.nextTemperature(30.0, 0.0, 0.5, unit, ambient = 25.0)
        assertTrue("струм нагріває стійку", loaded > rest)
        assertTrue("без струму стійка охолоджується", rest < 30.0)
        var t = 40.0
        repeat(60 * 24) { t = BatteryPhysics.nextTemperature(t, 0.0, 1 / 60.0, unit, ambient = 25.0) }
        assertEquals(25.0, t, 0.1)
    }

    @Test
    fun `cell spread grows towards SoC edges and with degradation`() {
        assertTrue(BatteryPhysics.cellSpread(unit, 95.0) > BatteryPhysics.cellSpread(unit, 50.0))
        val worn = EssSimulator.DEFAULT_UNITS.first { it.id == 3 }
        assertTrue(BatteryPhysics.cellSpread(worn, 50.0) > BatteryPhysics.cellSpread(unit, 50.0))
    }

    @Test
    fun `C-rate is power over usable capacity`() {
        assertEquals(100.0 / unit.usableCapacityKwh, BatteryPhysics.cRate(-100.0, unit), 1e-9)
    }
}
