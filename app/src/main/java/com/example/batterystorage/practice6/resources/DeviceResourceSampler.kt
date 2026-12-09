package com.example.batterystorage.practice6.resources

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.TrafficStats
import android.os.BatteryManager
import android.os.Process
import android.os.StatFs
import android.os.SystemClock
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.io.File
import kotlin.math.abs

/** Джерело знімків ресурсів; у тестах підміняється фейком. */
fun interface ResourceSampler {
    suspend fun sample(): ResourceSnapshot
}

/**
 * Збір показників пристрою. Кожна група (CPU, пам’ять, батарея, мережа,
 * сховище) читається в ОКРЕМІЙ корутині на пулі потоків [io] (async),
 * тож повільне джерело (наприклад, обхід файлів) не затримує решту —
 * це і є багатопоточна обробка в моніторингу.
 *
 * Сукупні лічильники (CPU-тики, байти мережі) потребують попереднього
 * значення, тому сэмплер зберігає його між викликами.
 */
class DeviceResourceSampler(
    context: Context,
    private val io: CoroutineDispatcher = Dispatchers.IO
) : ResourceSampler {
    private val app = context.applicationContext
    private val am = app.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    private val bm = app.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
    private val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val cores = Runtime.getRuntime().availableProcessors()

    @Volatile private var prevCpu: CpuTimes? = null
    @Volatile private var procStatReadable = true
    @Volatile private var prevProcCpuMs = Process.getElapsedCpuTime()
    @Volatile private var prevWallMs = SystemClock.elapsedRealtime()
    @Volatile private var prevRx = TrafficStats.getTotalRxBytes()
    @Volatile private var prevTx = TrafficStats.getTotalTxBytes()
    @Volatile private var prevNetMs = SystemClock.elapsedRealtime()
    @Volatile private var filesBytes = 0L
    private var samples = 0

    override suspend fun sample(): ResourceSnapshot = coroutineScope {
        val t0 = SystemClock.elapsedRealtime()
        val cpu = async(io) { readCpu() }
        val mem = async(io) { readMemory() }
        val bat = async(io) { readBattery() }
        val net = async(io) { readNetwork() }
        val sto = async(io) { readStorage() }
        val (cpuPct, src, appCpu) = cpu.await()
        val m = mem.await(); val b = bat.await(); val n = net.await(); val s = sto.await()
        ResourceSnapshot(
            System.currentTimeMillis(), cpuPct, src, appCpu, cores,
            m.total, m.avail, m.low, m.heapUsed, m.heapMax,
            b.percent, b.charging, b.temp, b.voltage, b.current, b.health,
            n.type, n.rx, n.tx, s.first, s.second, filesBytes,
            SystemClock.elapsedRealtime() - t0
        )
    }

    // ---------------- CPU ----------------
    private fun readCpu(): Triple<Float?, CpuSource, Float> {
        val now = SystemClock.elapsedRealtime()
        val procMs = Process.getElapsedCpuTime()
        val appCpu = ResourceMath.processCpu(prevProcCpuMs, procMs, prevWallMs, now, cores)
        prevProcCpuMs = procMs; prevWallMs = now

        if (procStatReadable) {
            // Android 8+ зазвичай забороняє читати /proc/stat (SELinux) — тоді перемикаємося на інші методи
            val times = runCatching { File("/proc/stat").bufferedReader().use { it.readLine() } }.getOrNull()?.let(ResourceMath::parseProcStat)
            if (times != null) {
                val usage = prevCpu?.let { ResourceMath.cpuUsage(it, times) }
                prevCpu = times
                return Triple(usage, CpuSource.PROC_STAT, appCpu)
            }
            procStatReadable = false
        }
        val freq = runCatching {
            val cur = (0 until cores).map { readLong("/sys/devices/system/cpu/cpu$it/cpufreq/scaling_cur_freq") ?: 0L }
            val min = (0 until cores).map { readLong("/sys/devices/system/cpu/cpu$it/cpufreq/cpuinfo_min_freq") ?: 0L }
            val max = (0 until cores).map { readLong("/sys/devices/system/cpu/cpu$it/cpufreq/cpuinfo_max_freq") ?: 0L }
            ResourceMath.frequencyLoad(cur, min, max)
        }.getOrNull()
        return if (freq != null) Triple(freq, CpuSource.CORE_FREQUENCY, appCpu) else Triple(null, CpuSource.APP_PROCESS, appCpu)
    }

    private fun readLong(path: String): Long? = runCatching { File(path).readText().trim().toLong() }.getOrNull()

    // ---------------- Пам’ять ----------------
    private class Mem(val total: Long, val avail: Long, val low: Boolean, val heapUsed: Long, val heapMax: Long)

    private fun readMemory(): Mem {
        val info = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        val rt = Runtime.getRuntime()
        return Mem(info.totalMem, info.availMem, info.lowMemory, rt.totalMemory() - rt.freeMemory(), rt.maxMemory())
    }

    // ---------------- Батарея ----------------
    private class Bat(val percent: Float?, val charging: Boolean, val temp: Float?, val voltage: Float?, val current: Float?, val health: String)

    private fun readBattery(): Bat {
        val i: Intent? = ContextCompat.registerReceiver(app, null, IntentFilter(Intent.ACTION_BATTERY_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
        val level = i?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = i?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val status = i?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val temp = i?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE
        val mv = i?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1) ?: -1
        val raw = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        val current = when (raw) { Int.MIN_VALUE, 0 -> null; else -> if (abs(raw) > 20_000) raw / 1000f else raw.toFloat() }
        val health = when (i?.getIntExtra(BatteryManager.EXTRA_HEALTH, -1)) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "Добрий"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Перегрів"
            BatteryManager.BATTERY_HEALTH_COLD -> "Переохолодження"
            BatteryManager.BATTERY_HEALTH_DEAD -> "Зношений"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Перенапруга"
            else -> "Невідомо"
        }
        return Bat(
            if (level < 0 || scale <= 0) null else level * 100f / scale,
            status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL,
            if (temp == Int.MIN_VALUE) null else temp / 10f,
            if (mv <= 0) null else mv / 1000f,
            current, health
        )
    }

    // ---------------- Мережа ----------------
    private class Net(val type: NetworkType, val rx: Double, val tx: Double)

    private fun readNetwork(): Net {
        val caps = runCatching { cm.getNetworkCapabilities(cm.activeNetwork) }.getOrNull()
        val type = when {
            caps == null -> NetworkType.NONE
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkType.WIFI
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkType.CELLULAR
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkType.ETHERNET
            else -> NetworkType.OTHER
        }
        val now = SystemClock.elapsedRealtime()
        val rx = TrafficStats.getTotalRxBytes()
        val tx = TrafficStats.getTotalTxBytes()
        val dt = now - prevNetMs
        val result = Net(type, ResourceMath.rate(prevRx, rx, dt), ResourceMath.rate(prevTx, tx, dt))
        prevRx = rx; prevTx = tx; prevNetMs = now
        return result
    }

    // ---------------- Сховище ----------------
    private fun readStorage(): Pair<Long, Long> {
        val st = StatFs(app.filesDir.path)
        // Обхід файлів застосунку — найдорожча операція, тому раз на 10 знімків
        if (samples++ % 10 == 0) filesBytes = app.filesDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        return st.totalBytes to st.availableBytes
    }
}
