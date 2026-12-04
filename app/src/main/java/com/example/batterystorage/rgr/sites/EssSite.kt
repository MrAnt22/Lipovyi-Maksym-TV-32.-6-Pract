package com.example.batterystorage.rgr.sites

import com.example.batterystorage.practice4.data.BatteryStation
import com.example.batterystorage.practice4.data.StationRepository
import com.example.batterystorage.practice4.data.StationStatus
import com.example.batterystorage.rgr.domain.ControlSettings
import com.example.batterystorage.rgr.domain.EssSimulator
import com.example.batterystorage.rgr.domain.StorageUnit
import kotlin.math.roundToInt

/**
 * Об'єкт (майданчик) із системою накопичення енергії.
 * Каталог об'єктів побудовано на даних станцій із практичної роботи № 4: назви,
 * координати, технологія, номінальна потужність і стан.
 */
data class EssSite(
    val id: Int,
    val name: String,
    val technology: String,
    val description: String,
    val latitude: Double,
    val longitude: Double,
    val ratedPowerKw: Int,
    val initialSoc: Double,
    val status: StationStatus,
    val lastUpdateMillis: Long,
    val primary: Boolean = false
) {
    /**
     * Моніторинг доступний для літій-іонних СНЕ: модель BatteryPhysics описує комірки LFP.
     * Для інших технологій (проточна, свинцево-кислотна, суперконденсатор) показуються лише паспортні дані.
     */
    val monitored: Boolean get() = technology == TECH_LI_ION

    /** Масштаб відносно базової СНЕ підприємства: 400 кВт, 4 × 215 кВт·год. */
    val scale: Double get() = ratedPowerKw / BASE_POWER_KW

    val energyKwh: Double get() = EssSimulator.DEFAULT_UNITS.sumOf { it.nominalCapacityKwh } * scale

    /**
     * Чотири стійки базової СНЕ, масштабовані за потужністю об'єкта: ємність, струм і
     * теплоємність ростуть у k разів, опір зменшується в k разів (паралельні гілки комірок),
     * тож C-rate, напруги і нагрів лишаються фізично узгодженими.
     */
    fun units(): List<StorageUnit> = EssSimulator.DEFAULT_UNITS.map { u ->
        u.copy(
            nominalCapacityKwh = u.nominalCapacityKwh * scale,
            capacityAh = u.capacityAh * scale,
            maxPowerKw = u.maxPowerKw * scale,
            internalResistanceOhm = u.internalResistanceOhm / scale,
            heatCapacityJPerK = u.heatCapacityJPerK * scale,
            enabled = status != StationStatus.MAINTENANCE
        )
    }

    /** Початкові налаштування керування з урахуванням потужності перетворювача об'єкта. */
    fun baseSettings(): ControlSettings {
        fun r(v: Double) = ((v * scale) / 10.0).roundToInt() * 10.0
        return ControlSettings(
            manualPowerKw = r(150.0), peakThresholdKw = r(320.0),
            maxChargeKw = r(400.0), maxDischargeKw = r(400.0)
        )
    }

    /** Перетворення на модель практичної № 4 — для повторного використання мапи і картки станції. */
    fun toStation(currentSoc: Double? = null) = BatteryStation(
        id, name, technology, description, latitude, longitude, ratedPowerKw,
        (currentSoc ?: initialSoc).roundToInt(), status, lastUpdateMillis
    )

    companion object {
        const val TECH_LI_ION = "Літій-іонна"
        const val BASE_POWER_KW = 400.0
        const val PRIMARY_ID = 100
    }
}

/** Каталог об'єктів продукту: основна СНЕ підприємства + станції з практичної роботи № 4. */
object SiteCatalog {

    val primary = EssSite(
        id = EssSite.PRIMARY_ID,
        name = "СНЕ підприємства (Київ)",
        technology = EssSite.TECH_LI_ION,
        description = "Накопичувач 860 кВт·год / 400 кВт для зрізання піків споживання власного виробництва.",
        latitude = 50.4485, longitude = 30.4562,
        ratedPowerKw = 400, initialSoc = 55.0,
        status = StationStatus.IDLE, lastUpdateMillis = System.currentTimeMillis(),
        primary = true
    )

    private val fromPractice4: List<EssSite> by lazy {
        (1..8).mapNotNull { StationRepository.byId(it) }.map { st ->
            EssSite(
                id = st.id, name = st.name, technology = st.type, description = st.description,
                latitude = st.latitude, longitude = st.longitude, ratedPowerKw = st.powerKw,
                initialSoc = st.chargePercent.toDouble().coerceIn(15.0, 90.0),
                status = st.status, lastUpdateMillis = st.lastUpdateMillis
            )
        }
    }

    fun all(): List<EssSite> = listOf(primary) + fromPractice4

    fun byId(id: Int): EssSite? = all().firstOrNull { it.id == id }
}
