package com.lufash.ai.data

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.MediaCodecList
import android.media.MediaMetadataRetriever
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.StatFs
import android.provider.OpenableColumns
import com.lufash.ai.model.CompatibilitySectionResult
import com.lufash.ai.model.CompatibilityStatus
import com.lufash.ai.model.CompatibilityVerdict
import com.lufash.ai.model.DeviceCompatibilityReport
import com.lufash.ai.model.LocalRuntimeEvaluation
import com.lufash.ai.model.LocalVideoVerificationResult
import com.lufash.ai.model.PerformanceProfileId
import com.lufash.ai.model.ThermalBatterySnapshot
import com.lufash.ai.model.VideoCodecSupport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

object DeviceScanner {
    private const val GIB = 1024L * 1024L * 1024L

    suspend fun scanDevice(context: Context): DeviceCompatibilityReport = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val now = System.currentTimeMillis()
        val cpuCores = Runtime.getRuntime().availableProcessors()
        val abis = Build.SUPPORTED_ABIS?.toList().orEmpty()
        val is64Bit = Build.SUPPORTED_64_BIT_ABIS?.isNotEmpty() == true

        val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        val totalRamBytes: Long? = if (am != null) {
            am.getMemoryInfo(memInfo)
            memInfo.totalMem
        } else {
            null
        }
        val availableRamBytes: Long? = if (am != null) memInfo.availMem else null

        val (totalStorageBytes, availableStorageBytes) = runCatching {
            val stat = StatFs(appContext.filesDir.absolutePath)
            stat.totalBytes to stat.availableBytes
        }.getOrDefault(null to null)

