package net.winedownwednesday.web

import kotlinx.browser.localStorage

private const val KEY = "wdw_dark_mode"

/** Returns true (dark) by default if no preference has been saved yet. */
fun loadThemePreference(): Boolean =
    runCatching { localStorage.getItem(KEY)?.toBooleanStrictOrNull() }.getOrNull() ?: true

fun saveThemePreference(isDark: Boolean) {
    try {
        localStorage.setItem(KEY, isDark.toString())
    } catch (_: Throwable) {
        // Ignore storage quota or private-browsing errors
    }
}
