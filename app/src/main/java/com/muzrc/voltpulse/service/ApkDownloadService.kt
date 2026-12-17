package com.muzrc.voltpulse.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.muzrc.voltpulse.MainActivity
import com.muzrc.voltpulse.R
import com.muzrc.voltpulse.core.locale.LocaleHelper
import com.muzrc.voltpulse.core.updater.ApkDownloadState
import com.muzrc.voltpulse.core.updater.DownloadStatus
import com.muzrc.voltpulse.core.updater.GitHubUpdateManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

class ApkDownloadService : Service() {

    companion object {
        const val CHANNEL_ID = "voltpulse_apk_download_channel"
        const val NOTIFICATION_ID_PROGRESS = 1002
        const val NOTIFICATION_ID_COMPLETE = 1003
        const val ACTION_START_DOWNLOAD = "com.muzrc.voltpulse.action.START_APK_DOWNLOAD"
        const val ACTION_CANCEL_DOWNLOAD = "com.muzrc.voltpulse.action.CANCEL_APK_DOWNLOAD"
        const val EXTRA_DOWNLOAD_URL = "extra_download_url"
        const val EXTRA_VERSION = "extra_version"
        private const val WAKE_LOCK_TIMEOUT_MS = 15 * 60 * 1000L
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var downloadJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(LocaleHelper.wrapContext(base))
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CANCEL_DOWNLOAD -> {
                downloadJob?.cancel()
                releaseWakeLock()
                val prev = GitHubUpdateManager.downloadState.value
                GitHubUpdateManager.updateDownloadState(
                    prev.copy(status = DownloadStatus.CANCELLED)
                )
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }

            ACTION_START_DOWNLOAD -> {
                val url = intent.getStringExtra(EXTRA_DOWNLOAD_URL).orEmpty()
                val version = intent.getStringExtra(EXTRA_VERSION).orEmpty()
                if (url.isBlank() || version.isBlank()) {
                    stopSelf()
                    return START_NOT_STICKY
                }

                createNotificationChannel()
                val initialNotif = buildProgressNotification(version, 0, -1L, 0L)
                val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                } else {
                    0
                }
                ServiceCompat.startForeground(this, NOTIFICATION_ID_PROGRESS, initialNotif, fgsType)

                startDownloadTask(url, version)
                return START_NOT_STICKY
            }

