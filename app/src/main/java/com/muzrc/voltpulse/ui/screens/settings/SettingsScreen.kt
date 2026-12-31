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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.muzrc.voltpulse.core.shizuku.ShizukuStatus
import com.muzrc.voltpulse.core.updater.ApkDownloadState
import com.muzrc.voltpulse.core.updater.DownloadStatus
import com.muzrc.voltpulse.core.updater.GitHubUpdateManager
import com.muzrc.voltpulse.core.usage.AppUsageTracker
import com.muzrc.voltpulse.ui.components.CollapsibleHeaderChevron
import com.muzrc.voltpulse.ui.components.GradientActionButton
import com.muzrc.voltpulse.ui.components.SegmentedPillRow
import com.muzrc.voltpulse.ui.components.StatusPillBadge
import com.muzrc.voltpulse.ui.components.TonalDarkCard
import com.muzrc.voltpulse.ui.components.UpdateDialog
import com.muzrc.voltpulse.ui.theme.AmoledBlack
import com.muzrc.voltpulse.ui.theme.ChargeGreen
import com.muzrc.voltpulse.ui.theme.DarkOutline
import com.muzrc.voltpulse.ui.theme.DischargeAmber
import com.muzrc.voltpulse.ui.theme.ElectricCyan
import com.muzrc.voltpulse.ui.theme.OverheatRed
import com.muzrc.voltpulse.ui.theme.TextPrimary
import com.muzrc.voltpulse.ui.theme.TextSecondary
import java.io.File
import com.muzrc.voltpulse.service.MonitorServiceStatus
import java.text.SimpleDateFormat
import java.util.Date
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
    val isRunningSuperGrant by viewModel.isRunningSuperGrant.collectAsState()
    val permissionFeedback by viewModel.permissionFeedback.collectAsState()
    val kernelSummary by viewModel.kernelHardwareSummary.collectAsState()
    val statusMessage by viewModel.updateStatusMessage.collectAsState()
    val availableUpdate by viewModel.availableUpdate.collectAsState()
    val isChecking by viewModel.isCheckingUpdate.collectAsState()
    val isInstallingViaShizuku by viewModel.isInstallingViaShizuku.collectAsState()
    val downloadState by viewModel.downloadState.collectAsState()
    val monitorServiceStatus by viewModel.monitorServiceStatus.collectAsState()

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
            onInstallApk = { viewModel.installDownloadedApk() },
            isShizukuReady = shizukuStatus == ShizukuStatus.READY,
            isInstallingViaShizuku = isInstallingViaShizuku,
            onInstallViaShizuku = { viewModel.installDownloadedApkViaShizuku() }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column {
                Text(
                    text = stringResource(R.string.settings_title_minimal),
                    style = MaterialTheme.typography.headlineSmall,
                    color = TextPrimary,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.settings_subtitle_minimal),
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )
            }
        }

        item {
            SystemAccessCard(
                permissionsState = permissionsState,
                shizukuStatus = shizukuStatus,
                kernelSummary = kernelSummary,
                isGrantingWriteSecure = isGrantingWriteSecure,
                isRunningSuperGrant = isRunningSuperGrant,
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
                onRunSuperGrant = { viewModel.runShizukuSuperGrant() },
                onRequestShizuku = { viewModel.requestShizukuPermission() },
                onRecheckAll = {
                    viewModel.refreshShizukuStatus()
                    viewModel.refreshPermissionsStatus()
                }
            )
        }

        item {
            PreferencesCard(
                selectedLanguage = selectedLanguage,
                designCapacity = designCapacity,
                monitorServiceStatus = monitorServiceStatus,
                onSelectLanguage = { option ->
                    if (viewModel.updateLanguage(option)) {
                        (context.applicationContext as? VoltPulseApp)?.startMonitorServiceSafely()
                        LocaleHelper.findActivity(context)?.recreate()
                    }
                },
                onDesignCapacityChange = { viewModel.updateDesignCapacityInput(it) },
                onSaveDesignCapacity = { viewModel.saveDesignCapacity() },
                onRestartMonitorService = {
                    (context.applicationContext as? VoltPulseApp)?.startMonitorServiceSafely()
                }
            )
        }

        item {
            UpdatesAndVersionCard(
                shizukuStatus = shizukuStatus,
                downloadState = downloadState,
                isChecking = isChecking,
                isInstallingViaShizuku = isInstallingViaShizuku,
                statusMessage = statusMessage,
                onCheckUpdates = { viewModel.checkForGitHubUpdate() },
                onCancelDownload = { viewModel.cancelUpdateDownload() },
                onInstallApk = { viewModel.installDownloadedApk() },
                onInstallViaShizuku = { viewModel.installDownloadedApkViaShizuku() }
            )
        }
    }
}

