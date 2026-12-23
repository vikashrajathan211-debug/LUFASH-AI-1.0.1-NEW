package com.lufash.ai.photostudio.data

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.StatFs
import com.lufash.ai.photostudio.model.DevicePhotoCapabilityReport
import com.lufash.ai.photostudio.model.PhotoCompatibilityProfile
import com.lufash.ai.photostudio.model.PhotoModelCatalogEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

object PhotoDeviceAnalyzer {
    private const val GIB = 1024.0 * 1024.0 * 1024.0

    suspend fun analyze(context: Context): DevicePhotoCapabilityReport = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        val totalRam = if (am != null) {
            am.getMemoryInfo(memInfo)
            memInfo.totalMem
        } else {
            0L
        }
        val availRam = if (am != null) memInfo.availMem else 0L

        val (totalStorage, availStorage) = runCatching {
            val stat = StatFs(appContext.filesDir.absolutePath)
            stat.totalBytes to stat.availableBytes
        }.getOrDefault(0L to 0L)

        val cpuCores = Runtime.getRuntime().availableProcessors()
        val abis = Build.SUPPORTED_ABIS?.toList().orEmpty()
        val is64Bit = Build.SUPPORTED_64_BIT_ABIS?.isNotEmpty() == true
        val pm = appContext.packageManager
        val vulkan = pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL)
        val nnapi = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1 && is64Bit

        val batteryIntent = runCatching {
            appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val pct = if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt() else null
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL

        val powerMgr = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val thermalStatus = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && powerMgr != null) {
            powerMgr.currentThermalStatus
        } else {
            -1
        }
        val thermalLabel = when {
            Build.VERSION.SDK_INT < Build.VERSION_CODES.Q -> "API 29+ required"
            thermalStatus == PowerManager.THERMAL_STATUS_NONE -> "Cool (Nominal)"
            thermalStatus == PowerManager.THERMAL_STATUS_LIGHT -> "Light Load"
            thermalStatus == PowerManager.THERMAL_STATUS_MODERATE -> "Warm — Moderate Throttling"
            thermalStatus == PowerManager.THERMAL_STATUS_SEVERE -> "Hot — Severe Throttling"
            thermalStatus >= PowerManager.THERMAL_STATUS_CRITICAL -> "Critical — Pause Inference"
            else -> "Nominal"
        }

        val totalRamGb = totalRam / GIB
        val profile = when {
            !is64Bit || totalRamGb < 5.0 || cpuCores < 4 -> PhotoCompatibilityProfile.LOW
            totalRamGb >= 7.5 && cpuCores >= 6 -> PhotoCompatibilityProfile.HIGH
            else -> PhotoCompatibilityProfile.BALANCED
        }

        val warnings = buildList {
            if (!is64Bit) {
                add("32-bit Android ABI detected. Multi-GB diffusion weights cannot safely map in memory.")
            }
            if (totalRamGb > 0.0 && totalRamGb < 4.0) {
                add("Under 4 GB RAM detected. Use only INT8-quantized LCM models at 512×512 or lower.")
            }
            if (availStorage > 0L && availStorage < 2L * 1024L * 1024L * 1024L) {
                add("Less than 2 GB free storage available. Free space before downloading model weights.")
            }
            if (pct != null && pct <= 20 && !charging) {
                add("Battery is low ($pct%). Charging is recommended during local diffusion generation.")
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && thermalStatus >= PowerManager.THERMAL_STATUS_MODERATE) {
                add("Device temperature is elevated ($thermalLabel). Performance may throttle.")
            }
        }

        val manufacturer = Build.MANUFACTURER.orEmpty().replaceFirstChar {
            if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString()
        }
        val deviceModel = "$manufacturer ${Build.MODEL.orEmpty()}".trim().ifEmpty { "Android Device" }

        DevicePhotoCapabilityReport(
            deviceModel = deviceModel,
            androidVersion = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            apiLevel = Build.VERSION.SDK_INT,
            cpuCores = cpuCores,
            abis = abis,
            is64Bit = is64Bit,
            totalRamBytes = totalRam,
            availableRamBytes = availRam,
            totalStorageBytes = totalStorage,
            availableStorageBytes = availStorage,
            vulkanSupported = vulkan,
            nnapiAvailable = nnapi,
            preferredExecutionProvider = if (nnapi) "NNAPI with CPU fallback" else "CPU (XNNPACK multi-thread)",
            thermalStateLabel = thermalLabel,
            batteryPercent = pct,
            isCharging = charging,
            profile = profile,
            maxRecommendedResolution = profile.maxNativeResolution,
            warnings = warnings,
            scannedAtMillis = System.currentTimeMillis(),
        )
    }

    fun evaluateModelCompatibility(
        entry: PhotoModelCatalogEntry,
        report: DevicePhotoCapabilityReport,
    ): Pair<Boolean, String> {
        if (!report.is64Bit && report.apiLevel > 0) {
            return false to "Requires 64-bit ARM64/x86_64 Android device"
        }
        if (report.totalRamBytes > 0L && report.totalRamGb + 0.35 < entry.minRamGb) {
            return false to "Needs ~${String.format(Locale.US, "%.1f", entry.minRamGb)} GB RAM (device has ${String.format(Locale.US, "%.1f", report.totalRamGb)} GB)"
        }
        if (report.availableStorageBytes > 0L && report.availableStorageBytes < entry.approximateSizeBytes + 250L * 1024L * 1024L) {
            return true to "Low free storage (${String.format(Locale.US, "%.1f", report.availableStorageGb)} GB free) — free space before download"
        }
        return true to "Compatible (${report.profile.label} profile)"
    }
}
