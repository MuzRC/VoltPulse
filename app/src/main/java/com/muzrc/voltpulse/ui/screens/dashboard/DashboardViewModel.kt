package com.muzrc.voltpulse.ui.screens.dashboard

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.muzrc.voltpulse.core.sensor.BatteryEstimates
import com.muzrc.voltpulse.core.sensor.BatteryTelemetrySnapshot
import com.muzrc.voltpulse.data.local.entity.BatteryLogEntity
import com.muzrc.voltpulse.data.repository.BatteryRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class UnpluggedStatus(
    val isCharging: Boolean = false,
    val elapsedMs: Long? = null,
    val unpluggedAtTimestamp: Long? = null,
    val startLevel: Int? = null,
    val currentLevel: Int = 0,
    val screenOnDurationMs: Long = 0L,
    val lastDischargeDurationMs: Long? = null,
    val lastDischargeStartLevel: Int? = null,
    val lastDischargeEndLevel: Int? = null,
    val lastDischargeSotMs: Long = 0L
)

class DashboardViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = BatteryRepository(application)

    init {
        viewModelScope.launch(Dispatchers.IO) {
            repository.cleanupMicroSessions()
        }
    }

    val telemetry: StateFlow<BatteryTelemetrySnapshot> = repository
        .observeLiveTelemetry(1500L)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = repository.telemetryManager.readCurrentSnapshot()
        )

    val estimates: StateFlow<BatteryEstimates> = repository
        .observeLiveEstimates()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = BatteryEstimates(
                actualCapacityMah = 5000f,
                designCapacityMah = 5000f,
                healthPercentage = 100f,
                remainingCapacityMah = 2500f,
                remainingSotHours = 5f,
                remainingStandbyHours = 48f,
                remainingCombinedHours = 18f,
                internalResistanceMohm = null
            )
        )

    val recentLogs: StateFlow<List<BatteryLogEntity>> = repository
        .observeRecentLogs(24)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val unpluggedStatus: StateFlow<UnpluggedStatus> = combine(
        telemetry,
        repository.observeLatestSession(),
        repository.observeLatestDischargeSession()
    ) { snapshot, latestSession, latestDischarge ->
        if (!snapshot.isCharging) {
            when {
                latestSession != null && latestSession.sessionType == "DISCHARGE" -> {
                    val elapsed = (snapshot.timestamp - latestSession.startTime).coerceAtLeast(0L)
                    UnpluggedStatus(
                        isCharging = false,
                        elapsedMs = elapsed,
                        unpluggedAtTimestamp = latestSession.startTime,
                        startLevel = latestSession.startLevel,
                        currentLevel = snapshot.level,
                        screenOnDurationMs = latestSession.screenOnDurationMs
                    )
                }
                latestSession != null && latestSession.sessionType == "CHARGE" -> {
                    // Dalam tetingkap debounce sejurus selepas pengecas dicabut
                    val elapsed = (snapshot.timestamp - latestSession.endTime).coerceAtLeast(0L)
                    UnpluggedStatus(
                        isCharging = false,
                        elapsedMs = elapsed,
                        unpluggedAtTimestamp = latestSession.endTime,
                        startLevel = latestSession.endLevel,
                        currentLevel = snapshot.level,
                        screenOnDurationMs = 0L
                    )
                }
                else -> {
                    UnpluggedStatus(
                        isCharging = false,
                        currentLevel = snapshot.level
                    )
                }
            }
        } else {
            val validLastDischarge = latestDischarge?.takeIf {
                (it.endTime - it.startTime) >= 60_000L || kotlin.math.abs(it.endLevel - it.startLevel) > 0
            }
            UnpluggedStatus(
                isCharging = true,
                currentLevel = snapshot.level,
                lastDischargeDurationMs = validLastDischarge?.let { (it.endTime - it.startTime).coerceAtLeast(0L) },
                lastDischargeStartLevel = validLastDischarge?.startLevel,
                lastDischargeEndLevel = validLastDischarge?.endLevel,
                lastDischargeSotMs = validLastDischarge?.screenOnDurationMs ?: 0L
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = UnpluggedStatus(
            isCharging = repository.telemetryManager.readCurrentSnapshot().isCharging
        )
    )
}
