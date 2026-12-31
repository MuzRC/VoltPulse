package com.muzrc.voltpulse.ui.screens.settings

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.muzrc.voltpulse.R
import com.muzrc.voltpulse.core.locale.AppLanguage
import com.muzrc.voltpulse.core.locale.LocaleHelper
import com.muzrc.voltpulse.core.power.AutoPowerSaverConfig
import com.muzrc.voltpulse.core.power.AutoPowerSaverState
import com.muzrc.voltpulse.core.power.ChargeAlertConfig
import com.muzrc.voltpulse.core.power.SystemPowerController
import com.muzrc.voltpulse.core.sensor.BatteryHealthCalculator
import com.muzrc.voltpulse.core.shizuku.ShizukuBridge
import com.muzrc.voltpulse.core.shizuku.ShizukuStatus
import com.muzrc.voltpulse.core.updater.ApkDownloadState
import com.muzrc.voltpulse.core.updater.AppUpdateInfo
import com.muzrc.voltpulse.core.updater.GitHubUpdateManager
import com.muzrc.voltpulse.core.usage.AppUsageTracker
import com.muzrc.voltpulse.service.BatteryMonitorService
import com.muzrc.voltpulse.service.MonitorServiceStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

data class AppPermissionsState(
    val notificationGranted: Boolean = true,
    val usageStatsGranted: Boolean = false,
    val installUnknownAppsGranted: Boolean = false,
    val batteryOptimizationIgnored: Boolean = false,
    val writeSecureSettingsGranted: Boolean = false,
    val dumpPermissionGranted: Boolean = false
) {
    val grantedCount: Int
        get() = listOf(
            notificationGranted,
            usageStatsGranted,
            installUnknownAppsGranted,
            batteryOptimizationIgnored,
            writeSecureSettingsGranted
        ).count { it }

    val totalCount: Int get() = 5
    val allGranted: Boolean get() = grantedCount == totalCount
    val needsSuperGrant: Boolean get() = !allGranted || !dumpPermissionGranted
}

