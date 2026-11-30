package com.example.batterystorage.practice5.sensors

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.BatteryManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.runningFold
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.flow.stateIn
import kotlin.math.abs

/** Миттєвий стан акумулятора телефону. */
data class BatterySnapshot(
    val temperatureC: Float,
    val voltageV: Float,
    val currentMa: Float,
    val levelPercent: Float,
    val isCharging: Boolean
)

/** Абстракція джерела даних — дозволяє підставити імітацію в тестах. */
interface SensorSource {
    fun isAvailable(kind: SensorKind): Boolean
    fun battery(): Flow<BatterySnapshot>
    fun accelerometer(): Flow<Vec3>
    fun gyroscope(): Flow<Vec3>
    fun magnetometer(): Flow<Vec3>
    fun light(): Flow<Float>

    /** Скалярні показники для будь-якого типу сенсора. */
    fun readings(kind: SensorKind): Flow<Float> = when (kind) {
        SensorKind.BATTERY_TEMPERATURE -> battery().map { it.temperatureC }
        SensorKind.BATTERY_VOLTAGE -> battery().map { it.voltageV }
        SensorKind.BATTERY_CURRENT -> battery().map { it.currentMa }
        SensorKind.BATTERY_LEVEL -> battery().map { it.levelPercent }
        SensorKind.LIGHT -> light()
        SensorKind.ACCELERATION -> accelerometer().map { it.magnitude }
        SensorKind.GYROSCOPE -> gyroscope().map { it.magnitude }
    }
}

/**
 * Реальні сенсори телефону.
 *
 * Апаратні сенсори (SensorManager) працюють за принципом «підписки»: ми
 * реєструємо SensorEventListener, а система викликає onSensorChanged при
 * кожному новому вимірюванні. callbackFlow перетворює цей колбек на Flow,
 * а awaitClose гарантує відписку (unregisterListener), коли збір потоку
 * скасовується — тобто сенсор не працює, коли екран закрито.
 *
 * Датчики акумулятора (температура, напруга, струм) читаються з
 * BatteryManager: температура й напруга приходять у «липкому» (sticky)
 * широкомовному повідомленні ACTION_BATTERY_CHANGED, а миттєвий струм —
 * через властивість BATTERY_PROPERTY_CURRENT_NOW.
 */
class PhoneSensorSource(context: Context) : SensorSource {

    private val app = context.applicationContext
    private val sensorManager = app.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val batteryManager = app.getSystemService(Context.BATTERY_SERVICE) as BatteryManager

    override fun isAvailable(kind: SensorKind): Boolean = when (kind) {
        SensorKind.LIGHT -> sensorManager.getDefaultSensor(Sensor.TYPE_LIGHT) != null
        SensorKind.ACCELERATION -> sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null
        SensorKind.GYROSCOPE -> sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE) != null
        else -> true // датчики акумулятора є на кожному телефоні
    }

    /** Універсальна обгортка SensorEventListener → Flow<Vec3>. */
    private fun sensorFlow(type: Int): Flow<Vec3> {
        val sensor = sensorManager.getDefaultSensor(type) ?: return emptyFlow()
        return callbackFlow {
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    val v = event.values
                    trySend(Vec3(v[0], v.getOrElse(1) { 0f }, v.getOrElse(2) { 0f }))
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }
            // SENSOR_DELAY_UI (~60 мс) — достатньо для плавного інтерфейсу
            sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
            awaitClose { sensorManager.unregisterListener(listener) }
        }
    }

    override fun accelerometer() = sensorFlow(Sensor.TYPE_ACCELEROMETER)
    override fun gyroscope() = sensorFlow(Sensor.TYPE_GYROSCOPE)
    override fun magnetometer() = sensorFlow(Sensor.TYPE_MAGNETIC_FIELD)
    override fun light() = sensorFlow(Sensor.TYPE_LIGHT).map { it.x }

    /** Опитування акумулятора раз на секунду. */
    override fun battery(): Flow<BatterySnapshot> = flow {
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        while (true) {
            // Передаємо null замість ресівера: система лише повертає останнє
            // «липке» повідомлення, нічого не реєструючи.
            val intent = ContextCompat.registerReceiver(
                app, null, filter, ContextCompat.RECEIVER_NOT_EXPORTED
            )
            if (intent != null) emit(intent.toSnapshot())
            delay(1000)
        }
    }.flowOn(Dispatchers.Default)

    private fun Intent.toSnapshot(): BatterySnapshot {
        val tenthsOfDegree = getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
        val millivolts = getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1)
        val level = getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        val status = getIntExtra(BatteryManager.EXTRA_STATUS, -1)

        // Різні виробники повертають CURRENT_NOW у мкА або мА —
        // приводимо до мА: значення понад 20 000 точно в мікроамперах.
        val rawCurrent = batteryManager
            .getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW).toFloat()
        val currentMa = if (abs(rawCurrent) > 20_000f) rawCurrent / 1000f else rawCurrent

        return BatterySnapshot(
            temperatureC = if (tenthsOfDegree == Int.MIN_VALUE) Float.NaN else tenthsOfDegree / 10f,
            voltageV = if (millivolts <= 0) Float.NaN else millivolts / 1000f,
            currentMa = currentMa,
            levelPercent = if (level < 0 || scale <= 0) Float.NaN else level * 100f / scale,
            isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
        )
    }
}

/**
 * Спільний «гарячий» потік останніх показників усіх сенсорів.
 * Використовується панеллю моніторингу (№17) та інтерактивними
 * сповіщеннями (№18), тому кожен сенсор підписується лише один раз.
 */
object SensorHub {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    private var source: SensorSource? = null

    @Volatile
    private var latestFlow: StateFlow<Map<SensorKind, SensorReading>>? = null

    fun source(context: Context): SensorSource =
        source ?: synchronized(this) {
            source ?: PhoneSensorSource(context).also { source = it }
        }

    /** Для тестів: підміна джерела даних імітацією. */
    fun overrideSource(fake: SensorSource) = synchronized(this) {
        source = fake
        latestFlow = null
    }

    /**
     * Мапа «сенсор → останнє коректне вимірювання».
     * merge об’єднує потоки всіх сенсорів, sample обмежує частоту оновлень
     * (не частіше 2 разів на секунду для кожного), filter відкидає збої,
     * а stateIn робить потік «гарячим» зі стартом WhileSubscribed(5 с).
     */
    fun latest(context: Context): StateFlow<Map<SensorKind, SensorReading>> =
        latestFlow ?: synchronized(this) {
            latestFlow ?: run {
                val src = source(context)
                val perSensor = SensorKind.entries
                    .filter { src.isAvailable(it) }
                    .map { kind ->
                        src.readings(kind)
                            .sample(500)
                            .filter { kind.isValid(it) }
                            .map { SensorReading(kind, it) }
                    }
                merge(*perSensor.toTypedArray())
                    .runningFold(emptyMap<SensorKind, SensorReading>()) { acc, r -> acc + (r.kind to r) }
                    .stateIn(scope, SharingStarted.WhileSubscribed(5_000), emptyMap())
                    .also { latestFlow = it }
            }
        }
}