@Composable
private fun SystemAccessCard(
    permissionsState: AppPermissionsState,
    shizukuStatus: ShizukuStatus,
    kernelSummary: String?,
    isGrantingWriteSecure: Boolean,
    isRunningSuperGrant: Boolean,
    permissionFeedback: String?,
    onRequestNotification: () -> Unit,
    onOpenUsageAccess: () -> Unit,
    onOpenInstallUnknown: () -> Unit,
    onOpenBatteryOptimization: () -> Unit,
    onGrantWriteSecureSettings: () -> Unit,
    onRunSuperGrant: () -> Unit,
    onRequestShizuku: () -> Unit,
    onRecheckAll: () -> Unit
) {
    val everythingReady = permissionsState.allGranted && shizukuStatus == ShizukuStatus.READY
    var expanded by remember(everythingReady) { mutableStateOf(!everythingReady) }

    val permBadgeText = stringResource(
        R.string.settings_access_perm_pill,
        permissionsState.grantedCount,
        permissionsState.totalCount
    )
    val permBadgeColor = if (permissionsState.allGranted) ChargeGreen else DischargeAmber

    val (shizukuBadgeText, shizukuBadgeColor) = when (shizukuStatus) {
        ShizukuStatus.READY -> stringResource(R.string.settings_access_shizuku_ok) to ChargeGreen
        ShizukuStatus.PERMISSION_REQUIRED -> stringResource(R.string.settings_access_shizuku_perm) to DischargeAmber
        ShizukuStatus.SERVICE_STOPPED -> stringResource(R.string.settings_access_shizuku_off) to OverheatRed
        ShizukuStatus.NOT_INSTALLED -> stringResource(R.string.settings_access_shizuku_missing) to TextSecondary
    }

    val writeSecureBtnLabel = when {
        isGrantingWriteSecure -> stringResource(R.string.settings_perm_btn_granting)
        shizukuStatus == ShizukuStatus.READY -> stringResource(R.string.settings_perm_btn_grant_shizuku)
        else -> stringResource(R.string.settings_perm_btn_copy_adb)
    }

    TonalDarkCard(
        accentColor = if (everythingReady) ChargeGreen else DischargeAmber,
        secondaryAccent = ElectricCyan,
        highlighted = true
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.settings_system_access_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPillBadge(text = permBadgeText, color = permBadgeColor)
                    StatusPillBadge(
                        text = shizukuBadgeText,
                        color = shizukuBadgeColor,
                        pulsing = shizukuStatus == ShizukuStatus.READY
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            CollapsibleHeaderChevron(expanded = expanded)
        }

        if (!expanded && !kernelSummary.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = kernelSummary,
                style = MaterialTheme.typography.labelSmall,
                color = ElectricCyan,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(modifier = Modifier.padding(top = 10.dp)) {
                HorizontalDivider(color = DarkOutline.copy(alpha = 0.7f))

                CompactPermissionRow(
                    title = stringResource(R.string.settings_perm_notif_title),
                    isGranted = permissionsState.notificationGranted,
                    onActionClick = onRequestNotification
                )
                HorizontalDivider(color = DarkOutline.copy(alpha = 0.45f))

                CompactPermissionRow(
                    title = stringResource(R.string.settings_perm_usage_title),
                    isGranted = permissionsState.usageStatsGranted,
                    onActionClick = onOpenUsageAccess
                )
                HorizontalDivider(color = DarkOutline.copy(alpha = 0.45f))

                CompactPermissionRow(
                    title = stringResource(R.string.settings_perm_install_title),
                    isGranted = permissionsState.installUnknownAppsGranted,
                    onActionClick = onOpenInstallUnknown
                )
                HorizontalDivider(color = DarkOutline.copy(alpha = 0.45f))

                CompactPermissionRow(
                    title = stringResource(R.string.settings_perm_battery_title),
                    isGranted = permissionsState.batteryOptimizationIgnored,
                    onActionClick = onOpenBatteryOptimization
                )
                HorizontalDivider(color = DarkOutline.copy(alpha = 0.45f))

                CompactPermissionRow(
                    title = stringResource(R.string.settings_perm_write_secure_short),
                    isGranted = permissionsState.writeSecureSettingsGranted,
                    actionLabel = writeSecureBtnLabel,
                    actionEnabled = !isGrantingWriteSecure,
                    onActionClick = onGrantWriteSecureSettings
                )
                HorizontalDivider(color = DarkOutline.copy(alpha = 0.65f))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_shizuku_title),
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Medium
                        )
                        kernelSummary?.let { summary ->
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = summary,
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricCyan
                            )
                        }
                    }
                    if (shizukuStatus == ShizukuStatus.PERMISSION_REQUIRED) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = onRequestShizuku,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ChargeGreen,
                                contentColor = AmoledBlack
                            )
                        ) {
                            Text(
                                text = stringResource(R.string.settings_perm_btn_grant),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                permissionFeedback?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }

                if (shizukuStatus == ShizukuStatus.READY && permissionsState.needsSuperGrant) {
                    GradientActionButton(
                        text = if (isRunningSuperGrant) {
                            stringResource(R.string.settings_perm_btn_super_granting)
                        } else {
                            stringResource(R.string.settings_perm_btn_super_grant)
                        },
                        onClick = onRunSuperGrant,
                        enabled = !isRunningSuperGrant,
                        modifier = Modifier.fillMaxWidth(),
                        accentStart = ChargeGreen,
                        accentEnd = ElectricCyan
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }

                OutlinedButton(
                    onClick = onRecheckAll,
                    modifier = Modifier.fillMaxWidth(),
                    border = BorderStroke(1.dp, DarkOutline)
                ) {
                    Text(
                        text = stringResource(R.string.settings_system_recheck_short),
                        style = MaterialTheme.typography.labelMedium,
                        color = ElectricCyan
                    )
                }
            }
        }
    }
}

