package net.winedownwednesday.web.data.cache

import kotlinx.browser.window

/**
 * Tab-scoped draft persistence backed by browser `sessionStorage`.
 *
 * Keys are namespaced with [PREFIX] (`"wdw_draft:"`) and never touch `localStorage`
 * so drafts survive `F5` refreshes within the same tab without leaking across tabs
 * or persisting past tab close. Never store secrets, tokens, passwords, or binary
 * payloads here.
 *
 * All storage operations catch [Throwable] so restricted environments (private
 * browsing, disabled storage, or exceeded quota) degrade gracefully.
 */
object DraftStorage {
    const val PREFIX: String = "wdw_draft:"

    fun normalizeUserKey(raw: String?): String? =
        raw?.trim()?.lowercase()?.takeIf { it.isNotBlank() }

    fun saveString(key: String, value: String) {
        if (key.isBlank()) return
        try {
            window.sessionStorage.setItem("$PREFIX$key", value)
        } catch (_: Throwable) {
            // Ignore restricted storage or quota errors
        }
    }

    fun loadString(key: String): String? {
        if (key.isBlank()) return null
        return try {
            window.sessionStorage.getItem("$PREFIX$key")
        } catch (_: Throwable) {
            null
        }
    }

    fun remove(key: String) {
        if (key.isBlank()) return
        try {
            window.sessionStorage.removeItem("$PREFIX$key")
        } catch (_: Throwable) {
            // Ignore restricted storage errors
        }
    }

    fun clearPrefix(prefix: String) {
        try {
            val storage = window.sessionStorage
            val fullPrefix = "$PREFIX$prefix"
            val keysToRemove = mutableListOf<String>()
            val count = storage.length
            for (i in 0 until count) {
                val storageKey = storage.key(i)
                if (storageKey != null && storageKey.startsWith(fullPrefix)) {
                    keysToRemove.add(storageKey)
                }
            }
            for (storageKey in keysToRemove) {
                storage.removeItem(storageKey)
            }
        } catch (_: Throwable) {
            // Ignore restricted storage errors
        }
    }

    fun saveRawSessionString(rawKey: String, value: String) {
        if (rawKey.isBlank()) return
        try {
            window.sessionStorage.setItem(rawKey, value)
        } catch (_: Throwable) {
            // Ignore restricted storage or quota errors
        }
    }

    fun loadRawSessionString(rawKey: String): String? {
        if (rawKey.isBlank()) return null
        return try {
            window.sessionStorage.getItem(rawKey)
        } catch (_: Throwable) {
            null
        }
    }

    fun removeRawSession(rawKey: String) {
        if (rawKey.isBlank()) return
        try {
            window.sessionStorage.removeItem(rawKey)
        } catch (_: Throwable) {
            // Ignore restricted storage errors
        }
    }

    fun clearRawSessionPrefix(rawPrefix: String) {
        try {
            val storage = window.sessionStorage
            val keysToRemove = mutableListOf<String>()
            val count = storage.length
            for (i in 0 until count) {
                val storageKey = storage.key(i)
                if (storageKey != null && storageKey.startsWith(rawPrefix)) {
                    keysToRemove.add(storageKey)
                }
            }
            for (storageKey in keysToRemove) {
                storage.removeItem(storageKey)
            }
        } catch (_: Throwable) {
            // Ignore restricted storage errors
        }
    }

    fun clearAllUserDrafts() {
        clearPrefix("user:")
        clearRawSessionPrefix("wdw_onboarding_draft_")
    }
}
