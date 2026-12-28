package com.muzrc.voltpulse.core.power

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.muzrc.voltpulse.core.sensor.BatteryTelemetrySnapshot

enum class AutoPowerSaverReason {
    NONE,
    OVERHEAT,
    LOW_BATTERY,
    OVERHEAT_AND_LOW_BATTERY
}

data class AutoPowerSaverConfig(
    val enabled: Boolean = false,
    val overheatTriggerEnabled: Boolean = true,
    val overheatTriggerTempC: Float = SystemPowerController.DEFAULT_OVERHEAT_TRIGGER_C,
    val overheatRestoreTempC: Float = SystemPowerController.DEFAULT_OVERHEAT_RESTORE_C,
    val lowBatteryTriggerEnabled: Boolean = true,
    val lowBatteryTriggerLevel: Int = SystemPowerController.DEFAULT_LOW_BATTERY_TRIGGER_PCT,
    val lowBatteryRestoreLevel: Int = SystemPowerController.DEFAULT_LOW_BATTERY_RESTORE_PCT,
    val cooldownMinutes: Int = SystemPowerController.DEFAULT_COOLDOWN_MINUTES
)

data class AutoPowerSaverState(
    val hasPermission: Boolean = false,
    val systemLowPowerActive: Boolean = false,
    val managedByVoltPulse: Boolean = false,
    val activeReason: AutoPowerSaverReason = AutoPowerSaverReason.NONE,
    val lastActionTimestamp: Long = 0L
)

object SystemPowerController {

    private const val PREFS_NAME = "voltpulse_auto_power_prefs"
    private const val SETTING_LOW_POWER = "low_power"

    private const val KEY_ENABLED = "auto_power_enabled"
    private const val KEY_OVERHEAT_ENABLED = "overheat_trigger_enabled"
    private const val KEY_OVERHEAT_TRIGGER_C = "overheat_trigger_temp_c"
    private const val KEY_OVERHEAT_RESTORE_C = "overheat_restore_temp_c"
    private const val KEY_LOW_BATT_ENABLED = "low_batt_trigger_enabled"
    private const val KEY_LOW_BATT_TRIGGER_PCT = "low_batt_trigger_pct"
    private const val KEY_LOW_BATT_RESTORE_PCT = "low_batt_restore_pct"
    private const val KEY_COOLDOWN_MINUTES = "cooldown_minutes"

    private const val KEY_MANAGED_BY_VOLTPULSE = "managed_by_voltpulse"
    private const val KEY_ACTIVE_REASON = "active_reason"
    private const val KEY_LAST_ACTION_TS = "last_action_timestamp"

    const val DEFAULT_OVERHEAT_TRIGGER_C = 42.0f
    const val DEFAULT_OVERHEAT_RESTORE_C = 38.5f
    const val DEFAULT_LOW_BATTERY_TRIGGER_PCT = 15
    const val DEFAULT_LOW_BATTERY_RESTORE_PCT = 20
    const val DEFAULT_COOLDOWN_MINUTES = 3

    private const val REQUIRED_DEBOUNCE_TICKS = 2
    private const val MIN_DEBOUNCE_SAMPLE_GAP_MS = 4_000L

    private var consecutiveTriggerTicks = 0
    private var consecutiveRestoreTicks = 0
    private var lastTriggerDebounceTs = 0L
    private var lastRestoreDebounceTs = 0L

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun hasWriteSecureSettingsPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_SECURE_SETTINGS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun isSystemLowPowerEnabled(context: Context): Boolean {
        val fromGlobal = try {
            Settings.Global.getInt(context.contentResolver, SETTING_LOW_POWER, -1)
        } catch (_: Exception) {
            -1
        }
        if (fromGlobal == 1) return true
        if (fromGlobal == 0) return false

        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        return pm?.isPowerSaveMode == true
    }

