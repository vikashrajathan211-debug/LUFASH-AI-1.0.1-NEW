package com.lufash.ai.filmstudio.network

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import com.lufash.ai.filmstudio.model.ConnectionVerificationSnapshot
import com.lufash.ai.filmstudio.model.ReadinessItem
import com.lufash.ai.filmstudio.model.VerificationStatus
import com.lufash.ai.filmstudio.notifications.VideoNotificationHelper
import com.lufash.ai.network.OnlineConnectivityMonitor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

data class VerifiedVideoMetadata(
    val isValid: Boolean,
    val fileSizeBytes: Long = 0L,
    val durationSeconds: Int? = null,
    val widthPx: Int = 0,
    val heightPx: Int = 0,
    val mimeType: String = "",
    val resolutionLabel: String = "",
    val aspectRatioLabel: String = "",
    val errorReason: String = "",
)

/**
 * Real device & network verification engine.
 * Verifies connectivity, website reachability, external browser intent handling,
 * Android 13-16 notification permissions, document picker availability, and
 * actual imported video file integrity using MediaMetadataRetriever.
 * Never fakes success and never conflates website reachability with AI generation access.
 */
object ConnectionAndMediaVerifier {

    suspend fun verifyConnectionEnvironment(
        context: Context,
        websiteUrl: String,
        signInConfirmedByProvider: Boolean = false,
        generationMechanismAvailable: Boolean = false,
    ): ConnectionVerificationSnapshot = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val appCtx = context.applicationContext
        val pm = appCtx.packageManager

        // 1. Real internet connectivity
        val hasInternet = OnlineConnectivityMonitor.hasActiveInternet(appCtx)
        val internetStatus = if (hasInternet) VerificationStatus.VERIFIED else VerificationStatus.CONNECTION_FAILED
        val internetDetail = if (hasInternet) {
            "Active network with internet capability detected."
        } else {
            "No active internet connection detected. Turn on Wi-Fi or mobile data."
        }

