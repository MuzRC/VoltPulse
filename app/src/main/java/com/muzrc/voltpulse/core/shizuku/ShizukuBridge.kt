package com.muzrc.voltpulse.core.shizuku

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.os.Process
import androidx.core.content.ContextCompat
import com.muzrc.voltpulse.core.usage.AppUsageTracker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import rikka.shizuku.ShizukuRemoteProcess
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.Locale
import java.util.regex.Pattern
import kotlin.math.abs

enum class ShizukuStatus {
    NOT_INSTALLED,
    SERVICE_STOPPED,
    PERMISSION_REQUIRED,
    READY
}

data class ShellExecResult(
    val exitCode: Int,
    val stdout: String,
    val stderr: String
) {
    val isSuccess: Boolean get() = exitCode == 0
}

data class KernelBatteryHardwareInfo(
    val chargeFullMah: Float? = null,
    val chargeFullDesignMah: Float? = null,
    val cycleCount: Int? = null,
    val currentAvgMa: Float? = null,
    val resistanceMohm: Float? = null,
    val chargeType: String? = null
)

data class ShizukuSuperGrantResult(
    val shizukuReady: Boolean = false,
    val writeSecureSettingsGranted: Boolean = false,
    val usageStatsGranted: Boolean = false,
    val batteryWhitelistGranted: Boolean = false,
    val dumpPermissionGranted: Boolean = false,
    val notificationsGranted: Boolean = true,
    val installPackagesAttempted: Boolean = false
) {
    val coreGrantedCount: Int
        get() = listOf(
            writeSecureSettingsGranted,
            usageStatsGranted,
            batteryWhitelistGranted,
            dumpPermissionGranted
        ).count { it }
}

data class RefreshRateSnapshot(
    val peakRefreshRateRaw: String? = null,
    val minRefreshRateRaw: String? = null
) {
    val peakHz: Float? get() = peakRefreshRateRaw?.toFloatOrNull()?.takeIf { it in 30f..240f }
    val minHz: Float? get() = minRefreshRateRaw?.toFloatOrNull()?.takeIf { it in 30f..240f }
}

object ShizukuBridge {

    const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
    const val REQUEST_CODE_SHIZUKU = 2001

    fun getStatus(context: Context): ShizukuStatus {
        val installed = try {
            context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
            true
        } catch (_: Exception) {
            false
        }
        if (!installed) return ShizukuStatus.NOT_INSTALLED

        val binderAlive = try {
            Shizuku.pingBinder()
        } catch (_: Exception) {
            false
        }
        if (!binderAlive) return ShizukuStatus.SERVICE_STOPPED

        val granted = try {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        } catch (_: Exception) {
            false
        }
        return if (granted) ShizukuStatus.READY else ShizukuStatus.PERMISSION_REQUIRED
    }

    fun isReady(context: Context): Boolean = getStatus(context) == ShizukuStatus.READY

    fun requestPermission() {
        try {
            if (Shizuku.pingBinder() && Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                Shizuku.requestPermission(REQUEST_CODE_SHIZUKU)
            }
        } catch (_: Exception) {
        }
    }

    fun hasWriteSecureSettingsPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_SECURE_SETTINGS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasDumpPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.DUMP
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Memberi kebenaran WRITE_SECURE_SETTINGS secara automatik kepada VoltPulse sendiri melalui Shizuku.
     */
    suspend fun grantWriteSecureSettingsViaShizuku(context: Context): Boolean {
        if (hasWriteSecureSettingsPermission(context)) return true
        if (!isReady(context)) return false

        val pkg = context.packageName
        execShellDetailed("pm grant $pkg android.permission.WRITE_SECURE_SETTINGS")
        return hasWriteSecureSettingsPermission(context)
    }

    /**
     * Shizuku Super-Grant: meluluskan serentak semua kebenaran teras VoltPulse dalam satu panggilan
     * (WRITE_SECURE_SETTINGS, DUMP, GET_USAGE_STATS, pengecualian Doze/Bateri, Notifikasi, dan Pasang APK).
     */
    suspend fun grantAllCorePermissionsViaShizuku(context: Context): ShizukuSuperGrantResult {
        if (!isReady(context)) return ShizukuSuperGrantResult(shizukuReady = false)

        val pkg = context.packageName
        val commands = mutableListOf(
            "pm grant $pkg android.permission.WRITE_SECURE_SETTINGS 2>/dev/null || true",
            "pm grant $pkg android.permission.DUMP 2>/dev/null || true",
            "cmd appops set $pkg GET_USAGE_STATS allow 2>/dev/null || true",
            "dumpsys deviceidle whitelist +$pkg 2>/dev/null || true",
            "cmd appops set $pkg REQUEST_INSTALL_PACKAGES allow 2>/dev/null || true"
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            commands.add("pm grant $pkg android.permission.POST_NOTIFICATIONS 2>/dev/null || true")
        }

        execShellDetailed(commands.joinToString("; "))

        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val notifOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        return ShizukuSuperGrantResult(
            shizukuReady = true,
            writeSecureSettingsGranted = hasWriteSecureSettingsPermission(context),
            usageStatsGranted = AppUsageTracker.hasUsageStatsPermission(context),
            batteryWhitelistGranted = pm?.isIgnoringBatteryOptimizations(pkg) == true,
            dumpPermissionGranted = hasDumpPermission(context),
            notificationsGranted = notifOk,
            installPackagesAttempted = true
        )
    }