            else -> {
                stopSelf()
                return START_NOT_STICKY
            }
        }
    }

    override fun onDestroy() {
        downloadJob?.cancel()
        releaseWakeLock()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startDownloadTask(downloadUrl: String, version: String) {
        downloadJob?.cancel()

        GitHubUpdateManager.updateDownloadState(
            ApkDownloadState(
                status = DownloadStatus.DOWNLOADING,
                version = version,
                bytesDownloaded = 0L,
                totalBytes = -1L,
                progressPercent = 0,
                apkFilePath = null,
                errorMessage = null
            )
        )

        downloadJob = serviceScope.launch {
            acquireWakeLock()
            val destinationFile = GitHubUpdateManager.getApkDestinationFile(this@ApkDownloadService, version)
            val tempFile = File(destinationFile.parentFile, "${destinationFile.name}.tmp")
            var connection: HttpURLConnection? = null

            try {
                if (tempFile.exists()) tempFile.delete()
                if (destinationFile.exists()) destinationFile.delete()

                connection = openConnectionWithRedirects(downloadUrl)
                val responseCode = connection.responseCode
                if (responseCode != HttpURLConnection.HTTP_OK) {
                    throw IllegalStateException(
                        LocaleHelper.getString(this@ApkDownloadService, R.string.updater_http_error, responseCode)
                    )
                }

                val totalBytes = connection.contentLengthLong
                var bytesDownloaded = 0L
                var lastNotifyTime = 0L
                var lastPercent = -1

                connection.inputStream.use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (isActive) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            bytesDownloaded += read

                            val percent = if (totalBytes > 0L) {
                                ((bytesDownloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                            } else {
                                0
                            }

                            val now = System.currentTimeMillis()
                            if (percent != lastPercent || now - lastNotifyTime >= 300L) {
                                lastPercent = percent
                                lastNotifyTime = now

                                GitHubUpdateManager.updateDownloadState(
                                    ApkDownloadState(
                                        status = DownloadStatus.DOWNLOADING,
                                        version = version,
                                        bytesDownloaded = bytesDownloaded,
                                        totalBytes = totalBytes,
                                        progressPercent = percent
                                    )
                                )
                                updateNotification(
                                    NOTIFICATION_ID_PROGRESS,
                                    buildProgressNotification(version, percent, totalBytes, bytesDownloaded)
                                )
                            }
                        }
                        output.flush()
                    }
                }

                if (!isActive) {
                    if (tempFile.exists()) tempFile.delete()
                    return@launch
                }

                if (!tempFile.renameTo(destinationFile)) {
                    tempFile.copyTo(destinationFile, overwrite = true)
                    tempFile.delete()
                }

                val finalSize = destinationFile.length()
                GitHubUpdateManager.updateDownloadState(
                    ApkDownloadState(
                        status = DownloadStatus.COMPLETED,
                        version = version,
                        bytesDownloaded = finalSize,
                        totalBytes = finalSize,
                        progressPercent = 100,
                        apkFilePath = destinationFile.absolutePath,
                        errorMessage = null
                    )
                )

                updateNotification(NOTIFICATION_ID_COMPLETE, buildCompletedNotification(version))
            } catch (_: CancellationException) {
                if (tempFile.exists()) tempFile.delete()
                GitHubUpdateManager.updateDownloadState(
                    ApkDownloadState(
                        status = DownloadStatus.CANCELLED,
                        version = version
                    )
                )
            } catch (e: Exception) {
                if (tempFile.exists()) tempFile.delete()
                val errText = e.message ?: LocaleHelper.getString(this@ApkDownloadService, R.string.common_unknown_error)
                GitHubUpdateManager.updateDownloadState(
                    ApkDownloadState(
                        status = DownloadStatus.FAILED,
                        version = version,
                        errorMessage = errText
                    )
                )
                updateNotification(NOTIFICATION_ID_COMPLETE, buildFailedNotification(version, errText))
            } finally {
                connection?.disconnect()
                releaseWakeLock()
                ServiceCompat.stopForeground(this@ApkDownloadService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    private fun openConnectionWithRedirects(initialUrl: String): HttpURLConnection {
        var currentUrl = initialUrl
        var redirects = 0
        while (redirects < 6) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("Accept", "application/vnd.android.package-archive, application/octet-stream, */*")
            }
            val code = conn.responseCode
            if (code in 300..399) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IllegalStateException("HTTP $code")
                }
                currentUrl = URL(URL(currentUrl), location).toString()
                redirects++
            } else {
                return conn
            }
        }
        throw IllegalStateException("Too many HTTP redirects")
    }

    private fun acquireWakeLock() {
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            if (wakeLock == null) {
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "VoltPulse:ApkDownloadWakeLock")
            }
            if (wakeLock?.isHeld == false) {
                wakeLock?.acquire(WAKE_LOCK_TIMEOUT_MS)
            }
        } catch (_: Exception) {
        }
    }

    private fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        } catch (_: Exception) {
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channelName = LocaleHelper.getString(this, R.string.updater_notif_channel_name)
            val channelDesc = LocaleHelper.getString(this, R.string.updater_notif_channel_desc)
            val channel = NotificationChannel(
                CHANNEL_ID,
                channelName,
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = channelDesc
                setShowBadge(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun openAppPendingIntent(): PendingIntent {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            this,
            1002,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun buildProgressNotification(
        version: String,
        percent: Int,
        totalBytes: Long,
        bytesDownloaded: Long
    ): Notification {
        val title = LocaleHelper.getString(this, R.string.updater_download_title, version)
        val mbDone = String.format(Locale.US, "%.1f", bytesDownloaded / (1024f * 1024f))
        val content = if (totalBytes > 0L) {
            val mbTotal = String.format(Locale.US, "%.1f", totalBytes / (1024f * 1024f))
            LocaleHelper.getString(this, R.string.updater_progress_mb, percent, mbDone, mbTotal)
        } else {
            LocaleHelper.getString(this, R.string.updater_progress_unknown_mb, mbDone)
        }

        val cancelIntent = Intent(this, ApkDownloadService::class.java).apply {
            action = ACTION_CANCEL_DOWNLOAD
        }
        val cancelPendingIntent = PendingIntent.getService(
            this,
            1004,
            cancelIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val cancelLabel = LocaleHelper.getString(this, R.string.update_dialog_btn_cancel)

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(content)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppPendingIntent())
            .addAction(0, cancelLabel, cancelPendingIntent)

        if (totalBytes > 0L) {
            builder.setProgress(100, percent, false)
        } else {
            builder.setProgress(0, 0, true)
        }
        return builder.build()
    }

    private fun buildCompletedNotification(version: String): Notification {
        val title = LocaleHelper.getString(this, R.string.updater_notif_done_title, version)
        val content = LocaleHelper.getString(this, R.string.updater_notif_done_desc)
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(title)
            .setContentText(content)
            .setAutoCancel(true)
            .setContentIntent(openAppPendingIntent())
            .build()
    }

    private fun buildFailedNotification(version: String, errorMsg: String): Notification {
        val title = LocaleHelper.getString(this, R.string.updater_notif_failed_title, version)
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle(title)
            .setContentText(errorMsg)
            .setAutoCancel(true)
            .setContentIntent(openAppPendingIntent())
            .build()
    }

    private fun updateNotification(id: Int, notification: Notification) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(id, notification)
    }
}
