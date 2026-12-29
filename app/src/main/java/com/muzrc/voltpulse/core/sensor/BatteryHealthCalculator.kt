package com.muzrc.voltpulse.core.sensor

import android.annotation.SuppressLint
import android.content.Context
import com.muzrc.voltpulse.core.shizuku.KernelBatteryHardwareInfo
import com.muzrc.voltpulse.data.local.entity.BatteryHealthEntity
import com.muzrc.voltpulse.data.local.entity.BatteryLogEntity
import kotlin.math.abs

data class BatteryEstimates(
    val actualCapacityMah: Float,
    val designCapacityMah: Float,
    val healthPercentage: Float,
    val remainingCapacityMah: Float,
    val remainingSotHours: Float,
    val remainingStandbyHours: Float,
    val remainingCombinedHours: Float,
    val internalResistanceMohm: Float?,
    val isKernelHardwareVerified: Boolean = false,
    val kernelCycleCount: Int? = null
)

object BatteryHealthCalculator {

    private const val PREFS_NAME = "voltpulse_prefs"
    private const val KEY_DESIGN_CAPACITY = "design_capacity_mah"

    fun getDesignCapacityMah(context: Context): Float {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val saved = prefs.getFloat(KEY_DESIGN_CAPACITY, -1f)
        if (saved > 500f) return saved

        val systemCapacity = readSystemDesignCapacity(context)
        if (systemCapacity > 500f) {
            prefs.edit().putFloat(KEY_DESIGN_CAPACITY, systemCapacity).apply()
            return systemCapacity
        }
        return 5000f
    }