    /**
     * Melaksanakan arahan shell melalui Shizuku dengan pembacaan serentak stdout/stderr
     * dan pengesahan exitCode sebenar (mengelakkan deadlock & positif palsu).
     */
    suspend fun execShellDetailed(command: String): ShellExecResult? = withContext(Dispatchers.IO) {
        var process: ShizukuRemoteProcess? = null
        try {
            if (!Shizuku.pingBinder() || Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                return@withContext null
            }

            val newProcessMethod = Shizuku::class.java.getDeclaredMethod(
                "newProcess",
                Array<String>::class.java,
                Array<String>::class.java,
                String::class.java
            ).apply {
                isAccessible = true
            }

            process = newProcessMethod.invoke(
                null,
                arrayOf("sh", "-c", command),
                null,
                null
            ) as ShizukuRemoteProcess

            val activeProcess = process
            val (stdout, stderr) = coroutineScope {
                val outJob = async(Dispatchers.IO) {
                    BufferedReader(InputStreamReader(activeProcess.inputStream)).use { it.readText() }
                }
                val errJob = async(Dispatchers.IO) {
                    BufferedReader(InputStreamReader(activeProcess.errorStream)).use { it.readText() }
                }
                outJob.await() to errJob.await()
            }

            val exitCode = activeProcess.waitFor()
            ShellExecResult(exitCode = exitCode, stdout = stdout, stderr = stderr)
        } catch (_: Exception) {
            null
        } finally {
            try {
                process?.destroy()
            } catch (_: Exception) {
            }
        }
    }

    suspend fun execShell(command: String): String? {
        val result = execShellDetailed(command) ?: return null
        return if (result.isSuccess) result.stdout else null
    }

    /**
     * Membaca tetapan semasa peak_refresh_rate dan min_refresh_rate daripada Settings.System.
     */
    suspend fun readRefreshRateSettings(context: Context): RefreshRateSnapshot {
        if (!isReady(context)) return RefreshRateSnapshot()
        val raw = execShell(
            "settings get system peak_refresh_rate 2>/dev/null || echo null; " +
                "echo '---'; " +
                "settings get system min_refresh_rate 2>/dev/null || echo null"
        ) ?: return RefreshRateSnapshot()

        val parts = raw.split("---").map { it.trim() }
        val peak = parts.getOrNull(0)?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
        val min = parts.getOrNull(1)?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
        return RefreshRateSnapshot(peakRefreshRateRaw = peak, minRefreshRateRaw = min)
    }

    /**
     * Menetapkan kadar segar skrin (contohnya 60.0 Hz semasa suhu panas/bateri rendah) melalui Shizuku.
     */
    suspend fun setRefreshRateHz(context: Context, targetHz: Float): Boolean {
        if (!isReady(context)) return false
        val safeHz = targetHz.coerceIn(30f, 240f)
        val hzText = String.format(Locale.US, "%.1f", safeHz)
        val cmd = "settings put system peak_refresh_rate $hzText && settings put system min_refresh_rate $hzText"
        return execShellDetailed(cmd)?.isSuccess == true
    }

    /**
     * Memulihkan nilai asal peak_refresh_rate & min_refresh_rate pengguna (atau memadam kunci
     * supaya kembali ke mod automatik/maksimum asal peranti seperti 90Hz/120Hz).
     */
    suspend fun restoreRefreshRateSettings(
        context: Context,
        originalPeakRaw: String?,
        originalMinRaw: String?,
        fallbackMaxHz: Int
    ): Boolean {
        if (!isReady(context)) return false

        val peakCmd = if (!originalPeakRaw.isNullOrBlank() && !originalPeakRaw.equals("null", ignoreCase = true)) {
            "settings put system peak_refresh_rate $originalPeakRaw"
        } else {
            val safeFallback = fallbackMaxHz.coerceIn(60, 240)
            "settings delete system peak_refresh_rate 2>/dev/null || settings put system peak_refresh_rate ${safeFallback}.0"
        }

        val minCmd = if (!originalMinRaw.isNullOrBlank() && !originalMinRaw.equals("null", ignoreCase = true)) {
            "settings put system min_refresh_rate $originalMinRaw"
        } else {
            "settings delete system min_refresh_rate 2>/dev/null || settings put system min_refresh_rate 60.0"
        }

        val res = execShellDetailed("$peakCmd && $minCmd")
        return res?.isSuccess == true
    }