class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val _selectedLanguage = MutableStateFlow(LocaleHelper.getSavedLanguage(application))
    val selectedLanguage: StateFlow<AppLanguage> = _selectedLanguage.asStateFlow()

    private val _permissionsState = MutableStateFlow(AppPermissionsState())
    val permissionsState: StateFlow<AppPermissionsState> = _permissionsState.asStateFlow()

    private val _designCapacity = MutableStateFlow(
        BatteryHealthCalculator.getDesignCapacityMah(application).toInt().toString()
    )
    val designCapacity: StateFlow<String> = _designCapacity.asStateFlow()

    private val _shizukuStatus = MutableStateFlow(ShizukuBridge.getStatus(application))
    val shizukuStatus: StateFlow<ShizukuStatus> = _shizukuStatus.asStateFlow()

    private val _isGrantingWriteSecureSettings = MutableStateFlow(false)
    val isGrantingWriteSecureSettings: StateFlow<Boolean> = _isGrantingWriteSecureSettings.asStateFlow()

    private val _isRunningSuperGrant = MutableStateFlow(false)
    val isRunningSuperGrant: StateFlow<Boolean> = _isRunningSuperGrant.asStateFlow()

    private val _permissionFeedback = MutableStateFlow<String?>(null)
    val permissionFeedback: StateFlow<String?> = _permissionFeedback.asStateFlow()

    private val _autoPowerConfig = MutableStateFlow(SystemPowerController.getConfig(application))
    val autoPowerConfig: StateFlow<AutoPowerSaverConfig> = _autoPowerConfig.asStateFlow()

    private val _autoPowerState = MutableStateFlow(SystemPowerController.getState(application))
    val autoPowerState: StateFlow<AutoPowerSaverState> = _autoPowerState.asStateFlow()

    private val _autoPowerFeedback = MutableStateFlow<String?>(null)
    val autoPowerFeedback: StateFlow<String?> = _autoPowerFeedback.asStateFlow()

    private val _standbyBoosterFeedback = MutableStateFlow<String?>(null)
    val standbyBoosterFeedback: StateFlow<String?> = _standbyBoosterFeedback.asStateFlow()

    private val _deepDozeFeedback = MutableStateFlow<String?>(null)
    val deepDozeFeedback: StateFlow<String?> = _deepDozeFeedback.asStateFlow()

    private val _kernelHardwareSummary = MutableStateFlow<String?>(null)
    val kernelHardwareSummary: StateFlow<String?> = _kernelHardwareSummary.asStateFlow()

    private val _updateStatusMessage = MutableStateFlow<String?>(null)
    val updateStatusMessage: StateFlow<String?> = _updateStatusMessage.asStateFlow()

    private val _availableUpdate = MutableStateFlow<AppUpdateInfo?>(null)
    val availableUpdate: StateFlow<AppUpdateInfo?> = _availableUpdate.asStateFlow()

    private val _chargeAlertConfig = MutableStateFlow(SystemPowerController.getChargeAlertConfig(application))
    val chargeAlertConfig: StateFlow<ChargeAlertConfig> = _chargeAlertConfig.asStateFlow()

    private val _isInstallingViaShizuku = MutableStateFlow(false)
    val isInstallingViaShizuku: StateFlow<Boolean> = _isInstallingViaShizuku.asStateFlow()

    private val _isCheckingUpdate = MutableStateFlow(false)
    val isCheckingUpdate: StateFlow<Boolean> = _isCheckingUpdate.asStateFlow()

    val downloadState: StateFlow<ApkDownloadState> = GitHubUpdateManager.downloadState
    val monitorServiceStatus: StateFlow<MonitorServiceStatus> = BatteryMonitorService.serviceStatus

    init {
        refreshShizukuStatus()
        refreshPermissionsStatus()
        refreshAutoPowerState()
    }

    fun refreshPermissionsStatus() {
        val ctx = getApplication<Application>()
        val notifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                ctx,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        val usageGranted = AppUsageTracker.hasUsageStatsPermission(ctx)
        val installGranted = GitHubUpdateManager.canRequestPackageInstalls(ctx)
        val pm = ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val batteryIgnored = pm?.isIgnoringBatteryOptimizations(ctx.packageName) == true
        val writeSecureGranted = ShizukuBridge.hasWriteSecureSettingsPermission(ctx)
        val dumpGranted = ShizukuBridge.hasDumpPermission(ctx)

        _permissionsState.value = AppPermissionsState(
            notificationGranted = notifGranted,
            usageStatsGranted = usageGranted,
            installUnknownAppsGranted = installGranted,
            batteryOptimizationIgnored = batteryIgnored,
            writeSecureSettingsGranted = writeSecureGranted,
            dumpPermissionGranted = dumpGranted
        )
        refreshAutoPowerState()
    }

    fun refreshAutoPowerState() {
        val ctx = getApplication<Application>()
        _autoPowerConfig.value = SystemPowerController.getConfig(ctx)
        _autoPowerState.value = SystemPowerController.getState(ctx)
        _chargeAlertConfig.value = SystemPowerController.getChargeAlertConfig(ctx)
    }

    fun updateLanguage(language: AppLanguage): Boolean {
        if (_selectedLanguage.value == language) return false
        val ctx = getApplication<Application>()
        LocaleHelper.saveLanguage(ctx, language)
        _selectedLanguage.value = language
        _updateStatusMessage.value = null
        _permissionFeedback.value = null
        _autoPowerFeedback.value = null
        _standbyBoosterFeedback.value = null
        _deepDozeFeedback.value = null
        refreshShizukuStatus()
        return true
    }

    fun refreshShizukuStatus() {
        val ctx = getApplication<Application>()
        val status = ShizukuBridge.getStatus(ctx)
        _shizukuStatus.value = status

        if (status == ShizukuStatus.READY) {
            viewModelScope.launch {
                if (!ShizukuBridge.hasWriteSecureSettingsPermission(ctx)) {
                    val granted = ShizukuBridge.grantWriteSecureSettingsViaShizuku(ctx)
                    if (granted) {
                        refreshPermissionsStatus()
                    }
                }

                val hw = ShizukuBridge.readKernelBatteryHardware(ctx)
                val parts = mutableListOf<String>()
                hw.chargeFullMah?.let {
                    parts.add(LocaleHelper.getString(ctx, R.string.settings_kernel_charge_full, it.toInt()))
                }
                hw.chargeFullDesignMah?.let {
                    parts.add(LocaleHelper.getString(ctx, R.string.settings_kernel_design_cap, it.toInt()))
                }
                hw.cycleCount?.let {
                    parts.add(LocaleHelper.getString(ctx, R.string.settings_kernel_cycle_count, it))
                }
                hw.chargeType?.let {
                    parts.add(LocaleHelper.getString(ctx, R.string.settings_kernel_charge_type, it))
                }
                _kernelHardwareSummary.value = if (parts.isNotEmpty()) {
                    parts.joinToString(" • ")
                } else {
                    LocaleHelper.getString(ctx, R.string.settings_shizuku_ready_fallback)
                }
            }
        } else {
            _kernelHardwareSummary.value = null
        }
    }

    fun requestShizukuPermission() {
        ShizukuBridge.requestPermission()
    }

    fun grantWriteSecureSettingsViaShizuku() {
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            _isGrantingWriteSecureSettings.value = true
            _permissionFeedback.value = null
            try {
                val granted = ShizukuBridge.grantWriteSecureSettingsViaShizuku(ctx)
                refreshPermissionsStatus()
                _permissionFeedback.value = if (granted) {
                    LocaleHelper.getString(ctx, R.string.settings_perm_write_secure_grant_success)
                } else {
                    LocaleHelper.getString(ctx, R.string.settings_perm_write_secure_grant_fail)
                }
            } finally {
                _isGrantingWriteSecureSettings.value = false
            }
        }
    }

    fun runShizukuSuperGrant() {
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            _isRunningSuperGrant.value = true
            _permissionFeedback.value = null
            try {
                val res = ShizukuBridge.grantAllCorePermissionsViaShizuku(ctx)
                refreshPermissionsStatus()
                _permissionFeedback.value = if (res.shizukuReady) {
                    LocaleHelper.getString(
                        ctx,
                        R.string.settings_perm_super_grant_success,
                        res.coreGrantedCount
                    )
                } else {
                    LocaleHelper.getString(ctx, R.string.settings_perm_super_grant_fail)
                }
            } finally {
                _isRunningSuperGrant.value = false
            }
        }
    }

    fun notifyWriteSecureAdbCopied() {
        val ctx = getApplication<Application>()
        _permissionFeedback.value = LocaleHelper.getString(
            ctx,
            R.string.settings_perm_write_secure_adb_copied
        )
    }

    // --- Standby Booster (WRITE_SECURE_SETTINGS) ---

    fun applyStandbyBooster() {
        val ctx = getApplication<Application>()
        val applied = SystemPowerController.applyStandbyBooster(ctx)
        refreshAutoPowerState()
        val status = _autoPowerState.value.standbyBoosterStatus
        _standbyBoosterFeedback.value = if (applied) {
            LocaleHelper.getString(
                ctx,
                R.string.settings_standby_applied_msg,
                status.activeOptimizationsCount,
                status.totalOptimizationsCount
            )
        } else {
            LocaleHelper.getString(ctx, R.string.settings_standby_apply_failed)
        }
    }

    fun restoreStandbyBoosterDefaults() {
        val ctx = getApplication<Application>()
        val restored = SystemPowerController.restoreStandbyBoosterDefaults(ctx)
        refreshAutoPowerState()
        _standbyBoosterFeedback.value = if (restored) {
            LocaleHelper.getString(ctx, R.string.settings_standby_restored_msg)
        } else {
            LocaleHelper.getString(ctx, R.string.settings_standby_restore_failed)
        }
    }

    // --- Auto Power Saver Controls ---

    fun setAutoPowerEnabled(enabled: Boolean) {
        val ctx = getApplication<Application>()
        if (enabled && !ShizukuBridge.hasWriteSecureSettingsPermission(ctx)) {
            _autoPowerFeedback.value = LocaleHelper.getString(
                ctx,
                R.string.settings_autopower_perm_needed
            )
            refreshAutoPowerState()
            return
        }
        SystemPowerController.setEnabled(ctx, enabled)
        if (!enabled) {
            viewModelScope.launch {
                SystemPowerController.restoreRefreshRateIfManaged(ctx)
                refreshAutoPowerState()
            }
        }
        _autoPowerFeedback.value = null
        refreshAutoPowerState()
    }

    fun setAutoPowerOverheatEnabled(enabled: Boolean) {
        val ctx = getApplication<Application>()
        SystemPowerController.setOverheatTriggerEnabled(ctx, enabled)
        _autoPowerFeedback.value = null
        refreshAutoPowerState()
    }

    fun setAutoPowerLowBatteryEnabled(enabled: Boolean) {
        val ctx = getApplication<Application>()
        SystemPowerController.setLowBatteryTriggerEnabled(ctx, enabled)
        _autoPowerFeedback.value = null
        refreshAutoPowerState()
    }

    fun setReduceAnimationsEnabled(enabled: Boolean) {
        val ctx = getApplication<Application>()
        SystemPowerController.setReduceAnimationsEnabled(ctx, enabled)
        _autoPowerFeedback.value = null
        refreshAutoPowerState()
    }

    fun setReduceRefreshRateEnabled(enabled: Boolean) {
        val ctx = getApplication<Application>()
        SystemPowerController.setReduceRefreshRateEnabled(ctx, enabled)
        if (!enabled) {
            viewModelScope.launch {
                SystemPowerController.restoreRefreshRateIfManaged(ctx)
                refreshAutoPowerState()
            }
        }
        _autoPowerFeedback.value = null
        refreshAutoPowerState()
    }

    fun setManualOplusRefreshMode(mode: Int) {
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            val ok = SystemPowerController.setOplusRefreshModeManually(ctx, mode)
            refreshAutoPowerState()
            _autoPowerFeedback.value = if (ok) {
                val maxHz = _autoPowerState.value.maxSupportedRefreshRateHz.coerceAtLeast(90)
                val label = when (mode) {
                    SystemPowerController.OPLUS_REFRESH_MODE_HIGH -> "${maxHz}Hz"
                    SystemPowerController.OPLUS_REFRESH_MODE_60HZ -> "60Hz"
                    else -> LocaleHelper.getString(ctx, R.string.settings_autopower_refresh_mode_auto)
                }
                LocaleHelper.getString(ctx, R.string.settings_autopower_refresh_switched_msg, label)
            } else {
                LocaleHelper.getString(ctx, R.string.settings_autopower_refresh_switch_failed)
            }
        }
    }

    fun adjustOverheatTriggerTemp(deltaC: Float) {
        val ctx = getApplication<Application>()
        val cur = _autoPowerConfig.value
        val nextTrigger = (((cur.overheatTriggerTempC + deltaC) * 2f).roundToInt() / 2f).coerceIn(35.0f, 50.0f)
        val safeRestore = cur.overheatRestoreTempC.coerceAtMost((nextTrigger - 1.5f).coerceAtLeast(30.0f))
        SystemPowerController.setOverheatThresholds(ctx, nextTrigger, safeRestore)
        _autoPowerFeedback.value = null
        refreshAutoPowerState()
    }

    fun adjustOverheatRestoreTemp(deltaC: Float) {
        val ctx = getApplication<Application>()
        val cur = _autoPowerConfig.value
        val maxRestore = (cur.overheatTriggerTempC - 1.5f).coerceAtLeast(30.0f)
        val nextRestore = (((cur.overheatRestoreTempC + deltaC) * 2f).roundToInt() / 2f).coerceIn(30.0f, maxRestore)
        SystemPowerController.setOverheatThresholds(ctx, cur.overheatTriggerTempC, nextRestore)
        _autoPowerFeedback.value = null
        refreshAutoPowerState()
    }

    fun adjustLowBatteryTriggerLevel(deltaPct: Int) {
        val ctx = getApplication<Application>()
        val cur = _autoPowerConfig.value
        val nextTrigger = (cur.lowBatteryTriggerLevel + deltaPct).coerceIn(5, 40)
        val safeRestore = cur.lowBatteryRestoreLevel.coerceAtLeast((nextTrigger + 3).coerceAtMost(60))
        SystemPowerController.setLowBatteryThresholds(ctx, nextTrigger, safeRestore)
        _autoPowerFeedback.value = null
        refreshAutoPowerState()
    }

    fun adjustLowBatteryRestoreLevel(deltaPct: Int) {
        val ctx = getApplication<Application>()
        val cur = _autoPowerConfig.value
        val minRestore = (cur.lowBatteryTriggerLevel + 3).coerceAtMost(60)
        val nextRestore = (cur.lowBatteryRestoreLevel + deltaPct).coerceIn(minRestore, 60)
        SystemPowerController.setLowBatteryThresholds(ctx, cur.lowBatteryTriggerLevel, nextRestore)
        _autoPowerFeedback.value = null
        refreshAutoPowerState()
    }

    fun adjustCooldownMinutes(deltaMin: Int) {
        val ctx = getApplication<Application>()
        val cur = _autoPowerConfig.value
        val nextCooldown = (cur.cooldownMinutes + deltaMin).coerceIn(1, 30)
        SystemPowerController.setCooldownMinutes(ctx, nextCooldown)
        _autoPowerFeedback.value = null
        refreshAutoPowerState()
    }

    fun resetAutoPowerThresholdsToDefaults() {
        val ctx = getApplication<Application>()
        SystemPowerController.setOverheatThresholds(
            ctx,
            SystemPowerController.DEFAULT_OVERHEAT_TRIGGER_C,
            SystemPowerController.DEFAULT_OVERHEAT_RESTORE_C
        )
        SystemPowerController.setLowBatteryThresholds(
            ctx,
            SystemPowerController.DEFAULT_LOW_BATTERY_TRIGGER_PCT,
            SystemPowerController.DEFAULT_LOW_BATTERY_RESTORE_PCT
        )
        SystemPowerController.setCooldownMinutes(ctx, SystemPowerController.DEFAULT_COOLDOWN_MINUTES)
        refreshAutoPowerState()
        _autoPowerFeedback.value = LocaleHelper.getString(ctx, R.string.settings_autopower_reset_msg)
    }

    fun restoreManagedPowerSaverNow() {
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            val restored = SystemPowerController.restoreAllManagedControls(ctx)
            refreshAutoPowerState()
            _autoPowerFeedback.value = if (restored) {
                LocaleHelper.getString(ctx, R.string.settings_autopower_restored_msg)
            } else {
                LocaleHelper.getString(ctx, R.string.settings_autopower_restore_failed)
            }
        }
    }

    // --- Auto Deep Doze (Shizuku) ---

    fun setAutoDeepDozeEnabled(enabled: Boolean) {
        val ctx = getApplication<Application>()
        SystemPowerController.setAutoDeepDozeEnabled(ctx, enabled)
        if (!enabled) {
            viewModelScope.launch {
                SystemPowerController.unforceDeepDozeIfManaged(ctx)
                refreshAutoPowerState()
            }
        }
        _deepDozeFeedback.value = null
        refreshAutoPowerState()
    }

    fun setDeepDozeDelayMinutes(minutes: Int) {
        val ctx = getApplication<Application>()
        SystemPowerController.setDeepDozeDelayMinutes(ctx, minutes)
        _deepDozeFeedback.value = null
        refreshAutoPowerState()
    }

    fun unforceDeepDozeNow() {
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            val ok = SystemPowerController.unforceDeepDozeIfManaged(ctx)
            refreshAutoPowerState()
            _deepDozeFeedback.value = if (ok) {
                LocaleHelper.getString(ctx, R.string.settings_deepdoze_unforced_msg)
            } else {
                LocaleHelper.getString(ctx, R.string.settings_deepdoze_unforce_failed)
            }
        }
    }

    // --- Design Capacity & Updates ---

    fun updateDesignCapacityInput(value: String) {
        _designCapacity.value = value.filter { it.isDigit() }
    }

    fun saveDesignCapacity() {
        val ctx = getApplication<Application>()
        val parsed = _designCapacity.value.toFloatOrNull()
        if (parsed != null && parsed in 500f..20000f) {
            BatteryHealthCalculator.setManualDesignCapacityMah(ctx, parsed)
            _updateStatusMessage.value = LocaleHelper.getString(
                ctx,
                R.string.settings_capacity_saved,
                parsed.toInt()
            )
        } else {
            _updateStatusMessage.value = LocaleHelper.getString(
                ctx,
                R.string.settings_capacity_invalid
            )
        }
    }

    fun checkForGitHubUpdate() {
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            _isCheckingUpdate.value = true
            _updateStatusMessage.value = null
            val result = GitHubUpdateManager.checkForUpdate(ctx)
            _isCheckingUpdate.value = false

            result.onSuccess { info ->
                if (info.isUpdateAvailable) {
                    _availableUpdate.value = info
                } else {
                    _updateStatusMessage.value = LocaleHelper.getString(
                        ctx,
                        R.string.settings_update_latest,
                        info.latestVersion
                    )
                }
            }.onFailure { err ->
                val errorText = err.message ?: LocaleHelper.getString(ctx, R.string.common_unknown_error)
                _updateStatusMessage.value = LocaleHelper.getString(
                    ctx,
                    R.string.settings_update_failed,
                    errorText
                )
            }
        }
    }

    fun startUpdateDownload(updateInfo: AppUpdateInfo) {
        _updateStatusMessage.value = null
        GitHubUpdateManager.startInAppDownload(getApplication(), updateInfo)
    }

    fun cancelUpdateDownload() {
        GitHubUpdateManager.cancelDownload(getApplication())
    }

    fun installDownloadedApk() {
        val ctx = getApplication<Application>()
        val path = downloadState.value.apkFilePath
        if (path.isNullOrBlank()) {
            _updateStatusMessage.value = LocaleHelper.getString(ctx, R.string.settings_apk_missing)
            return
        }
        val apkFile = File(path)
        if (!apkFile.exists()) {
            _updateStatusMessage.value = LocaleHelper.getString(ctx, R.string.settings_apk_missing)
            GitHubUpdateManager.resetDownloadState()
            return
        }
        val launched = GitHubUpdateManager.installApkFile(ctx, apkFile)
        if (!launched) {
            _updateStatusMessage.value = LocaleHelper.getString(ctx, R.string.settings_install_perm_needed)
        }
    }


    // --- Amaran Pintar Had Cas & Suhu Cas ---

    fun setChargeLimitEnabled(enabled: Boolean) {
        val ctx = getApplication<Application>()
        SystemPowerController.setChargeLimitEnabled(ctx, enabled)
        _chargeAlertConfig.value = SystemPowerController.getChargeAlertConfig(ctx)
    }

    fun setChargeLimitPercent(percent: Int) {
        val ctx = getApplication<Application>()
        SystemPowerController.setChargeLimitPercent(ctx, percent)
        _chargeAlertConfig.value = SystemPowerController.getChargeAlertConfig(ctx)
    }

    fun setChargeTempAlertEnabled(enabled: Boolean) {
        val ctx = getApplication<Application>()
        SystemPowerController.setChargeTempAlertEnabled(ctx, enabled)
        _chargeAlertConfig.value = SystemPowerController.getChargeAlertConfig(ctx)
    }

    fun adjustChargeTempAlertC(deltaC: Float) {
        val ctx = getApplication<Application>()
        val cur = _chargeAlertConfig.value.chargeTempAlertC
        val nextTemp = (((cur + deltaC) * 2f).roundToInt() / 2f).coerceIn(36.0f, 46.0f)
        SystemPowerController.setChargeTempAlertC(ctx, nextTemp)
        _chargeAlertConfig.value = SystemPowerController.getChargeAlertConfig(ctx)
    }

    fun installDownloadedApkViaShizuku() {
        val ctx = getApplication<Application>()
        val path = downloadState.value.apkFilePath
        if (path.isNullOrBlank()) {
            _updateStatusMessage.value = LocaleHelper.getString(ctx, R.string.settings_apk_missing)
            return
        }
        val apkFile = File(path)
        if (!apkFile.exists()) {
            _updateStatusMessage.value = LocaleHelper.getString(ctx, R.string.settings_apk_missing)
            GitHubUpdateManager.resetDownloadState()
            return
        }

        viewModelScope.launch {
            _isInstallingViaShizuku.value = true
            _updateStatusMessage.value = LocaleHelper.getString(ctx, R.string.update_dialog_shizuku_installing)
            try {
                val res = GitHubUpdateManager.installApkViaShizuku(ctx, apkFile)
                res.onSuccess {
                    _updateStatusMessage.value = LocaleHelper.getString(
                        ctx,
                        R.string.settings_shizuku_install_success,
                        downloadState.value.version
                    )
                }.onFailure { err ->
                    val errText = err.message ?: LocaleHelper.getString(ctx, R.string.common_unknown_error)
                    _updateStatusMessage.value = LocaleHelper.getString(
                        ctx,
                        R.string.settings_shizuku_install_failed,
                        errText
                    )
                }
            } finally {
                _isInstallingViaShizuku.value = false
            }
        }
    }

    fun dismissUpdateDialog() {
        _availableUpdate.value = null
    }
}