@Composable
private fun PreferencesCard(
    selectedLanguage: AppLanguage,
    designCapacity: String,
    monitorServiceStatus: MonitorServiceStatus,
    onSelectLanguage: (AppLanguage) -> Unit,
    onDesignCapacityChange: (String) -> Unit,
    onSaveDesignCapacity: () -> Unit,
    onRestartMonitorService: () -> Unit
) {
    val languageOptions = listOf(
        AppLanguage.SYSTEM to stringResource(R.string.settings_language_system),
        AppLanguage.MALAY to stringResource(R.string.settings_language_ms),
        AppLanguage.ENGLISH to stringResource(R.string.settings_language_en)
    )

    TonalDarkCard(
        accentColor = ElectricCyan,
        highlighted = false
    ) {
        Text(
            text = stringResource(R.string.settings_preferences_title),
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary,
            fontWeight = FontWeight.SemiBold
        )

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = stringResource(R.string.settings_language_title),
            style = MaterialTheme.typography.labelMedium,
            color = TextSecondary
        )
        Spacer(modifier = Modifier.height(6.dp))
        SegmentedPillRow(
            options = languageOptions,
            selected = selectedLanguage,
            onSelect = onSelectLanguage,
            accentStart = ElectricCyan,
            accentEnd = ChargeGreen
        )

        Spacer(modifier = Modifier.height(14.dp))
        HorizontalDivider(color = DarkOutline.copy(alpha = 0.6f))
        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = stringResource(R.string.settings_design_cap_title),
            style = MaterialTheme.typography.labelMedium,
            color = TextSecondary
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = designCapacity,
                onValueChange = onDesignCapacityChange,
                placeholder = { Text(stringResource(R.string.settings_design_cap_hint)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ElectricCyan,
                    unfocusedBorderColor = DarkOutline,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    cursorColor = ElectricCyan
                ),
                modifier = Modifier.weight(1f)
            )
            GradientActionButton(
                text = stringResource(R.string.settings_btn_save_short),
                onClick = onSaveDesignCapacity,
                accentStart = ElectricCyan,
                accentEnd = ChargeGreen
            )
        }

        Spacer(modifier = Modifier.height(14.dp))
        HorizontalDivider(color = DarkOutline.copy(alpha = 0.6f))
        Spacer(modifier = Modifier.height(10.dp))

        val currentLocale = Locale.getDefault()
        val timeFmt = remember(currentLocale) { SimpleDateFormat("HH:mm", currentLocale) }
        val isMonitorRunning = monitorServiceStatus.isRunning
        val monitorBadgeText = if (isMonitorRunning) {
            if (monitorServiceStatus.lastTickTimestamp > 0L) {
                stringResource(
                    R.string.settings_monitor_badge_running_time,
                    timeFmt.format(Date(monitorServiceStatus.lastTickTimestamp))
                )
            } else {
                stringResource(R.string.settings_monitor_badge_running)
            }
        } else {
            stringResource(R.string.settings_monitor_badge_stopped)
        }
        val monitorBadgeColor = if (isMonitorRunning) ChargeGreen else OverheatRed

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.settings_monitor_short_title),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.height(4.dp))
                StatusPillBadge(
                    text = monitorBadgeText,
                    color = monitorBadgeColor,
                    pulsing = isMonitorRunning
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            OutlinedButton(
                onClick = onRestartMonitorService,
                border = BorderStroke(
                    1.dp,
                    (if (isMonitorRunning) ChargeGreen else DischargeAmber).copy(alpha = 0.75f)
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    text = if (isMonitorRunning) {
                        stringResource(R.string.settings_monitor_btn_restart_short)
                    } else {
                        stringResource(R.string.settings_monitor_btn_start_short)
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isMonitorRunning) ChargeGreen else DischargeAmber,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun UpdatesAndVersionCard(
    shizukuStatus: ShizukuStatus,
    downloadState: ApkDownloadState,
    isChecking: Boolean,
    isInstallingViaShizuku: Boolean,
    statusMessage: String?,
    onCheckUpdates: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstallApk: () -> Unit,
    onInstallViaShizuku: () -> Unit
) {
    val isDownloading = downloadState.status == DownloadStatus.DOWNLOADING
    val isReadyToInstall = downloadState.status == DownloadStatus.COMPLETED &&
        downloadState.apkFilePath?.let { File(it).exists() } == true

    TonalDarkCard(
        accentColor = if (isReadyToInstall) ChargeGreen else ElectricCyan,
        secondaryAccent = ChargeGreen,
        highlighted = isReadyToInstall || isDownloading
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "VoltPulse v${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Build #${BuildConfig.VERSION_CODE} • MuzRC/VoltPulse",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
            if (isReadyToInstall) {
                StatusPillBadge(
                    text = "v${downloadState.version}",
                    color = ChargeGreen,
                    pulsing = true
                )
            }
        }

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
                        .height(6.dp),
                    color = ElectricCyan,
                    trackColor = DarkOutline
                )
            } else {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp),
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = progressLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
                OutlinedButton(
                    onClick = onCancelDownload,
                    border = BorderStroke(1.dp, OverheatRed),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = stringResource(R.string.update_dialog_btn_cancel),
                        style = MaterialTheme.typography.labelSmall,
                        color = OverheatRed
                    )
                }
            }
        } else {
            GradientActionButton(
                text = if (isChecking) {
                    stringResource(R.string.settings_update_checking)
                } else {
                    stringResource(R.string.settings_update_btn_check)
                },
                onClick = onCheckUpdates,
                enabled = !isChecking,
                modifier = Modifier.fillMaxWidth(),
                accentStart = ElectricCyan,
                accentEnd = ChargeGreen
            )
        }

        if (isReadyToInstall) {
            Spacer(modifier = Modifier.height(10.dp))
            if (shizukuStatus == ShizukuStatus.READY) {
                GradientActionButton(
                    text = if (isInstallingViaShizuku) {
                        stringResource(R.string.update_dialog_shizuku_installing)
                    } else {
                        stringResource(R.string.settings_btn_install_shizuku_apk, downloadState.version)
                    },
                    onClick = onInstallViaShizuku,
                    enabled = !isInstallingViaShizuku,
                    modifier = Modifier.fillMaxWidth(),
                    accentStart = ElectricCyan,
                    accentEnd = ChargeGreen
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onInstallApk,
                    enabled = !isInstallingViaShizuku,
                    modifier = Modifier.fillMaxWidth(),
                    border = BorderStroke(1.dp, ChargeGreen)
                ) {
                    Text(
                        text = stringResource(R.string.settings_btn_install_ready_apk, downloadState.version),
                        color = ChargeGreen,
                        fontWeight = FontWeight.Bold
                    )
                }
            } else {
                GradientActionButton(
                    text = stringResource(R.string.settings_btn_install_ready_apk, downloadState.version),
                    onClick = onInstallApk,
                    modifier = Modifier.fillMaxWidth(),
                    accentStart = ChargeGreen,
                    accentEnd = ElectricCyan
                )
            }
        }

        if (downloadState.status == DownloadStatus.FAILED && !downloadState.errorMessage.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.update_dialog_download_failed, downloadState.errorMessage.orEmpty()),
                style = MaterialTheme.typography.labelSmall,
                color = OverheatRed
            )
        }

        statusMessage?.let { msg ->
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = msg,
                style = MaterialTheme.typography.labelSmall,
                color = ChargeGreen
            )
        }
    }
}

@Composable
private fun CompactPermissionRow(
    title: String,
    isGranted: Boolean,
    actionLabel: String? = null,
    actionEnabled: Boolean = true,
    onActionClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            color = TextPrimary,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.width(8.dp))
        if (isGranted) {
            StatusPillBadge(
                text = stringResource(R.string.settings_perm_status_granted),
                color = ChargeGreen
            )
        } else {
            Button(
                onClick = onActionClick,
                enabled = actionEnabled,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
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
