package com.muzrc.voltpulse.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.muzrc.voltpulse.R
import com.muzrc.voltpulse.core.updater.ApkDownloadState
import com.muzrc.voltpulse.core.updater.AppUpdateInfo
import com.muzrc.voltpulse.core.updater.DownloadStatus
import com.muzrc.voltpulse.ui.theme.AmoledBlack
import com.muzrc.voltpulse.ui.theme.ChargeGreen
import com.muzrc.voltpulse.ui.theme.DarkOutline
import com.muzrc.voltpulse.ui.theme.DarkSurfaceVariant
import com.muzrc.voltpulse.ui.theme.DischargeAmber
import com.muzrc.voltpulse.ui.theme.ElectricCyan
import com.muzrc.voltpulse.ui.theme.OverheatRed
import com.muzrc.voltpulse.ui.theme.TextPrimary
import com.muzrc.voltpulse.ui.theme.TextSecondary
import java.util.Locale

@Composable
fun UpdateDialog(
    updateInfo: AppUpdateInfo,
    downloadState: ApkDownloadState,
    onDismiss: () -> Unit,
    onConfirmDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstallApk: () -> Unit,
    isShizukuReady: Boolean = false,
    isInstallingViaShizuku: Boolean = false,
    onInstallViaShizuku: (() -> Unit)? = null
) {
    val isThisVersion = downloadState.version.isBlank() || downloadState.version == updateInfo.latestVersion
    val activeStatus = if (isThisVersion) downloadState.status else DownloadStatus.IDLE

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DarkSurfaceVariant,
        title = {
            Text(
                text = stringResource(R.string.update_dialog_title, updateInfo.latestVersion),
                style = MaterialTheme.typography.headlineSmall,
                color = ElectricCyan
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(
                        R.string.update_dialog_body,
                        updateInfo.versionCode,
                        updateInfo.releaseNotes
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary
                )

                when (activeStatus) {
                    DownloadStatus.DOWNLOADING -> {
                        Spacer(modifier = Modifier.height(16.dp))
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

                        Spacer(modifier = Modifier.height(8.dp))
                        val mbDone = String.format(Locale.US, "%.1f", downloadState.bytesDownloaded / (1024f * 1024f))
                        val progressText = if (downloadState.totalBytes > 0L) {
                            val mbTotal = String.format(Locale.US, "%.1f", downloadState.totalBytes / (1024f * 1024f))
                            stringResource(R.string.updater_progress_mb, downloadState.progressPercent, mbDone, mbTotal)
                        } else {
                            stringResource(R.string.updater_progress_unknown_mb, mbDone)
                        }
                        Text(
                            text = progressText,
                            style = MaterialTheme.typography.labelMedium,
                            color = ElectricCyan,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.update_dialog_screen_off_note),
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }

                    DownloadStatus.COMPLETED -> {
                        Spacer(modifier = Modifier.height(16.dp))
                        if (isInstallingViaShizuku) {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp),
                                color = ElectricCyan,
                                trackColor = DarkOutline
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.update_dialog_shizuku_installing),
                                style = MaterialTheme.typography.bodyMedium,
                                color = ElectricCyan,
                                fontWeight = FontWeight.Bold
                            )
                        } else {
                            LinearProgressIndicator(
                                progress = { 1f },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp),
                                color = ChargeGreen,
                                trackColor = DarkOutline
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.update_dialog_download_complete),
                                style = MaterialTheme.typography.bodyMedium,
                                color = ChargeGreen,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        if (isShizukuReady && onInstallViaShizuku != null) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = onInstallViaShizuku,
                                enabled = !isInstallingViaShizuku,
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ElectricCyan,
                                    contentColor = AmoledBlack
                                )
                            ) {
                                Text(
                                    text = if (isInstallingViaShizuku) {
                                        stringResource(R.string.update_dialog_shizuku_installing)
                                    } else {
                                        stringResource(R.string.update_dialog_btn_install_shizuku)
                                    },
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    DownloadStatus.FAILED -> {
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = stringResource(
                                R.string.update_dialog_download_failed,
                                downloadState.errorMessage ?: stringResource(R.string.common_unknown_error)
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = OverheatRed
                        )
                    }

                    DownloadStatus.CANCELLED -> {
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = stringResource(R.string.update_dialog_download_cancelled),
                            style = MaterialTheme.typography.bodyMedium,
                            color = DischargeAmber
                        )
                    }

                    DownloadStatus.IDLE -> Unit
                }
            }
        },
        confirmButton = {
            when (activeStatus) {
                DownloadStatus.DOWNLOADING -> {
                    OutlinedButton(onClick = onDismiss) {
                        Text(stringResource(R.string.update_dialog_btn_hide), color = ElectricCyan)
                    }
                }

                DownloadStatus.COMPLETED -> {
                    Button(
                        onClick = onInstallApk,
                        enabled = !isInstallingViaShizuku,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ChargeGreen,
                            contentColor = AmoledBlack
                        )
                    ) {
                        Text(
                            text = stringResource(R.string.update_dialog_btn_install_apk),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                DownloadStatus.FAILED -> {
                    Button(
                        onClick = onConfirmDownload,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricCyan,
                            contentColor = AmoledBlack
                        )
                    ) {
                        Text(stringResource(R.string.update_dialog_btn_retry))
                    }
                }

                DownloadStatus.IDLE,
                DownloadStatus.CANCELLED -> {
                    Button(
                        onClick = onConfirmDownload,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricCyan,
                            contentColor = AmoledBlack
                        )
                    ) {
                        Text(stringResource(R.string.update_dialog_btn_download))
                    }
                }
            }
        },
        dismissButton = {
            when (activeStatus) {
                DownloadStatus.DOWNLOADING -> {
                    TextButton(onClick = onCancelDownload) {
                        Text(stringResource(R.string.update_dialog_btn_cancel), color = OverheatRed)
                    }
                }

                DownloadStatus.COMPLETED -> {
                    TextButton(onClick = onDismiss, enabled = !isInstallingViaShizuku) {
                        Text(stringResource(R.string.update_dialog_btn_close), color = TextSecondary)
                    }
                }

                else -> {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.update_dialog_btn_later), color = TextSecondary)
                    }
                }
            }
        }
    )
}
