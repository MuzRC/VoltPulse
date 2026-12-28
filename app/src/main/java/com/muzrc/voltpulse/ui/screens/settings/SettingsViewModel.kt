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
import com.muzrc.voltpulse.core.power.SystemPowerController
import com.muzrc.voltpulse.core.sensor.BatteryHealthCalculator
import com.muzrc.voltpulse.core.shizuku.ShizukuBridge
import com.muzrc.voltpulse.core.shizuku.ShizukuStatus
import com.muzrc.voltpulse.core.updater.ApkDownloadState
import com.muzrc.voltpulse.core.updater.AppUpdateInfo
import com.muzrc.voltpulse.core.updater.GitHubUpdateManager
import com.muzrc.voltpulse.core.usage.AppUsageTracker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

data class AppPermissionsState(
    val notificationGranted: Boolean = true,
    val usageStatsGranted: Boolean = false,
    val installUnknownAppsGranted: Boolean = false,
    val batteryOptimizationIgnored: Boolean = false,
    val writeSecureSettingsGranted: Boolean = false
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

    private val _permissionFeedback = MutableStateFlow<String?>(null)
    val permissionFeedback: StateFlow<String?> = _permissionFeedback.asStateFlow()

    private val _autoPowerConfig = MutableStateFlow(SystemPowerController.getConfig(application))
    val autoPowerConfig: StateFlow<AutoPowerSaverConfig> = _autoPowerConfig.asStateFlow()

    private val _autoPowerState = MutableStateFlow(SystemPowerController.getState(application))
    val autoPowerState: StateFlow<AutoPowerSaverState> = _autoPowerState.asStateFlow()

    private val _autoPowerFeedback = MutableStateFlow<String?>(null)
    val autoPowerFeedback: StateFlow<String?> = _autoPowerFeedback.asStateFlow()

    private val _kernelHardwareSummary = MutableStateFlow<String?>(null)
    val kernelHardwareSummary: StateFlow<String?> = _kernelHardwareSummary.asStateFlow()

    private val _updateStatusMessage = MutableStateFlow<String?>(null)
    val updateStatusMessage: StateFlow<String?> = _updateStatusMessage.asStateFlow()

    private val _availableUpdate = MutableStateFlow<AppUpdateInfo?>(null)
    val availableUpdate: StateFlow<AppUpdateInfo?> = _availableUpdate.asStateFlow()

    private val _isCheckingUpdate = MutableStateFlow(false)
    val isCheckingUpdate: StateFlow<Boolean> = _isCheckingUpdate.asStateFlow()

    val downloadState: StateFlow<ApkDownloadState> = GitHubUpdateManager.downloadState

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

        _permissionsState.value = AppPermissionsState(
            notificationGranted = notifGranted,
            usageStatsGranted = usageGranted,
            installUnknownAppsGranted = installGranted,
            batteryOptimizationIgnored = batteryIgnored,
            writeSecureSettingsGranted = writeSecureGranted
        )
        refreshAutoPowerState()
    }

    fun refreshAutoPowerState() {
        val ctx = getApplication<Application>()
        _autoPowerConfig.value = SystemPowerController.getConfig(ctx)
        _autoPowerState.value = SystemPowerController.getState(ctx)
    }

    fun updateLanguage(language: AppLanguage): Boolean {
        if (_selectedLanguage.value == language) return false
        val ctx = getApplication<Application>()
        LocaleHelper.saveLanguage(ctx, language)
        _selectedLanguage.value = language
        _updateStatusMessage.value = null
        _permissionFeedback.value = null
        _autoPowerFeedback.value = null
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

    fun notifyWriteSecureAdbCopied() {
        val ctx = getApplication<Application>()
        _permissionFeedback.value = LocaleHelper.getString(
            ctx,
            R.string.settings_perm_write_secure_adb_copied
        )
    }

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

    fun restoreManagedPowerSaverNow() {
        val ctx = getApplication<Application>()
        val restored = SystemPowerController.restoreIfManaged(ctx)
        refreshAutoPowerState()
        _autoPowerFeedback.value = if (restored) {
            LocaleHelper.getString(ctx, R.string.settings_autopower_restored_msg)
        } else {
            LocaleHelper.getString(ctx, R.string.settings_autopower_restore_failed)
        }
    }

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

    fun dismissUpdateDialog() {
        _availableUpdate.value = null
    }
}
