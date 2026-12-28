package com.muzrc.voltpulse.ui.screens.settings

import android.Manifest
import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.muzrc.voltpulse.BuildConfig
import com.muzrc.voltpulse.R
import com.muzrc.voltpulse.VoltPulseApp
import com.muzrc.voltpulse.core.locale.AppLanguage
import com.muzrc.voltpulse.core.locale.LocaleHelper
import com.muzrc.voltpulse.core.power.AutoPowerSaverConfig
import com.muzrc.voltpulse.core.power.AutoPowerSaverReason
import com.muzrc.voltpulse.core.power.AutoPowerSaverState
import com.muzrc.voltpulse.core.shizuku.ShizukuStatus
import com.muzrc.voltpulse.core.updater.DownloadStatus
import com.muzrc.voltpulse.core.updater.GitHubUpdateManager
import com.muzrc.voltpulse.core.usage.AppUsageTracker
import com.muzrc.voltpulse.ui.components.UpdateDialog
import com.muzrc.voltpulse.ui.theme.AmoledBlack
import com.muzrc.voltpulse.ui.theme.ChargeGreen
import com.muzrc.voltpulse.ui.theme.DarkOutline
import com.muzrc.voltpulse.ui.theme.DarkSurface
import com.muzrc.voltpulse.ui.theme.DischargeAmber
import com.muzrc.voltpulse.ui.theme.ElectricCyan
import com.muzrc.voltpulse.ui.theme.OverheatRed
import com.muzrc.voltpulse.ui.theme.TextPrimary
import com.muzrc.voltpulse.ui.theme.TextSecondary
import java.io.File
import java.util.Locale

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel = viewModel()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val selectedLanguage by viewModel.selectedLanguage.collectAsState()
    val permissionsState by viewModel.permissionsState.collectAsState()
    val designCapacity by viewModel.designCapacity.collectAsState()
    val shizukuStatus by viewModel.shizukuStatus.collectAsState()
    val isGrantingWriteSecure by viewModel.isGrantingWriteSecureSettings.collectAsState()
    val permissionFeedback by viewModel.permissionFeedback.collectAsState()
    val autoPowerConfig by viewModel.autoPowerConfig.collectAsState()
    val autoPowerState by viewModel.autoPowerState.collectAsState()
    val autoPowerFeedback by viewModel.autoPowerFeedback.collectAsState()
    val kernelSummary by viewModel.kernelHardwareSummary.collectAsState()
    val statusMessage by viewModel.updateStatusMessage.collectAsState()
    val availableUpdate by viewModel.availableUpdate.collectAsState()
    val isChecking by viewModel.isCheckingUpdate.collectAsState()
    val downloadState by viewModel.downloadState.collectAsState()

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.refreshPermissionsStatus()
        if (granted) {
            (context.applicationContext as? VoltPulseApp)?.startMonitorServiceSafely()
        } else {
            openAppNotificationSettings(context)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshShizukuStatus()
                viewModel.refreshPermissionsStatus()
                viewModel.refreshAutoPowerState()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    availableUpdate?.let { updateInfo ->
        UpdateDialog(
            updateInfo = updateInfo,
            downloadState = downloadState,
            onDismiss = { viewModel.dismissUpdateDialog() },
            onConfirmDownload = { viewModel.startUpdateDownload(updateInfo) },
            onCancelDownload = { viewModel.cancelUpdateDownload() },
            onInstallApk = { viewModel.installDownloadedApk() }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.headlineSmall,
                color = TextPrimary
            )
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = DarkSurface),
                border = BorderStroke(1.dp, DarkOutline)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = stringResource(R.string.settings_language_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.settings_language_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    val options = listOf(
                        AppLanguage.SYSTEM to stringResource(R.string.settings_language_system),
                        AppLanguage.MALAY to stringResource(R.string.settings_language_ms),
                        AppLanguage.ENGLISH to stringResource(R.string.settings_language_en)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        options.forEach { (option, label) ->
                            val isSelected = selectedLanguage == option
                            if (isSelected) {
                                Button(
                                    onClick = {},
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = ElectricCyan,
                                        contentColor = AmoledBlack
                                    )
                                ) {
                                    Text(
                                        text = label,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            } else {
                                OutlinedButton(
                                    onClick = {
                                        if (viewModel.updateLanguage(option)) {
                                            (context.applicationContext as? VoltPulseApp)?.startMonitorServiceSafely()
                                            LocaleHelper.findActivity(context)?.recreate()
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                                    border = BorderStroke(1.dp, DarkOutline)
                                ) {
                                    Text(
                                        text = label,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            PermissionsCheckCard(
                permissionsState = permissionsState,
                shizukuStatus = shizukuStatus,
                isGrantingWriteSecure = isGrantingWriteSecure,
                permissionFeedback = permissionFeedback,
                onRequestNotification = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        openAppNotificationSettings(context)
                    }
                },
                onOpenUsageAccess = { AppUsageTracker.openUsageAccessSettings(context) },
                onOpenInstallUnknown = { GitHubUpdateManager.openUnknownSourcesSettings(context) },
                onOpenBatteryOptimization = { openBatteryOptimizationSettings(context) },
                onGrantWriteSecureSettings = {
                    if (shizukuStatus == ShizukuStatus.READY) {
                        viewModel.grantWriteSecureSettingsViaShizuku()
                    } else {
                        copyWriteSecureAdbCommand(context)
                        viewModel.notifyWriteSecureAdbCopied()
                    }
                },
                onRecheckAll = { viewModel.refreshPermissionsStatus() }
            )
        }

        item {
            val (badgeText, badgeColor) = when (shizukuStatus) {
                ShizukuStatus.READY -> stringResource(R.string.settings_shizuku_badge_ready) to ChargeGreen
                ShizukuStatus.PERMISSION_REQUIRED -> stringResource(R.string.settings_shizuku_badge_permission) to DischargeAmber
                ShizukuStatus.SERVICE_STOPPED -> stringResource(R.string.settings_shizuku_badge_stopped) to OverheatRed
                ShizukuStatus.NOT_INSTALLED -> stringResource(R.string.settings_shizuku_badge_not_installed) to TextSecondary
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = DarkSurface),
                border = BorderStroke(
                    1.dp,
                    if (shizukuStatus == ShizukuStatus.READY) ChargeGreen.copy(alpha = 0.45f) else DarkOutline
                )
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.settings_shizuku_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = badgeColor.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = badgeText,
                                style = MaterialTheme.typography.labelSmall,
                                color = badgeColor,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.settings_shizuku_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )

                    kernelSummary?.let { summary ->
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = summary,
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan
                        )
                    }

                    if (shizukuStatus == ShizukuStatus.PERMISSION_REQUIRED) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = { viewModel.requestShizukuPermission() },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ChargeGreen,
                                contentColor = AmoledBlack
                            )
                        ) {
                            Text(stringResource(R.string.settings_shizuku_btn_grant))
                        }
                    } else {
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(onClick = { viewModel.refreshShizukuStatus() }) {
                            Text(
                                text = stringResource(R.string.settings_shizuku_btn_recheck),
                                color = ElectricCyan
                            )
                        }
                    }
                }
            }
        }

        item {
            AutoPowerSaverCard(
                config = autoPowerConfig,
                state = autoPowerState,
                feedback = autoPowerFeedback,
                onMasterToggle = { viewModel.setAutoPowerEnabled(it) },
                onOverheatToggle = { viewModel.setAutoPowerOverheatEnabled(it) },
                onLowBatteryToggle = { viewModel.setAutoPowerLowBatteryEnabled(it) },
                onRestoreNow = { viewModel.restoreManagedPowerSaverNow() }
            )
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = DarkSurface),
                border = BorderStroke(1.dp, DarkOutline)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = stringResource(R.string.settings_design_cap_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.settings_design_cap_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = designCapacity,
                        onValueChange = { viewModel.updateDesignCapacityInput(it) },
                        label = { Text(stringResource(R.string.settings_design_cap_hint)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = { viewModel.saveDesignCapacity() },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricCyan,
                            contentColor = AmoledBlack
                        )
                    ) {
                        Text(stringResource(R.string.settings_design_cap_btn_save))
                    }
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = DarkSurface),
                border = BorderStroke(1.dp, DarkOutline)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = stringResource(R.string.settings_monitor_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.settings_monitor_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = {
                            (context.applicationContext as? VoltPulseApp)?.startMonitorServiceSafely()
                        }
                    ) {
                        Text(
                            text = stringResource(R.string.settings_monitor_btn_restart),
                            color = ChargeGreen
                        )
                    }
                }
            }
        }

        item {
            val isDownloading = downloadState.status == DownloadStatus.DOWNLOADING
            val isReadyToInstall = downloadState.status == DownloadStatus.COMPLETED &&
                downloadState.apkFilePath?.let { File(it).exists() } == true

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = DarkSurface),
                border = BorderStroke(
                    1.dp,
                    if (isReadyToInstall) ChargeGreen.copy(alpha = 0.45f) else DarkOutline
                )
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = stringResource(
                            R.string.settings_app_version,
                            BuildConfig.VERSION_NAME,
                            BuildConfig.VERSION_CODE
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.settings_repo_label, "MuzRC/VoltPulse"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    if (isDownloading) {
                        Text(
                            text = stringResource(R.string.updater_download_title, downloadState.version),
                            style = MaterialTheme.typography.labelMedium,
                            color = ElectricCyan,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        if (downloadState.totalBytes > 0L) {
                            LinearProgressIndicator(
                                progress = { (downloadState.progressPercent / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp),
                                color = ElectricCyan,
                                trackColor = DarkOutline
                            )
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp),
                                color = ElectricCyan,
                                trackColor = DarkOutline
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        val mbDone = String.format(Locale.US, "%.1f", downloadState.bytesDownloaded / (1024f * 1024f))
                        val progressLabel = if (downloadState.totalBytes > 0L) {
                            val mbTotal = String.format(Locale.US, "%.1f", downloadState.totalBytes / (1024f * 1024f))
                            stringResource(R.string.updater_progress_mb, downloadState.progressPercent, mbDone, mbTotal)
                        } else {
                            stringResource(R.string.updater_progress_unknown_mb, mbDone)
                        }
                        Text(
                            text = progressLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { viewModel.cancelUpdateDownload() },
                            border = BorderStroke(1.dp, OverheatRed)
                        ) {
                            Text(
                                text = stringResource(R.string.update_dialog_btn_cancel),
                                color = OverheatRed
                            )
                        }
                    } else {
                        Button(
                            onClick = { viewModel.checkForGitHubUpdate() },
                            enabled = !isChecking,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ElectricCyan,
                                contentColor = AmoledBlack
                            )
                        ) {
                            Text(
                                text = if (isChecking) {
                                    stringResource(R.string.settings_update_checking)
                                } else {
                                    stringResource(R.string.settings_update_btn_check)
                                }
                            )
                        }
                    }

                    if (isReadyToInstall) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = { viewModel.installDownloadedApk() },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ChargeGreen,
                                contentColor = AmoledBlack
                            )
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.settings_btn_install_ready_apk,
                                    downloadState.version
                                ),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (downloadState.status == DownloadStatus.FAILED && !downloadState.errorMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(
                                R.string.update_dialog_download_failed,
                                downloadState.errorMessage.orEmpty()
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = OverheatRed
                        )
                    }

                    statusMessage?.let { msg ->
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodyMedium,
                            color = ChargeGreen
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionsCheckCard(
    permissionsState: AppPermissionsState,
    shizukuStatus: ShizukuStatus,
    isGrantingWriteSecure: Boolean,
    permissionFeedback: String?,
    onRequestNotification: () -> Unit,
    onOpenUsageAccess: () -> Unit,
    onOpenInstallUnknown: () -> Unit,
    onOpenBatteryOptimization: () -> Unit,
    onGrantWriteSecureSettings: () -> Unit,
    onRecheckAll: () -> Unit
) {
    val summaryColor = if (permissionsState.allGranted) ChargeGreen else DischargeAmber
    val summaryText = if (permissionsState.allGranted) {
        stringResource(
            R.string.settings_perm_badge_all_ok,
            permissionsState.grantedCount,
            permissionsState.totalCount
        )
    } else {
        stringResource(
            R.string.settings_perm_badge_pending,
            permissionsState.grantedCount,
            permissionsState.totalCount
        )
    }

    val writeSecureBtnLabel = when {
        isGrantingWriteSecure -> stringResource(R.string.settings_perm_btn_granting)
        shizukuStatus == ShizukuStatus.READY -> stringResource(R.string.settings_perm_btn_grant_shizuku)
        else -> stringResource(R.string.settings_perm_btn_copy_adb)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = DarkSurface),
        border = BorderStroke(
            1.dp,
            if (permissionsState.allGranted) ChargeGreen.copy(alpha = 0.45f) else DischargeAmber.copy(alpha = 0.45f)
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.settings_perm_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = summaryColor.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = summaryText,
                        style = MaterialTheme.typography.labelSmall,
                        color = summaryColor,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.settings_perm_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = DarkOutline)

            PermissionItemRow(
                title = stringResource(R.string.settings_perm_notif_title),
                description = stringResource(R.string.settings_perm_notif_desc),
                isGranted = permissionsState.notificationGranted,
                onActionClick = onRequestNotification
            )
            HorizontalDivider(color = DarkOutline)

            PermissionItemRow(
                title = stringResource(R.string.settings_perm_usage_title),
                description = stringResource(R.string.settings_perm_usage_desc),
                isGranted = permissionsState.usageStatsGranted,
                onActionClick = onOpenUsageAccess
            )
            HorizontalDivider(color = DarkOutline)

            PermissionItemRow(
                title = stringResource(R.string.settings_perm_install_title),
                description = stringResource(R.string.settings_perm_install_desc),
                isGranted = permissionsState.installUnknownAppsGranted,
                onActionClick = onOpenInstallUnknown
            )
            HorizontalDivider(color = DarkOutline)

            PermissionItemRow(
                title = stringResource(R.string.settings_perm_battery_title),
                description = stringResource(R.string.settings_perm_battery_desc),
                isGranted = permissionsState.batteryOptimizationIgnored,
                onActionClick = onOpenBatteryOptimization
            )
            HorizontalDivider(color = DarkOutline)

            PermissionItemRow(
                title = stringResource(R.string.settings_perm_write_secure_title),
                description = stringResource(R.string.settings_perm_write_secure_desc),
                isGranted = permissionsState.writeSecureSettingsGranted,
                actionLabel = writeSecureBtnLabel,
                actionEnabled = !isGrantingWriteSecure,
                onActionClick = onGrantWriteSecureSettings
            )

            permissionFeedback?.let { msg ->
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = msg,
                    style = MaterialTheme.typography.labelSmall,
                    color = ElectricCyan
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(onClick = onRecheckAll) {
                Text(
                    text = stringResource(R.string.settings_perm_btn_recheck),
                    color = ElectricCyan
                )
            }
        }
    }
}