    fun getConfig(context: Context): AutoPowerSaverConfig {
        val p = prefs(context)
        val triggerTemp = p.getFloat(KEY_OVERHEAT_TRIGGER_C, DEFAULT_OVERHEAT_TRIGGER_C)
            .coerceIn(35.0f, 50.0f)
        val restoreTemp = p.getFloat(KEY_OVERHEAT_RESTORE_C, DEFAULT_OVERHEAT_RESTORE_C)
            .coerceIn(30.0f, (triggerTemp - 1.5f).coerceAtLeast(30.0f))

        val triggerBatt = p.getInt(KEY_LOW_BATT_TRIGGER_PCT, DEFAULT_LOW_BATTERY_TRIGGER_PCT)
            .coerceIn(5, 40)
        val restoreBatt = p.getInt(KEY_LOW_BATT_RESTORE_PCT, DEFAULT_LOW_BATTERY_RESTORE_PCT)
            .coerceIn((triggerBatt + 3).coerceAtMost(60), 60)

        val cooldownMin = p.getInt(KEY_COOLDOWN_MINUTES, DEFAULT_COOLDOWN_MINUTES)
            .coerceIn(1, 30)

        return AutoPowerSaverConfig(
            enabled = p.getBoolean(KEY_ENABLED, false),
            overheatTriggerEnabled = p.getBoolean(KEY_OVERHEAT_ENABLED, true),
            overheatTriggerTempC = triggerTemp,
            overheatRestoreTempC = restoreTemp,
            lowBatteryTriggerEnabled = p.getBoolean(KEY_LOW_BATT_ENABLED, true),
            lowBatteryTriggerLevel = triggerBatt,
            lowBatteryRestoreLevel = restoreBatt,
            cooldownMinutes = cooldownMin
        )
    }

    @Synchronized
    fun saveConfig(context: Context, config: AutoPowerSaverConfig) {
        val safeTriggerTemp = config.overheatTriggerTempC.coerceIn(35.0f, 50.0f)
        val safeRestoreTemp = config.overheatRestoreTempC
            .coerceIn(30.0f, (safeTriggerTemp - 1.5f).coerceAtLeast(30.0f))
        val safeTriggerBatt = config.lowBatteryTriggerLevel.coerceIn(5, 40)
        val safeRestoreBatt = config.lowBatteryRestoreLevel
            .coerceIn((safeTriggerBatt + 3).coerceAtMost(60), 60)
        val safeCooldown = config.cooldownMinutes.coerceIn(1, 30)

        prefs(context).edit()
            .putBoolean(KEY_ENABLED, config.enabled)
            .putBoolean(KEY_OVERHEAT_ENABLED, config.overheatTriggerEnabled)
            .putFloat(KEY_OVERHEAT_TRIGGER_C, safeTriggerTemp)
            .putFloat(KEY_OVERHEAT_RESTORE_C, safeRestoreTemp)
            .putBoolean(KEY_LOW_BATT_ENABLED, config.lowBatteryTriggerEnabled)
            .putInt(KEY_LOW_BATT_TRIGGER_PCT, safeTriggerBatt)
            .putInt(KEY_LOW_BATT_RESTORE_PCT, safeRestoreBatt)
            .putInt(KEY_COOLDOWN_MINUTES, safeCooldown)
            .apply()

        if (!config.enabled) {
            resetDebounceCounters()
            restoreIfManaged(context)
        }
    }

    @Synchronized
    fun setEnabled(context: Context, enabled: Boolean) {
        val current = getConfig(context)
        saveConfig(context, current.copy(enabled = enabled))
    }

    @Synchronized
    fun setOverheatTriggerEnabled(context: Context, enabled: Boolean) {
        val current = getConfig(context)
        saveConfig(context, current.copy(overheatTriggerEnabled = enabled))
    }

    @Synchronized
    fun setLowBatteryTriggerEnabled(context: Context, enabled: Boolean) {
        val current = getConfig(context)
        saveConfig(context, current.copy(lowBatteryTriggerEnabled = enabled))
    }

    @Synchronized
    fun setOverheatThresholds(context: Context, triggerTempC: Float, restoreTempC: Float) {
        val current = getConfig(context)
        saveConfig(
            context,
            current.copy(
                overheatTriggerTempC = triggerTempC,
                overheatRestoreTempC = restoreTempC
            )
        )
    }