    /**
     * Memaksa sistem masuk ke mod Deep Doze semasa skrin padam (jimat bateri latar belakang maksimum).
     */
    suspend fun forceDeepDoze(context: Context): Boolean {
        if (!isReady(context)) return false
        val res = execShellDetailed("dumpsys deviceidle force-idle")
        return res?.isSuccess == true
    }

    /**
     * Membatalkan paksaan Deep Doze serta-merta apabila skrin menyala atau pengecas disambung.
     */
    suspend fun unforceDeepDoze(context: Context): Boolean {
        if (!isReady(context)) return false
        val res = execShellDetailed("dumpsys deviceidle unforce")
        return res?.isSuccess == true
    }

    suspend fun isDeviceInDeepIdle(context: Context): Boolean {
        if (!isReady(context)) return false
        val out = execShell("dumpsys deviceidle get deep")?.trim().orEmpty()
        return out.equals("IDLE", ignoreCase = true) || out.equals("IDLE_MAINTENANCE", ignoreCase = true)
    }

    /**
     * Membaca nod perkakasan PMIC kernel daripada /sys/class/power_supply/ (battery, bms, qcom-battery, max170xx)
     * serta sandaran dumpsys battery untuk kitaran cas dan baki kapasiti.
     */
    suspend fun readKernelBatteryHardware(context: Context): KernelBatteryHardwareInfo {
        if (!isReady(context)) return KernelBatteryHardwareInfo()

        val cmd = listOf(
            "read_first() { for f in \"\$@\"; do if [ -r \"\$f\" ]; then v=\$(cat \"\$f\" 2>/dev/null | head -n 1); if [ -n \"\$v\" ]; then echo \"\$v\"; return 0; fi; fi; done; echo -1; }",
            "read_first /sys/class/power_supply/battery/charge_full /sys/class/power_supply/bms/charge_full /sys/class/power_supply/qcom-battery/charge_full /sys/class/power_supply/max170xx_battery/charge_full /sys/class/power_supply/battery/batt_full_capacity",
            "echo '---'",
            "read_first /sys/class/power_supply/battery/charge_full_design /sys/class/power_supply/bms/charge_full_design /sys/class/power_supply/qcom-battery/charge_full_design /sys/class/power_supply/max170xx_battery/charge_full_design",
            "echo '---'",
            "read_first /sys/class/power_supply/battery/cycle_count /sys/class/power_supply/bms/cycle_count /sys/class/power_supply/qcom-battery/cycle_count /sys/class/power_supply/max170xx_battery/cycle_count",
            "echo '---'",
            "read_first /sys/class/power_supply/battery/current_avg /sys/class/power_supply/bms/current_avg /sys/class/power_supply/qcom-battery/current_avg",
            "echo '---'",
            "read_first /sys/class/power_supply/battery/resistance /sys/class/power_supply/bms/resistance /sys/class/power_supply/qcom-battery/resistance",
            "echo '---'",
            "read_first /sys/class/power_supply/battery/charge_type /sys/class/power_supply/usb/real_type",
            "echo '---'",
            "dumpsys battery 2>/dev/null | grep -iE 'cycle|counter' || true"
        ).joinToString("\n")

        val raw = execShell(cmd) ?: return KernelBatteryHardwareInfo()
        val parts = raw.split("---").map { it.trim() }

        val fullRaw = parts.getOrNull(0)?.toLongOrNull() ?: -1L
        val designRaw = parts.getOrNull(1)?.toLongOrNull() ?: -1L
        val cycleRaw = parts.getOrNull(2)?.toIntOrNull() ?: -1
        val currentAvgRaw = parts.getOrNull(3)?.toLongOrNull() ?: 0L
        val resistanceRaw = parts.getOrNull(4)?.toLongOrNull() ?: -1L
        val chargeTypeRaw = parts.getOrNull(5)?.takeIf {
            it.isNotBlank() && it != "-1" && !it.equals("Unknown", ignoreCase = true) && !it.equals("N/A", ignoreCase = true)
        }
        val dumpsysExtra = parts.getOrNull(6).orEmpty()

        val fullMah = normalizeUahToMah(fullRaw)
        val designMah = normalizeUahToMah(designRaw)
        var cycles = cycleRaw.takeIf { it >= 0 }
        if (cycles == null && dumpsysExtra.isNotBlank()) {
            val m = Pattern.compile("cycle\\s*count\\s*:\\s*(\\d+)", Pattern.CASE_INSENSITIVE)
                .matcher(dumpsysExtra)
            if (m.find()) {
                cycles = m.group(1)?.toIntOrNull()?.takeIf { it >= 0 }
            }
        }

        val currentAvgMa = normalizeKernelCurrentMa(currentAvgRaw)
        val resistanceMohm = normalizeKernelResistanceMohm(resistanceRaw)

        return KernelBatteryHardwareInfo(
            chargeFullMah = fullMah,
            chargeFullDesignMah = designMah,
            cycleCount = cycles,
            currentAvgMa = currentAvgMa,
            resistanceMohm = resistanceMohm,
            chargeType = chargeTypeRaw
        )
    }

