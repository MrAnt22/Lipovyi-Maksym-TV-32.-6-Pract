package com.example.batterystorage.practice6.logic

import com.example.batterystorage.practice4.data.StationStatus
import com.example.batterystorage.practice6.files.CsvCodec
import com.example.batterystorage.practice6.files.DateFormats
import com.example.batterystorage.practice6.files.EnergyDemoData
import com.example.batterystorage.practice6.files.EnergyRecord
import com.example.batterystorage.practice6.files.JsonCodec
import com.example.batterystorage.practice6.files.Period
import com.example.batterystorage.practice6.files.RecordAnalytics
import com.example.batterystorage.practice6.files.RecordForm
import com.example.batterystorage.practice6.files.RecordFormValidator
import com.example.batterystorage.practice6.files.RecordQuery
import com.example.batterystorage.practice6.files.SortField
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

/**
 * №25 · юніт-тести заняття №22: CSV/JSON-кодеки, фільтрація, агрегація, валідація форми.
 * Тестові дані підібрано так, щоб зачепити «незручні» символи (кома, лапки,
 * перенос рядка, кирилиця), межі періодів і некоректні рядки.
 */
class FilesLogicTest {
    private val utc = TimeZone.getTimeZone("UTC")
    private val now = 1_796_000_000_000L          // фіксований «зараз» — тести не залежать від годинника
    private val hour = 3_600_000L

    private fun rec(id: Long, station: Int = 1, t: Long = now, p: Double = 100.0, e: Double = 50.0, soc: Int = 50,
                    status: StationStatus = StationStatus.CHARGING, type: String = "Літій-іонна", note: String = "") =
        EnergyRecord(id, station, "Станція $station", type, t, p, e, soc, status, 25.5, note)

    // ---------------- CSV ----------------

    @Test fun csv_escape_quotesOnlyWhenNeeded() {
        assertEquals("plain", CsvCodec.escape("plain"))
        assertEquals("\"a,b\"", CsvCodec.escape("a,b"))
        assertEquals("\"он сказав \"\"так\"\"\"", CsvCodec.escape("он сказав \"так\""))
        assertEquals("\"рядок1\nрядок2\"", CsvCodec.escape("рядок1\nрядок2"))
    }

    @Test fun csv_roundTrip_preservesSpecialCharacters() {
        val list = listOf(rec(1, note = "ТО, етап \"2\""), rec(2, note = "два\nрядки"), rec(3, p = -250.5, e = -1000.25).copy(temperatureC = null))
        val back = CsvCodec.decode(CsvCodec.encode(list))
        assertTrue(back.errors.isEmpty())
        assertEquals(list, back.records)
    }

    @Test fun csv_columnsFoundByName_inAnyOrder_withBom() {
        val text = "﻿status,socPercent,energyKwh,powerKw,timestamp,stationName,stationId,id\n" +
            "IDLE,77,0,0,$now,Ірпінь,4,9\n"
        val r = CsvCodec.decode(text)
        assertEquals(1, r.records.size)
        assertEquals(77, r.records[0].socPercent)
        assertEquals(StationStatus.IDLE, r.records[0].status)
    }

    @Test fun csv_badRows_areSkippedWithLineNumbers() {
        val good = CsvCodec.encode(listOf(rec(1)))
        val text = good + "2,1,X,Y,$now,,1,1\n" +                                       // мало полів
            "3,1,X,Y,$now,,abc,1,50,CHARGING,,\n" +                                        // не число
            "4,1,X,Y,$now,,1,1,150,CHARGING,,\n" +                                         // SoC > 100
            "5,1,X,Y,$now,,1,1,50,BROKEN,,\n"                                              // невідомий статус
        val r = CsvCodec.decode(text)
        assertEquals(1, r.records.size)
        assertEquals(listOf("рядок 3", "рядок 4", "рядок 5", "рядок 6"), r.errors.map { it.location })
        assertTrue(r.errors[1].message.contains("powerKw"))
    }

    @Test fun csv_missingRequiredHeader_isSingleError() {
        val r = CsvCodec.decode("id,name\n1,x\n")
        assertTrue(r.records.isEmpty())
        assertTrue(r.errors.single().message.contains("stationId"))
    }

    @Test fun csv_emptyText_givesNothing() {
        val r = CsvCodec.decode("")
        assertTrue(r.records.isEmpty() && r.errors.isEmpty())
    }

    // ---------------- JSON ----------------

    @Test fun json_roundTrip_groupsByStation() {
        val list = listOf(rec(1, 2, now - hour), rec(2, 1, now), rec(3, 2, now))
        val text = JsonCodec.encode(list, now)
        assertTrue(text.contains("\"schemaVersion\": 1"))
        assertTrue(text.indexOf("Станція 1") < text.indexOf("Станція 2"))    // станції відсортовані
        val back = JsonCodec.decode(text)
        assertTrue(back.errors.isEmpty())
        assertEquals(list.sortedBy { it.timestamp }.map { it.id }.toSet(), back.records.map { it.id }.toSet())
        assertEquals(list.first { it.id == 3L }, back.records.first { it.id == 3L })
    }

    @Test fun json_syntaxError_isReportedOnce() {
        val r = JsonCodec.decode("{ \"stations\": [ ")
        assertTrue(r.records.isEmpty())
        assertEquals("файл", r.errors.single().location)
    }