    @Synchronized
    fun setLowBatteryThresholds(context: Context, triggerLevel: Int, restoreLevel: Int) {
        val current = getConfig(context)
        saveConfig(
            context,
            current.copy(
                lowBatteryTriggerLevel = triggerLevel,
                lowBatteryRestoreLevel = restoreLevel
            )
        )
    }

    @Synchronized
    fun setCooldownMinutes(context: Context, minutes: Int) {
        val current = getConfig(context)
        saveConfig(context, current.copy(cooldownMinutes = minutes))
    }

    fun getState(context: Context): AutoPowerSaverState {
        val p = prefs(context)
        val managed = p.getBoolean(KEY_MANAGED_BY_VOLTPULSE, false)
        val reason = parseReason(p.getString(KEY_ACTIVE_REASON, null))
        val lastTs = p.getLong(KEY_LAST_ACTION_TS, 0L)
        return AutoPowerSaverState(
            hasPermission = hasWriteSecureSettingsPermission(context),
            systemLowPowerActive = isSystemLowPowerEnabled(context),
            managedByVoltPulse = managed,
            activeReason = if (managed) reason else AutoPowerSaverReason.NONE,
            lastActionTimestamp = lastTs
        )
    }

    /**
     * Memulihkan mod jimat kuasa sistem ke OFF hanya jika VoltPulse sendiri yang mengaktifkannya.
     */
    @Synchronized
    fun restoreIfManaged(context: Context): Boolean {
        val p = prefs(context)
        val managed = p.getBoolean(KEY_MANAGED_BY_VOLTPULSE, false)
        if (!managed) return false

        val hasPerm = hasWriteSecureSettingsPermission(context)
        val restored = if (hasPerm && isSystemLowPowerEnabled(context)) {
            setSystemLowPowerMode(context, false)
        } else {
            true
        }

        if (restored || !hasPerm) {
            p.edit()
                .putBoolean(KEY_MANAGED_BY_VOLTPULSE, false)
                .putString(KEY_ACTIVE_REASON, AutoPowerSaverReason.NONE.name)
                .putLong(KEY_LAST_ACTION_TS, System.currentTimeMillis())
                .apply()
            resetDebounceCounters()
        }
        return restored
    }