    fun setManualDesignCapacityMah(context: Context, capacityMah: Float) {
        if (capacityMah in 500f..20000f) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putFloat(KEY_DESIGN_CAPACITY, capacityMah)
                .apply()
        }
    }

    @SuppressLint("PrivateApi")
    private fun readSystemDesignCapacity(context: Context): Float {
        return try {
            val powerProfileClass = Class.forName("com.android.internal.os.PowerProfile")
            val constructor = powerProfileClass.getConstructor(Context::class.java)
            val powerProfile = constructor.newInstance(context)
            val getAveragePower = powerProfileClass.getMethod("getBatteryCapacity")
            val capacity = getAveragePower.invoke(powerProfile) as Double
            capacity.toFloat()
        } catch (_: Exception) {
            -1f
        }
    }

    fun calculateCoulombCountedCapacity(
        chargeLogs: List<BatteryLogEntity>,
        startLevel: Int,
        endLevel: Int
    ): Float? {
        val deltaPercent = endLevel - startLevel
        if (deltaPercent < 15 || chargeLogs.size < 2) return null

        var totalMahTransferred = 0.0
        for (i in 1 until chargeLogs.size) {
            val prev = chargeLogs[i - 1]
            val curr = chargeLogs[i]
            val deltaSeconds = (curr.timestamp - prev.timestamp) / 1000.0
            if (deltaSeconds in 0.5..120.0 && curr.currentMa > 0f) {
                val avgCurrentMa = (abs(prev.currentMa) + abs(curr.currentMa)) / 2.0
                totalMahTransferred += avgCurrentMa * (deltaSeconds / 3600.0)
            }
        }

        if (totalMahTransferred <= 50.0) return null
        val estimatedFullMah = (totalMahTransferred / deltaPercent) * 100.0
        return if (estimatedFullMah in 500.0..20000.0) estimatedFullMah.toFloat() else null
    }

    fun calculateHardwareCounterCapacity(chargeCounterUah: Long, currentLevel: Int): Float? {
        if (chargeCounterUah <= 0L || currentLevel !in 5..100) return null
        val remainingMah = chargeCounterUah / 1000f
        val fullMah = (remainingMah / currentLevel) * 100f
        return if (fullMah in 500f..20000f) fullMah else null
    }

    fun calculateMedianCapacity(
        healthHistory: List<BatteryHealthEntity>,
        fallbackHardwareCapacity: Float?,
        designCapacity: Float
    ): Float {
        val validCapacities = healthHistory
            .map { it.estimatedCapacityMah }
            .filter { it in 500f..20000f }
            .sorted()

        if (validCapacities.isNotEmpty()) {
            return medianFloat(validCapacities)
        }

        return fallbackHardwareCapacity ?: designCapacity
    }

    /**
     * Menganggarkan rintangan dalaman bateri (mΩ) menggunakan hukum Ohm pada perubahan beban:
     * V = Voc + I * R_int (cas I > 0, nyahcas I < 0 => dV dan dI mesti bertanda sama).
     * Serasi dengan sela pensampelan 5–6 saat dan menggunakan median sampel terkini.
     */
    fun estimateInternalResistanceMohm(recentLogs: List<BatteryLogEntity>): Float? {
        if (recentLogs.size < 2) return null

        val samples = mutableListOf<Float>()
        for (i in recentLogs.size - 1 downTo 1) {
            val prev = recentLogs[i - 1]
            val curr = recentLogs[i]
            val deltaTimeMs = curr.timestamp - prev.timestamp

            if (deltaTimeMs in 200L..25_000L && prev.isCharging == curr.isCharging) {
                val deltaCurrentMa = curr.currentMa - prev.currentMa
                val deltaVoltageMv = (curr.voltageMv - prev.voltageMv).toFloat()

                if (abs(deltaCurrentMa) >= 180f && abs(deltaVoltageMv) >= 4f && (deltaVoltageMv * deltaCurrentMa) > 0f) {
                    val resistanceMohm = (deltaVoltageMv / deltaCurrentMa) * 1000f
                    if (resistanceMohm in 15f..800f) {
                        samples.add(resistanceMohm)
                        if (samples.size >= 15) break
                    }
                }
            }
        }

        if (samples.isEmpty()) return null
        return medianFloat(samples.sorted())
    }

    fun computeAllEstimates(
        snapshot: BatteryTelemetrySnapshot,
        designCapacityMah: Float,
        healthHistory: List<BatteryHealthEntity>,
        avgActiveMa: Float?,
        avgStandbyMa: Float?,
        recentLogs: List<BatteryLogEntity>,
        kernelInfo: KernelBatteryHardwareInfo = KernelBatteryHardwareInfo()
    ): BatteryEstimates {
        val effectiveDesignCap = kernelInfo.chargeFullDesignMah ?: designCapacityMah
        val hwCap = calculateHardwareCounterCapacity(snapshot.chargeCounterUah, snapshot.level)
        val actualCap = kernelInfo.chargeFullMah
            ?: calculateMedianCapacity(healthHistory, hwCap, effectiveDesignCap)

        val healthPct = ((actualCap / effectiveDesignCap) * 100f).coerceIn(1f, 110f)

        // Pastikan baki mAh sentiasa selaras dengan kapasiti sebenar bateri (actualCap)
        val levelBasedRemainingMah = actualCap * (snapshot.level.coerceIn(0, 100) / 100f)
        val remainingMah = if (snapshot.chargeCounterUah > 0L) {
            val counterMah = snapshot.chargeCounterUah / 1000f
            val discrepancyRatio = if (levelBasedRemainingMah > 10f) {
                abs(counterMah - levelBasedRemainingMah) / levelBasedRemainingMah
            } else {
                0f
            }
            if (discrepancyRatio <= 0.12f && counterMah <= actualCap) {
                counterMah
            } else {
                levelBasedRemainingMah
            }
        } else {
            levelBasedRemainingMah
        }

        val activeDrainMa = (avgActiveMa?.takeIf { it in 80f..3500f }
            ?: if (!snapshot.isCharging && snapshot.isScreenOn && abs(snapshot.currentNowMa) in 80f..3500f) {
                abs(snapshot.currentNowMa)
            } else {
                450f
            })

        val rawStandbyMa = avgStandbyMa?.takeIf { it in 5f..300f } ?: 35f
        val standbyDrainMa = minOf(rawStandbyMa, (activeDrainMa * 0.45f).coerceAtLeast(15f))

        val sotHours = if (remainingMah > 0f) remainingMah / activeDrainMa else 0f
        val standbyHours = if (remainingMah > 0f) remainingMah / standbyDrainMa else 0f

        val combinedDrainMa = (0.25f * activeDrainMa) + (0.75f * standbyDrainMa)
        val combinedHours = if (remainingMah > 0f) remainingMah / combinedDrainMa else 0f

        val resistance = kernelInfo.resistanceMohm
            ?: estimateInternalResistanceMohm(recentLogs)
            ?: healthHistory.firstOrNull { it.internalResistanceMohm != null }?.internalResistanceMohm

        return BatteryEstimates(
            actualCapacityMah = actualCap,
            designCapacityMah = effectiveDesignCap,
            healthPercentage = healthPct,
            remainingCapacityMah = remainingMah,
            remainingSotHours = sotHours,
            remainingStandbyHours = standbyHours,
            remainingCombinedHours = combinedHours,
            internalResistanceMohm = resistance,
            isKernelHardwareVerified = kernelInfo.chargeFullMah != null,
            kernelCycleCount = kernelInfo.cycleCount ?: snapshot.cycleCount.takeIf { it >= 0 }
        )
    }

    private fun medianFloat(sortedValues: List<Float>): Float {
        val mid = sortedValues.size / 2
        return if (sortedValues.size % 2 == 0) {
            (sortedValues[mid - 1] + sortedValues[mid]) / 2f
        } else {
            sortedValues[mid]
        }
    }
}
