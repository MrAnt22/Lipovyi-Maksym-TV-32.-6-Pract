package com.example.batterystorage.practice6.logic

import com.example.batterystorage.practice4.data.StationStatus
import com.example.batterystorage.practice5.sensors.Vec3
import com.example.batterystorage.practice6.animation.EssLiveSim
import com.example.batterystorage.practice6.animation.MotionMath
import com.example.batterystorage.practice6.animation.MotionState
import com.example.batterystorage.practice6.animation.SyntheticMotion
import com.example.batterystorage.practice6.animation.TiltLevel
import com.example.batterystorage.practice6.animation.Trend
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * №25 · юніт-тести логіки заняття №21 (обробка сенсорів і модель ДЗ).
 * Тестові дані: «ідеальні» вектори гравітації з відомими кутами (0°, 45°, 90°)
 * і граничні значення порогів, щоб перевірити кожну гілку when.
 */
class MotionAndLiveTest {
    private val g = MotionMath.G
    private val eps = 0.01f

    @Test fun lowPass_movesFractionTowardsTarget_andClampsAlpha() {
        val r = MotionMath.lowPass(Vec3(0f, 0f, 0f), Vec3(10f, -10f, 4f), 0.25f)
        assertEquals(Vec3(2.5f, -2.5f, 1f), r)
        // α > 1 обмежується до 1 — результат дорівнює новому значенню, а не «перелітає» його
        assertEquals(Vec3(10f, 0f, 0f), MotionMath.lowPass(Vec3(), Vec3(10f, 0f, 0f), 5f))
    }

    @Test fun tilt_flatPhone_isZeroAndFlat() {
        val t = MotionMath.tilt(Vec3(0f, 0f, g))
        assertEquals(0f, t.totalDeg, eps)
        assertEquals(TiltLevel.FLAT, t.level)
        assertEquals(0f, t.nx, eps)
    }

    @Test fun tilt_45degreesRoll_givesFullBubbleOffset() {
        val s = g * 0.70710677f
        val t = MotionMath.tilt(Vec3(-s, 0f, s))
        assertEquals(45f, t.rollDeg, 0.1f)
        assertEquals(45f, t.totalDeg, 0.1f)
        assertEquals(1f, t.nx, 0.01f)
        assertEquals(TiltLevel.EXTREME, t.level)
    }

    @Test fun tilt_zeroVector_doesNotDivideByZero() {
        assertEquals(0f, MotionMath.tilt(Vec3()).totalDeg, 0f)
    }

    @Test fun level_thresholdsAreHalfOpen() {
        assertEquals(TiltLevel.FLAT, MotionMath.level(2.99f))
        assertEquals(TiltLevel.SLIGHT, MotionMath.level(3f))
        assertEquals(TiltLevel.STRONG, MotionMath.level(15f))
        assertEquals(TiltLevel.EXTREME, MotionMath.level(35f))
    }

    @Test fun angles_wrapAndShortestPath() {
        assertEquals(350f, MotionMath.wrap360(-10f), eps)
        assertEquals(10f, MotionMath.wrap360(730f), eps)
        assertEquals(20f, MotionMath.shortestDelta(350f, 10f), eps)
        assertEquals(-20f, MotionMath.shortestDelta(10f, 350f), eps)
        assertEquals(180f, MotionMath.shortestDelta(0f, 180f), eps)
    }

    @Test fun reduce_integratesGyroAndCapsHistory() {
        var s = MotionState()
        val gyro = Vec3(0f, 0f, Math.toRadians(90.0).toFloat())    // 90°/с навколо Z
        val t0 = 1_000_000_000L
        for (i in 0..10) s = MotionMath.reduce(s, Vec3(0f, 0f, g), gyro, t0 + i * 100_000_000L, simulated = false, maxHistory = 5)
        // 10 інтервалів по 0.1 с при 90°/с; перший гіроскоп не згладжується, далі α=0.5 до тієї ж величини
        assertEquals(90f, s.yawDeg, 1f)
        assertEquals(5, s.history.size)
        assertEquals(11, s.samples)
        assertEquals(1f, s.elapsedSec, 0.001f)
    }

    @Test fun reduce_largePauseIsClampedTo500ms() {
        val s1 = MotionMath.reduce(MotionState(), Vec3(0f, 0f, g), Vec3(), 1_000L, false)
        val s2 = MotionMath.reduce(s1, Vec3(0f, 0f, g), Vec3(), 1_000L + 60_000_000_000L, false)
        assertEquals(0.5f, s2.elapsedSec, 0.001f)
    }

    @Test fun syntheticMotion_hasGravityMagnitude() {
        for (t in listOf(0.0, 1.3, 7.7)) assertEquals(g, SyntheticMotion.accel(t).magnitude, 0.01f)
    }

    // ---------------- ДЗ: модель парку накопичувачів ----------------

    @Test fun ess_initial_has8StationsWithValidSoc() {
        val s = EssLiveSim.initial()
        assertEquals(8, s.stations.size)
        assertTrue(s.stations.all { it.soc in 0f..100f })
    }

    @Test fun ess_step_chargingRaisesSoc_dischargingLowersIt() {
        val s0 = EssLiveSim.initial()
        val s1 = EssLiveSim.step(s0, Random(1))
        val charging = s0.stations.first { it.status == StationStatus.CHARGING }
        val discharging = s0.stations.first { it.status == StationStatus.DISCHARGING }
        assertTrue(s1.stations.first { it.id == charging.id }.soc > charging.soc)
        assertTrue(s1.stations.first { it.id == discharging.id }.soc < discharging.soc)
        assertEquals(Trend.UP, s1.stations.first { it.id == charging.id }.trend)
        assertEquals(2, s1.totalPowerHistory.size)
    }

    @Test fun ess_longRun_staysWithinLimits_andStopsAtThresholds() {
        var s = EssLiveSim.initial()
        val rnd = Random(7)
        repeat(500) { s = EssLiveSim.step(s, rnd, dtHours = 0.5f) }
        assertTrue(s.stations.all { it.soc in 0f..100f })
        // за 250 год модельного часу всі робочі станції досягли меж і перейшли в очікування
        assertTrue(s.stations.filter { it.status != StationStatus.MAINTENANCE }.all { it.status == StationStatus.IDLE })
        assertEquals(EssLiveSim.HISTORY, s.totalPowerHistory.size)
    }

    @Test fun ess_command_changesMode_butNotForMaintenance() {
        val s0 = EssLiveSim.initial()
        val idle = s0.stations.first { it.status == StationStatus.IDLE }
        val maint = s0.stations.first { it.status == StationStatus.MAINTENANCE }
        val s1 = EssLiveSim.command(EssLiveSim.command(s0, idle.id, StationStatus.DISCHARGING), maint.id, StationStatus.CHARGING)
        assertTrue(s1.stations.first { it.id == idle.id }.powerKw < 0)
        assertEquals(StationStatus.MAINTENANCE, s1.stations.first { it.id == maint.id }.status)
    }

    @Test fun ess_hoursToLimit_isNullWhenIdle() {
        val st = EssLiveSim.initial().stations.first { it.status == StationStatus.IDLE }
        assertEquals(null, st.hoursToLimit)
        assertEquals(0f, EssLiveSim.flowIntensity(st), 0f)
    }
}
