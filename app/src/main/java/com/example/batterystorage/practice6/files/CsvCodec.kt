package com.example.batterystorage.practice6.files

import com.example.batterystorage.practice4.data.StationStatus
import java.util.Locale

/**
 * Запис і читання CSV за RFC 4180:
 * - роздільник — кома, рядки закінчуються \n;
 * - поле, що містить кому, лапки або перенос рядка, береться в лапки,
 *   а лапки всередині подвоюються ("" → ");
 * - перший рядок — заголовок; колонки шукаються за назвою, тож порядок
 *   колонок у файлі може бути довільним.
 *
 * Читання «толерантне»: некоректний рядок не зупиняє розбір, а
 * потрапляє в список помилок із номером рядка.
 */
object CsvCodec {
    val HEADER = listOf(
        "id", "stationId", "stationName", "stationType", "timestamp", "datetime",
        "powerKw", "energyKwh", "socPercent", "status", "temperatureC", "note"
    )
    private val REQUIRED = listOf("id", "stationId", "stationName", "timestamp", "powerKw", "energyKwh", "socPercent", "status")

    fun escape(field: String): String =
        if (field.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + field.replace("\"", "\"\"") + "\""
        else field

    private fun num(v: Double) = String.format(Locale.US, "%.2f", v).trimEnd('0').trimEnd('.')

    fun encodeRow(r: EnergyRecord): String = listOf(
        r.id.toString(), r.stationId.toString(), r.stationName, r.stationType, r.timestamp.toString(),
        DateFormats.iso(r.timestamp), num(r.powerKw), num(r.energyKwh), r.socPercent.toString(), r.status.name,
        r.temperatureC?.let(::num) ?: "", r.note
    ).joinToString(",") { escape(it) }

    fun encode(records: List<EnergyRecord>): String = buildString {
        append(HEADER.joinToString(",")).append('\n')
        records.forEach { append(encodeRow(it)).append('\n') }
    }

    /**
     * Токенізатор: розбиває текст на записи з полями, враховуючи лапки
     * (поле в лапках може містити кому й перенос рядка). Повертає пари
     * «номер рядка, з якого почався запис → поля».
     */
    fun tokenize(text: String): List<Pair<Int, List<String>>> {
        val rows = ArrayList<Pair<Int, List<String>>>()
        var fields = ArrayList<String>()
        val sb = StringBuilder()
        var inQuotes = false
        var line = 1
        var rowStart = 1
        var i = 0
        var rowHasContent = false
        fun endField() { fields.add(sb.toString()); sb.setLength(0) }
        fun endRow() {
            endField()
            if (rowHasContent || fields.any { it.isNotEmpty() }) rows.add(rowStart to fields)
            fields = ArrayList(); rowHasContent = false; rowStart = line
        }
        val src = text.removePrefix("﻿")            // BOM, який додає Excel
        while (i < src.length) {
            val c = src[i]
            if (inQuotes) {
                when {
                    c == '"' && i + 1 < src.length && src[i + 1] == '"' -> { sb.append('"'); i++ }
                    c == '"' -> inQuotes = false
                    else -> { if (c == '\n') line++; sb.append(c) }
                }
            } else when (c) {
                '"' -> { inQuotes = true; rowHasContent = true }
                ',' -> { endField(); rowHasContent = true }
                '\r' -> Unit
                '\n' -> { line++; endRow() }
                else -> { sb.append(c); rowHasContent = true }
            }
            i++
        }
        if (sb.isNotEmpty() || fields.isNotEmpty() || rowHasContent) endRow()
        return rows
    }

    fun decode(text: String): ParseResult {
        val rows = tokenize(text)
        if (rows.isEmpty()) return ParseResult(emptyList(), emptyList())
        val header = rows.first().second.map { it.trim() }
        val missing = REQUIRED.filter { it !in header }
        if (missing.isNotEmpty()) {
            return ParseResult(emptyList(), listOf(ParseError("рядок 1", "у заголовку немає колонок: ${missing.joinToString()}")))
        }
        val idx = header.withIndex().associate { it.value to it.index }
        val records = ArrayList<EnergyRecord>()
        val errors = ArrayList<ParseError>()
        rows.drop(1).forEach { (line, f) ->
            val loc = "рядок $line"
            if (f.size != header.size) {
                errors += ParseError(loc, "очікувалось ${header.size} полів, отримано ${f.size}")
                return@forEach
            }
            fun get(name: String) = idx[name]?.let { f[it].trim() } ?: ""
            runCatching { parseRecord(::get) }
                .onSuccess { records += it }
                .onFailure { errors += ParseError(loc, it.message ?: "некоректний рядок") }
        }
        return ParseResult(records, errors)
    }

    /** Перетворення текстових полів на модель з перевіркою кожного значення. */
    internal fun parseRecord(get: (String) -> String): EnergyRecord {
        fun long(name: String) = get(name).toLongOrNull() ?: error("поле «$name» не є цілим числом: «${get(name)}»")
        fun dbl(name: String) = get(name).replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }
            ?: error("поле «$name» не є числом: «${get(name)}»")
        val soc = long("socPercent").toInt()
        require(soc in 0..100) { "SoC поза межами 0…100: $soc" }
        val status = runCatching { StationStatus.valueOf(get("status")) }.getOrNull()
            ?: error("невідомий статус «${get("status")}»")
        val name = get("stationName")
        require(name.isNotBlank()) { "порожня назва станції" }
        val temp = get("temperatureC").takeIf { it.isNotEmpty() }?.let { dbl("temperatureC") }
        return EnergyRecord(
            id = long("id"), stationId = long("stationId").toInt(), stationName = name,
            stationType = get("stationType"), timestamp = long("timestamp"),
            powerKw = dbl("powerKw"), energyKwh = dbl("energyKwh"), socPercent = soc,
            status = status, temperatureC = temp, note = get("note")
        )
    }
}
