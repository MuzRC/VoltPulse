package com.muzrc.voltpulse.data.repository

import android.content.Context
import com.muzrc.voltpulse.core.sensor.BatteryEstimates
import com.muzrc.voltpulse.core.sensor.BatteryHealthCalculator
import com.muzrc.voltpulse.core.sensor.BatteryTelemetryManager
import com.muzrc.voltpulse.core.sensor.BatteryTelemetrySnapshot
import com.muzrc.voltpulse.core.shizuku.KernelBatteryHardwareInfo
import com.muzrc.voltpulse.core.shizuku.ShizukuBridge
import com.muzrc.voltpulse.data.local.VoltPulseDatabase
import com.muzrc.voltpulse.data.local.entity.BatteryHealthEntity
import com.muzrc.voltpulse.data.local.entity.BatteryLogEntity
import com.muzrc.voltpulse.data.local.entity.ChargeSessionEntity
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlin.math.abs

@OptIn(ExperimentalCoroutinesApi::class)
class BatteryRepository(private val context: Context) {

    companion object {
        private const val WINDOW_REFRESH_MS = 15 * 60_000L
        private const val KERNEL_POLL_MS = 60_000L
        private const val STANDBY_SETTLE_AFTER_SCREEN_OFF_MS = 30_000L
    }

    private val database = VoltPulseDatabase.getInstance(context)
    val dao = database.batteryDao()
    val telemetryManager = BatteryTelemetryManager(context)

    fun observeLiveTelemetry(intervalMs: Long = 1500L): Flow<BatteryTelemetrySnapshot> {
        return telemetryManager.observeTelemetry(intervalMs)
    }

    private fun observeRollingWindowStart(windowMs: Long): Flow<Long> = flow {
        while (true) {
            emit(System.currentTimeMillis() - windowMs)
            delay(WINDOW_REFRESH_MS)
        }
    }

    fun observeRecentLogs(hoursBack: Int = 24): Flow<List<BatteryLogEntity>> {
        val windowMs = hoursBack * 3_600_000L
        return observeRollingWindowStart(windowMs).flatMapLatest { since ->
            dao.getLogsSince(since)
        }
    }

    fun observeRecentSessions(): Flow<List<ChargeSessionEntity>> {
        return dao.getRecentSessions(50)
    }

    fun observeAllSessions(): Flow<List<ChargeSessionEntity>> {
        return dao.observeAllSessions()
    }

    suspend fun deleteSessionsForDayRange(dayStartMs: Long, dayEndMs: Long): Int {
        return dao.deleteSessionsForDayRange(dayStartMs, dayEndMs)
    }

    suspend fun deleteSessionsBefore(beforeTimestamp: Long): Int {
        return dao.deleteSessionsBefore(beforeTimestamp)
    }

    fun observeLatestSession(): Flow<ChargeSessionEntity?> {
        return dao.observeLatestSession()
    }

    fun observeLatestDischargeSession(): Flow<ChargeSessionEntity?> {
        return dao.observeLatestDischargeSession()
    }

    suspend fun cleanupMicroSessions() {
        val now = System.currentTimeMillis()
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
    }

    fun observeHealthHistory(): Flow<List<BatteryHealthEntity>> {
        return dao.getRecentHealthRecords()
    }

    private fun observeKernelHardwareInfo(): Flow<KernelBatteryHardwareInfo> = flow {
        while (true) {
            emit(ShizukuBridge.readKernelBatteryHardware(context))
            delay(KERNEL_POLL_MS)
        }
    }

    fun observeLiveEstimates(): Flow<BatteryEstimates> {
        return combine(
            observeLiveTelemetry(2000L),
            dao.getRecentHealthRecords(),
            observeRecentLogs(24),
            observeKernelHardwareInfo()
        ) { snapshot, healthHistory, logs, kernelInfo ->
            val designCap = BatteryHealthCalculator.getDesignCapacityMah(context)
            val cutoff24h = snapshot.timestamp - 86_400_000L
            val windowLogs = logs.filter { it.timestamp >= cutoff24h }

            val activeSamples = ArrayList<Float>()
            val standbySamples = ArrayList<Float>()
            var lastScreenOnTimestamp = 0L

            for (log in windowLogs) {
                if (log.isScreenOn) {
                    lastScreenOnTimestamp = log.timestamp
                }
                if (log.isCharging) continue

                val ma = abs(log.currentMa)
                if (log.isScreenOn) {
                    if (ma in 30f..4000f) {
                        activeSamples.add(ma)
                    }
                } else {
                    // Abaikan 30 saat pertama selepas skrin padam supaya arus CPU/modem sempat turun ke mod sedia
                    val settledAfterScreenOff = lastScreenOnTimestamp == 0L ||
                        (log.timestamp - lastScreenOnTimestamp) >= STANDBY_SETTLE_AFTER_SCREEN_OFF_MS
                    if (settledAfterScreenOff && ma in 3f..350f) {
                        standbySamples.add(ma)
                    }
                }
            }

            val medianActiveMa = computeMedian(activeSamples)
            val medianStandbyMa = computeMedian(standbySamples)

            BatteryHealthCalculator.computeAllEstimates(
                snapshot = snapshot,
                designCapacityMah = designCap,
                healthHistory = healthHistory,
                avgActiveMa = medianActiveMa,
                avgStandbyMa = medianStandbyMa,
                recentLogs = windowLogs.takeLast(120),
                kernelInfo = kernelInfo
            )
        }
    }

    private fun computeMedian(values: List<Float>): Float? {
        if (values.isEmpty()) return null
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 0) {
            (sorted[mid - 1] + sorted[mid]) / 2f
        } else {
            sorted[mid]
        }
    }

    suspend fun saveLogBatch(logs: List<BatteryLogEntity>) {
        if (logs.isNotEmpty()) {
            dao.insertLogsBatch(logs)
        }
    }
}
