package com.example.data.preferences

import android.content.Context

/**
 * Tiny synchronous mirror of the user's theme choice.
 *
 * DataStore is the source of truth, but its first read on a cold start can take hundreds of
 * milliseconds. SharedPreferences is already in memory after the first access, so reading it in
 * the ViewModel constructor lets the very first frame use the saved theme.
 */
class ThemeCache(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)

    fun read(): Pair<ThemePreference, AppColorTheme>? {
        val theme = prefs.getString(KEY_THEME, null) ?: return null
        val color = prefs.getString(KEY_COLOR, null) ?: return null
        val themePref = runCatching { ThemePreference.valueOf(theme) }.getOrNull() ?: return null
        val colorTheme = runCatching { AppColorTheme.valueOf(color) }.getOrNull() ?: return null
        return themePref to colorTheme
    }

    fun write(themePreference: ThemePreference, colorTheme: AppColorTheme) {
        prefs.edit()
            .putString(KEY_THEME, themePreference.name)
            .putString(KEY_COLOR, colorTheme.name)
            .apply()
    }

    private companion object {
        const val FILE_NAME = "masroofi_theme_cache"
        const val KEY_THEME = "theme_preference"
        const val KEY_COLOR = "color_theme"
    }
}
