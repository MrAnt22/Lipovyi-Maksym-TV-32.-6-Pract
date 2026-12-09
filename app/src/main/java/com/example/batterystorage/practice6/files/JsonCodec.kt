package com.example.batterystorage.practice6.files

import androidx.annotation.Keep
import com.example.batterystorage.practice4.data.StationStatus
import com.google.gson.GsonBuilder
import com.google.gson.JsonParseException
import com.google.gson.annotations.SerializedName

/*
 * Структура JSON-файлу (вкладена: система → станції → показники):
 * {
 *   "schemaVersion": 1,
 *   "system": "Battery Storage",
 *   "exportedAt": "2026-12-08T16:00:00Z",
 *   "stations": [
 *     { "id": 1, "name": "…", "type": "Літій-іонна",
 *       "readings": [ { "id": 1, "time": "…Z", "timestamp": 1796…, "powerKw": 2750.0,
 *                       "energyKwh": 16500.0, "socPercent": 81, "status": "CHARGING",
 *                       "temperatureC": 27.1, "note": "" } ] }
 *   ]
 * }
 * DTO-класи мають nullable-поля: Gson не перевіряє обов’язковість, тому
 * відсутні поля ми виявляємо самі й повідомляємо шлях до помилкового елемента.
 * @Keep і @SerializedName захищають імена полів від перейменування R8 у release-збірці.
 */
@Keep
data class EnergyFileDto(
    @SerializedName("schemaVersion") val schemaVersion: Int? = null,
    @SerializedName("system") val system: String? = null,
    @SerializedName("exportedAt") val exportedAt: String? = null,
    @SerializedName("stations") val stations: List<StationDto>? = null
)

@Keep
data class StationDto(
    @SerializedName("id") val id: Int? = null,
    @SerializedName("name") val name: String? = null,
    @SerializedName("type") val type: String? = null,
    @SerializedName("readings") val readings: List<ReadingDto>? = null
)

@Keep
data class ReadingDto(
    @SerializedName("id") val id: Long? = null,
    @SerializedName("time") val time: String? = null,
    @SerializedName("timestamp") val timestamp: Long? = null,
    @SerializedName("powerKw") val powerKw: Double? = null,
    @SerializedName("energyKwh") val energyKwh: Double? = null,
    @SerializedName("socPercent") val socPercent: Int? = null,
    @SerializedName("status") val status: String? = null,
    @SerializedName("temperatureC") val temperatureC: Double? = null,
    @SerializedName("note") val note: String? = null
)

/** Серіалізація / десеріалізація журналу показників у JSON (бібліотека Gson). */
object JsonCodec {
    const val SCHEMA_VERSION = 1
    private val gson = GsonBuilder().setPrettyPrinting().disableHtmlEscaping().serializeNulls().create()

    /** Модель → DTO: записи групуються за станціями і сортуються за часом. */
    fun encode(records: List<EnergyRecord>, now: Long = System.currentTimeMillis()): String {
        val stations = records.groupBy { it.stationId }.toSortedMap().map { (id, list) ->
            val first = list.first()
            StationDto(id, first.stationName, first.stationType, list.sortedBy { it.timestamp }.map { r ->
                ReadingDto(
                    r.id, DateFormats.iso(r.timestamp), r.timestamp, r.powerKw, r.energyKwh,
                    r.socPercent, r.status.name, r.temperatureC, r.note
                )
            })
        }
        return gson.toJson(EnergyFileDto(SCHEMA_VERSION, "Battery Storage", DateFormats.iso(now), stations))
    }

    /** DTO → модель з перевіркою кожного показника. Синтаксично зламаний JSON дає одну загальну помилку. */
    fun decode(text: String): ParseResult {
        if (text.isBlank()) return ParseResult(emptyList(), emptyList())
        val root = try {
            gson.fromJson(text, EnergyFileDto::class.java)
        } catch (e: JsonParseException) {
            return ParseResult(emptyList(), listOf(ParseError("файл", "некоректний JSON: ${e.cause?.message ?: e.message}")))
        } catch (e: IllegalStateException) {
            return ParseResult(emptyList(), listOf(ParseError("файл", "некоректна структура JSON: ${e.message}")))
        } ?: return ParseResult(emptyList(), emptyList())

        val errors = ArrayList<ParseError>()
        if (root.schemaVersion != null && root.schemaVersion > SCHEMA_VERSION) {
            errors += ParseError("schemaVersion", "версія ${root.schemaVersion} новіша за підтримувану $SCHEMA_VERSION — читаємо відомі поля")
        }
        val stations = root.stations ?: return ParseResult(emptyList(), errors + ParseError("stations", "відсутній масив станцій"))
        val records = ArrayList<EnergyRecord>()
        stations.forEachIndexed { si, st ->
            val sp = "stations[$si]"
            if (st.id == null || st.name.isNullOrBlank()) {
                errors += ParseError(sp, "станція без id або назви — пропущено"); return@forEachIndexed
            }
            st.readings.orEmpty().forEachIndexed { ri, r ->
                val p = "$sp.readings[$ri]"
                try {
                    val ts = r.timestamp ?: r.time?.let(DateFormats::parseIso) ?: error("немає часу (timestamp/time)")
                    val soc = r.socPercent ?: error("немає socPercent")
                    require(soc in 0..100) { "SoC поза межами 0…100: $soc" }
                    val status = r.status?.let { s -> StationStatus.entries.firstOrNull { it.name == s } }
                        ?: error("невідомий статус «${r.status}»")
                    records += EnergyRecord(
                        id = r.id ?: error("немає id"), stationId = st.id, stationName = st.name, stationType = st.type.orEmpty(),
                        timestamp = ts, powerKw = r.powerKw ?: error("немає powerKw"),
                        energyKwh = r.energyKwh ?: error("немає energyKwh"), socPercent = soc, status = status,
                        temperatureC = r.temperatureC, note = r.note.orEmpty()
                    )
                } catch (e: IllegalStateException) {
                    errors += ParseError(p, e.message ?: "некоректний показник")
                } catch (e: IllegalArgumentException) {
                    errors += ParseError(p, e.message ?: "некоректний показник")
                }
            }
        }
        return ParseResult(records.sortedBy { it.timestamp }, errors)
    }
}
