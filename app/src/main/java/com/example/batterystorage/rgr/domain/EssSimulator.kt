package com.example.batterystorage.rgr.domain

import java.util.Calendar
import java.util.TimeZone

/**
 * Імітатор фізичного об'єкта: чотири батарейні стійки LFP за спільним перетворювачем.
 * У реальній системі ці дані надходили б від BMS по Modbus/MQTT; у прототипі вони
 * розраховуються моделлю [BatteryPhysics], тож поводяться фізично узгоджено.
 *
 * Клас зберігає лише стан (SoC і температуру кожної стійки) і не залежить від Android.
 */
class EssSimulator(
    val units: List<StorageUnit>,
    initialSoc: Map<Int, Double> = units.associate { it.id to 55.0 },
    initialTemp: Map<Int, Double> = units.associate { it.id to BatteryPhysics.AMBIENT_TEMP_C },
    private val timeZone: TimeZone = TimeZone.getDefault(),
    /** Масштаб профілю навантаження: 1,0 — підприємство з піками до 400 кВт. */
    private val loadScale: Double = 1.0
) {
    private val soc = initialSoc.toMutableMap()
    private val temp = initialTemp.toMutableMap()

    fun socOf(unitId: Int) = soc[unitId] ?: 0.0
    fun temperatureOf(unitId: Int) = temp[unitId] ?: BatteryPhysics.AMBIENT_TEMP_C

    /** Година доби з дробовою частиною для моменту [timestamp]. */
    fun hourOfDay(timestamp: Long): Double {
        val c = Calendar.getInstance(timeZone).apply { timeInMillis = timestamp }
        return c.get(Calendar.HOUR_OF_DAY) + c.get(Calendar.MINUTE) / 60.0
    }

    /**
     * Один крок моделювання тривалістю [dtHours].
     * 1) навантаження з профілю; 2) уставка за режимом; 3) обмеження за SoC і температурою;
     * 4) розподіл між стійками; 5) розрахунок струму, напруги, нового SoC і температури.
     */
    fun step(timestamp: Long, dtHours: Double, settings: ControlSettings): SystemSnapshot {
        val hour = hourOfDay(timestamp)
        val day = timestamp / 86_400_000L
        val load = LoadProfile.loadKw(hour, day) * loadScale

        val capacities = units.associate { it.id to it.usableCapacityKwh }
        val avgSoc = units.sumOf { socOf(it.id) * it.usableCapacityKwh } / units.sumOf { it.usableCapacityKwh }
        val maxTemp = units.maxOf { temperatureOf(it.id) }

        val requested = ControlStrategy.requestedPower(settings, load, hour)
        val setpoint = ControlStrategy.applyLimits(requested, settings, avgSoc, maxTemp)
        // Уставка задана на боці змінного струму; на шину постійного струму припадає
        // менше при заряді і більше при розряді — різниця йде на втрати перетворювача.
        val eta = SystemSnapshot.PCS_EFFICIENCY
        val dcSetpoint = if (setpoint >= 0) setpoint * eta else setpoint / eta
        val shares = ControlStrategy.distribute(dcSetpoint, units, soc, settings)

        val telemetry = units.map { u ->
            val s = socOf(u.id)
            val p = if (u.enabled) shares[u.id] ?: 0.0 else 0.0
            val i = BatteryPhysics.currentForPower(p, u, s)
            val v = BatteryPhysics.terminalVoltage(u, s, i)
            val spread = BatteryPhysics.cellSpread(u, s)
            val cellAvg = v / u.cellsInSeries
            val t = UnitTelemetry(
                unitId = u.id, timestamp = timestamp, soc = s, voltage = v, current = i,
                powerKw = v * i / 1000.0, temperature = temperatureOf(u.id),
                cellMaxV = cellAvg + spread * 0.6, cellMinV = cellAvg - spread * 0.4
            )
            soc[u.id] = BatteryPhysics.nextSoc(s, i, dtHours, u)
            temp[u.id] = BatteryPhysics.nextTemperature(temperatureOf(u.id), i, dtHours, u, LoadProfile.ambientC(hour))
            t
        }
        return SystemSnapshot(timestamp, settings.mode, load, setpoint, telemetry, capacities)
    }

    companion object {
        /**
         * Типова конфігурація: 4 стійки по 240 комірок LFP 280 А·год (768 В, 215 кВт·год),
         * перетворювач 400 кВт. Стійка 3 має найбільшу деградацію і гірше охолодження —
         * на ній зручно демонструвати тривоги.
         */
        val DEFAULT_UNITS = listOf(
            StorageUnit(1, "Стійка 1", "LFP", 215.0, 280.0, 240, 125.0, 98.6, 0.072, 2.0),
            StorageUnit(2, "Стійка 2", "LFP", 215.0, 280.0, 240, 125.0, 97.9, 0.074, 2.0),
            StorageUnit(3, "Стійка 3", "LFP", 215.0, 280.0, 240, 125.0, 91.4, 0.118, 7.0),
            StorageUnit(4, "Стійка 4", "LFP", 215.0, 280.0, 240, 125.0, 96.2, 0.079, 2.2)
        )
    }
}
