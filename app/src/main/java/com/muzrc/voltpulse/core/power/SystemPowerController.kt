package com.muzrc.voltpulse.core.power

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.os.PowerManager
import android.provider.Settings
import android.view.Display
import androidx.core.content.ContextCompat
import com.muzrc.voltpulse.core.sensor.BatteryTelemetrySnapshot
import com.muzrc.voltpulse.core.shizuku.ShizukuBridge
import kotlin.math.roundToInt

enum class AutoPowerSaverReason {
    NONE,
    OVERHEAT,
    LOW_BATTERY,
    OVERHEAT_AND_LOW_BATTERY
}

data class StandbyBoosterStatus(
    val wifiScanDisabled: Boolean = false,
    val bleScanDisabled: Boolean = false,
    val adaptiveBatteryEnabled: Boolean = false,
    val appStandbyEnabled: Boolean = false,
    val cachedAppsFreezerEnabled: Boolean = false,
    val hasBackupToRestore: Boolean = false
) {
    val activeOptimizationsCount: Int
        get() = listOf(
            wifiScanDisabled,
            bleScanDisabled,
            adaptiveBatteryEnabled,
            appStandbyEnabled,
            cachedAppsFreezerEnabled
        ).count { it }

    val totalOptimizationsCount: Int get() = 5
    val isFullyOptimized: Boolean get() = activeOptimizationsCount == totalOptimizationsCount
}

data class AutoPowerSaverConfig(
    val enabled: Boolean = false,
    val overheatTriggerEnabled: Boolean = true,
    val overheatTriggerTempC: Float = SystemPowerController.DEFAULT_OVERHEAT_TRIGGER_C,
    val overheatRestoreTempC: Float = SystemPowerController.DEFAULT_OVERHEAT_RESTORE_C,
    val lowBatteryTriggerEnabled: Boolean = true,
    val lowBatteryTriggerLevel: Int = SystemPowerController.DEFAULT_LOW_BATTERY_TRIGGER_PCT,
    val lowBatteryRestoreLevel: Int = SystemPowerController.DEFAULT_LOW_BATTERY_RESTORE_PCT,
    val cooldownMinutes: Int = SystemPowerController.DEFAULT_COOLDOWN_MINUTES,
    val reduceAnimationsEnabled: Boolean = true,
    val reduceRefreshRateEnabled: Boolean = true,
    val autoDeepDozeEnabled: Boolean = false,
    val deepDozeDelayMinutes: Int = SystemPowerController.DEFAULT_DEEP_DOZE_DELAY_MINUTES
)


data class ChargeAlertConfig(
    val chargeLimitEnabled: Boolean = false,
    val chargeLimitPercent: Int = SystemPowerController.DEFAULT_CHARGE_LIMIT_PCT,
    val chargeTempAlertEnabled: Boolean = true,
    val chargeTempAlertC: Float = SystemPowerController.DEFAULT_CHARGE_TEMP_ALERT_C
)

data class AutoPowerSaverState(
    val hasPermission: Boolean = false,
    val systemLowPowerActive: Boolean = false,
    val managedByVoltPulse: Boolean = false,
    val activeReason: AutoPowerSaverReason = AutoPowerSaverReason.NONE,
    val lastActionTimestamp: Long = 0L,
    val maxSupportedRefreshRateHz: Int = 60,
    val supportedRefreshRatesHz: List<Int> = listOf(60),
    val supportsOplusSecureRefreshRate: Boolean = false,
    val currentOplusRefreshMode: Int = -1,
    val animationsManaged: Boolean = false,
    val refreshRateManaged: Boolean = false,
    val deepDozeForcedByVoltPulse: Boolean = false,
    val standbyBoosterStatus: StandbyBoosterStatus = StandbyBoosterStatus()
) {
    val supportsHighRefreshRate: Boolean
        get() = maxSupportedRefreshRateHz > 60 || supportsOplusSecureRefreshRate
}

object SystemPowerController {

    private const val PREFS_NAME = "voltpulse_auto_power_prefs"

    // Tetapan sistem Settings.Global (WRITE_SECURE_SETTINGS)
    private const val SETTING_LOW_POWER = "low_power"
    private const val SETTING_WIFI_SCAN_ALWAYS = "wifi_scan_always_enabled"
    private const val SETTING_BLE_SCAN_ALWAYS = "ble_scan_always_enabled"
    private const val SETTING_ADAPTIVE_BATTERY = "adaptive_battery_management_enabled"
    private const val SETTING_APP_STANDBY = "app_standby_enabled"
    private const val SETTING_CACHED_APPS_FREEZER = "cached_apps_freezer"
    private const val SETTING_WINDOW_ANIM = Settings.Global.WINDOW_ANIMATION_SCALE
    private const val SETTING_TRANSITION_ANIM = Settings.Global.TRANSITION_ANIMATION_SCALE
    private const val SETTING_ANIMATOR_ANIM = Settings.Global.ANIMATOR_DURATION_SCALE

    // Tetapan sistem Settings.Secure khas Realme UI / ColorOS / OPlus (WRITE_SECURE_SETTINGS)
    private const val SETTING_OPLUS_REFRESH_RATE = "oplus_customize_screen_refresh_rate"
    const val OPLUS_REFRESH_MODE_AUTO = 0
    const val OPLUS_REFRESH_MODE_HIGH = 1
    const val OPLUS_REFRESH_MODE_60HZ = 2

