package com.example.batterystorage.practice6.resources

/** Звідки отримано завантаження CPU (на Android 8+ /proc/stat зазвичай закритий для застосунків). */
enum class CpuSource(val label: String) {
    PROC_STAT("система (/proc/stat)"),
    CORE_FREQUENCY("оцінка за частотами ядер"),
    APP_PROCESS("лише процес застосунку")
}

enum class ResourceLevel { OK, WARN, CRIT }

enum class NetworkType(val label: String) { WIFI("Wi-Fi"), CELLULAR("Мобільна"), ETHERNET("Ethernet"), OTHER("Інша"), NONE("Немає") }

/** Сукупні лічильники часу CPU з /proc/stat (у «тіках»). */
data class CpuTimes(val total: Long, val idle: Long)

/** Миттєвий знімок усіх ресурсів пристрою. Null — показник недоступний на цьому пристрої. */
data class ResourceSnapshot(
    val timeMs: Long,
    val cpuPercent: Float?,
    val cpuSource: CpuSource,
    val appCpuPercent: Float,
    val cores: Int,
    val memTotal: Long,
    val memAvailable: Long,
    val lowMemory: Boolean,
    val appHeapUsed: Long,
    val appHeapMax: Long,
    val batteryPercent: Float?,
    val charging: Boolean,
    val batteryTempC: Float?,
    val batteryVoltage: Float?,
    val batteryCurrentMa: Float?,
    val batteryHealth: String,
    val network: NetworkType,
    val rxBytesPerSec: Double,
    val txBytesPerSec: Double,
    val storageTotal: Long,
    val storageFree: Long,
    val appFilesBytes: Long,
    /** Скільки мілісекунд зайняв збір знімка — показник «вартості» моніторингу. */
    val sampleCostMs: Long = 0
) {
    val memUsedPercent: Float get() = ResourceMath.percent(memTotal - memAvailable, memTotal)
    val storageUsedPercent: Float get() = ResourceMath.percent(storageTotal - storageFree, storageTotal)
    val heapPercent: Float get() = ResourceMath.percent(appHeapUsed, appHeapMax)
}

/** Ковзні історії для графіків (останні [ResourceMath.HISTORY] точок). */
data class ResourceHistory(
    val cpu: List<Float> = emptyList(),
    val memory: List<Float> = emptyList(),
    val battery: List<Float> = emptyList(),
    val rx: List<Float> = emptyList(),
    val tx: List<Float> = emptyList()
) {
    fun add(s: ResourceSnapshot) = ResourceHistory(
        (cpu + (s.cpuPercent ?: s.appCpuPercent)).takeLast(ResourceMath.HISTORY),
        (memory + s.memUsedPercent).takeLast(ResourceMath.HISTORY),
        (battery + (s.batteryPercent ?: 0f)).takeLast(ResourceMath.HISTORY),
        (rx + (s.rxBytesPerSec / 1024).toFloat()).takeLast(ResourceMath.HISTORY),
        (tx + (s.txBytesPerSec / 1024).toFloat()).takeLast(ResourceMath.HISTORY)
    )
}

/** Чисті обчислення моніторингу (без Android API — покриті юніт-тестами). */
object ResourceMath {
    const val HISTORY = 60

    /**
     * Рядок «cpu  user nice system idle iowait irq softirq steal …» з /proc/stat.
     * idle = idle + iowait, total = сума всіх полів.
     */
    fun parseProcStat(line: String): CpuTimes? {
        val parts = line.trim().split(Regex("\\s+"))
        if (parts.size < 5 || parts[0] != "cpu") return null
        val v = parts.drop(1).mapNotNull { it.toLongOrNull() }
        if (v.size < 4) return null
        val idle = v[3] + (v.getOrNull(4) ?: 0)
        return CpuTimes(v.sum(), idle)
    }

    /** Завантаження між двома зчитуваннями: частка «не-idle» часу, %. */
    fun cpuUsage(prev: CpuTimes, cur: CpuTimes): Float? {
        val dt = cur.total - prev.total
        val di = cur.idle - prev.idle
        if (dt <= 0) return null
        return ((dt - di).toFloat() / dt * 100f).coerceIn(0f, 100f)
    }

    /** CPU процесу: приріст процесорного часу / (приріст реального часу × кількість ядер). */
    fun processCpu(prevCpuMs: Long, curCpuMs: Long, prevWallMs: Long, curWallMs: Long, cores: Int): Float {
        val wall = (curWallMs - prevWallMs).coerceAtLeast(1)
        return ((curCpuMs - prevCpuMs).toFloat() / (wall * cores.coerceAtLeast(1)) * 100f).coerceIn(0f, 100f)
    }

    /** Наближене навантаження за частотами: середнє (поточна − мін)/(макс − мін) по ядрах, %. */
    fun frequencyLoad(cur: List<Long>, min: List<Long>, max: List<Long>): Float? {
        val ratios = cur.indices.mapNotNull { i ->
            val lo = min.getOrNull(i) ?: 0L
            val hi = max.getOrNull(i) ?: return@mapNotNull null
            if (hi <= lo) null else ((cur[i] - lo).toFloat() / (hi - lo)).coerceIn(0f, 1f)
        }
        return if (ratios.isEmpty()) null else ratios.average().toFloat() * 100f
    }

    /** Швидкість за лічильником байтів; скидання лічильника (перезапуск мережі) дає 0, а не від’ємне число. */
    fun rate(prevBytes: Long, curBytes: Long, dtMs: Long): Double =
        if (dtMs <= 0 || curBytes < prevBytes || prevBytes < 0) 0.0 else (curBytes - prevBytes) * 1000.0 / dtMs

    fun percent(part: Long, total: Long): Float = if (total <= 0) 0f else (part.toFloat() / total * 100f).coerceIn(0f, 100f)

    /** Рівень за порогами; для батареї/вільного місця «менше — гірше» ([lowerIsWorse]). */
    fun level(value: Float, warn: Float, crit: Float, lowerIsWorse: Boolean = false): ResourceLevel =
        if (lowerIsWorse) when { value <= crit -> ResourceLevel.CRIT; value <= warn -> ResourceLevel.WARN; else -> ResourceLevel.OK }
        else when { value >= crit -> ResourceLevel.CRIT; value >= warn -> ResourceLevel.WARN; else -> ResourceLevel.OK }

    /**
     * Адаптивний інтервал опитування: при низькому заряді без зарядки
     * моніторинг сам «пригальмовує», щоб не витрачати батарею.
     */
    fun adaptiveInterval(baseMs: Long, batteryPercent: Float?, charging: Boolean): Long = when {
        batteryPercent == null || charging -> baseMs
        batteryPercent < 10f -> maxOf(baseMs, 5_000L)
        batteryPercent < 20f -> maxOf(baseMs, 2_000L)
        else -> baseMs
    }

    fun formatRate(bytesPerSec: Double): String = when {
        bytesPerSec < 1024 -> "${bytesPerSec.toInt()} Б/с"
        bytesPerSec < 1024 * 1024 -> String.format(java.util.Locale.US, "%.1f КБ/с", bytesPerSec / 1024)
        else -> String.format(java.util.Locale.US, "%.2f МБ/с", bytesPerSec / 1024 / 1024)
    }
}
