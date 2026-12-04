package com.example.batterystorage.rgr.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.batterystorage.rgr.data.repository.SyncRepository
import com.example.batterystorage.rgr.data.repository.SyncResult
import com.example.batterystorage.rgr.di.EssContainer
import com.example.batterystorage.rgr.sites.SiteCatalog
import java.util.concurrent.TimeUnit

/**
 * Фонова синхронізація телеметрії всіх об'єктів (WorkManager, як відкладені сповіщення
 * в практичній № 5). Виконується лише за наявності мережі; якщо хоча б для одного об'єкта
 * виникла тимчасова помилка, WorkManager повторить задачу з експоненційною затримкою.
 */
class EssSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val repos = syncSources(applicationContext)
        var uploaded = 0
        var failed = 0
        for (repo in repos) {
            when (val r = repo.syncPending()) {
                is SyncResult.Success -> uploaded += r.uploaded
                is SyncResult.Failure -> { uploaded += r.uploaded; failed++ }
                SyncResult.NothingToSync -> Unit
            }
        }
        val output = workDataOf(KEY_UPLOADED to uploaded, KEY_FAILED to failed)
        return if (failed > 0 && runAttemptCount < MAX_RETRIES) Result.retry() else Result.success(output)
    }

    companion object {
        const val WORK_NAME = "ess_background_sync"
        const val KEY_UPLOADED = "uploaded"
        const val KEY_FAILED = "failed"
        const val MAX_RETRIES = 3

        /** Джерела для синхронізації: об'єкти з моніторингом, для яких уже є локальна база. Замінюється в тестах. */
        @Volatile
        var syncSources: (Context) -> List<SyncRepository> = { ctx ->
            SiteCatalog.all().filter { it.monitored && EssContainer.hasData(ctx, it) }.map { EssContainer.get(ctx, it).sync }
        }

        /** Вмикає (з новим інтервалом) або вимикає періодичну синхронізацію. */
        fun schedule(context: Context, enabled: Boolean, intervalMinutes: Int) {
            val wm = WorkManager.getInstance(context)
            if (!enabled) {
                wm.cancelUniqueWork(WORK_NAME)
                return
            }
            val request = PeriodicWorkRequestBuilder<EssSyncWorker>(intervalMinutes.toLong(), TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            wm.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
        }
    }
}
