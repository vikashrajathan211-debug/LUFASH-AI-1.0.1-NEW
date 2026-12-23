package com.lufash.ai.liquidglass.model

import androidx.compose.ui.graphics.Color
import kotlinx.serialization.Serializable

/**
 * Six Liquid Glass visual themes that switch both native Compose surfaces and
 * live website CSS styling instantaneously without reloading the website.
 */
@Serializable
enum class LiquidGlassTheme(
    val displayName: String,
    val shortName: String,
    val cssSurfaceBg: String,
    val cssSurfaceStrong: String,
    val cssBorder: String,
    val cssGlow: String,
    val cssAccent: String,
    val cssAccentSecondary: String,
    val cssTextPrimary: String,
    val cssBlurPx: Int,
    val cssRadiusPx: Int,
    val composePrimaryArgb: Long,
    val composeSecondaryArgb: Long,
    val composeSurfaceArgb: Long,
    val composeRimArgb: Long,
    val composeInkArgb: Long,
    val composeBubbleRimArgb: Long,
    val isDark: Boolean,
) {
    CRYSTAL_GLASS(
        displayName = "Crystal Glass",
        shortName = "Crystal",
        cssSurfaceBg = "rgba(235, 246, 255, 0.22)",
        cssSurfaceStrong = "rgba(220, 238, 255, 0.34)",
        cssBorder = "rgba(255, 255, 255, 0.52)",
        cssGlow = "rgba(125, 211, 252, 0.36)",
        cssAccent = "rgba(56, 189, 248, 0.85)",
        cssAccentSecondary = "rgba(167, 139, 250, 0.85)",
        cssTextPrimary = "inherit",
        cssBlurPx = 16,
        cssRadiusPx = 16,
        composePrimaryArgb = 0xFF38BDF8,
        composeSecondaryArgb = 0xFFA78BFA,
        composeSurfaceArgb = 0xD11E2F4A,
        composeRimArgb = 0x99E0F2FE,
        composeInkArgb = 0xFFF0F9FF,
        composeBubbleRimArgb = 0x80BAE6FD,
        isDark = true,
    ),
    DARK_LIQUID_GLASS(
        displayName = "Dark Liquid Glass",
        shortName = "Dark",
        cssSurfaceBg = "rgba(38, 16, 66, 0.42)",
        cssSurfaceStrong = "rgba(58, 22, 92, 0.56)",
        cssBorder = "rgba(244, 114, 182, 0.42)",
        cssGlow = "rgba(192, 132, 252, 0.38)",
        cssAccent = "rgba(192, 132, 252, 0.90)",
        cssAccentSecondary = "rgba(244, 114, 182, 0.90)",
        cssTextPrimary = "#F8FAFC",
        cssBlurPx = 18,
        cssRadiusPx = 16,
        composePrimaryArgb = 0xFFC084FC,
        composeSecondaryArgb = 0xFFF472B6,
        composeSurfaceArgb = 0xDA2B0E4E,
        composeRimArgb = 0x88F9A8D4,
        composeInkArgb = 0xFFFDF4FF,
        composeBubbleRimArgb = 0x88F472B6,
        isDark = true,
    ),
    FROSTED_GLASS(
        displayName = "Frosted Glass",
        shortName = "Frosted",
        cssSurfaceBg = "rgba(248, 250, 252, 0.28)",
        cssSurfaceStrong = "rgba(241, 245, 249, 0.42)",
        cssBorder = "rgba(255, 255, 255, 0.62)",
        cssGlow = "rgba(226, 232, 240, 0.34)",
        cssAccent = "rgba(148, 163, 184, 0.88)",
        cssAccentSecondary = "rgba(96, 165, 250, 0.82)",
        cssTextPrimary = "inherit",
        cssBlurPx = 22,
        cssRadiusPx = 18,
        composePrimaryArgb = 0xFFCBD5E1,
        composeSecondaryArgb = 0xFF93C5FD,
        composeSurfaceArgb = 0xD1283344,
        composeRimArgb = 0xB3F8FAFC,
        composeInkArgb = 0xFFF8FAFC,
        composeBubbleRimArgb = 0x80E2E8F0,
        isDark = true,
    ),
    AURORA_GLASS(
        displayName = "Aurora Glass",
        shortName = "Aurora",
        cssSurfaceBg = "rgba(14, 52, 62, 0.36)",
        cssSurfaceStrong = "rgba(32, 72, 88, 0.48)",
        cssBorder = "rgba(94, 234, 212, 0.46)",
        cssGlow = "rgba(45, 212, 191, 0.34)",
        cssAccent = "rgba(45, 212, 191, 0.90)",
        cssAccentSecondary = "rgba(167, 139, 250, 0.88)",
        cssTextPrimary = "#ECFDF5",
        cssBlurPx = 16,
        cssRadiusPx = 16,
        composePrimaryArgb = 0xFF2DD4BF,
        composeSecondaryArgb = 0xFFA78BFA,
        composeSurfaceArgb = 0xD90E3540,
        composeRimArgb = 0x995EEAD4,
        composeInkArgb = 0xFFECFDF5,
        composeBubbleRimArgb = 0x885EEAD4,
        isDark = true,
    ),
    MIDNIGHT_GLASS(
        displayName = "Midnight Glass",
        shortName = "Midnight",
        cssSurfaceBg = "rgba(15, 23, 42, 0.54)",
        cssSurfaceStrong = "rgba(30, 41, 59, 0.68)",
        cssBorder = "rgba(96, 165, 250, 0.42)",
        cssGlow = "rgba(59, 130, 246, 0.35)",
        cssAccent = "rgba(96, 165, 250, 0.92)",
        cssAccentSecondary = "rgba(129, 140, 248, 0.90)",
        cssTextPrimary = "#E2E8F0",
        cssBlurPx = 18,
        cssRadiusPx = 14,
        composePrimaryArgb = 0xFF60A5FA,
        composeSecondaryArgb = 0xFF818CF8,
        composeSurfaceArgb = 0xE60F172A,
        composeRimArgb = 0x8093C5FD,
        composeInkArgb = 0xFFE2E8F0,
        composeBubbleRimArgb = 0x7A60A5FA,
        isDark = true,
    ),
    TRANSPARENT_MINIMAL_GLASS(
        displayName = "Transparent Minimal Glass",
        shortName = "Minimal",
        cssSurfaceBg = "rgba(255, 255, 255, 0.08)",
        cssSurfaceStrong = "rgba(255, 255, 255, 0.14)",
        cssBorder = "rgba(255, 255, 255, 0.28)",
        cssGlow = "rgba(255, 255, 255, 0.16)",
        cssAccent = "rgba(226, 232, 240, 0.85)",
        cssAccentSecondary = "rgba(196, 181, 253, 0.78)",
        cssTextPrimary = "inherit",
        cssBlurPx = 10,
        cssRadiusPx = 12,
        composePrimaryArgb = 0xFFE2E8F0,
        composeSecondaryArgb = 0xFFC4B5FD,
        composeSurfaceArgb = 0x9919152E,
        composeRimArgb = 0x59FFFFFF,
        composeInkArgb = 0xFFF8FAFC,
        composeBubbleRimArgb = 0x55FFFFFF,
        isDark = true,
    );

    val primaryColor: Color get() = Color(composePrimaryArgb)
    val secondaryColor: Color get() = Color(composeSecondaryArgb)
    val surfaceColor: Color get() = Color(composeSurfaceArgb)
    val rimColor: Color get() = Color(composeRimArgb)
    val inkColor: Color get() = Color(composeInkArgb)
    val bubbleRimColor: Color get() = Color(composeBubbleRimArgb)
}

