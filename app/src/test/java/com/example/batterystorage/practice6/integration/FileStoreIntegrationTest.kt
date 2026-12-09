package com.example.batterystorage.practice6.integration

import com.example.batterystorage.practice6.files.EnergyDemoData
import com.example.batterystorage.practice6.files.EnergyFileStore
import com.example.batterystorage.practice6.files.FileFormat
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** №25 · інтеграційні тести файлового сховища: реальні файли в тимчасовій теці. */
class FileStoreIntegrationTest {
    @get:Rule val tmp = TemporaryFolder()
    private val now = 1_796_000_000_000L

    @Test fun missingFile_isEmptyResult_notError() = runBlocking {
        val r = EnergyFileStore(tmp.root).load(FileFormat.CSV)
        assertFalse(r.exists)
        assertTrue(r.records.isEmpty() && r.errors.isEmpty() && r.ioError == null)
    }

    @Test fun bothFormats_roundTrip_largeDataset() = runBlocking {
        val store = EnergyFileStore(tmp.root)
        val data = EnergyDemoData.generate(now, days = 30)        // ~960 записів
        FileFormat.entries.forEach { f ->
            store.save(f, data)
            val back = store.load(f)
            assertEquals(f.name, data.size, back.records.size)
            assertTrue(back.errors.isEmpty())
            assertEquals(data.sortedBy { it.id }, back.records.sortedBy { it.id })
            assertTrue(back.sizeBytes > 10_000)
        }
        // атомарний запис не лишає тимчасових файлів
        assertTrue(tmp.root.listFiles()!!.none { it.name.endsWith(".tmp") })
    }

    @Test fun concurrentAppends_areNotLost() = runBlocking {
        val store = EnergyFileStore(tmp.root)
        val base = EnergyDemoData.generate(now, days = 1).take(20)
        // 20 паралельних додавань: Mutex у сховищі серіалізує читання-запис
        base.map { r -> async { store.append(FileFormat.JSON, r) } }.awaitAll()
        assertEquals(20, store.load(FileFormat.JSON).records.size)
    }

    @Test fun deleteAndClear() = runBlocking {
        val store = EnergyFileStore(tmp.root)
        val data = EnergyDemoData.generate(now, days = 1)
        store.save(FileFormat.CSV, data)
        val r = store.delete(FileFormat.CSV, data.first().id)
        assertEquals(data.size - 1, r.records.size)
        store.clear(FileFormat.CSV)
        assertFalse(store.file(FileFormat.CSV).exists())
        assertEquals("", store.rawText(FileFormat.CSV))
    }

    @Test fun corruptedJson_givesSingleError_andRecoversAfterSave() = runBlocking {
        val store = EnergyFileStore(tmp.root)
        store.save(FileFormat.JSON, EnergyDemoData.generate(now, days = 1))
        store.corrupt(FileFormat.JSON)
        val broken = store.load(FileFormat.JSON)
        assertTrue(broken.records.isEmpty())
        assertEquals(1, broken.errors.size)
        store.save(FileFormat.JSON, emptyList())
        assertTrue(store.load(FileFormat.JSON).errors.isEmpty())
    }
}