        // 2. Real external browser intent handling (works on Android 11-16 thanks to <queries>)
        val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
        }
        val browserResolve = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.resolveActivity(browserIntent, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.resolveActivity(browserIntent, PackageManager.MATCH_DEFAULT_ONLY)
            }
        }.getOrNull()
        val browserStatus = if (browserResolve != null) VerificationStatus.VERIFIED else VerificationStatus.CONNECTION_FAILED
        val browserLabel = runCatching { browserResolve?.loadLabel(pm)?.toString() }.getOrNull().orEmpty()
        val browserDetail = if (browserResolve != null) {
            "Browser available${if (browserLabel.isNotBlank()) " ($browserLabel)" else ""}."
        } else {
            "No external HTTPS browser handler found on this device."
        }

        // 3. Real Android deep-link intent handling check (return-to-app intent filter)
        val callbackIntent = Intent(Intent.ACTION_VIEW, Uri.parse("com.aistudio.lufashai.kxqmzp://oauth/callback")).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
            setPackage(appCtx.packageName)
        }
        val intentResolve = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.resolveActivity(callbackIntent, PackageManager.ResolveInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.resolveActivity(callbackIntent, 0)
            }
        }.getOrNull()
        val intentStatus = if (intentResolve != null) VerificationStatus.VERIFIED else VerificationStatus.NOT_VERIFIED
        val intentDetail = if (intentResolve != null) {
            "App return intent filter is registered."
        } else {
            "Return-to-app intent filter could not be verified."
        }

        // 4. Real Document Picker check (zero-permission video import on Android 13-16)
        val docIntent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "video/*"
        }
        val docResolve = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.resolveActivity(docIntent, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.resolveActivity(docIntent, PackageManager.MATCH_DEFAULT_ONLY)
            }
        }.getOrNull()
        val docStatus = if (docResolve != null) VerificationStatus.VERIFIED else VerificationStatus.NOT_VERIFIED
        val docDetail = if (docResolve != null) {
            "Native Android document picker is available (no broad storage permission required)."
        } else {
            "Document picker handler not detected; Photo Picker fallback will be used."
        }

        // 5. Real Android 13/14/15/16 Notification Permission check
        val notifGranted = VideoNotificationHelper.hasNotificationPermission(appCtx)
        val notifStatus = if (notifGranted) VerificationStatus.VERIFIED else VerificationStatus.PERMISSION_REQUIRED
        val notifDetail = if (notifGranted) {
            "Notifications allowed (Android ${Build.VERSION.RELEASE})."
        } else {
            "Grant notification permission to receive alerts on Android 13–16."
        }

        // 6. Real website reachability check (strictly separate from AI generation availability)
        var websiteStatus = VerificationStatus.NOT_VERIFIED
        var websiteDetail = "No website URL entered yet."
        var httpCode = 0
        var latencyMs = 0L

        if (websiteUrl.isNotBlank()) {
            val urlCheck = UrlSecurityValidator.validateHttpsUrl(websiteUrl)
            if (urlCheck is UrlValidationResult.Invalid) {
                websiteStatus = VerificationStatus.CONNECTION_FAILED
                websiteDetail = urlCheck.reason
            } else if (!hasInternet) {
                websiteStatus = VerificationStatus.CONNECTION_FAILED
                websiteDetail = "Cannot reach website while offline."
            } else {
                val valid = urlCheck as UrlValidationResult.Valid
                val dnsError = UrlSecurityValidator.verifyPublicHostResolution(valid.host)
                if (dnsError != null) {
                    websiteStatus = VerificationStatus.CONNECTION_FAILED
                    websiteDetail = dnsError
                } else {
                    val start = System.currentTimeMillis()
                    val resp = HttpExecutor.request(
                        method = "GET",
                        urlString = valid.fullUrl,
                        accept = "text/html,application/xhtml+xml;q=0.9,*/*;q=0.5",
                    )
                    latencyMs = (System.currentTimeMillis() - start).coerceAtLeast(1L)
                    resp.onSuccess { ok ->
                        httpCode = ok.code
                        if (ok.code in 200..399) {
                            websiteStatus = VerificationStatus.VERIFIED
                            websiteDetail = "Reachable (HTTP ${ok.code} · ${latencyMs}ms). Does not verify AI generation access."
                        } else {
                            websiteStatus = VerificationStatus.PROVIDER_UNAVAILABLE
                            websiteDetail = "Website responded with HTTP ${ok.code} (${latencyMs}ms)."
                        }
                    }.onFailure { err ->
                        websiteStatus = VerificationStatus.CONNECTION_FAILED
                        websiteDetail = err.message?.take(120) ?: "Failed to reach ${valid.host}."
                    }
                }
            }
        }

        // 7. Sign-in status (never faked!)
        val signInStatus = if (signInConfirmedByProvider) VerificationStatus.VERIFIED else VerificationStatus.EXTERNAL_BROWSER_REQUIRED
        val signInDetail = if (signInConfirmedByProvider) {
            "Sign-in confirmed by provider."
        } else {
            "Sign-in status cannot be confirmed from a public scan; authenticate on the official site if needed."
        }

        // 8. Generation connectivity (strictly separate from website accessibility!)
        val genStatus = if (generationMechanismAvailable) VerificationStatus.VERIFIED else VerificationStatus.PROVIDER_UNAVAILABLE
        val genDetail = if (generationMechanismAvailable) {
            "Authorized native generation mechanism verified."
        } else {
            "Separate from website accessibility. No authorized native generation mechanism is connected."
        }

        ConnectionVerificationSnapshot(
            internetStatus = internetStatus,
            internetDetail = internetDetail,
            websiteStatus = websiteStatus,
            websiteDetail = websiteDetail,
            websiteHttpCode = httpCode,
            websiteLatencyMs = latencyMs,
            externalBrowserStatus = browserStatus,
            externalBrowserDetail = browserDetail,
            intentHandlingStatus = intentStatus,
            intentHandlingDetail = intentDetail,
            documentPickerStatus = docStatus,
            documentPickerDetail = docDetail,
            notificationPermissionStatus = notifStatus,
            notificationPermissionDetail = notifDetail,
            signInStatus = signInStatus,
            signInDetail = signInDetail,
            generationConnectivityStatus = genStatus,
            generationConnectivityDetail = genDetail,
            checkedAtMillis = now,
            isChecking = false,
        )
    }

    fun buildReadinessItems(
        snapshot: ConnectionVerificationSnapshot,
        publicScanStatus: VerificationStatus,
        publicScanDetail: String,
        modelDiscoveryStatus: VerificationStatus,
        modelDiscoveryDetail: String,
        featureDiscoveryStatus: VerificationStatus,
        featureDiscoveryDetail: String,
    ): List<ReadinessItem> = listOf(
        ReadinessItem("internet", "Internet Connectivity", snapshot.internetStatus, snapshot.internetDetail),
        ReadinessItem("website", "Provider Website Reachable", snapshot.websiteStatus, snapshot.websiteDetail),
        ReadinessItem("public_scan", "Public Interface Scanning", publicScanStatus, publicScanDetail),
        ReadinessItem("model_discovery", "Model Discovery", modelDiscoveryStatus, modelDiscoveryDetail),
        ReadinessItem("feature_discovery", "Feature Discovery", featureDiscoveryStatus, featureDiscoveryDetail),
        ReadinessItem("browser", "External Browser Launch", snapshot.externalBrowserStatus, snapshot.externalBrowserDetail),
        ReadinessItem("intent", "Android Intent Handling", snapshot.intentHandlingStatus, snapshot.intentHandlingDetail),
        ReadinessItem("sign_in", "User Sign-In Confirmation", snapshot.signInStatus, snapshot.signInDetail),
        ReadinessItem("video_import", "Native Video Picker (Android 13–16)", snapshot.documentPickerStatus, snapshot.documentPickerDetail),
        ReadinessItem("notifications", "Notification Permission", snapshot.notificationPermissionStatus, snapshot.notificationPermissionDetail),
        ReadinessItem("generation", "In-App Generation Execution", snapshot.generationConnectivityStatus, snapshot.generationConnectivityDetail),
    )

    /**
     * Verifies an actual imported video file before marking import successful.
     * Confirms non-zero size, readable video track, valid duration, and dimensions.
     */
    fun verifyImportedVideoFile(file: File, reportedMime: String = ""): VerifiedVideoMetadata {
        if (!file.exists() || file.length() <= 0L) {
            return VerifiedVideoMetadata(isValid = false, errorReason = "Imported file is empty or missing.")
        }
        val sizeBytes = file.length()
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val hasVideo = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO)
            if (!hasVideo.equals("yes", ignoreCase = true)) {
                return VerifiedVideoMetadata(
                    isValid = false,
                    fileSizeBytes = sizeBytes,
                    errorReason = "Selected file does not contain a readable video track.",
                )
            }
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val mime = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE).orEmpty()
                .ifBlank { reportedMime }

            if (durationMs <= 0L) {
                return VerifiedVideoMetadata(
                    isValid = false,
                    fileSizeBytes = sizeBytes,
                    mimeType = mime,
                    errorReason = "Video duration could not be verified (file may be incomplete or corrupted).",
                )
            }
            if (width <= 0 || height <= 0) {
                return VerifiedVideoMetadata(
                    isValid = false,
                    fileSizeBytes = sizeBytes,
                    mimeType = mime,
                    errorReason = "Video dimensions could not be verified.",
                )
            }

            val resLabel = formatResolutionLabel(width, height)
            val ratioLabel = formatAspectRatioLabel(width, height)
            VerifiedVideoMetadata(
                isValid = true,
                fileSizeBytes = sizeBytes,
                durationSeconds = ((durationMs + 500L) / 1000L).toInt().coerceAtLeast(1),
                widthPx = width,
                heightPx = height,
                mimeType = mime,
                resolutionLabel = resLabel,
                aspectRatioLabel = ratioLabel,
            )
        } catch (err: Throwable) {
            VerifiedVideoMetadata(
                isValid = false,
                fileSizeBytes = sizeBytes,
                errorReason = "Failed to verify video file: ${err.message ?: "unsupported codec or corrupted file"}.",
            )
        } finally {
            runCatching { retriever.release() }
        }
    }

    internal fun formatResolutionLabel(width: Int, height: Int): String {
        val shortEdge = minOf(width, height)
        return when {
            shortEdge >= 2160 -> "4K (${width}x${height})"
            shortEdge >= 1080 -> "1080p"
            shortEdge >= 720 -> "720p"
            shortEdge >= 480 -> "480p"
            else -> "${width}x${height}"
        }
    }

    internal fun formatAspectRatioLabel(width: Int, height: Int): String {
        if (width <= 0 || height <= 0) return ""
        val ratio = width.toFloat() / height.toFloat()
        return when {
            abs(ratio - (16f / 9f)) < 0.08f -> "16:9"
            abs(ratio - (9f / 16f)) < 0.08f -> "9:16"
            abs(ratio - 1f) < 0.06f -> "1:1"
            abs(ratio - (4f / 3f)) < 0.08f -> "4:3"
            abs(ratio - (3f / 4f)) < 0.08f -> "3:4"
            abs(ratio - (21f / 9f)) < 0.12f -> "21:9"
            else -> "$width:$height"
        }
    }
}
