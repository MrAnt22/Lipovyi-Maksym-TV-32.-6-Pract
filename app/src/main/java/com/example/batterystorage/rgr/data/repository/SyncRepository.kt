package com.example.batterystorage.rgr.data.repository

import com.example.batterystorage.network.NetworkErrorHandler
import com.example.batterystorage.rgr.data.local.TelemetryDao
import com.example.batterystorage.rgr.data.remote.EssApiService
import com.example.batterystorage.rgr.data.remote.TelemetryBatchDto
import com.example.batterystorage.rgr.data.remote.TelemetryPointDto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import retrofit2.HttpException
import java.io.IOException

/** Результат сеансу синхронізації. */
sealed interface SyncResult {
    data object NothingToSync : SyncResult
    data class Success(val uploaded: Int, val batches: Int) : SyncResult
    data class Failure(val message: String, val uploaded: Int, val attempts: Int) : SyncResult
}

interface SyncRepository {
    suspend fun syncPending(): SyncResult
}

/**
 * Вивантаження ще не синхронізованої телеметрії на сервер пакетами.
 *
 * Алгоритм: беремо до [batchSize] записів із synced = 0, надсилаємо POST,
 * після відповіді 2xx позначаємо їх synced = 1. Тимчасові помилки (IOException,
 * HTTP 429 і 5xx) повторюються до [maxAttempts] разів з експоненційною затримкою
 * baseDelay·2ⁿ; постійні (4xx) — одразу завершують сеанс. Позначка synced ставиться
 * лише після успіху, тож дані не втрачаються, а повторне надсилання безпечне.
 */
class TelemetrySyncRepository(
    private val api: EssApiService,
    private val telemetryDao: TelemetryDao,
    private val siteId: String = "ESS-KYIV-01",
    private val batchSize: Int = 240,
    private val maxBatches: Int = 10,
    private val maxAttempts: Int = 3,
    private val baseDelayMs: Long = 1_000,
    private val now: () -> Long = System::currentTimeMillis
) : SyncRepository {

    override suspend fun syncPending(): SyncResult {
        var uploaded = 0
        var batches = 0
        while (batches < maxBatches) {
            val rows = telemetryDao.getUnsynced(batchSize)
            if (rows.isEmpty()) break
            val batch = TelemetryBatchDto(
                siteId = siteId,
                sentAt = now(),
                points = rows.map { TelemetryPointDto(it.unitId, it.timestamp, it.soc, it.voltage, it.current, it.powerKw, it.temperature) }
            )
            var attempt = 0
            while (true) {
                attempt++
                try {
                    api.uploadTelemetry(batch)
                    telemetryDao.markSynced(rows.map { it.id })
                    uploaded += rows.size
                    batches++
                    break
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (!isTransient(e) || attempt >= maxAttempts) {
                        return SyncResult.Failure(NetworkErrorHandler.getErrorMessage(e), uploaded, attempt)
                    }
                    delay(baseDelayMs shl (attempt - 1))
                }
            }
        }
        return if (uploaded == 0) SyncResult.NothingToSync else SyncResult.Success(uploaded, batches)
    }

    private fun isTransient(e: Exception) = when (e) {
        is HttpException -> e.code() == 429 || e.code() in 500..599
        is IOException -> true
        else -> false
    }
}