@Composable
private fun AutoPowerSaverCard(
    config: AutoPowerSaverConfig,
    state: AutoPowerSaverState,
    feedback: String?,
    onMasterToggle: (Boolean) -> Unit,
    onOverheatToggle: (Boolean) -> Unit,
    onLowBatteryToggle: (Boolean) -> Unit,
    onRestoreNow: () -> Unit
) {
    val (badgeText, badgeColor) = when {
        !state.hasPermission -> stringResource(R.string.settings_autopower_badge_no_perm) to DischargeAmber
        !config.enabled -> stringResource(R.string.settings_autopower_badge_off) to TextSecondary
        state.managedByVoltPulse -> stringResource(R.string.settings_autopower_badge_active) to ChargeGreen
        else -> stringResource(R.string.settings_autopower_badge_standby) to ElectricCyan
    }

    val borderColor = when {
        state.managedByVoltPulse -> ChargeGreen.copy(alpha = 0.55f)
        config.enabled && state.hasPermission -> ElectricCyan.copy(alpha = 0.45f)
        else -> DarkOutline
    }

    val triggerTempText = String.format(Locale.US, "%.1f", config.overheatTriggerTempC)
    val restoreTempText = String.format(Locale.US, "%.1f", config.overheatRestoreTempC)

    val switchColors = SwitchDefaults.colors(
        checkedThumbColor = AmoledBlack,
        checkedTrackColor = ChargeGreen,
        uncheckedThumbColor = TextSecondary,
        uncheckedTrackColor = DarkOutline
    )

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = DarkSurface),
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.settings_autopower_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = badgeColor.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeColor,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.settings_autopower_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )

            if (!state.hasPermission) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.settings_autopower_perm_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = DischargeAmber
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = DarkOutline)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_autopower_master_title),
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.settings_autopower_master_desc),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Switch(
                    checked = config.enabled,
                    onCheckedChange = onMasterToggle,
                    enabled = state.hasPermission || config.enabled,
                    colors = switchColors
                )
            }

            HorizontalDivider(color = DarkOutline)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_autopower_overheat_title),
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(
                            R.string.settings_autopower_overheat_desc,
                            triggerTempText,
                            restoreTempText
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Switch(
                    checked = config.overheatTriggerEnabled,
                    onCheckedChange = onOverheatToggle,
                    enabled = config.enabled && state.hasPermission,
                    colors = switchColors
                )
            }

            HorizontalDivider(color = DarkOutline)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_autopower_lowbatt_title),
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(
                            R.string.settings_autopower_lowbatt_desc,
                            config.lowBatteryTriggerLevel,
                            config.lowBatteryRestoreLevel
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Switch(
                    checked = config.lowBatteryTriggerEnabled,
                    onCheckedChange = onLowBatteryToggle,
                    enabled = config.enabled && state.hasPermission,
                    colors = switchColors
                )
            }

            HorizontalDivider(color = DarkOutline)
            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = stringResource(
                    R.string.settings_autopower_safety_note,
                    config.cooldownMinutes
                ),
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )

            if (state.managedByVoltPulse) {
                val reasonLabel = when (state.activeReason) {
                    AutoPowerSaverReason.OVERHEAT -> stringResource(R.string.settings_autopower_reason_overheat)
                    AutoPowerSaverReason.LOW_BATTERY -> stringResource(R.string.settings_autopower_reason_lowbatt)
                    AutoPowerSaverReason.OVERHEAT_AND_LOW_BATTERY -> stringResource(R.string.settings_autopower_reason_both)
                    AutoPowerSaverReason.NONE -> stringResource(R.string.settings_autopower_reason_active)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.settings_autopower_active_reason_fmt, reasonLabel),
                    style = MaterialTheme.typography.labelSmall,
                    color = ChargeGreen,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onRestoreNow,
                    border = BorderStroke(1.dp, ElectricCyan)
                ) {
                    Text(
                        text = stringResource(R.string.settings_autopower_btn_restore),
                        color = ElectricCyan
                    )
                }
            } else if (state.systemLowPowerActive) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.settings_autopower_manual_detected),
                    style = MaterialTheme.typography.labelSmall,
                    color = ElectricCyan
                )
            }

            feedback?.let { msg ->
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = msg,
                    style = MaterialTheme.typography.labelSmall,
                    color = ChargeGreen
                )
            }
        }
    }
}

