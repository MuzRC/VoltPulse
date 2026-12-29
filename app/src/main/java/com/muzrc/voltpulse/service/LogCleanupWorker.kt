package com.muzrc.voltpulse.service

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.muzrc.voltpulse.data.local.VoltPulseDatabase

class LogCleanupWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        return try {
            val dao = VoltPulseDatabase.getInstance(applicationContext).batteryDao()
            val now = System.currentTimeMillis()
            val fourteenDaysAgoMs = now - (14L * 24L * 3600_000L)
            dao.deleteLogsOlderThan(fourteenDaysAgoMs)

            // Pembersihan berkala bagi rekod sesi mikro/sampah
            dao.deleteStaleMicroSessions(
                staleBeforeTimestamp = now - 120_000L,
                minDurationMs = 60_000L,
                minMah = 20f,
                hardMinDurationMs = 20_000L
            )
            val latest = dao.getLatestSession()
            dao.deleteMicroSessionsExcluding(
                excludeSessionId = latest?.sessionId ?: -1L,
                minDurationMs = 60_000L,
                minMah = 20f,
                hardMinDurationMs = 20_000L
            )
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }
}