        val pm = appContext.packageManager
        val vulkanSupported = pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL)
        val vulkanVersionSupported = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_VERSION)
        } else {
            false
        }

        val thermalBattery = readThermalAndBattery(appContext)
        val codecs = detectCodecs()
        val supportedCodecCount = codecs.count { it.isSupported }
        val networkLabel = readNetworkLabel(appContext)

        val dm = appContext.resources.displayMetrics
        val widthDp = (dm.widthPixels / dm.density).roundToInt()
        val heightDp = (dm.heightPixels / dm.density).roundToInt()
        val screenClassLabel = when {
            widthDp >= 840 -> "Expanded / Tablet"
            widthDp >= 600 -> "Medium / Foldable"
            else -> "Compact Mobile"
        }

        val safeAiBudgetBytes = if (totalRamBytes != null) {
            max(512L * 1024L * 1024L, (totalRamBytes * 0.45).toLong())
        } else {
            (1.5 * GIB).toLong()
        }

        val recommendedProfile = when {
            totalRamBytes != null && totalRamBytes >= 6L * GIB && cpuCores >= 6 -> PerformanceProfileId.ENHANCED
            totalRamBytes != null && totalRamBytes >= 4L * GIB -> PerformanceProfileId.BALANCED
            else -> PerformanceProfileId.LOW
        }

        val runtimeEvaluations = listOf(
            LocalRuntimeEvaluation(
                id = "native_ggml_vulkan",
                label = "Native Android GGML / Vulkan",
                category = "NATIVE_ANDROID",
                status = if (vulkanSupported) CompatibilityStatus.LIMITED else CompatibilityStatus.UNSUPPORTED,
                summary = if (vulkanSupported) {
                    "Vulkan driver present (inference library not bundled)"
                } else {
                    "Vulkan hardware level not reported"
                },
                note = "Requires linking a compiled C++/NDK GGML Vulkan binary and verified quantized T2V/I2V weights.",
            ),
            LocalRuntimeEvaluation(
                id = "opencl_android",
                label = "OpenCL GPU Compute",
                category = "NATIVE_ANDROID",
                status = CompatibilityStatus.UNSUPPORTED,
                summary = "OpenCL runtime not bundled",
                note = "GPU vendor name alone never guarantees OpenCL compute compatibility across Android devices.",
            ),
            LocalRuntimeEvaluation(
                id = "onnx_mobile",
                label = "ONNX Runtime Mobile (NNAPI / XNNPACK)",
                category = "NATIVE_ANDROID",
                status = CompatibilityStatus.UNSUPPORTED,
                summary = "Native AAR runtime not bundled",
                note = "Requires verified ONNX video diffusion graphs and compiled native execution providers.",
            ),
            LocalRuntimeEvaluation(
                id = "arm64_cpu",
                label = "ARM64 Multi-Thread CPU",
                category = "CPU",
                status = if (is64Bit) CompatibilityStatus.LIMITED else CompatibilityStatus.UNSUPPORTED,
                summary = if (is64Bit) {
                    "64-bit ABI supported (${abis.joinToString()})"
                } else {
                    "32-bit ABI only — cannot map multi-GB weights"
                },
                note = "CPU diffusion without GPU shaders is typically very slow (tens of minutes per clip).",
            ),
            LocalRuntimeEvaluation(
                id = "media_codec",
                label = "Android MediaCodec Hardware Video",
                category = "MEDIA",
                status = if (supportedCodecCount >= 2) CompatibilityStatus.COMPATIBLE else CompatibilityStatus.LIMITED,
                summary = "$supportedCodecCount of ${codecs.size} standard codecs available",
                note = "Used for genuine local MP4 decoding and output metadata verification.",
            ),
        )

        val memoryStatus = when {
            totalRamBytes == null -> CompatibilityStatus.LIMITED
            totalRamBytes >= 6L * GIB -> CompatibilityStatus.COMPATIBLE
            totalRamBytes >= 4L * GIB -> CompatibilityStatus.LIMITED
            else -> CompatibilityStatus.UNSUPPORTED
        }
        val storageStatus = when {
            availableStorageBytes == null -> CompatibilityStatus.LIMITED
            availableStorageBytes >= 3L * GIB -> CompatibilityStatus.COMPATIBLE
            else -> CompatibilityStatus.LIMITED
        }
        val graphicsStatus = when {
            vulkanSupported && vulkanVersionSupported -> CompatibilityStatus.COMPATIBLE
            vulkanSupported -> CompatibilityStatus.LIMITED
            else -> CompatibilityStatus.UNSUPPORTED
        }
        val videoStatus = when {
            supportedCodecCount >= 2 -> CompatibilityStatus.COMPATIBLE
            supportedCodecCount >= 1 -> CompatibilityStatus.LIMITED
            else -> CompatibilityStatus.UNSUPPORTED
        }

        val verdict = if (vulkanSupported && is64Bit) {
            CompatibilityVerdict.EXPERIMENTAL_MODE
        } else {
            CompatibilityVerdict.NOT_COMPATIBLE
        }
        val verdictLabel = if (vulkanSupported && is64Bit) {
            "RUNTIME & WEIGHTS MISSING (NO SERVER FALLBACK)"
        } else {
            "NOT COMPATIBLE — NO LOCAL RUNTIME BUNDLED"
        }

        val manufacturer = Build.MANUFACTURER.orEmpty().replaceFirstChar {
            if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString()
        }
        val modelName = Build.MODEL.orEmpty()
        val deviceModel = "$manufacturer $modelName".trim().ifEmpty { "Android Device" }
        val osVersion = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"

        val adaptationsApplied = listOf(
            "Server Engine is disabled — zero cloud APIs or hidden server fallbacks.",
            "Recommended starting profile: ${recommendedProfile.name} (RAM alone never guarantees compatibility).",
            "Adaptive crystal-glass layout tuned for $screenClassLabel (${widthDp}×${heightDp}dp @ ${String.format(Locale.US, "%.1f", dm.density)}x).",
        )

        val limitations = listOf(
            "No genuine local neural T2V/I2V video diffusion runtime is bundled in this APK.",
            "Verified quantized model weights (GGUF/ONNX/SafeTensors) are not pre-installed.",
            "Never assumes GPU acceleration merely from device brand — capability checks are enforced dynamically.",
            "Never substitutes fake slideshows, zooms, or server requests when local inference is unavailable.",
        )

        val availNote = availableRamBytes?.let { " (${VideoModels.formatBytes(it)} currently free)" }.orEmpty()

        DeviceCompatibilityReport(
            scannedAtMillis = now,
            overallCompatibility = CompatibilitySectionResult(
                title = "Overall Local Engine Readiness",
                status = CompatibilityStatus.UNSUPPORTED,
                summary = "$deviceModel · Local Neural Video Runtime Missing",
                detail = "All Lufash AI Mobile-Only UI controls, Prompt Intelligence, Model Manager (SHA-256 verification), and local MP4 verification work offline. Actual on-device T2V/I2V diffusion requires a compiled native runtime and model weights.",
            ),
            deviceDetected = CompatibilitySectionResult(
                title = "Device & CPU",
                status = if (cpuCores >= 4 && is64Bit) CompatibilityStatus.COMPATIBLE else CompatibilityStatus.LIMITED,
                summary = "$deviceModel · $cpuCores CPU cores",
                detail = "ABIs: ${abis.joinToString().ifEmpty { "Unknown" }} · 64-bit: ${if (is64Bit) "Yes" else "No"}.",
            ),
            platformCompatibility = CompatibilitySectionResult(
                title = "Android Runtime & APIs",
                status = CompatibilityStatus.COMPATIBLE,
                summary = osVersion,
                detail = "Crypto SHA-256: Available · MediaMetadataRetriever: Available · ThermalManager: ${if (thermalBattery.thermalApiSupported) "Active" else "API 29+ required"}.",
            ),
            screenCompatibility = CompatibilitySectionResult(
                title = "Display & Viewport",
                status = CompatibilityStatus.COMPATIBLE,
                summary = "$screenClassLabel · ${dm.widthPixels}×${dm.heightPixels}px",
                detail = "Logical size ${widthDp}×${heightDp}dp · Preserves pearl-white crystal-glass studio layout.",
            ),
            memoryStatus = CompatibilitySectionResult(
                title = "Physical RAM & Safe Budget",
                status = memoryStatus,
                summary = "${VideoModels.formatBytes(totalRamBytes)}$availNote",
                detail = "Estimated safe AI ceiling (reserving OS headroom): ${VideoModels.formatBytes(safeAiBudgetBytes)}. Devices with 6 GB+ may be considered for Enhanced mode, but RAM alone never guarantees compatibility.",
            ),
            graphicsCompatibility = CompatibilitySectionResult(
                title = "Graphics & Vulkan",
                status = graphicsStatus,
                summary = if (vulkanSupported) "Vulkan Hardware Feature Reported" else "Vulkan Not Reported",
                detail = "Vulkan version feature: ${if (vulkanVersionSupported) "Yes" else "No"} · Native OpenCL/GGML shaders: Not bundled.",
            ),
            videoPlaybackCompatibility = CompatibilitySectionResult(
                title = "Video Playback & Codecs",
                status = videoStatus,
                summary = "$supportedCodecCount of ${codecs.size} video codecs supported",
                detail = "Probed directly against Android MediaCodecList for genuine local MP4 verification.",
            ),
            storageStatus = CompatibilitySectionResult(
                title = "Internal App Storage",
                status = storageStatus,
                summary = "${VideoModels.formatBytes(availableStorageBytes)} free of ${VideoModels.formatBytes(totalStorageBytes)}",
                detail = "Multi-GB model weights require explicit user consent and stay strictly on-device.",
            ),
            thermalBattery = thermalBattery,
            runtimeEvaluations = runtimeEvaluations,
            codecs = codecs,
            networkLabel = networkLabel,
            screenClassLabel = screenClassLabel,
            adaptationsApplied = adaptationsApplied,
            limitations = limitations,
            deviceModel = deviceModel,
            osVersion = osVersion,
            cpuCores = cpuCores,
            totalRamBytes = totalRamBytes,
            availableStorageBytes = availableStorageBytes,
            totalStorageBytes = totalStorageBytes,
            vulkanSupported = vulkanSupported,
            is64Bit = is64Bit,
            safeAiBudgetBytes = safeAiBudgetBytes,
            recommendedProfile = recommendedProfile,
            verdict = verdict,
            verdictLabel = verdictLabel,
            compatibilityMessage = "Device capabilities were scanned locally without brand hardcoding. Genuine on-device T2V/I2V requires a compiled neural video runtime and verified quantized weights.",
        )
    }

    private fun readThermalAndBattery(context: Context): ThermalBatterySnapshot {
        val batteryIntent = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()

        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val pct = if (level >= 0 && scale > 0) ((level * 100f) / scale).roundToInt() else null
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL

        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val thermalSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && pm != null
        val thermalStatus = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && pm != null) {
            pm.currentThermalStatus
        } else {
            -1
        }
        val thermalLabel = when {
            !thermalSupported -> "Thermal status API requires Android 10 (API 29+)"
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> when (thermalStatus) {
                PowerManager.THERMAL_STATUS_NONE -> "Nominal (cool)"
                PowerManager.THERMAL_STATUS_LIGHT -> "Light thermal load"
                PowerManager.THERMAL_STATUS_MODERATE -> "Moderate thermal throttling risk"
                PowerManager.THERMAL_STATUS_SEVERE -> "Severe thermal throttling"
                PowerManager.THERMAL_STATUS_CRITICAL -> "Critical — pause heavy tasks"
                PowerManager.THERMAL_STATUS_EMERGENCY -> "Emergency thermal state"
                PowerManager.THERMAL_STATUS_SHUTDOWN -> "Thermal shutdown imminent"
                else -> "Status code $thermalStatus"
            }
            else -> "Unavailable"
        }

        val warning = buildList {
            if (pct != null && pct <= 20 && !charging) {
                add("Low battery ($pct%). Charge the device before attempting sustained local inference.")
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && thermalStatus >= PowerManager.THERMAL_STATUS_MODERATE) {
                add("Device thermal status is elevated ($thermalLabel).")
            }
        }.joinToString(" ").ifBlank { null }

        return ThermalBatterySnapshot(
            batteryApiSupported = pct != null,
            batteryLevelPercent = pct,
            isCharging = if (pct != null) charging else null,
            thermalApiSupported = thermalSupported,
            thermalStateLabel = thermalLabel,
            warning = warning,
        )
    }

    private fun detectCodecs(): List<VideoCodecSupport> {
        val candidates = listOf(
            "H.264 / AVC" to "video/avc",
            "H.265 / HEVC" to "video/hevc",
            "VP9" to "video/x-vnd.on2.vp9",
            "AV1" to "video/av01",
            "MPEG-4" to "video/mp4v-es",
        )
        val codecs = runCatching {
            MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.filter { !it.isEncoder }
        }.getOrDefault(emptyList())

        return candidates.map { (label, mime) ->
            val matching = codecs.filter { info ->
                info.supportedTypes.any { it.equals(mime, ignoreCase = true) }
            }
            val isSupported = matching.isNotEmpty()
            val isHw = matching.any { info ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    info.isHardwareAccelerated
                } else {
                    !info.name.startsWith("OMX.google.", ignoreCase = true) &&
                        !info.name.startsWith("c2.android.", ignoreCase = true)
                }
            }
            VideoCodecSupport(
                label = label,
                mime = mime,
                isSupported = isSupported,
                isHardwareAccelerated = isHw,
            )
        }
    }

    private fun readNetworkLabel(context: Context): String {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return "Offline (local-only mode)"
        val active = cm.activeNetwork ?: return "Offline (local-only mode)"
        val caps = cm.getNetworkCapabilities(active) ?: return "Offline (local-only mode)"
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi (unused in Mobile-Only)"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular (unused in Mobile-Only)"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet (unused in Mobile-Only)"
            else -> "Online (unused in Mobile-Only)"
        }
    }

    fun queryDisplayName(context: Context, uri: Uri): String {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) return cursor.getString(idx) ?: uri.lastPathSegment ?: "file"
                    }
                }
        }
        return uri.lastPathSegment ?: "file"
    }

    private fun queryFileSize(context: Context, uri: Uri): Long {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (idx >= 0 && !cursor.isNull(idx)) return cursor.getLong(idx)
                    }
                }
        }
        return 0L
    }

    suspend fun computeSha256(context: Context, uri: Uri): Pair<String, Long> = withContext(Dispatchers.IO) {
        val digest = MessageDigest.getInstance("SHA-256")
        var totalBytes = 0L
        val buffer = ByteArray(64 * 1024)
        val input = context.contentResolver.openInputStream(uri)
            ?: error("Could not open selected file.")
        input.use { stream ->
            while (true) {
                val read = stream.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
                totalBytes += read
            }
        }
        val hex = digest.digest().joinToString("") { "%02x".format(it) }
        hex to totalBytes
    }

    suspend fun verifyLocalVideoUri(
        context: Context,
        uri: Uri,
        expectedDurationSeconds: Int?,
    ): LocalVideoVerificationResult = withContext(Dispatchers.IO) {
        val name = queryDisplayName(context, uri)
        val sizeBytes = queryFileSize(context, uri)
        val mime = context.contentResolver.getType(uri) ?: "unknown"
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
            val durationSec = durationMs?.let { it / 1000.0 }
            val hasAudio = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)
                ?.equals("yes", ignoreCase = true)
            val frameCount = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)?.toLongOrNull()
            val fps = if (frameCount != null && durationSec != null && durationSec > 0.1) {
                frameCount / durationSec
            } else {
                null
            }

            val warnings = buildList {
                if (expectedDurationSeconds != null && durationSec != null) {
                    if (abs(durationSec - expectedDurationSeconds) > 0.35) {
                        add(
                            "Actual duration (${String.format(Locale.US, "%.2f", durationSec)}s) does not match requested ${expectedDurationSeconds}s."
                        )
                    }
                }
                if (width == null || height == null || width == 0 || height == 0) {
                    add("Video track reported empty dimensions (may be audio-only or corrupted).")
                }
            }
            val durationMatches = if (expectedDurationSeconds != null && durationSec != null) {
                abs(durationSec - expectedDurationSeconds) <= 0.35
            } else {
                null
            }
            val playable = (width ?: 0) > 0 && (height ?: 0) > 0 && (durationSec ?: 0.0) > 0.0

            LocalVideoVerificationResult(
                fileName = name,
                fileSizeBytes = sizeBytes,
                mimeType = mime,
                playable = playable,
                width = width,
                height = height,
                durationSeconds = durationSec,
                expectedDurationSeconds = expectedDurationSeconds,
                durationMatches = durationMatches,
                frameRate = fps,
                hasAudio = hasAudio,
                warnings = warnings,
                error = null,
            )
        } catch (t: Throwable) {
            LocalVideoVerificationResult(
                fileName = name,
                fileSizeBytes = sizeBytes,
                mimeType = mime,
                playable = false,
                width = null,
                height = null,
                durationSeconds = null,
                expectedDurationSeconds = expectedDurationSeconds,
                durationMatches = null,
                frameRate = null,
                hasAudio = null,
                warnings = emptyList(),
                error = "File could not be decoded as a playable video on this device (${t.message ?: "decoder error"}).",
            )
        } finally {
            runCatching { retriever.release() }
        }
    }
}