@Composable
private fun PermissionItemRow(
    title: String,
    description: String,
    isGranted: Boolean,
    actionLabel: String? = null,
    actionEnabled: Boolean = true,
    onActionClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        if (isGranted) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = ChargeGreen.copy(alpha = 0.16f)
            ) {
                Text(
                    text = stringResource(R.string.settings_perm_status_granted),
                    style = MaterialTheme.typography.labelSmall,
                    color = ChargeGreen,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        } else {
            Button(
                onClick = onActionClick,
                enabled = actionEnabled,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = DischargeAmber,
                    contentColor = AmoledBlack
                )
            ) {
                Text(
                    text = actionLabel ?: stringResource(R.string.settings_perm_btn_grant),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

private fun copyWriteSecureAdbCommand(context: Context) {
    try {
        val cmd = "adb shell pm grant ${context.packageName} android.permission.WRITE_SECURE_SETTINGS"
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("VoltPulse ADB", cmd))
    } catch (_: Exception) {
    }
}

private fun openAppNotificationSettings(context: Context) {
    try {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
        } else {
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.packageName, null)
            )
        }.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (_: Exception) {
        AppUsageTracker.openAppInfoSettings(context, context.packageName)
    }
}

@SuppressLint("BatteryLife")
private fun openBatteryOptimizationSettings(context: Context) {
    try {
        val intent = Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Uri.parse("package:${context.packageName}")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (_: Exception) {
        try {
            val fallback = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(fallback)
        } catch (_: Exception) {
            AppUsageTracker.openAppInfoSettings(context, context.packageName)
        }
    }
}
