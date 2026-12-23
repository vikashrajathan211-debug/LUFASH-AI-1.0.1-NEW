package com.lufash.ai.liquidglass.data

import android.content.Context
import com.lufash.ai.liquidglass.model.LiquidGlassTheme
import com.lufash.ai.liquidglass.model.TransformationMode

/**
 * Lightweight local preferences store for the Liquid Glass Transformation Engine.
 * Stores UI preferences and recent URLs only — never stores cookies, passwords, or account secrets.
 */
class LiquidGlassPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadTheme(): LiquidGlassTheme {
        val raw = prefs.getString(KEY_THEME, LiquidGlassTheme.DARK_LIQUID_GLASS.name)
        return LiquidGlassTheme.entries.firstOrNull { it.name == raw } ?: LiquidGlassTheme.DARK_LIQUID_GLASS
    }

    fun saveTheme(theme: LiquidGlassTheme) {
        prefs.edit().putString(KEY_THEME, theme.name).apply()
    }

    fun loadMode(): TransformationMode {
        val raw = prefs.getString(KEY_MODE, TransformationMode.LIQUID_GLASS_ENHANCED.name)
        return TransformationMode.entries.firstOrNull { it.name == raw } ?: TransformationMode.LIQUID_GLASS_ENHANCED
    }

    fun saveMode(mode: TransformationMode) {
        prefs.edit().putString(KEY_MODE, mode.name).apply()
    }

    fun isBubbleEffectsEnabled(): Boolean = prefs.getBoolean(KEY_BUBBLES_ENABLED, true)

    fun setBubbleEffectsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BUBBLES_ENABLED, enabled).apply()
    }

    fun isLowPowerMode(): Boolean = prefs.getBoolean(KEY_LOW_POWER_MODE, false)

    fun setLowPowerMode(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LOW_POWER_MODE, enabled).apply()
    }

    fun loadLastUrl(): String = prefs.getString(KEY_LAST_URL, "").orEmpty()

    fun saveLastUrl(url: String) {
        if (url.startsWith("https://", ignoreCase = true)) {
            prefs.edit().putString(KEY_LAST_URL, url.take(500)).apply()
        }
    }

    private companion object {
        const val PREFS_NAME = "lufash_liquid_glass_prefs"
        const val KEY_THEME = "theme"
        const val KEY_MODE = "mode"
        const val KEY_BUBBLES_ENABLED = "bubbles_enabled"
        const val KEY_LOW_POWER_MODE = "low_power_mode"
        const val KEY_LAST_URL = "last_url"
    }
}
