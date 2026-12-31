package com.muzrc.voltpulse.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.muzrc.voltpulse.MainActivity
import com.muzrc.voltpulse.R
import com.muzrc.voltpulse.core.locale.LocaleHelper
import com.muzrc.voltpulse.core.power.SystemPowerController
import com.muzrc.voltpulse.core.sensor.BatteryHealthCalculator
import com.muzrc.voltpulse.core.sensor.BatteryTelemetryManager
import com.muzrc.voltpulse.core.sensor.BatteryTelemetrySnapshot
import com.muzrc.voltpulse.core.usage.AppUsageTracker
import com.muzrc.voltpulse.data.local.VoltPulseDatabase
import com.muzrc.voltpulse.data.local.entity.BatteryHealthEntity
import com.muzrc.voltpulse.data.local.entity.BatteryLogEntity
import com.muzrc.voltpulse.data.local.entity.ChargeSessionEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Locale
import kotlin.math.abs

data class MonitorServiceStatus(
    val isRunning: Boolean = false,
    val lastTickTimestamp: Long = 0L
)

class BatteryMonitorService : Service() {

    companion object {
        const val CHANNEL_ID = "voltpulse_telemetry_channel"
        const val NOTIFICATION_ID = 1001
        const val ALERT_CHANNEL_ID = "voltpulse_charge_alerts_channel"
        const val CHARGE_LIMIT_NOTIFICATION_ID = 1002
        const val CHARGE_TEMP_NOTIFICATION_ID = 1003
        private const val CHARGE_TEMP_ALERT_COOLDOWN_MS = 10 * 60_000L
        private const val BUFFER_FLUSH_SIZE = 15

        // Penapisan debounce & sesi mikro untuk elak sesi berganda semasa handshake pengecas
        private const val TRANSITION_DEBOUNCE_MS = 8_000L
        private const val MICRO_SESSION_MIN_DURATION_MS = 60_000L
        private const val MICRO_SESSION_HARD_MIN_DURATION_MS = 20_000L
        private const val MICRO_SESSION_MIN_MAH = 20f
        private const val RESUME_SAME_TYPE_MAX_GAP_MS = 120_000L
        private const val STALE_SESSION_CUTOFF_MS = 120_000L
        private const val MAX_INTEGRATION_DELTA_MS = 10 * 60_000L
        private const val MAX_SOT_SLICE_MS = 120_000L

        private val _serviceStatus = MutableStateFlow(MonitorServiceStatus())
        val serviceStatus: StateFlow<MonitorServiceStatus> = _serviceStatus.asStateFlow()
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val tickMutex = Mutex()
    private lateinit var telemetryManager: BatteryTelemetryManager
    private lateinit var powerManager: PowerManager
    private val dao by lazy { VoltPulseDatabase.getInstance(this).batteryDao() }

    private val logBuffer = mutableListOf<BatteryLogEntity>()
    private var activeSession: ChargeSessionEntity? = null
    private var sessionInitialized: Boolean = false
    private var pendingTransitionType: String? = null
    private var pendingTransitionStartSnapshot: BatteryTelemetrySnapshot? = null
    private var pendingConfirmJob: Job? = null
    private var deepDozeScheduleJob: Job? = null
    private var lastTickWasScreenOn: Boolean = false
    private var screenOffSinceTimestamp: Long = 0L
    private var chargeLimitAlertSent: Boolean = false
    private var lastChargeLimitPercentNotified: Int = -1
    private var lastChargeTempAlertTimestamp: Long = 0L

    private var lastSampleTimestamp: Long = 0L
    private var lastRecordedLevel: Int = -1
    private var samplingJob: Job? = null

    private val systemEventReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    screenOffSinceTimestamp = System.currentTimeMillis()
                    scheduleDeepDozeCheck()
                    serviceScope.launch {
                        processTelemetryTick(forceRecord = true)
                    }
                }
                Intent.ACTION_SCREEN_ON -> {
                    screenOffSinceTimestamp = 0L
                    deepDozeScheduleJob?.cancel()
                    deepDozeScheduleJob = null
                    serviceScope.launch {
                        SystemPowerController.unforceDeepDozeIfManaged(this@BatteryMonitorService)
                        processTelemetryTick(forceRecord = true)
                    }
                }
                Intent.ACTION_POWER_CONNECTED -> {
                    deepDozeScheduleJob?.cancel()
                    deepDozeScheduleJob = null
                    serviceScope.launch {
                        SystemPowerController.unforceDeepDozeIfManaged(this@BatteryMonitorService)
                        processTelemetryTick(forceRecord = true)
                    }
                }
                Intent.ACTION_POWER_DISCONNECTED -> {
                    if (!powerManager.isInteractive) {
                        screenOffSinceTimestamp = System.currentTimeMillis()
                        scheduleDeepDozeCheck()
                    }
                    serviceScope.launch {
                        processTelemetryTick(forceRecord = true)
                    }
                }
                Intent.ACTION_BATTERY_CHANGED -> {
                    serviceScope.launch {
                        processTelemetryTick(forceRecord = false)
                    }
                }
            }
        }
    }

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(LocaleHelper.wrapContext(base))
    }

    override fun onCreate() {
        super.onCreate()
        telemetryManager = BatteryTelemetryManager(this)
        powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        lastTickWasScreenOn = powerManager.isInteractive
        screenOffSinceTimestamp = if (lastTickWasScreenOn) 0L else System.currentTimeMillis()

        createNotificationChannel()
        startForegroundCompat(buildNotification(telemetryManager.readCurrentSnapshot()))

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        registerReceiver(systemEventReceiver, filter)

        _serviceStatus.value = MonitorServiceStatus(
            isRunning = true,
            lastTickTimestamp = System.currentTimeMillis()
        )
        startAdaptiveSamplingLoop()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createNotificationChannel()
        if (::telemetryManager.isInitialized) {
            updateForegroundNotification(telemetryManager.readCurrentSnapshot())
        }
        _serviceStatus.value = MonitorServiceStatus(
            isRunning = true,
            lastTickTimestamp = System.currentTimeMillis()
        )
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        _serviceStatus.value = _serviceStatus.value.copy(isRunning = false)
        try {
            unregisterReceiver(systemEventReceiver)
        } catch (_: IllegalArgumentException) {
        }
        pendingConfirmJob?.cancel()
        deepDozeScheduleJob?.cancel()
        samplingJob?.cancel()
        serviceScope.launch {
            tickMutex.withLock {
                SystemPowerController.unforceDeepDozeIfManaged(this@BatteryMonitorService)
                flushBufferToDatabase()
            }
            serviceScope.cancel()
        }
        super.onDestroy()
    }

    private fun startForegroundCompat(notification: Notification) {
        val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, serviceType)
    }

    private fun scheduleDeepDozeCheck() {
        deepDozeScheduleJob?.cancel()
        val config = SystemPowerController.getConfig(this)
        if (!config.autoDeepDozeEnabled) return

        val delayMs = (config.deepDozeDelayMinutes.coerceIn(2, 30) * 60_000L) + 1_500L
        deepDozeScheduleJob = serviceScope.launch {
            delay(delayMs)
            processTelemetryTick(forceRecord = false)
        }
    }

    private fun startAdaptiveSamplingLoop() {
        samplingJob = serviceScope.launch {
            while (isActive) {
                processTelemetryTick(forceRecord = false)
                val snapshot = telemetryManager.readCurrentSnapshot()
                val nextDelay = if (snapshot.isScreenOn || snapshot.isCharging) 6_000L else 60_000L
                delay(nextDelay)
            }
        }
    }

    private suspend fun processTelemetryTick(forceRecord: Boolean) {
        tickMutex.withLock {
            val snapshot = telemetryManager.readCurrentSnapshot()
            val now = snapshot.timestamp
            _serviceStatus.value = MonitorServiceStatus(
                isRunning = true,
                lastTickTimestamp = now
            )

            if (snapshot.isScreenOn) {
                screenOffSinceTimestamp = 0L
            } else if (screenOffSinceTimestamp == 0L) {
                screenOffSinceTimestamp = now
            }

            ensureSessionInitializedLocked(now)
            updateForegroundNotification(snapshot)
            handleSessionTransitionLocked(snapshot)
            SystemPowerController.evaluateTelemetry(this, snapshot)
            SystemPowerController.evaluateShizukuAutomations(this, snapshot, screenOffSinceTimestamp)
            evaluateChargeAlertsLocked(snapshot)

            val elapsedSinceLast = now - lastSampleTimestamp
            val levelChanged = snapshot.level != lastRecordedLevel
            val minInterval = if (snapshot.isScreenOn || snapshot.isCharging) 5_000L else 300_000L

            if (forceRecord || levelChanged || elapsedSinceLast >= minInterval) {
                lastSampleTimestamp = now
                lastRecordedLevel = snapshot.level

                synchronized(logBuffer) {
                    logBuffer.add(
                        BatteryLogEntity(
                            timestamp = now,
                            level = snapshot.level,
                            currentMa = snapshot.currentNowMa,
                            voltageMv = snapshot.voltageMv,
                            temperatureC = snapshot.temperatureC,
                            isCharging = snapshot.isCharging,
                            isScreenOn = snapshot.isScreenOn
                        )
                    )
                }

                if (logBuffer.size >= BUFFER_FLUSH_SIZE) {
                    flushBufferToDatabase()
                }
            }
        }
    }

    private suspend fun ensureSessionInitializedLocked(now: Long) {
        if (sessionInitialized) return

        // Bersihkan rekod sesi mikro/sampah lama secara automatik
        dao.deleteStaleMicroSessions(
            staleBeforeTimestamp = now - STALE_SESSION_CUTOFF_MS,
            minDurationMs = MICRO_SESSION_MIN_DURATION_MS,
            minMah = MICRO_SESSION_MIN_MAH,
            hardMinDurationMs = MICRO_SESSION_HARD_MIN_DURATION_MS
        )

        val latest = dao.getLatestSession()
        dao.deleteMicroSessionsExcluding(
            excludeSessionId = latest?.sessionId ?: -1L,
            minDurationMs = MICRO_SESSION_MIN_DURATION_MS,
            minMah = MICRO_SESSION_MIN_MAH,
            hardMinDurationMs = MICRO_SESSION_HARD_MIN_DURATION_MS
        )

        activeSession = latest
        sessionInitialized = true
    }

    private suspend fun handleSessionTransitionLocked(snapshot: BatteryTelemetrySnapshot) {
        val currentType = if (snapshot.isCharging) "CHARGE" else "DISCHARGE"
        val now = snapshot.timestamp
        val wasScreenOn = lastTickWasScreenOn
        lastTickWasScreenOn = snapshot.isScreenOn

        val current = activeSession

        if (current == null) {
            clearPendingTransition()
            val newSession = ChargeSessionEntity(
                sessionType = currentType,
                startTime = now,
                endTime = now,
                startLevel = snapshot.level,
                endLevel = snapshot.level,
                mahTransferred = 0f,
                maxTemperatureC = snapshot.temperatureC,
                screenOnDurationMs = 0L
            )
            val id = dao.insertSession(newSession)
            activeSession = newSession.copy(sessionId = id)
            return
        }

        if (current.sessionType == currentType) {
            // Status kembali/kekal sama dengan sesi aktif -> batalkan sebarang pending flap
            clearPendingTransition()

            val deltaTimeMs = (now - current.endTime).coerceAtLeast(0L)
            val safeDeltaForMah = deltaTimeMs.coerceAtMost(MAX_INTEGRATION_DELTA_MS)
            val addedSot = if (wasScreenOn && !snapshot.isCharging) {
                deltaTimeMs.coerceAtMost(MAX_SOT_SLICE_MS)
            } else 0L
            val addedMah = abs(snapshot.currentNowMa) * (safeDeltaForMah / 3_600_000f)

            val updated = current.copy(
                endTime = now,
                endLevel = snapshot.level,
                mahTransferred = current.mahTransferred + addedMah,
                maxTemperatureC = maxOf(current.maxTemperatureC, snapshot.temperatureC),
                screenOnDurationMs = current.screenOnDurationMs + addedSot
            )
            activeSession = updated
            dao.updateSession(updated)
            return
        }

        // Perubahan status (CHARGE <-> DISCHARGE): guna tetingkap debounce 8 saat
        if (pendingTransitionType != currentType) {
            pendingTransitionType = currentType
            pendingTransitionStartSnapshot = snapshot
            schedulePendingConfirmCheck()
            return
        }

        val firstSnapshot = pendingTransitionStartSnapshot ?: snapshot
        val pendingElapsed = (now - firstSnapshot.timestamp).coerceAtLeast(0L)
        if (pendingElapsed < TRANSITION_DEBOUNCE_MS) {
            return
        }

        // Status kekal melepasi tetingkap debounce -> sahkan peralihan sesi
        clearPendingTransition()
        flushBufferToDatabase()

        if (isMicroSession(current)) {
            dao.deleteSessionById(current.sessionId)
            val previous = dao.getLatestSession()
            if (previous != null &&
                previous.sessionType == currentType &&
                (now - previous.endTime) in 0L..RESUME_SAME_TYPE_MAX_GAP_MS
            ) {
                val resumeDeltaMs = (now - previous.endTime).coerceAtLeast(0L)
                val addedSot = if (wasScreenOn && !snapshot.isCharging) {
                    resumeDeltaMs.coerceAtMost(MAX_SOT_SLICE_MS)
                } else 0L
                val addedMah = abs(snapshot.currentNowMa) * (resumeDeltaMs / 3_600_000f)

                val resumed = previous.copy(
                    endTime = now,
                    endLevel = snapshot.level,
                    mahTransferred = previous.mahTransferred + addedMah,
                    maxTemperatureC = maxOf(previous.maxTemperatureC, snapshot.temperatureC),
                    screenOnDurationMs = previous.screenOnDurationMs + addedSot
                )
                activeSession = resumed
                dao.updateSession(resumed)
                return
            }
        } else {
            finalizeCompletedSession(current, snapshot)
        }

        val initialDeltaMs = (now - firstSnapshot.timestamp).coerceAtLeast(0L)
        val initialSot = if ((wasScreenOn || firstSnapshot.isScreenOn) && !snapshot.isCharging) {
            initialDeltaMs.coerceAtMost(MAX_SOT_SLICE_MS)
        } else 0L
        val initialMah = abs(snapshot.currentNowMa) * (initialDeltaMs / 3_600_000f)

        val nextSession = ChargeSessionEntity(
            sessionType = currentType,
            startTime = firstSnapshot.timestamp,
            endTime = now,
            startLevel = firstSnapshot.level,
            endLevel = snapshot.level,
            mahTransferred = initialMah,
            maxTemperatureC = maxOf(firstSnapshot.temperatureC, snapshot.temperatureC),
            screenOnDurationMs = initialSot
        )
        val newId = dao.insertSession(nextSession)
        activeSession = nextSession.copy(sessionId = newId)
    }

    private fun schedulePendingConfirmCheck() {
        pendingConfirmJob?.cancel()
        pendingConfirmJob = serviceScope.launch {
            delay(TRANSITION_DEBOUNCE_MS + 250L)
            serviceScope.launch {
                processTelemetryTick(forceRecord = false)
            }
        }
    }

    private fun clearPendingTransition() {
        pendingTransitionType = null
        pendingTransitionStartSnapshot = null
        pendingConfirmJob?.cancel()
        pendingConfirmJob = null
    }

    private fun isMicroSession(session: ChargeSessionEntity): Boolean {
        val durationMs = (session.endTime - session.startTime).coerceAtLeast(0L)
        val levelDelta = abs(session.endLevel - session.startLevel)
        return (durationMs < MICRO_SESSION_MIN_DURATION_MS && levelDelta == 0 && session.mahTransferred < MICRO_SESSION_MIN_MAH) ||
            (durationMs < MICRO_SESSION_HARD_MIN_DURATION_MS && levelDelta == 0)
    }

    private suspend fun finalizeCompletedSession(
        completed: ChargeSessionEntity,
        latestSnapshot: BatteryTelemetrySnapshot
    ) {
        val sessionLogs = dao.getLogsSinceSync(completed.startTime)

        if (completed.sessionType == "CHARGE") {
            val estimatedFullCap = BatteryHealthCalculator.calculateCoulombCountedCapacity(
                chargeLogs = sessionLogs,
                startLevel = completed.startLevel,
                endLevel = completed.endLevel
            )
            if (estimatedFullCap != null) {
                val designCap = BatteryHealthCalculator.getDesignCapacityMah(this)
                val resistance = BatteryHealthCalculator.estimateInternalResistanceMohm(sessionLogs)
                dao.insertHealthRecord(
                    BatteryHealthEntity(
                        dateTimestamp = latestSnapshot.timestamp,
                        estimatedCapacityMah = estimatedFullCap,
                        designCapacityMah = designCap,
                        internalResistanceMohm = resistance
                    )
                )
            }
        } else if (completed.sessionType == "DISCHARGE") {
            val appUsages = AppUsageTracker.collectSessionAppUsage(
                context = this,
                sessionId = completed.sessionId,
                startTime = completed.startTime,
                endTime = completed.endTime,
                totalSessionMah = completed.mahTransferred
            )
            if (appUsages.isNotEmpty()) {
                dao.insertAppUsageBatch(appUsages)
            }
        }
    }

    private suspend fun flushBufferToDatabase() {
        val toWrite: List<BatteryLogEntity>
        synchronized(logBuffer) {
            if (logBuffer.isEmpty()) return
            toWrite = logBuffer.toList()
            logBuffer.clear()
        }
        dao.insertLogsBatch(toWrite)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channelName = LocaleHelper.getString(this, R.string.notif_channel_name)
            val channelDesc = LocaleHelper.getString(this, R.string.notif_channel_desc)
            val channel = NotificationChannel(
                CHANNEL_ID,
                channelName,
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = channelDesc
                setShowBadge(false)
            }
            val alertChannelName = LocaleHelper.getString(this, R.string.notif_alert_channel_name)
            val alertChannelDesc = LocaleHelper.getString(this, R.string.notif_alert_channel_desc)
            val alertChannel = NotificationChannel(
                ALERT_CHANNEL_ID,
                alertChannelName,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = alertChannelDesc
                enableVibration(true)
            }

            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
            manager.createNotificationChannel(alertChannel)
        }
    }

    private fun evaluateChargeAlertsLocked(snapshot: BatteryTelemetrySnapshot) {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        if (!snapshot.isCharging) {
            if (chargeLimitAlertSent || lastChargeTempAlertTimestamp > 0L) {
                manager.cancel(CHARGE_LIMIT_NOTIFICATION_ID)
                manager.cancel(CHARGE_TEMP_NOTIFICATION_ID)
            }
            chargeLimitAlertSent = false
            lastChargeLimitPercentNotified = -1
            lastChargeTempAlertTimestamp = 0L
            return
        }

        val alertConfig = SystemPowerController.getChargeAlertConfig(this)
        val now = snapshot.timestamp.takeIf { it > 0L } ?: System.currentTimeMillis()
        val tempText = String.format(Locale.US, "%.1f", snapshot.temperatureC)

        // 1. Amaran Had Cas Pintar (cth. 80% / 85% / 90% / 95%)
        if (!alertConfig.chargeLimitEnabled) {
            if (chargeLimitAlertSent) {
                manager.cancel(CHARGE_LIMIT_NOTIFICATION_ID)
            }
            chargeLimitAlertSent = false
            lastChargeLimitPercentNotified = -1
        } else {
            if (lastChargeLimitPercentNotified != -1 &&
                lastChargeLimitPercentNotified != alertConfig.chargeLimitPercent
            ) {
                chargeLimitAlertSent = false
            }

            if (snapshot.level >= alertConfig.chargeLimitPercent) {
                if (!chargeLimitAlertSent) {
                    chargeLimitAlertSent = true
                    lastChargeLimitPercentNotified = alertConfig.chargeLimitPercent
                    val title = LocaleHelper.getString(
                        this,
                        R.string.notif_charge_limit_title,
                        snapshot.level
                    )
                    val body = LocaleHelper.getString(
                        this,
                        R.string.notif_charge_limit_body,
                        alertConfig.chargeLimitPercent,
                        tempText
                    )
                    postChargeAlertNotification(
                        manager = manager,
                        notificationId = CHARGE_LIMIT_NOTIFICATION_ID,
                        title = title,
                        body = body
                    )
                }
            } else if (snapshot.level <= (alertConfig.chargeLimitPercent - 3)) {
                chargeLimitAlertSent = false
                manager.cancel(CHARGE_LIMIT_NOTIFICATION_ID)
            }
        }

        // 2. Amaran Suhu Tinggi Semasa Mengecas
        if (!alertConfig.chargeTempAlertEnabled) {
            manager.cancel(CHARGE_TEMP_NOTIFICATION_ID)
            lastChargeTempAlertTimestamp = 0L
        } else if (snapshot.temperatureC >= alertConfig.chargeTempAlertC) {
            if (lastChargeTempAlertTimestamp == 0L ||
                (now - lastChargeTempAlertTimestamp) >= CHARGE_TEMP_ALERT_COOLDOWN_MS
            ) {
                lastChargeTempAlertTimestamp = now
                val title = LocaleHelper.getString(
                    this,
                    R.string.notif_charge_temp_title,
                    tempText
                )
                val body = LocaleHelper.getString(
                    this,
                    R.string.notif_charge_temp_body,
                    tempText,
                    snapshot.level
                )
                postChargeAlertNotification(
                    manager = manager,
                    notificationId = CHARGE_TEMP_NOTIFICATION_ID,
                    title = title,
                    body = body
                )
            }
        } else if (snapshot.temperatureC <= (alertConfig.chargeTempAlertC - 2.0f)) {
            manager.cancel(CHARGE_TEMP_NOTIFICATION_ID)
        }
    }

    private fun postChargeAlertNotification(
        manager: NotificationManager,
        notificationId: Int,
        title: String,
        body: String
    ) {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            notificationId,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val alertNotification = NotificationCompat.Builder(this, ALERT_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        manager.notify(notificationId, alertNotification)
    }

    private fun updateForegroundNotification(snapshot: BatteryTelemetrySnapshot) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification(snapshot))
    }

    private fun buildNotification(snapshot: BatteryTelemetrySnapshot): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val currentSign = if (snapshot.currentNowMa > 0) "+" else ""
        val title = String.format(
            Locale.US,
            "%d%% • %s%.0f mA • %.1f W",
            snapshot.level,
            currentSign,
            snapshot.currentNowMa,
            snapshot.powerWatts
        )
        val tempText = String.format(Locale.US, "%.1f", snapshot.temperatureC)
        val content = LocaleHelper.getString(
            this,
            R.string.notif_content_format,
            tempText,
            snapshot.voltageMv,
            snapshot.chargeSource
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_charging)
            .setContentTitle(title)
            .setContentText(content)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pendingIntent)
            .build()
    }
}