    @Test fun json_invalidReadings_reportPath_andKeepValidOnes() {
        val text = """
            {"schemaVersion": 2, "stations": [
              {"id": 1, "name": "A", "type": "T", "readings": [
                 {"id": 1, "time": "2026-12-01T10:00:00Z", "powerKw": 5, "energyKwh": 1, "socPercent": 40, "status": "IDLE"},
                 {"id": 2, "timestamp": 1, "powerKw": 5, "energyKwh": 1, "socPercent": 140, "status": "IDLE"},
                 {"id": 3, "timestamp": 1, "energyKwh": 1, "socPercent": 40, "status": "IDLE"}
              ]},
              {"name": "без id", "readings": []}
            ]}
        """.trimIndent()
        val r = JsonCodec.decode(text)
        assertEquals(1, r.records.size)
        assertEquals(DateFormats.parseIso("2026-12-01T10:00:00Z"), r.records[0].timestamp)
        val locations = r.errors.map { it.location }
        assertTrue("schemaVersion" in locations)
        assertTrue("stations[0].readings[1]" in locations)
        assertTrue(r.errors.first { it.location == "stations[0].readings[2]" }.message.contains("powerKw"))
        assertTrue("stations[1]" in locations)
    }

    @Test fun json_missingStationsArray() {
        assertEquals("stations", JsonCodec.decode("{\"schemaVersion\":1}").errors.single().location)
    }

    // ---------------- Фільтрація / сортування / агрегація ----------------

    @Test fun analytics_periodBoundaryIsInclusive() {
        val list = listOf(rec(1, t = now - 24 * hour), rec(2, t = now - 24 * hour - 1), rec(3, t = now))
        val r = RecordAnalytics.apply(list, RecordQuery(period = Period.DAY), now)
        assertEquals(setOf(1L, 3L), r.map { it.id }.toSet())
    }

    @Test fun analytics_filtersByTypeAndStatus_andSortsBothWays() {
        val list = listOf(
            rec(1, p = 300.0, type = "A"), rec(2, p = -100.0, type = "B", status = StationStatus.DISCHARGING), rec(3, p = 200.0, type = "A")
        )
        val q = RecordQuery(types = setOf("A"), sort = SortField.POWER, ascending = true)
        assertEquals(listOf(3L, 1L), RecordAnalytics.apply(list, q, now).map { it.id })
        assertEquals(listOf(1L, 3L), RecordAnalytics.apply(list, q.copy(ascending = false), now).map { it.id })
        assertEquals(listOf(2L), RecordAnalytics.apply(list, RecordQuery(statuses = setOf(StationStatus.DISCHARGING)), now).map { it.id })
    }

    @Test fun analytics_byDay_splitsChargeAndDischarge() {
        val day = RecordAnalytics.dayStart(now, utc)
        val list = listOf(rec(1, t = day + hour, e = 100.0), rec(2, t = day + 2 * hour, e = -40.0), rec(3, t = day - hour, e = 10.0))
        val days = RecordAnalytics.byDay(list, utc)
        assertEquals(2, days.size)
        assertEquals(100.0, days.last().chargedKwh, 1e-9)
        assertEquals(40.0, days.last().dischargedKwh, 1e-9)
    }

    @Test fun analytics_byStation_roundTripAndNextId() {
        val list = listOf(rec(1, e = 100.0, soc = 40), rec(2, e = -80.0, soc = 60, t = now + 1))
        val s = RecordAnalytics.byStation(list).single()
        assertEquals(80.0, s.roundTripPercent!!, 1e-9)
        assertEquals(60, s.lastSoc)
        assertEquals(3L, RecordAnalytics.nextId(list))
        assertEquals(1L, RecordAnalytics.nextId(emptyList()))
    }

    @Test fun demoData_isDeterministic_andWithinLimits() {
        val a = EnergyDemoData.generate(now, days = 5)
        assertEquals(a, EnergyDemoData.generate(now, days = 5))
        assertTrue(a.all { it.socPercent in 0..100 && it.timestamp <= now })
        assertEquals(8, a.map { it.stationId }.distinct().size)
    }

    // ---------------- Форма ----------------

    @Test fun form_valid_producesRecordWithAutoStatus() {
        val r = RecordFormValidator.validate(RecordForm(stationId = 2, powerKw = "-1500,5", energyKwh = "-3000", socPercent = "45"), 7, now, utc)
        r as RecordFormValidator.Result.Ok
        assertEquals(StationStatus.DISCHARGING, r.record.status)
        assertEquals(-1500.5, r.record.powerKw, 1e-9)
        assertEquals(now, r.record.timestamp)          // порожня дата — «зараз»
        assertEquals(7L, r.record.id)
    }

    @Test fun form_invalid_reportsEveryField() {
        val r = RecordFormValidator.validate(
            RecordForm(stationId = 99, dateTime = "31.02.2026 10:00", powerKw = "abc", energyKwh = "", socPercent = "101", temperatureC = "200"),
            1, now, utc
        ) as RecordFormValidator.Result.Invalid
        assertEquals(setOf("station", "dateTime", "powerKw", "energyKwh", "socPercent", "temperatureC"), r.errors.keys)
    }

    @Test fun form_futureDate_signMismatch_andOverLimit() {
        val future = DateFormats.human(now + 48 * hour, utc)
        val r = RecordFormValidator.validate(
            RecordForm(stationId = 4, dateTime = future, powerKw = "5000", energyKwh = "-10", socPercent = "50"), 1, now, utc
        ) as RecordFormValidator.Result.Invalid
        assertTrue(r.errors.getValue("dateTime").contains("майбутньому"))
        assertTrue(r.errors.getValue("powerKw").contains("номінал"))     // станція 4: 1200 кВт × 1.2
        assertTrue(r.errors.containsKey("energyKwh"))
    }
}