/**
 * Three reversible transformation modes for rendered websites.
 */
@Serializable
enum class TransformationMode(
    val displayName: String,
    val shortName: String,
    val description: String,
) {
    ORIGINAL(
        displayName = "Original Website",
        shortName = "Original",
        description = "Exact original website appearance with zero Lufash styling applied.",
    ),
    LIQUID_GLASS_ENHANCED(
        displayName = "Liquid Glass Enhanced",
        shortName = "Enhanced",
        description = "Keeps original layout and functionality while adding compatible glass surfaces.",
    ),
    NATIVE_EXPERIENCE(
        displayName = "Native Experience",
        shortName = "Native",
        description = "Transforms compatible controls into Lufash AI glass design with safe automatic fallback.",
    ),
}

/**
 * Exact four compatibility states assigned to every scanned website component.
 */
@Serializable
enum class ComponentCompatibilityState(val label: String) {
    FULLY_COMPATIBLE("Fully Compatible"),
    PARTIALLY_COMPATIBLE("Partially Compatible"),
    ORIGINAL_INTERFACE_REQUIRED("Original Interface Required"),
    UNSUPPORTED("Unsupported"),
}

@Serializable
data class ScannedComponentEntry(
    val categoryKey: String,
    val originalName: String,
    val lufashTargetName: String,
    val count: Int,
    val compatibility: ComponentCompatibilityState,
    val note: String = "",
)

@Serializable
data class ResponsiveInfo(
    val hasViewportMeta: Boolean = false,
    val viewportWidth: Int = 0,
    val scrollWidth: Int = 0,
    val hasHorizontalOverflow: Boolean = false,
    val accessibleStylesheetCount: Int = 0,
    val restrictedStylesheetCount: Int = 0,
    val landmarks: List<String> = emptyList(),
)

@Serializable
data class WebsiteScanSnapshot(
    val scannedAtMillis: Long = 0L,
    val url: String = "",
    val title: String = "",
    val siteName: String = "",
    val logoUrl: String = "",
    val readyState: String = "",
    val scannerStatus: String = "Idle",
    val components: List<ScannedComponentEntry> = emptyList(),
    val responsive: ResponsiveInfo = ResponsiveInfo(),
    val crossOriginIframeCount: Int = 0,
    val hasLoginFormDetected: Boolean = false,
    val hasCaptchaOrChallengeDetected: Boolean = false,
    val hasActiveLoadingIndicator: Boolean = false,
    val compatibilityNote: String = "",
    val scanFailed: Boolean = false,
    val failureReason: String = "",
) {
    val totalDetectedElements: Int
        get() = components.sumOf { it.count }

    val fullyCompatibleCount: Int
        get() = components.filter { it.compatibility == ComponentCompatibilityState.FULLY_COMPATIBLE }.sumOf { it.count }

    val partiallyCompatibleCount: Int
        get() = components.filter { it.compatibility == ComponentCompatibilityState.PARTIALLY_COMPATIBLE }.sumOf { it.count }

    val originalRequiredCount: Int
        get() = components.filter { it.compatibility == ComponentCompatibilityState.ORIGINAL_INTERFACE_REQUIRED }.sumOf { it.count }

    val unsupportedCount: Int
        get() = components.filter { it.compatibility == ComponentCompatibilityState.UNSUPPORTED }.sumOf { it.count }
}

@Serializable
data class BrowserErrorEntry(
    val timestampMillis: Long,
    val source: String,
    val message: String,
)

enum class WebLoadStatus(val label: String) {
    IDLE("Ready"),
    LOADING("Loading…"),
    LOADED("Loaded"),
    FAILED("Load Failed"),
    BLOCKED("Embedded View Blocked"),
    OFFLINE("No Internet"),
}
