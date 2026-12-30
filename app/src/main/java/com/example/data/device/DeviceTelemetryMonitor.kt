package com.example.data.device

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import java.io.File
import java.util.Locale

data class DeviceTelemetry(
    val manufacturer: String,
    val model: String,
    val sdkInt: Int,
    val cpuAbis: List<String>,
    val totalRamBytes: Long,
    val availableRamBytes: Long,
    val lowMemory: Boolean,
    val internalTotalBytes: Long,
    val internalFreeBytes: Long,
    val externalAvailable: Boolean,
    val externalTotalBytes: Long,
    val externalFreeBytes: Long,
    val batteryPercent: Int,
    val batteryTempCelsius: Float,
    val batteryCharging: Boolean,
    val batteryHealthLabel: String,
    val cpuCores: Int = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
) {
    val ramUsedFraction: Float
        get() = if (totalRamBytes > 0) ((totalRamBytes - availableRamBytes).toFloat() / totalRamBytes).coerceIn(0f, 1f) else 0f

    val internalUsedFraction: Float
        get() = if (internalTotalBytes > 0) ((internalTotalBytes - internalFreeBytes).toFloat() / internalTotalBytes).coerceIn(0f, 1f) else 0f

    val internalUsedPercent: Int
        get() = (internalUsedFraction * 100f).toInt()
}

data class CompatibilityAssessment(
    val isWarning: Boolean,
    val badgeLabel: String,
    val explanation: String,
    val projectedStoragePercent: Int
)

class DeviceTelemetryMonitor(private val context: Context) {

    fun snapshot(): DeviceTelemetry {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)

        val internalDir = context.filesDir
        val internalStat = StatFs(internalDir.absolutePath)
        val internalTotal = internalStat.totalBytes
        val internalFree = internalStat.availableBytes

        val externalDir = getExternalModelsRoot()
        val extAvailable = externalDir != null && Environment.getExternalStorageState(externalDir) == Environment.MEDIA_MOUNTED
        val extStat = if (extAvailable && externalDir != null) runCatching { StatFs(externalDir.absolutePath) }.getOrNull() else null

        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val batteryPct = if (level >= 0 && scale > 0) (level * 100 / scale) else 0
        val tempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val healthCode = batteryIntent?.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN)
            ?: BatteryManager.BATTERY_HEALTH_UNKNOWN
        val healthLabel = when (healthCode) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "Good"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheating"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over voltage"
            BatteryManager.BATTERY_HEALTH_COLD -> "Cold"
            BatteryManager.BATTERY_HEALTH_DEAD -> "Degraded"
            else -> "Unknown"
        }

        return DeviceTelemetry(
            manufacturer = Build.MANUFACTURER.replaceFirstChar { it.uppercase(Locale.getDefault()) },
            model = Build.MODEL,
            sdkInt = Build.VERSION.SDK_INT,
            cpuAbis = Build.SUPPORTED_ABIS.toList(),
            totalRamBytes = memInfo.totalMem,
            availableRamBytes = memInfo.availMem,
            lowMemory = memInfo.lowMemory,
            internalTotalBytes = internalTotal,
            internalFreeBytes = internalFree,
            externalAvailable = extAvailable && extStat != null && externalDir != internalDir,
            externalTotalBytes = extStat?.totalBytes ?: 0L,
            externalFreeBytes = extStat?.availableBytes ?: 0L,
            batteryPercent = batteryPct,
            batteryTempCelsius = tempTenths / 10f,
            batteryCharging = charging,
            batteryHealthLabel = healthLabel,
            cpuCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        )
    }

    fun getInternalModelsDir(): File = File(context.filesDir, "models").apply { mkdirs() }

    fun getExternalModelsRoot(): File? {
        val dirs = context.getExternalFilesDirs("models")
        return dirs.filterNotNull().lastOrNull { Environment.getExternalStorageState(it) == Environment.MEDIA_MOUNTED }
    }

    fun assessModelCompatibility(
        estimatedSizeBytes: Long,
        storageThresholdPercent: Int,
        telemetry: DeviceTelemetry = snapshot()
    ): CompatibilityAssessment {
        val projectedUsed = (telemetry.internalTotalBytes - telemetry.internalFreeBytes) + estimatedSizeBytes
        val projectedPct = if (telemetry.internalTotalBytes > 0) {
            ((projectedUsed.toDouble() / telemetry.internalTotalBytes.toDouble()) * 100.0).toInt().coerceIn(0, 100)
        } else 0

        val ramEstimateBytes = (estimatedSizeBytes * 1.25).toLong()
        val exceedsFreeStorage = estimatedSizeBytes > telemetry.internalFreeBytes
        val exceedsThreshold = projectedPct >= storageThresholdPercent
        val tightRam = estimatedSizeBytes > 0 && ramEstimateBytes > telemetry.availableRamBytes

        return when {
            exceedsFreeStorage -> CompatibilityAssessment(
                isWarning = true,
                badgeLabel = "Too large for free space",
                explanation = "This file (${formatBytes(estimatedSizeBytes)}) exceeds free internal storage (${formatBytes(telemetry.internalFreeBytes)}). Consider a smaller quantization or moving existing models to external storage.",
                projectedStoragePercent = projectedPct
            )
            exceedsThreshold -> CompatibilityAssessment(
                isWarning = true,
                badgeLabel = "Over $storageThresholdPercent% cutoff",
                explanation = "Downloading this file (${formatBytes(estimatedSizeBytes)}) would bring storage to about $projectedPct%, crossing your $storageThresholdPercent% safety limit. Kelvin warns first and lets you choose.",
                projectedStoragePercent = projectedPct
            )
            tightRam -> CompatibilityAssessment(
                isWarning = true,
                badgeLabel = "Heavy RAM",
                explanation = "Running this file locally will likely need ~${formatBytes(ramEstimateBytes)} RAM while ${formatBytes(telemetry.availableRamBytes)} is currently free. Cloud inference or a smaller Q4 build will feel smoother.",
                projectedStoragePercent = projectedPct
            )
            else -> CompatibilityAssessment(
                isWarning = false,
                badgeLabel = if (estimatedSizeBytes == 0L) "Check files" else "Fits device",
                explanation = "Comfortably fits your current RAM and storage headroom.",
                projectedStoragePercent = projectedPct
            )
        }
    }
}

fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = 1024.0
    val mb = kb * 1024.0
    val gb = mb * 1024.0
    return when {
        bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
        bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
        bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
        else -> "$bytes B"
    }
}
