package com.muzrc.voltpulse.ui.screens.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.muzrc.voltpulse.R
import com.muzrc.voltpulse.core.locale.AppLanguage
import com.muzrc.voltpulse.core.locale.LocaleHelper
import com.muzrc.voltpulse.core.sensor.BatteryHealthCalculator
import com.muzrc.voltpulse.core.shizuku.ShizukuBridge
import com.muzrc.voltpulse.core.shizuku.ShizukuStatus
import com.muzrc.voltpulse.core.updater.AppUpdateInfo
import com.muzrc.voltpulse.core.updater.GitHubUpdateManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val _selectedLanguage = MutableStateFlow(LocaleHelper.getSavedLanguage(application))
    val selectedLanguage: StateFlow<AppLanguage> = _selectedLanguage.asStateFlow()

    private val _designCapacity = MutableStateFlow(
        BatteryHealthCalculator.getDesignCapacityMah(application).toInt().toString()
    )
    val designCapacity: StateFlow<String> = _designCapacity.asStateFlow()

    private val _shizukuStatus = MutableStateFlow(ShizukuBridge.getStatus(application))
    val shizukuStatus: StateFlow<ShizukuStatus> = _shizukuStatus.asStateFlow()

    private val _kernelHardwareSummary = MutableStateFlow<String?>(null)
    val kernelHardwareSummary: StateFlow<String?> = _kernelHardwareSummary.asStateFlow()

    private val _updateStatusMessage = MutableStateFlow<String?>(null)
    val updateStatusMessage: StateFlow<String?> = _updateStatusMessage.asStateFlow()

    private val _availableUpdate = MutableStateFlow<AppUpdateInfo?>(null)
    val availableUpdate: StateFlow<AppUpdateInfo?> = _availableUpdate.asStateFlow()

    private val _isCheckingUpdate = MutableStateFlow(false)
    val isCheckingUpdate: StateFlow<Boolean> = _isCheckingUpdate.asStateFlow()

    init {
        refreshShizukuStatus()
    }

    fun updateLanguage(language: AppLanguage): Boolean {
        if (_selectedLanguage.value == language) return false
        val ctx = getApplication<Application>()
        LocaleHelper.saveLanguage(ctx, language)
        _selectedLanguage.value = language
        _updateStatusMessage.value = null
        refreshShizukuStatus()
        return true
    }

    fun refreshShizukuStatus() {
        val ctx = getApplication<Application>()
        val status = ShizukuBridge.getStatus(ctx)
        _shizukuStatus.value = status

        if (status == ShizukuStatus.READY) {
            viewModelScope.launch {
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

    fun dismissUpdateDialog() {
        _availableUpdate.value = null
    }
}