    // Kunci konfigurasi
    private const val KEY_ENABLED = "auto_power_enabled"
    private const val KEY_OVERHEAT_ENABLED = "overheat_trigger_enabled"
    private const val KEY_OVERHEAT_TRIGGER_C = "overheat_trigger_temp_c"
    private const val KEY_OVERHEAT_RESTORE_C = "overheat_restore_temp_c"
    private const val KEY_LOW_BATT_ENABLED = "low_batt_trigger_enabled"
    private const val KEY_LOW_BATT_TRIGGER_PCT = "low_batt_trigger_pct"
    private const val KEY_LOW_BATT_RESTORE_PCT = "low_batt_restore_pct"
    private const val KEY_COOLDOWN_MINUTES = "cooldown_minutes"
    private const val KEY_REDUCE_ANIMATIONS = "reduce_animations_enabled"
    private const val KEY_REDUCE_REFRESH_RATE = "reduce_refresh_rate_enabled"
    private const val KEY_AUTO_DEEP_DOZE = "auto_deep_doze_enabled"
    private const val KEY_DEEP_DOZE_DELAY_MIN = "deep_doze_delay_minutes"

    // Kunci status pemilikan & sandaran nilai asal pengguna
    private const val KEY_MANAGED_BY_VOLTPULSE = "managed_by_voltpulse"
    private const val KEY_ACTIVE_REASON = "active_reason"
    private const val KEY_LAST_ACTION_TS = "last_action_timestamp"

    private const val KEY_ANIM_MANAGED = "anim_managed_by_voltpulse"
    private const val KEY_SAVED_WINDOW_ANIM = "saved_window_anim_scale"
    private const val KEY_SAVED_TRANSITION_ANIM = "saved_transition_anim_scale"
    private const val KEY_SAVED_ANIMATOR_ANIM = "saved_animator_anim_scale"

    private const val KEY_REFRESH_MANAGED = "refresh_managed_by_voltpulse"
    private const val KEY_SAVED_PEAK_REFRESH = "saved_peak_refresh_raw"
    private const val KEY_SAVED_MIN_REFRESH = "saved_min_refresh_raw"
    private const val KEY_OPLUS_REFRESH_MANAGED = "oplus_refresh_managed_by_voltpulse"
    private const val KEY_SAVED_OPLUS_REFRESH_MODE = "saved_oplus_refresh_mode"

    private const val KEY_DEEP_DOZE_FORCED = "deep_doze_forced_by_voltpulse"

    private const val KEY_STANDBY_BACKUP_SAVED = "standby_backup_saved"
    private const val KEY_ORIG_WIFI_SCAN = "orig_wifi_scan_always"
    private const val KEY_ORIG_BLE_SCAN = "orig_ble_scan_always"
    private const val KEY_ORIG_ADAPTIVE_BATT = "orig_adaptive_battery"
    private const val KEY_ORIG_APP_STANDBY = "orig_app_standby"
    private const val KEY_ORIG_FREEZER = "orig_cached_apps_freezer"

    private const val KEY_CHARGE_LIMIT_ENABLED = "charge_limit_alert_enabled"
    private const val KEY_CHARGE_LIMIT_PCT = "charge_limit_alert_pct"
    private const val KEY_CHARGE_TEMP_ALERT_ENABLED = "charge_temp_alert_enabled"
    private const val KEY_CHARGE_TEMP_ALERT_C = "charge_temp_alert_c"

    const val DEFAULT_CHARGE_LIMIT_PCT = 85
    const val DEFAULT_CHARGE_TEMP_ALERT_C = 40.0f

    const val DEFAULT_OVERHEAT_TRIGGER_C = 42.0f
    const val DEFAULT_OVERHEAT_RESTORE_C = 38.5f
    const val DEFAULT_LOW_BATTERY_TRIGGER_PCT = 15
    const val DEFAULT_LOW_BATTERY_RESTORE_PCT = 20
    const val DEFAULT_COOLDOWN_MINUTES = 3
    const val DEFAULT_DEEP_DOZE_DELAY_MINUTES = 5
    private const val POWER_SAVER_ANIMATION_SCALE = 0.5f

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

    fun getCurrentOplusRefreshRateMode(context: Context): Int {
        return try {
            Settings.Secure.getInt(context.contentResolver, SETTING_OPLUS_REFRESH_RATE, -1)
        } catch (_: Exception) {
            -1
        }
    }

    fun isOplusRefreshRateSupported(context: Context): Boolean {
        return getCurrentOplusRefreshRateMode(context) >= 0
    }

    fun detectSupportedRefreshRatesHz(context: Context): List<Int> {
        val detected = mutableSetOf<Int>()
        try {
            val dm = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
            val display = dm?.getDisplay(Display.DEFAULT_DISPLAY)
            display?.supportedModes?.forEach { mode ->
                val hz = mode.refreshRate.roundToInt()
                if (hz in 30..240) detected.add(hz)
            }
        } catch (_: Exception) {
        }

        // Semak kunci Realme UI / ColorOS jika skrin sedang terkunci pada 60Hz semasa disemak
        if (isOplusRefreshRateSupported(context)) {
            val cr = context.contentResolver
            val minSysHz = try {
                Settings.System.getFloat(cr, "min_refresh_rate", 0f).roundToInt()
            } catch (_: Exception) {
                0
            }
            val peakSysHz = try {
                Settings.System.getFloat(cr, "peak_refresh_rate", 0f).roundToInt()
            } catch (_: Exception) {
                0
            }
            if (minSysHz in 61..240) detected.add(minSysHz)
            if (peakSysHz in 61..240) detected.add(peakSysHz)
            if ((detected.maxOrNull() ?: 60) <= 60) {
                detected.add(90)
            }
        }

        if (detected.isEmpty()) detected.add(60)
        return detected.sorted()
    }

