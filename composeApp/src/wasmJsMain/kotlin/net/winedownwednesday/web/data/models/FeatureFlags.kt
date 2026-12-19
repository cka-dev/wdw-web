package net.winedownwednesday.web.data.models

import kotlinx.serialization.Serializable

/**
 * Per-platform feature flags resolved by the server.
 *
 * ## Default Values & Endpoint Failure
 *
 * All remaining active flags are rollout or remotely-configured features
 * that default to `false` if the flag endpoint is unreachable so
 * server-driven modals or gated behaviors stay safely off until confirmed.
 * Matured features are permanently enabled and retired from this model
 * (unknown remote keys are silently ignored via `ignoreUnknownKeys = true`).
 *
 * ## Flag Lifecycle
 *
 * 1. **New feature** → add flag with `default = false`
 * 2. **Feature enabled on target platforms** → server returns
 *    `true` for those platforms, `false` for others
 * 3. **Feature stable on all platforms** → REMOVE the flag check
 *    from code and archive/delete the flag in Firestore once older
 *    client versions are retired
 *
 * Flags are temporary — don't let them litter the codebase.
 * Once stable, remove them.
 *
 * Usage:
 * ```
 * val flags = LocalFeatureFlags.current
 * if (flags.chatTimestamps) { ... }
 * ```
 */
@Serializable
data class FeatureFlags(
    // ── Active rollout / remote-configured flags (default OFF — hidden until enabled) ──
    val onboardingEnforcement: Boolean = false,
    val whatsNew: Boolean = false,
    val chatTimestamps: Boolean = false,
    val mentionAll: Boolean = false,
    val eventPromo: Boolean = false,
)