    @Synchronized
    fun evaluateTelemetry(context: Context, snapshot: BatteryTelemetrySnapshot) {
        val config = getConfig(context)
        val p = prefs(context)
        val managedByApp = p.getBoolean(KEY_MANAGED_BY_VOLTPULSE, false)
        val hasPerm = hasWriteSecureSettingsPermission(context)

        if (!config.enabled) {
            resetDebounceCounters()
            if (managedByApp) {
                restoreIfManaged(context)
            }
            return
        }

        if (!hasPerm) {
            resetDebounceCounters()
            return
        }

        val now = snapshot.timestamp.takeIf { it > 0L } ?: System.currentTimeMillis()
        val systemLowPower = isSystemLowPowerEnabled(context)

        // Jika pengguna mematikan Penjimat Bateri secara manual, hormati tindakan pengguna
        // dan mulakan tempoh cooldown sebelum boleh dicetuskan semula.
        if (managedByApp && !systemLowPower) {
            p.edit()
                .putBoolean(KEY_MANAGED_BY_VOLTPULSE, false)
                .putString(KEY_ACTIVE_REASON, AutoPowerSaverReason.NONE.name)
                .putLong(KEY_LAST_ACTION_TS, now)
                .apply()
            resetDebounceCounters()
            return
        }

        val overheatTriggered =
            config.overheatTriggerEnabled && snapshot.temperatureC >= config.overheatTriggerTempC
        val lowBattTriggered =
            config.lowBatteryTriggerEnabled &&
                !snapshot.isCharging &&
                snapshot.level in 1..config.lowBatteryTriggerLevel

        val shouldTrigger = overheatTriggered || lowBattTriggered
        val triggerReason = when {
            overheatTriggered && lowBattTriggered -> AutoPowerSaverReason.OVERHEAT_AND_LOW_BATTERY
            overheatTriggered -> AutoPowerSaverReason.OVERHEAT
            lowBattTriggered -> AutoPowerSaverReason.LOW_BATTERY
            else -> AutoPowerSaverReason.NONE
        }

        val overheatRecovered =
            !config.overheatTriggerEnabled || snapshot.temperatureC <= config.overheatRestoreTempC
        val lowBattRecovered =
            !config.lowBatteryTriggerEnabled ||
                snapshot.isCharging ||
                snapshot.level >= config.lowBatteryRestoreLevel
        val shouldRestore = overheatRecovered && lowBattRecovered

        val cooldownMs = config.cooldownMinutes.coerceIn(1, 30) * 60_000L
        val lastActionTs = p.getLong(KEY_LAST_ACTION_TS, 0L)
        val cooldownPassed = lastActionTs == 0L || (now - lastActionTs) >= cooldownMs

        if (!managedByApp) {
            if (shouldTrigger) {
                consecutiveRestoreTicks = 0
                lastRestoreDebounceTs = 0L

                // Jika Penjimat Bateri sudah aktif secara manual oleh pengguna, jangan ambil alih pemilikan.
                if (systemLowPower) {
                    consecutiveTriggerTicks = 0
                    lastTriggerDebounceTs = 0L
                    return
                }

                if (lastTriggerDebounceTs == 0L || (now - lastTriggerDebounceTs) >= MIN_DEBOUNCE_SAMPLE_GAP_MS) {
                    consecutiveTriggerTicks += 1
                    lastTriggerDebounceTs = now
                }

                if (consecutiveTriggerTicks >= REQUIRED_DEBOUNCE_TICKS && cooldownPassed) {
                    if (setSystemLowPowerMode(context, true)) {
                        p.edit()
                            .putBoolean(KEY_MANAGED_BY_VOLTPULSE, true)
                            .putString(KEY_ACTIVE_REASON, triggerReason.name)
                            .putLong(KEY_LAST_ACTION_TS, now)
                            .apply()
                        resetDebounceCounters()
                    }
                }
            } else {
                consecutiveTriggerTicks = 0
                lastTriggerDebounceTs = 0L
            }
        } else {
            if (shouldTrigger) {
                consecutiveRestoreTicks = 0
                lastRestoreDebounceTs = 0L
                val savedReason = parseReason(p.getString(KEY_ACTIVE_REASON, null))
                if (savedReason != triggerReason && triggerReason != AutoPowerSaverReason.NONE) {
                    p.edit().putString(KEY_ACTIVE_REASON, triggerReason.name).apply()
                }
            } else if (shouldRestore) {
                if (lastRestoreDebounceTs == 0L || (now - lastRestoreDebounceTs) >= MIN_DEBOUNCE_SAMPLE_GAP_MS) {
                    consecutiveRestoreTicks += 1
                    lastRestoreDebounceTs = now
                }

                if (consecutiveRestoreTicks >= REQUIRED_DEBOUNCE_TICKS && cooldownPassed) {
                    if (setSystemLowPowerMode(context, false)) {
                        p.edit()
                            .putBoolean(KEY_MANAGED_BY_VOLTPULSE, false)
                            .putString(KEY_ACTIVE_REASON, AutoPowerSaverReason.NONE.name)
                            .putLong(KEY_LAST_ACTION_TS, now)
                            .apply()
                        resetDebounceCounters()
                    }
                }
            } else {
                // Berada dalam zon histeresis (antara had aktif & had pulih)
                resetDebounceCounters()
            }
        }
    }

    private fun setSystemLowPowerMode(context: Context, enabled: Boolean): Boolean {
        return try {
            Settings.Global.putInt(
                context.contentResolver,
                SETTING_LOW_POWER,
                if (enabled) 1 else 0
            )
        } catch (_: SecurityException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    private fun resetDebounceCounters() {
        consecutiveTriggerTicks = 0
        consecutiveRestoreTicks = 0
        lastTriggerDebounceTs = 0L
        lastRestoreDebounceTs = 0L
    }

    private fun parseReason(raw: String?): AutoPowerSaverReason {
        if (raw.isNullOrBlank()) return AutoPowerSaverReason.NONE
        return try {
            AutoPowerSaverReason.valueOf(raw)
        } catch (_: IllegalArgumentException) {
            AutoPowerSaverReason.NONE
        }
    }
}
