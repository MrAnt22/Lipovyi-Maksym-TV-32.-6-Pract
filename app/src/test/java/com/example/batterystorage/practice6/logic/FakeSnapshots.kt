package com.example.batterystorage.practice6.logic

import com.example.batterystorage.practice5.sensors.BatterySnapshot
import com.example.batterystorage.practice5.sensors.SensorKind
import com.example.batterystorage.practice5.sensors.SensorSource
import com.example.batterystorage.practice5.sensors.Vec3
import com.example.batterystorage.practice6.resources.CpuSource
import com.example.batterystorage.practice6.resources.NetworkType
import com.example.batterystorage.practice6.resources.ResourceSnapshot
import com.example.batterystorage.practice6.resources.UiSettings
import com.example.batterystorage.practice6.resources.UiSettingsStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update

/**
 * Тестові дублери (mocked data) для ізоляції компонентів:
 * знімки ресурсів із заданими значеннями, налаштування в пам’яті
 * та джерело сенсорів, якому можна «підкидати» показники.
 */
object FakeSnapshots {
    fun snapshot(
        cpu: Float? = 35f, mem: Float = 62f, battery: Float? = 78f, charging: Boolean = false,
        network: NetworkType = NetworkType.WIFI, rx: Double = 12_000.0, t: Long = 1_796_000_000_000L
    ): ResourceSnapshot {
        val total = 8L * 1024 * 1024 * 1024
        return ResourceSnapshot(
            timeMs = t, cpuPercent = cpu, cpuSource = if (cpu == null) CpuSource.APP_PROCESS else CpuSource.CORE_FREQUENCY,
            appCpuPercent = 4.2f, cores = 8, memTotal = total, memAvailable = (total * (1 - mem / 100)).toLong(), lowMemory = false,
            appHeapUsed = 48L * 1024 * 1024, appHeapMax = 256L * 1024 * 1024, batteryPercent = battery, charging = charging,
            batteryTempC = 31.4f, batteryVoltage = 4.12f, batteryCurrentMa = -420f, batteryHealth = "Добрий",
            network = network, rxBytesPerSec = rx, txBytesPerSec = rx / 4,
            storageTotal = 128L * 1024 * 1024 * 1024, storageFree = 41L * 1024 * 1024 * 1024, appFilesBytes = 3_400_000, sampleCostMs = 6
        )
    }
}

class InMemoryUiSettings(initial: UiSettings = UiSettings()) : UiSettingsStore {
    val state = MutableStateFlow(initial)
    override val settings: Flow<UiSettings> = state
    override suspend fun update(transform: (UiSettings) -> UiSettings) = state.update(transform)
}

/**
 * Сенсори-імітація: тест змінює [accel]/[gyro], а потоки, як справжній
 * SensorManager, безперервно віддають поточне значення кожні 20 мс.
 */
class FakeSensorSource(private val available: Boolean = true) : SensorSource {
    val accel = MutableStateFlow(Vec3(0f, 0f, 9.81f))
    val gyro = MutableStateFlow(Vec3())
    private fun ticking(src: MutableStateFlow<Vec3>): Flow<Vec3> = flow { while (true) { emit(src.value); delay(20) } }
    override fun isAvailable(kind: SensorKind) = available
    override fun battery(): Flow<BatterySnapshot> = emptyFlow()
    override fun accelerometer(): Flow<Vec3> = ticking(accel)
    override fun gyroscope(): Flow<Vec3> = ticking(gyro)
    override fun magnetometer(): Flow<Vec3> = emptyFlow()
    override fun light(): Flow<Float> = emptyFlow()
}