    private fun normalizeUahToMah(raw: Long): Float? {
        if (raw <= 0L) return null
        val mah = if (raw > 100_000L) raw / 1000f else raw.toFloat()
        return mah.takeIf { it in 500f..25000f }
    }

    private fun normalizeKernelCurrentMa(raw: Long): Float? {
        if (raw == 0L || raw == -1L) return null
        val mag = abs(raw).toFloat()
        val ma = if (mag > 10_000f) raw / 1000f else raw.toFloat()
        return ma.takeIf { abs(it) in 1f..15_000f }
    }

    private fun normalizeKernelResistanceMohm(raw: Long): Float? {
        if (raw <= 0L) return null
        val mohm = when {
            raw in 15_000L..1_000_000L -> raw / 1000f // mikro-ohm -> milli-ohm
            raw in 15L..800L -> raw.toFloat()          // sudah dalam milli-ohm
            else -> return null
        }
        return mohm.takeIf { it in 15f..800f }
    }

    /**
     * Mengekstrak anggaran penggunaan mAh sebenar setiap aplikasi daripada enjin sistem:
     * dumpsys batterystats
     */
    suspend fun readSystemBatteryStatsMah(context: Context): Map<String, Float> {
        if (!isReady(context)) return emptyMap()

        val output = execShell("dumpsys batterystats") ?: return emptyMap()
        val pm = context.packageManager
        val resultMap = mutableMapOf<String, Float>()

        val lines = output.lines()
        var inPowerSection = false
        val uidPattern = Pattern.compile("^\\s*Uid\\s+([a-zA-Z0-9_]+):\\s+([0-9.]+)")

        for (line in lines) {
            if (line.contains("Estimated power use (mAh):")) {
                inPowerSection = true
                continue
            }
            if (inPowerSection) {
                if (line.isBlank() || (!line.startsWith(" ") && !line.startsWith("\t"))) {
                    if (resultMap.isNotEmpty()) break
                    continue
                }
                val matcher = uidPattern.matcher(line)
                if (matcher.find()) {
                    val uidStr = matcher.group(1) ?: continue
                    val mahVal = matcher.group(2)?.toFloatOrNull() ?: continue
                    if (mahVal <= 0.1f) continue

                    val numericUid = parseAndroidUidString(uidStr) ?: continue
                    val packages = pm.getPackagesForUid(numericUid) ?: continue
                    if (packages.isNotEmpty()) {
                        val sharePerPkg = mahVal / packages.size.toFloat()
                        for (pkg in packages) {
                            if (pkg != context.packageName) {
                                resultMap[pkg] = (resultMap[pkg] ?: 0f) + sharePerPkg
                            }
                        }
                    }
                }
            }
        }
        return resultMap
    }

    private fun parseAndroidUidString(uidStr: String): Int? {
        val clean = uidStr.trim().lowercase(Locale.US)
        clean.toIntOrNull()?.let { return it }

        val match = Pattern.compile("^u(\\d+)a(\\d+)$").matcher(clean)
        if (match.find()) {
            val userId = match.group(1)?.toIntOrNull() ?: 0
            val appId = match.group(2)?.toIntOrNull() ?: return null
            return (userId * 100_000) + Process.FIRST_APPLICATION_UID + appId
        }
        return null
    }

    suspend fun restrictBackgroundViaShizuku(context: Context, packageName: String): Boolean {
        if (!isReady(context)) return false
        val cmd = "cmd appops set $packageName RUN_IN_BACKGROUND ignore && " +
            "cmd appops set $packageName RUN_ANY_IN_BACKGROUND ignore"
        val res = execShellDetailed(cmd)
        return res?.isSuccess == true
    }

    suspend fun forceStopViaShizuku(context: Context, packageName: String): Boolean {
        if (!isReady(context)) return false
        val res = execShellDetailed("am force-stop $packageName")
        return res?.isSuccess == true
    }
}
