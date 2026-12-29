package com.muzrc.voltpulse.core.updater

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.content.FileProvider
import com.muzrc.voltpulse.BuildConfig
import com.muzrc.voltpulse.R
import com.muzrc.voltpulse.core.locale.LocaleHelper
import com.muzrc.voltpulse.core.shizuku.ShizukuBridge
import com.muzrc.voltpulse.service.ApkDownloadService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class AppUpdateInfo(
    val latestVersion: String,
    val versionCode: Int,
    val releaseNotes: String,
    val downloadUrl: String,
    val isUpdateAvailable: Boolean
)

enum class DownloadStatus {
    IDLE,
    DOWNLOADING,
    COMPLETED,
    FAILED,
    CANCELLED
}

data class ApkDownloadState(
    val status: DownloadStatus = DownloadStatus.IDLE,
    val version: String = "",
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = -1L,
    val progressPercent: Int = 0,
    val apkFilePath: String? = null,
    val errorMessage: String? = null
)

object GitHubUpdateManager {

    private const val VERSION_JSON_URL =
        "https://raw.githubusercontent.com/MuzRC/VoltPulse/main/version.json"

    private val _downloadState = MutableStateFlow(ApkDownloadState())
    val downloadState: StateFlow<ApkDownloadState> = _downloadState.asStateFlow()

    internal fun updateDownloadState(state: ApkDownloadState) {
        _downloadState.value = state
    }

    fun resetDownloadState() {
        if (_downloadState.value.status != DownloadStatus.DOWNLOADING) {
            _downloadState.value = ApkDownloadState()
        }
    }

    fun getApkDestinationFile(context: Context, version: String): File {
        val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
        if (dir != null && !dir.exists()) {
            dir.mkdirs()
        }
        return File(dir, "VoltPulse-v$version-signed.apk")
    }

    suspend fun checkForUpdate(context: Context? = null): Result<AppUpdateInfo> = withContext(Dispatchers.IO) {
        try {
            val url = URL("$VERSION_JSON_URL?t=${System.currentTimeMillis()}")
            val connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("Accept", "application/json")
            }

            val responseCode = connection.responseCode
            if (responseCode != HttpURLConnection.HTTP_OK) {
                val errMsg = if (context != null) {
                    LocaleHelper.getString(context, R.string.updater_http_error, responseCode)
                } else {
                    "GitHub server error: HTTP $responseCode"
                }
                return@withContext Result.failure(Exception(errMsg))
            }

            val jsonText = connection.inputStream.bufferedReader().use { it.readText() }
            connection.disconnect()

            val json = JSONObject(jsonText)
            val latestVersion = json.optString("latestVersion", BuildConfig.VERSION_NAME)
            val remoteVersionCode = json.optInt("versionCode", BuildConfig.VERSION_CODE)
            val defaultNotes = if (context != null) {
                LocaleHelper.getString(context, R.string.updater_default_release_notes)
            } else {
                "New update available."
            }
            val releaseNotes = json.optString("releaseNotes", defaultNotes).ifBlank { defaultNotes }
            val downloadUrl = json.optString("downloadUrl", "")

            val hasUpdate = remoteVersionCode > BuildConfig.VERSION_CODE && downloadUrl.isNotBlank()

            val currentDownload = _downloadState.value
            if (currentDownload.status != DownloadStatus.DOWNLOADING) {
                val keepCompleted = currentDownload.status == DownloadStatus.COMPLETED &&
                    currentDownload.version == latestVersion &&
                    currentDownload.apkFilePath?.let { File(it).exists() } == true
                if (!keepCompleted) {
                    _downloadState.value = ApkDownloadState()
                }
            }

            Result.success(
                AppUpdateInfo(
                    latestVersion = latestVersion,
                    versionCode = remoteVersionCode,
                    releaseNotes = releaseNotes,
                    downloadUrl = downloadUrl,
                    isUpdateAvailable = hasUpdate
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun startInAppDownload(context: Context, updateInfo: AppUpdateInfo) {
        val intent = Intent(context, ApkDownloadService::class.java).apply {
            action = ApkDownloadService.ACTION_START_DOWNLOAD
            putExtra(ApkDownloadService.EXTRA_DOWNLOAD_URL, updateInfo.downloadUrl)
            putExtra(ApkDownloadService.EXTRA_VERSION, updateInfo.latestVersion)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(intent)
        } else {
            context.startService(intent)
        }
    }

    fun downloadAndInstallApk(context: Context, updateInfo: AppUpdateInfo) {
        startInAppDownload(context, updateInfo)
    }

    fun cancelDownload(context: Context) {
        val intent = Intent(context, ApkDownloadService::class.java).apply {
            action = ApkDownloadService.ACTION_CANCEL_DOWNLOAD
        }
        try {
            context.startService(intent)
        } catch (_: Exception) {
            _downloadState.value = _downloadState.value.copy(status = DownloadStatus.CANCELLED)
        }
    }

    fun canRequestPackageInstalls(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun openUnknownSourcesSettings(context: Context) {
        try {
            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                )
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
            try {
                val fallback = Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null)
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(fallback)
            } catch (_: Exception) {
            }
        }
    }

    fun installApkFile(context: Context, apkFile: File): Boolean {
        if (!apkFile.exists()) return false
        if (!canRequestPackageInstalls(context)) {
            openUnknownSourcesSettings(context)
            return false
        }

        val apkUri = FileProvider.getUriForFile(
            context,
            "${BuildConfig.APPLICATION_ID}.fileprovider",
            apkFile
        )

        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(installIntent)
        return true
    }

    /**
     * Pemasangan pantas APK kemas kini terus melalui Shizuku (`pm install -r -S <saiz>`).
     * Pengguna masih boleh beralih ke pemasangan sistem biasa jika Shizuku tidak tersedia.
     */
    suspend fun installApkViaShizuku(context: Context, apkFile: File): Result<String> {
        if (!apkFile.exists()) {
            return Result.failure(Exception(LocaleHelper.getString(context, R.string.settings_apk_missing)))
        }
        if (!ShizukuBridge.isReady(context)) {
            return Result.failure(Exception(LocaleHelper.getString(context, R.string.updater_shizuku_not_ready)))
        }

        val execResult = ShizukuBridge.installApkViaShizuku(context, apkFile)
            ?: return Result.failure(Exception(LocaleHelper.getString(context, R.string.updater_shizuku_install_failed_generic)))

        val combined = listOf(execResult.stdout.trim(), execResult.stderr.trim())
            .filter { it.isNotBlank() }
            .joinToString("\n")

        return if (execResult.isSuccess || execResult.stdout.contains("Success", ignoreCase = true)) {
            Result.success(combined.ifBlank { "Success" })
        } else {
            val reason = combined.lines().firstOrNull { it.isNotBlank() }
                ?: LocaleHelper.getString(context, R.string.updater_shizuku_install_failed_generic)
            Result.failure(Exception(reason))
        }
    }
}