    fun detectMaxSupportedRefreshRateHz(context: Context): Int {
        return detectSupportedRefreshRatesHz(context).maxOrNull() ?: 60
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
        val dozeDelay = p.getInt(KEY_DEEP_DOZE_DELAY_MIN, DEFAULT_DEEP_DOZE_DELAY_MINUTES)
            .coerceIn(2, 30)

        return AutoPowerSaverConfig(
            enabled = p.getBoolean(KEY_ENABLED, false),
            overheatTriggerEnabled = p.getBoolean(KEY_OVERHEAT_ENABLED, true),
            overheatTriggerTempC = triggerTemp,
            overheatRestoreTempC = restoreTemp,
            lowBatteryTriggerEnabled = p.getBoolean(KEY_LOW_BATT_ENABLED, true),
            lowBatteryTriggerLevel = triggerBatt,
            lowBatteryRestoreLevel = restoreBatt,
            cooldownMinutes = cooldownMin,
            reduceAnimationsEnabled = p.getBoolean(KEY_REDUCE_ANIMATIONS, true),
            reduceRefreshRateEnabled = p.getBoolean(KEY_REDUCE_REFRESH_RATE, true),
            autoDeepDozeEnabled = p.getBoolean(KEY_AUTO_DEEP_DOZE, false),
            deepDozeDelayMinutes = dozeDelay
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
        val safeDozeDelay = config.deepDozeDelayMinutes.coerceIn(2, 30)

        prefs(context).edit()
            .putBoolean(KEY_ENABLED, config.enabled)
            .putBoolean(KEY_OVERHEAT_ENABLED, config.overheatTriggerEnabled)
            .putFloat(KEY_OVERHEAT_TRIGGER_C, safeTriggerTemp)
            .putFloat(KEY_OVERHEAT_RESTORE_C, safeRestoreTemp)
            .putBoolean(KEY_LOW_BATT_ENABLED, config.lowBatteryTriggerEnabled)
            .putInt(KEY_LOW_BATT_TRIGGER_PCT, safeTriggerBatt)
            .putInt(KEY_LOW_BATT_RESTORE_PCT, safeRestoreBatt)
            .putInt(KEY_COOLDOWN_MINUTES, safeCooldown)
            .putBoolean(KEY_REDUCE_ANIMATIONS, config.reduceAnimationsEnabled)
            .putBoolean(KEY_REDUCE_REFRESH_RATE, config.reduceRefreshRateEnabled)
            .putBoolean(KEY_AUTO_DEEP_DOZE, config.autoDeepDozeEnabled)
            .putInt(KEY_DEEP_DOZE_DELAY_MIN, safeDozeDelay)
            .apply()

        if (!config.enabled) {
            resetDebounceCounters()
            restoreIfManaged(context)
        } else {
            if (!config.reduceAnimationsEnabled) {
                restoreAnimationScalesIfManaged(context)
            }
            if (!config.reduceRefreshRateEnabled) {
                restoreOplusRefreshRateIfManaged(context)
            }
        }
    }

    @Synchronized
    fun setEnabled(context: Context, enabled: Boolean) {
        saveConfig(context, getConfig(context).copy(enabled = enabled))
    }

    @Synchronized
    fun setOverheatTriggerEnabled(context: Context, enabled: Boolean) {
        saveConfig(context, getConfig(context).copy(overheatTriggerEnabled = enabled))
    }

    @Synchronized
    fun setLowBatteryTriggerEnabled(context: Context, enabled: Boolean) {
        saveConfig(context, getConfig(context).copy(lowBatteryTriggerEnabled = enabled))
    }

    @Synchronized
    fun setReduceAnimationsEnabled(context: Context, enabled: Boolean) {
        saveConfig(context, getConfig(context).copy(reduceAnimationsEnabled = enabled))
    }

    @Synchronized
    fun setReduceRefreshRateEnabled(context: Context, enabled: Boolean) {
        saveConfig(context, getConfig(context).copy(reduceRefreshRateEnabled = enabled))
    }

    @Synchronized
    fun setAutoDeepDozeEnabled(context: Context, enabled: Boolean) {
        saveConfig(context, getConfig(context).copy(autoDeepDozeEnabled = enabled))
    }

    @Synchronized
    fun setDeepDozeDelayMinutes(context: Context, minutes: Int) {
        saveConfig(context, getConfig(context).copy(deepDozeDelayMinutes = minutes))
    }

    @Synchronized
    fun setOverheatThresholds(context: Context, triggerTempC: Float, restoreTempC: Float) {
        saveConfig(
            context,
            getConfig(context).copy(
                overheatTriggerTempC = triggerTempC,
                overheatRestoreTempC = restoreTempC
            )
        )
    }

    @Synchronized
    fun setLowBatteryThresholds(context: Context, triggerLevel: Int, restoreLevel: Int) {
        saveConfig(
            context,
            getConfig(context).copy(
                lowBatteryTriggerLevel = triggerLevel,
                lowBatteryRestoreLevel = restoreLevel
            )
        )
    }

    @Synchronized
    fun setCooldownMinutes(context: Context, minutes: Int) {
        saveConfig(context, getConfig(context).copy(cooldownMinutes = minutes))
    }


    // --- Konfigurasi Amaran Had Cas & Suhu Cas Pintar ---

    fun getChargeAlertConfig(context: Context): ChargeAlertConfig {
        val p = prefs(context)
        val limitPct = p.getInt(KEY_CHARGE_LIMIT_PCT, DEFAULT_CHARGE_LIMIT_PCT).coerceIn(70, 100)
        val tempAlertC = p.getFloat(KEY_CHARGE_TEMP_ALERT_C, DEFAULT_CHARGE_TEMP_ALERT_C).coerceIn(36.0f, 46.0f)
        return ChargeAlertConfig(
            chargeLimitEnabled = p.getBoolean(KEY_CHARGE_LIMIT_ENABLED, false),
            chargeLimitPercent = limitPct,
            chargeTempAlertEnabled = p.getBoolean(KEY_CHARGE_TEMP_ALERT_ENABLED, true),
            chargeTempAlertC = tempAlertC
        )
    }

    @Synchronized
    fun saveChargeAlertConfig(context: Context, config: ChargeAlertConfig) {
        val safeLimit = config.chargeLimitPercent.coerceIn(70, 100)
        val safeTemp = config.chargeTempAlertC.coerceIn(36.0f, 46.0f)
        prefs(context).edit()
            .putBoolean(KEY_CHARGE_LIMIT_ENABLED, config.chargeLimitEnabled)
            .putInt(KEY_CHARGE_LIMIT_PCT, safeLimit)
            .putBoolean(KEY_CHARGE_TEMP_ALERT_ENABLED, config.chargeTempAlertEnabled)
            .putFloat(KEY_CHARGE_TEMP_ALERT_C, safeTemp)
            .apply()
    }

    @Synchronized
    fun setChargeLimitEnabled(context: Context, enabled: Boolean) {
        saveChargeAlertConfig(context, getChargeAlertConfig(context).copy(chargeLimitEnabled = enabled))
    }

    @Synchronized
    fun setChargeLimitPercent(context: Context, percent: Int) {
        saveChargeAlertConfig(context, getChargeAlertConfig(context).copy(chargeLimitPercent = percent))
    }

    @Synchronized
    fun setChargeTempAlertEnabled(context: Context, enabled: Boolean) {
        saveChargeAlertConfig(context, getChargeAlertConfig(context).copy(chargeTempAlertEnabled = enabled))
    }

    @Synchronized
    fun setChargeTempAlertC(context: Context, tempC: Float) {
        saveChargeAlertConfig(context, getChargeAlertConfig(context).copy(chargeTempAlertC = tempC))
    }

    fun readStandbyBoosterStatus(context: Context): StandbyBoosterStatus {
        val cr = context.contentResolver
        val p = prefs(context)
        val wifiScan = try {
            Settings.Global.getInt(cr, SETTING_WIFI_SCAN_ALWAYS, 1)
        } catch (_: Exception) {
            1
        }
        val bleScan = try {
            Settings.Global.getInt(cr, SETTING_BLE_SCAN_ALWAYS, 1)
        } catch (_: Exception) {
            1
        }
        val adaptiveBatt = try {
            Settings.Global.getInt(cr, SETTING_ADAPTIVE_BATTERY, 0)
        } catch (_: Exception) {
            0
        }
        val appStandby = try {
            Settings.Global.getInt(cr, SETTING_APP_STANDBY, 1)
        } catch (_: Exception) {
            1
        }
        val freezer = try {
            Settings.Global.getString(cr, SETTING_CACHED_APPS_FREEZER).orEmpty()
        } catch (_: Exception) {
            ""
        }

        return StandbyBoosterStatus(
            wifiScanDisabled = wifiScan == 0,
            bleScanDisabled = bleScan == 0,
            adaptiveBatteryEnabled = adaptiveBatt == 1,
            appStandbyEnabled = appStandby == 1,
            cachedAppsFreezerEnabled = freezer.equals("enabled", ignoreCase = true),
            hasBackupToRestore = p.getBoolean(KEY_STANDBY_BACKUP_SAVED, false)
        )
    }

    /**
     * Standby Booster (WRITE_SECURE_SETTINGS): mengoptimumkan tetapan sistem untuk kurangkan
     * kehabisan bateri semasa skrin padam sambil menyimpan sandaran nilai asal pengguna.
     */
    @Synchronized
    fun applyStandbyBooster(context: Context): Boolean {
        if (!hasWriteSecureSettingsPermission(context)) return false
        val cr = context.contentResolver
        val p = prefs(context)

        if (!p.getBoolean(KEY_STANDBY_BACKUP_SAVED, false)) {
            val origWifi = try { Settings.Global.getInt(cr, SETTING_WIFI_SCAN_ALWAYS, 1) } catch (_: Exception) { 1 }
            val origBle = try { Settings.Global.getInt(cr, SETTING_BLE_SCAN_ALWAYS, 1) } catch (_: Exception) { 1 }
            val origAdaptive = try { Settings.Global.getInt(cr, SETTING_ADAPTIVE_BATTERY, 1) } catch (_: Exception) { 1 }
            val origStandby = try { Settings.Global.getInt(cr, SETTING_APP_STANDBY, 1) } catch (_: Exception) { 1 }
            val origFreezer = try { Settings.Global.getString(cr, SETTING_CACHED_APPS_FREEZER) ?: "default" } catch (_: Exception) { "default" }

            p.edit()
                .putBoolean(KEY_STANDBY_BACKUP_SAVED, true)
                .putInt(KEY_ORIG_WIFI_SCAN, origWifi)
                .putInt(KEY_ORIG_BLE_SCAN, origBle)
                .putInt(KEY_ORIG_ADAPTIVE_BATT, origAdaptive)
                .putInt(KEY_ORIG_APP_STANDBY, origStandby)
                .putString(KEY_ORIG_FREEZER, origFreezer)
                .apply()
        }

        var anySuccess = false
        anySuccess = putGlobalIntSafe(context, SETTING_WIFI_SCAN_ALWAYS, 0) || anySuccess
        anySuccess = putGlobalIntSafe(context, SETTING_BLE_SCAN_ALWAYS, 0) || anySuccess
        anySuccess = putGlobalIntSafe(context, SETTING_ADAPTIVE_BATTERY, 1) || anySuccess
        anySuccess = putGlobalIntSafe(context, SETTING_APP_STANDBY, 1) || anySuccess
        anySuccess = putGlobalStringSafe(context, SETTING_CACHED_APPS_FREEZER, "enabled") || anySuccess
        return anySuccess
    }

    /**
     * Memulihkan tetapan asal pengguna sebelum Standby Booster diterapkan.
     */
    @Synchronized
    fun restoreStandbyBoosterDefaults(context: Context): Boolean {
        if (!hasWriteSecureSettingsPermission(context)) return false
        val p = prefs(context)
        if (!p.getBoolean(KEY_STANDBY_BACKUP_SAVED, false)) return false

        val origWifi = p.getInt(KEY_ORIG_WIFI_SCAN, 1)
        val origBle = p.getInt(KEY_ORIG_BLE_SCAN, 1)
        val origAdaptive = p.getInt(KEY_ORIG_ADAPTIVE_BATT, 1)
        val origStandby = p.getInt(KEY_ORIG_APP_STANDBY, 1)
        val origFreezer = p.getString(KEY_ORIG_FREEZER, "default") ?: "default"

        var anySuccess = false
        anySuccess = putGlobalIntSafe(context, SETTING_WIFI_SCAN_ALWAYS, origWifi) || anySuccess
        anySuccess = putGlobalIntSafe(context, SETTING_BLE_SCAN_ALWAYS, origBle) || anySuccess
        anySuccess = putGlobalIntSafe(context, SETTING_ADAPTIVE_BATTERY, origAdaptive) || anySuccess
        anySuccess = putGlobalIntSafe(context, SETTING_APP_STANDBY, origStandby) || anySuccess
        anySuccess = putGlobalStringSafe(context, SETTING_CACHED_APPS_FREEZER, origFreezer) || anySuccess

        if (anySuccess) {
            p.edit().putBoolean(KEY_STANDBY_BACKUP_SAVED, false).apply()
        }
        return anySuccess
    }

    fun getState(context: Context): AutoPowerSaverState {
        val p = prefs(context)
        val managed = p.getBoolean(KEY_MANAGED_BY_VOLTPULSE, false)
        val reason = parseReason(p.getString(KEY_ACTIVE_REASON, null))
        val lastTs = p.getLong(KEY_LAST_ACTION_TS, 0L)
        val rates = detectSupportedRefreshRatesHz(context)
        val maxHz = rates.maxOrNull() ?: 60
        val oplusMode = getCurrentOplusRefreshRateMode(context)
        val oplusSupported = oplusMode >= 0
        val refreshManagedAny = p.getBoolean(KEY_REFRESH_MANAGED, false) ||
            p.getBoolean(KEY_OPLUS_REFRESH_MANAGED, false)

        return AutoPowerSaverState(
            hasPermission = hasWriteSecureSettingsPermission(context),
            systemLowPowerActive = isSystemLowPowerEnabled(context),
            managedByVoltPulse = managed,
            activeReason = if (managed) reason else AutoPowerSaverReason.NONE,
            lastActionTimestamp = lastTs,
            maxSupportedRefreshRateHz = maxHz,
            supportedRefreshRatesHz = rates,
            supportsOplusSecureRefreshRate = oplusSupported,
            currentOplusRefreshMode = oplusMode,
            animationsManaged = p.getBoolean(KEY_ANIM_MANAGED, false),
            refreshRateManaged = refreshManagedAny,
            deepDozeForcedByVoltPulse = p.getBoolean(KEY_DEEP_DOZE_FORCED, false),
            standbyBoosterStatus = readStandbyBoosterStatus(context)
        )
    }

    /**
     * Memulihkan mod jimat kuasa sistem & skala animasi (WRITE_SECURE_SETTINGS) hanya jika VoltPulse yang mengaktifkannya.
     */
    @Synchronized
    fun restoreIfManaged(context: Context): Boolean {
        val p = prefs(context)
        val managed = p.getBoolean(KEY_MANAGED_BY_VOLTPULSE, false)
        val animManaged = p.getBoolean(KEY_ANIM_MANAGED, false)
        val oplusRefreshManaged = p.getBoolean(KEY_OPLUS_REFRESH_MANAGED, false)
        if (!managed && !animManaged && !oplusRefreshManaged) return false

        val hasPerm = hasWriteSecureSettingsPermission(context)
        val restoredLowPower = if (managed && hasPerm && isSystemLowPowerEnabled(context)) {
            setSystemLowPowerMode(context, false)
        } else {
            true
        }

        if (animManaged) {
            restoreAnimationScalesIfManaged(context)
        }

        val restoredOplus = if (oplusRefreshManaged) {
            restoreOplusRefreshRateIfManaged(context)
        } else {
            false
        }

        if (managed && (restoredLowPower || !hasPerm)) {
            p.edit()
                .putBoolean(KEY_MANAGED_BY_VOLTPULSE, false)
                .putString(KEY_ACTIVE_REASON, AutoPowerSaverReason.NONE.name)
                .putLong(KEY_LAST_ACTION_TS, System.currentTimeMillis())
                .apply()
            resetDebounceCounters()
        }
        return restoredLowPower || restoredOplus
    }

    /**
     * Memulihkan semua lapisan kawalan termasuk kadar segar skrin (Refresh Rate) & Deep Doze (Shizuku).
     */
    suspend fun restoreAllManagedControls(context: Context): Boolean {
        val baseRestored = restoreIfManaged(context)
        val refreshRestored = restoreRefreshRateIfManaged(context)
        val dozeRestored = unforceDeepDozeIfManaged(context)
        return baseRestored || refreshRestored || dozeRestored
    }

    /**
     * Enjin automasi WRITE_SECURE_SETTINGS (berjalan 24/7 walaupun Shizuku berhenti):
     * Mengurus Penjimat Bateri sistem & pengurangan skala animasi semasa terlalu panas / bateri rendah.
     */
    @Synchronized
    fun evaluateTelemetry(context: Context, snapshot: BatteryTelemetrySnapshot) {
        val config = getConfig(context)
        val p = prefs(context)
        val managedByApp = p.getBoolean(KEY_MANAGED_BY_VOLTPULSE, false)
        val hasPerm = hasWriteSecureSettingsPermission(context)

        if (!config.enabled) {
            resetDebounceCounters()
            if (managedByApp || p.getBoolean(KEY_ANIM_MANAGED, false) || p.getBoolean(KEY_OPLUS_REFRESH_MANAGED, false)) {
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
        // dan pulihkan animasi serta mulakan tempoh cooldown.
        if (managedByApp && !systemLowPower) {
            restoreAnimationScalesIfManaged(context)
            restoreOplusRefreshRateIfManaged(context)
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
                        if (config.reduceAnimationsEnabled) {
                            applyReducedAnimationScales(context)
                        }
                        if (config.reduceRefreshRateEnabled && isOplusRefreshRateSupported(context)) {
                            applyOplus60HzCap(context)
                        }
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
                if (config.reduceAnimationsEnabled && !p.getBoolean(KEY_ANIM_MANAGED, false)) {
                    applyReducedAnimationScales(context)
                }
                if (config.reduceRefreshRateEnabled &&
                    isOplusRefreshRateSupported(context) &&
                    !p.getBoolean(KEY_OPLUS_REFRESH_MANAGED, false)
                ) {
                    applyOplus60HzCap(context)
                }
            } else if (shouldRestore) {
                if (lastRestoreDebounceTs == 0L || (now - lastRestoreDebounceTs) >= MIN_DEBOUNCE_SAMPLE_GAP_MS) {
                    consecutiveRestoreTicks += 1
                    lastRestoreDebounceTs = now
                }

                if (consecutiveRestoreTicks >= REQUIRED_DEBOUNCE_TICKS && cooldownPassed) {
                    if (setSystemLowPowerMode(context, false)) {
                        restoreAnimationScalesIfManaged(context)
                        restoreOplusRefreshRateIfManaged(context)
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

    /**
     * Enjin automasi lanjutan berasaskan Shizuku:
     * 1. Menurunkan kadar segar skrin ke 60Hz (bagi skrin 90Hz/120Hz+) apabila perlindungan aktif
     *    dan memulihkan tepat ke kadar asal apabila pulih.
     * 2. Auto Deep Doze: memaksa mod Deep Idle selepas skrin padam melebihi tempoh ditetapkan
     *    semasa tidak mengecas, dan nyahpaksa serta-merta apabila skrin menyala/mengecas.
     */
    suspend fun evaluateShizukuAutomations(
        context: Context,
        snapshot: BatteryTelemetrySnapshot,
        screenOffSinceTimestamp: Long
    ) {
        val config = getConfig(context)
        val p = prefs(context)
        val managedPowerSaver = p.getBoolean(KEY_MANAGED_BY_VOLTPULSE, false)
        val refreshManaged = p.getBoolean(KEY_REFRESH_MANAGED, false)
        val maxHz = detectMaxSupportedRefreshRateHz(context)

        // 1. Kawalan Refresh Rate dinamik:
        //    - Realme UI / ColorOS / OPlus: oplus_customize_screen_refresh_rate diurus terus via WRITE_SECURE_SETTINGS (24/7).
        //    - Jika Shizuku aktif, selaraskan juga peak_refresh_rate supaya tiada konflik pada ROM.
        val oplusSupported = isOplusRefreshRateSupported(context)
        val oplusManaged = p.getBoolean(KEY_OPLUS_REFRESH_MANAGED, false)
        val shouldCapViaShizuku = config.enabled &&
            config.reduceRefreshRateEnabled &&
            managedPowerSaver &&
            maxHz > 60 &&
            (!oplusSupported || oplusManaged)

        if (shouldCapViaShizuku) {
            if (!refreshManaged && ShizukuBridge.isReady(context)) {
                val currentRates = ShizukuBridge.readRefreshRateSettings(context)
                if (ShizukuBridge.setRefreshRateHz(context, 60.0f)) {
                    p.edit()
                        .putBoolean(KEY_REFRESH_MANAGED, true)
                        .putString(KEY_SAVED_PEAK_REFRESH, currentRates.peakRefreshRateRaw ?: "null")
                        .putString(KEY_SAVED_MIN_REFRESH, currentRates.minRefreshRateRaw ?: "null")
                        .apply()
                }
            }
        } else if (refreshManaged) {
            restoreRefreshRateIfManaged(context)
        }

        // 2. Enjin Auto Deep Doze selepas skrin padam
        val deepDozeForced = p.getBoolean(KEY_DEEP_DOZE_FORCED, false)
        if (!config.autoDeepDozeEnabled || snapshot.isScreenOn || snapshot.isCharging) {
            if (deepDozeForced) {
                unforceDeepDozeIfManaged(context)
            }
            return
        }

        if (!deepDozeForced && screenOffSinceTimestamp > 0L && ShizukuBridge.isReady(context)) {
            val now = snapshot.timestamp.takeIf { it > 0L } ?: System.currentTimeMillis()
            val delayMs = config.deepDozeDelayMinutes.coerceIn(2, 30) * 60_000L
            if ((now - screenOffSinceTimestamp) >= delayMs) {
                if (ShizukuBridge.forceDeepDoze(context)) {
                    p.edit().putBoolean(KEY_DEEP_DOZE_FORCED, true).apply()
                }
            }
        }
    }

    suspend fun restoreRefreshRateIfManaged(context: Context): Boolean {
        val oplusRestored = restoreOplusRefreshRateIfManaged(context)
        val p = prefs(context)
        if (!p.getBoolean(KEY_REFRESH_MANAGED, false)) return oplusRestored
        if (!ShizukuBridge.isReady(context)) return oplusRestored

        val savedPeak = p.getString(KEY_SAVED_PEAK_REFRESH, "null")
        val savedMin = p.getString(KEY_SAVED_MIN_REFRESH, "null")
        val maxHz = detectMaxSupportedRefreshRateHz(context)
        val ok = ShizukuBridge.restoreRefreshRateSettings(context, savedPeak, savedMin, maxHz)
        if (ok) {
            p.edit().putBoolean(KEY_REFRESH_MANAGED, false).apply()
        }
        return oplusRestored || ok
    }

    /**
     * Suis manual pantas kadar segar skrin Realme UI / ColorOS menerusi WRITE_SECURE_SETTINGS:
     * 0 = Auto, 1 = Tinggi (90Hz/maks), 2 = Standard (60Hz).
     * Jika Shizuku aktif, turut menyelaraskan peak_refresh_rate agar tiada sekatan silang.
     */
    suspend fun setOplusRefreshModeManually(context: Context, mode: Int): Boolean {
        if (!hasWriteSecureSettingsPermission(context) || !isOplusRefreshRateSupported(context)) {
            return false
        }
        val safeMode = when (mode) {
            OPLUS_REFRESH_MODE_AUTO,
            OPLUS_REFRESH_MODE_HIGH,
            OPLUS_REFRESH_MODE_60HZ -> mode
            else -> OPLUS_REFRESH_MODE_AUTO
        }

        val secureOk = putSecureIntSafe(context, SETTING_OPLUS_REFRESH_RATE, safeMode)
        if (!secureOk) return false

        // Pilihan manual pengguna mengatasi pemilikan automatik VoltPulse
        prefs(context).edit()
            .putBoolean(KEY_OPLUS_REFRESH_MANAGED, false)
            .putBoolean(KEY_REFRESH_MANAGED, false)
            .apply()

        if (ShizukuBridge.isReady(context)) {
            val maxHz = detectMaxSupportedRefreshRateHz(context).coerceAtLeast(90)
            when (safeMode) {
                OPLUS_REFRESH_MODE_60HZ -> {
                    ShizukuBridge.setRefreshRateHz(context, 60.0f)
                }
                OPLUS_REFRESH_MODE_HIGH -> {
                    ShizukuBridge.execShellDetailed(
                        "settings put system peak_refresh_rate ${maxHz}.0 && settings put system min_refresh_rate ${maxHz}.0"
                    )
                }
                OPLUS_REFRESH_MODE_AUTO -> {
                    ShizukuBridge.execShellDetailed(
                        "settings put system peak_refresh_rate ${maxHz}.0 && settings delete system min_refresh_rate 2>/dev/null || true"
                    )
                }
            }
        }
        return true
    }

    private fun applyOplus60HzCap(context: Context): Boolean {
        if (!hasWriteSecureSettingsPermission(context) || !isOplusRefreshRateSupported(context)) {
            return false
        }
        val p = prefs(context)
        val currentMode = getCurrentOplusRefreshRateMode(context)

        if (!p.getBoolean(KEY_OPLUS_REFRESH_MANAGED, false)) {
            // Jika pengguna sendiri sudah memilih 60Hz (mod 2), hormati pilihan manual dan jangan ambil alih
            if (currentMode == OPLUS_REFRESH_MODE_60HZ || currentMode < 0) {
                return false
            }
            p.edit().putInt(KEY_SAVED_OPLUS_REFRESH_MODE, currentMode).apply()
        }

        val ok = putSecureIntSafe(context, SETTING_OPLUS_REFRESH_RATE, OPLUS_REFRESH_MODE_60HZ)
        if (ok) {
            p.edit().putBoolean(KEY_OPLUS_REFRESH_MANAGED, true).apply()
        }
        return ok
    }

    @Synchronized
    fun restoreOplusRefreshRateIfManaged(context: Context): Boolean {
        val p = prefs(context)
        if (!p.getBoolean(KEY_OPLUS_REFRESH_MANAGED, false)) return false

        var restored = false
        if (hasWriteSecureSettingsPermission(context) && isOplusRefreshRateSupported(context)) {
            val savedMode = p.getInt(KEY_SAVED_OPLUS_REFRESH_MODE, OPLUS_REFRESH_MODE_HIGH)
                .takeIf { it >= 0 && it != OPLUS_REFRESH_MODE_60HZ }
                ?: OPLUS_REFRESH_MODE_HIGH
            restored = putSecureIntSafe(context, SETTING_OPLUS_REFRESH_RATE, savedMode)
        }
        p.edit().putBoolean(KEY_OPLUS_REFRESH_MANAGED, false).apply()
        return restored
    }

    suspend fun unforceDeepDozeIfManaged(context: Context): Boolean {
        val p = prefs(context)
        if (!p.getBoolean(KEY_DEEP_DOZE_FORCED, false)) return false

        val ok = if (ShizukuBridge.isReady(context)) {
            ShizukuBridge.unforceDeepDoze(context)
        } else {
            false
        }
        if (ok || !ShizukuBridge.isReady(context)) {
            p.edit().putBoolean(KEY_DEEP_DOZE_FORCED, false).apply()
        }
        return ok
    }

    private fun applyReducedAnimationScales(context: Context) {
        if (!hasWriteSecureSettingsPermission(context)) return
        val p = prefs(context)
        val cr = context.contentResolver

        if (!p.getBoolean(KEY_ANIM_MANAGED, false)) {
            val origWin = try { Settings.Global.getFloat(cr, SETTING_WINDOW_ANIM, 1.0f) } catch (_: Exception) { 1.0f }
            val origTrans = try { Settings.Global.getFloat(cr, SETTING_TRANSITION_ANIM, 1.0f) } catch (_: Exception) { 1.0f }
            val origAnim = try { Settings.Global.getFloat(cr, SETTING_ANIMATOR_ANIM, 1.0f) } catch (_: Exception) { 1.0f }

            // Hanya simpan dan turunkan jika skala asal lebih tinggi daripada sasaran
            if (origWin <= POWER_SAVER_ANIMATION_SCALE &&
                origTrans <= POWER_SAVER_ANIMATION_SCALE &&
                origAnim <= POWER_SAVER_ANIMATION_SCALE
            ) {
                return
            }

            p.edit()
                .putFloat(KEY_SAVED_WINDOW_ANIM, origWin)
                .putFloat(KEY_SAVED_TRANSITION_ANIM, origTrans)
                .putFloat(KEY_SAVED_ANIMATOR_ANIM, origAnim)
                .apply()
        }

        val ok1 = putGlobalFloatSafe(context, SETTING_WINDOW_ANIM, POWER_SAVER_ANIMATION_SCALE)
        val ok2 = putGlobalFloatSafe(context, SETTING_TRANSITION_ANIM, POWER_SAVER_ANIMATION_SCALE)
        val ok3 = putGlobalFloatSafe(context, SETTING_ANIMATOR_ANIM, POWER_SAVER_ANIMATION_SCALE)
        if (ok1 || ok2 || ok3) {
            p.edit().putBoolean(KEY_ANIM_MANAGED, true).apply()
        }
    }

    private fun restoreAnimationScalesIfManaged(context: Context) {
        val p = prefs(context)
        if (!p.getBoolean(KEY_ANIM_MANAGED, false)) return

        if (hasWriteSecureSettingsPermission(context)) {
            val origWin = p.getFloat(KEY_SAVED_WINDOW_ANIM, 1.0f)
            val origTrans = p.getFloat(KEY_SAVED_TRANSITION_ANIM, 1.0f)
            val origAnim = p.getFloat(KEY_SAVED_ANIMATOR_ANIM, 1.0f)

            putGlobalFloatSafe(context, SETTING_WINDOW_ANIM, origWin)
            putGlobalFloatSafe(context, SETTING_TRANSITION_ANIM, origTrans)
            putGlobalFloatSafe(context, SETTING_ANIMATOR_ANIM, origAnim)
        }
        p.edit().putBoolean(KEY_ANIM_MANAGED, false).apply()
    }

    private fun setSystemLowPowerMode(context: Context, enabled: Boolean): Boolean {
        return putGlobalIntSafe(context, SETTING_LOW_POWER, if (enabled) 1 else 0)
    }

    private fun putSecureIntSafe(context: Context, key: String, value: Int): Boolean {
        return try {
            Settings.Secure.putInt(context.contentResolver, key, value)
        } catch (_: SecurityException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    private fun putGlobalIntSafe(context: Context, key: String, value: Int): Boolean {
        return try {
            Settings.Global.putInt(context.contentResolver, key, value)
        } catch (_: SecurityException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    private fun putGlobalFloatSafe(context: Context, key: String, value: Float): Boolean {
        return try {
            Settings.Global.putFloat(context.contentResolver, key, value)
        } catch (_: SecurityException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    private fun putGlobalStringSafe(context: Context, key: String, value: String): Boolean {
        return try {
            Settings.Global.putString(context.contentResolver, key, value)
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
