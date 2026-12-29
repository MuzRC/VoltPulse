package com.muzrc.voltpulse.core.sensor

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import com.muzrc.voltpulse.R
import com.muzrc.voltpulse.core.locale.LocaleHelper
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs

data class BatteryTelemetrySnapshot(
    val timestamp: Long = System.currentTimeMillis(),
    val level: Int = 0,
    val voltageMv: Int = 0,
    val temperatureC: Float = 0f,
    val currentNowMa: Float = 0f,
    val currentAverageMa: Float = 0f,
    val powerWatts: Float = 0f,
    val chargeCounterUah: Long = -1L,
    val cycleCount: Int = -1,
    val isCharging: Boolean = false,
    val chargeSource: String = "Battery",
    val healthStatus: String = "Good",
    val technology: String = "Li-ion",
    val isScreenOn: Boolean = true
)

class BatteryTelemetryManager(private val context: Context) {

    companion object {
        private const val ROLLING_WINDOW_MS = 60_000L
        private const val MAX_ROLLING_SAMPLES = 20

        private val rollingLock = Any()
        private var lastRollingChargingState: Boolean? = null
        private val rollingCurrentSamples = ArrayDeque<Pair<Long, Float>>()

        private fun updateAndComputeRollingAverageMa(
            nowMs: Long,
            currentNowMa: Float,
            isCharging: Boolean
        ): Float {
            synchronized(rollingLock) {
                if (lastRollingChargingState != null && lastRollingChargingState != isCharging) {
                    rollingCurrentSamples.clear()
                }
                lastRollingChargingState = isCharging

                if (abs(currentNowMa) > 1f) {
                    rollingCurrentSamples.addLast(nowMs to currentNowMa)
                }

                val cutoff = nowMs - ROLLING_WINDOW_MS
                while (rollingCurrentSamples.isNotEmpty() &&
                    (rollingCurrentSamples.first().first < cutoff || rollingCurrentSamples.size > MAX_ROLLING_SAMPLES)
                ) {
                    rollingCurrentSamples.removeFirst()
                }

                if (rollingCurrentSamples.isEmpty()) return currentNowMa
                return rollingCurrentSamples.map { it.second }.average().toFloat()
            }
        }
    }

    private val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
    private val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager

    fun readCurrentSnapshot(): BatteryTelemetrySnapshot {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        return parseIntent(intent)
    }

    fun observeTelemetry(intervalMs: Long = 1500L): Flow<BatteryTelemetrySnapshot> = callbackFlow {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action == Intent.ACTION_BATTERY_CHANGED) {
                    trySend(parseIntent(intent))
                }
            }
        }

        val initialIntent = context.registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        trySend(parseIntent(initialIntent))

        val pollingJob = launch {
            while (isActive) {
                delay(intervalMs)
                val latestIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                trySend(parseIntent(latestIntent))
            }
        }

        awaitClose {
            pollingJob.cancel()
            try {
                context.unregisterReceiver(receiver)
            } catch (_: IllegalArgumentException) {
            }
        }
    }

    private fun parseIntent(intent: Intent?): BatteryTelemetrySnapshot {
        val now = System.currentTimeMillis()
        val rawLevel = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val level = if (rawLevel >= 0 && scale > 0) ((rawLevel * 100f) / scale).toInt() else 0

        val voltageMv = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        val tempTenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val temperatureC = tempTenths / 10f

        val statusInt = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = statusInt == BatteryManager.BATTERY_STATUS_CHARGING ||
                statusInt == BatteryManager.BATTERY_STATUS_FULL

        val pluggedInt = intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val chargeSourceRes = when (pluggedInt) {
            BatteryManager.BATTERY_PLUGGED_AC -> R.string.charge_source_ac
            BatteryManager.BATTERY_PLUGGED_USB -> R.string.charge_source_usb
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> R.string.charge_source_wireless
            BatteryManager.BATTERY_PLUGGED_DOCK -> R.string.charge_source_dock
            else -> R.string.charge_source_battery
        }
        val chargeSource = LocaleHelper.getString(context, chargeSourceRes)

        val healthInt = intent?.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN)
            ?: BatteryManager.BATTERY_HEALTH_UNKNOWN
        val healthStatusRes = when (healthInt) {
            BatteryManager.BATTERY_HEALTH_GOOD -> R.string.battery_health_good
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> R.string.battery_health_overheat
            BatteryManager.BATTERY_HEALTH_DEAD -> R.string.battery_health_dead
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> R.string.battery_health_over_voltage
            BatteryManager.BATTERY_HEALTH_COLD -> R.string.battery_health_cold
            else -> R.string.battery_health_normal
        }
        val healthStatus = LocaleHelper.getString(context, healthStatusRes)

        val technology = intent?.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY)?.ifBlank { "Li-ion" } ?: "Li-ion"

        val cycleCount = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            intent?.getIntExtra(BatteryManager.EXTRA_CYCLE_COUNT, -1) ?: -1
        } else {
            -1
        }

        // Bacaan arus elektrik & penormalan tanda (+/-) mengikut pengeluar cip
        val rawCurrentNow = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        val rawCurrentAvg = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_AVERAGE)

        val normalizedNowMa = normalizeCurrentToMa(rawCurrentNow, isCharging)
        val hardwareAvgMa = normalizeCurrentToMa(rawCurrentAvg, isCharging)
        val rollingAvgMa = updateAndComputeRollingAverageMa(now, normalizedNowMa, isCharging)
        val effectiveAvgMa = if (abs(hardwareAvgMa) > 1f) hardwareAvgMa else rollingAvgMa

        val chargeCounterUah = batteryManager.getLongProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)

        val powerWatts = (voltageMv / 1000f) * (abs(normalizedNowMa) / 1000f)

        return BatteryTelemetrySnapshot(
            timestamp = now,
            level = level,
            voltageMv = voltageMv,
            temperatureC = temperatureC,
            currentNowMa = normalizedNowMa,
            currentAverageMa = effectiveAvgMa,
            powerWatts = powerWatts,
            chargeCounterUah = chargeCounterUah,
            cycleCount = cycleCount,
            isCharging = isCharging,
            chargeSource = chargeSource,
            healthStatus = healthStatus,
            technology = technology,
            isScreenOn = powerManager.isInteractive
        )
    }

    /**
     * Menukar nilai microampere (uA) atau milliampere (mA) dan menormalkan tanda:
     * Positif (+) semasa mengecas, Negatif (-) semasa menyahcas.
     */
    private fun normalizeCurrentToMa(rawValue: Int, isCharging: Boolean): Float {
        if (rawValue == Int.MIN_VALUE || rawValue == 0) return 0f
        val magnitude = abs(rawValue).toFloat()
        // Kebanyakan peranti Android memulangkan nilai dalam uA (> 10,000), sebahagian kecil dalam mA
        val ma = if (magnitude > 10000f) magnitude / 1000f else magnitude
        return if (isCharging) ma else -ma
    }
}
