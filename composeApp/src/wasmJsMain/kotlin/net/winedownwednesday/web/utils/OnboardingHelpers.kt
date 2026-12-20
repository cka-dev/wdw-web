package net.winedownwednesday.web.utils

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import net.winedownwednesday.web.sanitizeNanpDigits

const val STEP_ESSENTIALS = 0
const val STEP_VERIFY_EMAIL = 1
const val STEP_ABOUT_AND_TASTES = 2
const val STEP_PROFILE_PHOTO = 3
const val ONBOARDING_TOTAL_STEPS = 4

const val MIN_SIGNUP_PASSWORD_LENGTH = 8
const val RESEND_COOLDOWN_SECONDS = 60
const val MAX_RESEND_COOLDOWN_SECONDS = 300
const val PASSKEY_PROMPT_COOLDOWN_MS = 30L * 24L * 60L * 60L * 1000L

private val MACHINE_ERROR_CODE_REGEX = Regex("^[A-Za-z][A-Za-z0-9]*_[A-Za-z0-9_]+$")
private val EMAIL_FORMAT_REGEX = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")
private val WHITESPACE_SPLIT_REGEX = Regex("\\s+")
private val SEMVER_REGEX = Regex("^v?(\\d+)\\.(\\d+)\\.(\\d+)(?:[-+].*)?$")

private val errorJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
}

/**
 * Strips all non-digit characters, drops a leading country-code "1" when 11 digits
 * start with "1" (e.g. "+1 (404) 555-1234" -> "4045551234"), and truncates to 10 digits.
 */
fun normalizeNanpPhoneDigits(raw: String?): String {
    if (raw.isNullOrEmpty()) return ""
    return sanitizeNanpDigits(raw)
}

/**
 * Returns true if a stored phone string represents a non-US / international number
 * (e.g. starts with '+' other than '+1', or has >10 digits not starting with US '1').
 * Used by ProfilePage to preserve existing international numbers untouched unless edited.
 */
fun isNonUsPhoneNumber(raw: String?): Boolean {
    val trimmed = raw?.trim().orEmpty()
    if (trimmed.isEmpty()) return false
    val digits = trimmed.filter(Char::isDigit)
    if (trimmed.startsWith("+") && !trimmed.startsWith("+1")) return true
    if (digits.length > 11) return true
    if (digits.length == 11 && !digits.startsWith("1")) return true
    return false
}

/**
 * Formats any phone input cleanly for display without mangling already-formatted strings.
 * Examples: "5551234567" -> "(555) 123-4567", "+1 (555) 123-4567" -> "(555) 123-4567",
 * "55512" -> "(555) 12", "" -> "".
 */
fun formatPhoneNumberForDisplay(raw: String?): String {
    if (isNonUsPhoneNumber(raw)) return raw?.trim().orEmpty()
    val trimmed = normalizeNanpPhoneDigits(raw)
    if (trimmed.isEmpty()) return ""
    return buildString(14) {
        append('(')
        for (i in trimmed.indices) {
            if (i == 3) append(") ")
            if (i == 6) append('-')
            append(trimmed[i])
        }
    }
}

/**
 * Parses comma- or newline-separated tags cleanly, stripping CR/LF and blank items.
 * Returns null (not emptyList()) when empty so optional clear semantics match mobile.
 */
fun parseCommaSeparatedTags(raw: String): List<String>? =
    raw.replace("\r", ",")
        .replace("\n", ",")
        .split(",")
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .ifEmpty { null }

/**
 * Graceful single-word & multi-word name splitter for RSVP prefill.
 * "Prince" -> ("Prince", ""), "Jordan   Taylor" -> ("Jordan", "Taylor"),
 * "Mary Jane Watson" -> ("Mary", "Jane Watson"), "   " -> ("", "").
 */
fun splitFullName(fullName: String?): Pair<String, String> {
    val safeName = fullName?.trim().orEmpty()
    if (safeName.isEmpty()) return "" to ""
    val parts = safeName.split(WHITESPACE_SPLIT_REGEX).filter { it.isNotEmpty() }
    val first = parts.getOrNull(0).orEmpty()
    val last = if (parts.size > 1) parts.drop(1).joinToString(" ") else ""
    return first to last
}

/**
 * Returns true only for Step 2 (About & Tastes). Step 3 (Profile Photo) has no Skip button.
 */
fun isStepSkippable(step: Int): Boolean = step == STEP_ABOUT_AND_TASTES

/**
 * Returns the human-readable progress label for each onboarding step.
 */
fun onboardingStepLabel(step: Int): String = when (step.coerceIn(0, ONBOARDING_TOTAL_STEPS - 1)) {
    STEP_ESSENTIALS -> "Essentials"
    STEP_VERIFY_EMAIL -> "Verify Email"
    STEP_ABOUT_AND_TASTES -> "About & Tastes"
    else -> "Profile Photo"
}

/**
 * Pure proceed condition for each step in the 4-step Onboarding Wizard.
 */
fun canProceedFromStep(
    step: Int,
    name: String,
    phone: String,
    emailVerified: Boolean,
): Boolean = when (step) {
    STEP_ESSENTIALS -> name.trim().isNotEmpty() && normalizeNanpPhoneDigits(phone).length == 10
    STEP_VERIFY_EMAIL -> emailVerified
    STEP_ABOUT_AND_TASTES, STEP_PROFILE_PHOTO -> true
    else -> false
}

/**
 * Smart Step Resume algorithm: jumps returning incomplete users directly to their
 * first incomplete step (`0..3`).
 */
fun computeInitialStep(
    name: String,
    normalizedPhone: String,
    emailVerified: Boolean,
    profession: String,
    company: String,
    interests: String,
    favoriteWines: String,
): Int = when {
    name.trim().isEmpty() || normalizeNanpPhoneDigits(normalizedPhone).length != 10 ->
        STEP_ESSENTIALS
    !emailVerified ->
        STEP_VERIFY_EMAIL
    profession.isBlank() &&
        company.isBlank() &&
        interests.isBlank() &&
        favoriteWines.isBlank() ->
        STEP_ABOUT_AND_TASTES
    else ->
        STEP_PROFILE_PHOTO
}

/**
 * Recomputes onboarding completion on ProfilePage saves. Never downgrades `true -> false`.
 */
fun computeOnboardingComplete(
    existingComplete: Boolean?,
    name: String?,
    phone: String?,
    isVerified: Boolean,
): Boolean? {
    if (existingComplete == true) return true
    val trimmedName = name?.trim().orEmpty()
    val normalizedPhone = normalizeNanpPhoneDigits(phone)
    val hasValidPhone = normalizedPhone.length == 10 || isNonUsPhoneNumber(phone)
    return if (trimmedName.isNotEmpty() && hasValidPhone && isVerified) {
        true
    } else {
        existingComplete
    }
}

/**
 * Trims and lowercases an email before auth API calls.
 */
fun normalizeAuthEmail(email: String?): String = email?.trim()?.lowercase().orEmpty()

/**
 * Strict client-side email format validator matching mobile parity.
 */
fun isValidEmailFormat(email: String?): Boolean {
    val trimmed = email?.trim().orEmpty()
    if (trimmed.isEmpty() || trimmed.length > 254) return false
    if (trimmed.contains("..")) return false
    return EMAIL_FORMAT_REGEX.matches(trimmed)
}

/**
 * Computes remaining resend cooldown seconds from a persisted epoch-ms timestamp.
 * Clamps the millisecond delta in [Long] space before converting to [Int] to prevent overflow.
 */
fun remainingCooldownSeconds(
    cooldownEndMs: Long,
    nowMs: Long,
    maxSeconds: Int = MAX_RESEND_COOLDOWN_SECONDS,
): Int {
    if (cooldownEndMs <= nowMs) return 0
    val maxSecs = maxSeconds.coerceAtLeast(0).toLong()
    val remainingSecs = ((cooldownEndMs - nowMs) + 999L) / 1000L
    return remainingSecs.coerceIn(0L, maxSecs).toInt()
}

/**
 * Formats a resend cooldown duration for button countdown labels:
 * - `<= 60s` -> `"45s"`, `"60s"` (preserving natural 60s countdown copy)
 * - `> 60s` -> `"2m 15s"`, `"2m"` (when exact minute)
 */
fun formatResendCooldown(seconds: Int): String {
    val clamped = seconds.coerceAtLeast(0)
    if (clamped <= 60) return "${clamped}s"
    val minutes = clamped / 60
    val remSecs = clamped % 60
    return if (remSecs == 0) "${minutes}m" else "${minutes}m ${remSecs}s"
}

/**
 * Canonical Semantic Version (`MAJOR.MINOR.PATCH`) parser & comparator.
 */
data class SemVer(
    val major: Int,
    val minor: Int,
    val patch: Int,
) : Comparable<SemVer> {
    val canonicalString: String get() = "$major.$minor.$patch"

    override fun compareTo(other: SemVer): Int {
        if (major != other.major) return major.compareTo(other.major)
        if (minor != other.minor) return minor.compareTo(other.minor)
        return patch.compareTo(other.patch)
    }

    companion object {
        fun parse(raw: String?): SemVer? {
            val trimmed = raw?.trim().orEmpty()
            if (trimmed.isEmpty()) return null
            val match = SEMVER_REGEX.matchEntire(trimmed) ?: return null
            val maj = match.groupValues[1].toIntOrNull() ?: return null
            val min = match.groupValues[2].toIntOrNull() ?: return null
            val pat = match.groupValues[3].toIntOrNull() ?: return null
            return SemVer(maj, min, pat)
        }

        fun maxCanonical(a: String?, b: String?): String? {
            val sa = parse(a)
            val sb = parse(b)
            return when {
                sa != null && sb != null -> if (sa >= sb) sa.canonicalString else sb.canonicalString
                sa != null -> sa.canonicalString
                sb != null -> sb.canonicalString
                else -> null
            }
        }
    }
}

fun whatsNewSeenKey(uid: String?): String {
    val trimmed = uid?.trim()?.takeIf { it.isNotEmpty() }
    val norm = if (trimmed != null && trimmed.contains("@")) trimmed.lowercase() else trimmed
    return if (norm != null) "wdw_whats_new_seen_version_$norm" else "wdw_whats_new_seen_version"
}

/**
 * Canonical What's New eligibility check using SemVer `>=` comparison.
 *
 * When [isLoggedIn] is `true`, strictly requires profile settlement (`didResolveProfile &&
 * hasLoadedProfile`) and `!isProfileIncomplete` so fresh installs and `Finish Later` users
 * never see What's New over an incomplete profile. When [isLoggedIn] is `false` (anonymous
 * web visitor on winedown.app), profile resolution checks are bypassed.
 */
fun shouldShowWhatsNew(
    currentWebVersion: String,
    whatsNewVersion: String?,
    seenVersion: String?,
    hasItems: Boolean,
    featureEnabled: Boolean,
    didResolveProfile: Boolean,
    hasLoadedProfile: Boolean,
    isProfileIncomplete: Boolean,
    isOnboardingBlocking: Boolean,
    isEventPromoActive: Boolean,
    isPasskeyPromptActive: Boolean,
    suppressForDeepLink: Boolean,
    isLoggedIn: Boolean = true,
): Boolean {
    if (!featureEnabled || !hasItems || isOnboardingBlocking || isEventPromoActive ||
        isPasskeyPromptActive || suppressForDeepLink
    ) {
        return false
    }
    if (isLoggedIn && (!didResolveProfile || !hasLoadedProfile || isProfileIncomplete)) {
        return false
    }
    val target = SemVer.parse(whatsNewVersion) ?: return false
    val current = SemVer.parse(currentWebVersion) ?: return false
    // Fail-safe: never show release notes for a version newer than deployed web build
    if (current < target) return false

    val rawSeen = seenVersion?.trim().orEmpty()
    if (rawSeen.isEmpty()) return true
    val seen = SemVer.parse(rawSeen)
    return if (seen != null) {
        seen < target
    } else {
        rawSeen != target.canonicalString
    }
}

/**
 * Canonical Passkey Upgrade Prompt eligibility check (strictly lowest priority).
 */
fun isPasskeyPromptEligible(
    armedAfterLogin: Boolean,
    completedOnboardingInThisSession: Boolean,
    isProfileIncomplete: Boolean,
    isOnHomeRoute: Boolean,
    justLoggedIn: Boolean,
    didResolveProfile: Boolean,
    homeInterstitialsSettled: Boolean,
    isHomeInterstitialActive: Boolean,
    suppressForDeepLink: Boolean,
    hasPassword: Boolean,
    nonRestorePasskeyCount: Int,
): Boolean {
    if (!armedAfterLogin || completedOnboardingInThisSession) return false
    if (isProfileIncomplete || !isOnHomeRoute) return false
    if (justLoggedIn || !didResolveProfile) return false
    if (suppressForDeepLink) return false
    if (!homeInterstitialsSettled || isHomeInterstitialActive) return false
    return hasPassword && nonRestorePasskeyCount == 0
}

/**
 * Extracts a structured machine error code from a JSON server error body.
 * Checks top-level `errorCode`/`code`, nested `error.code`/`error.errorCode`/`error.status`,
 * and top-level snake_case `error` strings (e.g. `"profile_incomplete"`).
 */
fun extractErrorCode(body: String): String? {
    val obj = runCatching {
        errorJson.parseToJsonElement(body.trim()) as? JsonObject
    }.getOrNull() ?: return null

    listOf("errorCode", "code").firstNotNullOfOrNull { key ->
        (obj[key] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()
            ?.takeIf { it.isNotEmpty() }
    }?.let { return it }

    (obj["error"] as? JsonObject)?.let { nested ->
        listOf("code", "errorCode", "status").firstNotNullOfOrNull { key ->
            (nested[key] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()
                ?.takeIf { it.isNotEmpty() }
        }?.let { return it }
    }

    val errStr = (obj["error"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()
    return if (errStr != null && MACHINE_ERROR_CODE_REGEX.matches(errStr)) errStr else null
}

/**
 * Extracts a human-readable error message from a server response body,
 * preferring `"message"` over machine snake_case `"error"` codes.
 */
fun extractErrorMessage(body: String, fallback: String): String {
    val trimmed = body.trim()
    if (trimmed.isEmpty()) return fallback
    val parsed = runCatching {
        val obj = errorJson.parseToJsonElement(trimmed) as? JsonObject
            ?: return@runCatching null
        val fromMessage = (obj["message"] as? JsonPrimitive)?.takeIf { it.isString }
            ?.content?.trim()?.takeIf { it.isNotEmpty() }
        val errorEl = obj["error"]
        val fromError = when (errorEl) {
            is JsonPrimitive ->
                if (errorEl.isString) errorEl.content.trim().takeIf { it.isNotEmpty() } else null
            is JsonObject ->
                (errorEl["message"] as? JsonPrimitive)?.takeIf { it.isString }
                    ?.content?.trim()?.takeIf { it.isNotEmpty() }
            else -> null
        }
        if (fromMessage != null &&
            (fromError == null || MACHINE_ERROR_CODE_REGEX.matches(fromError))
        ) {
            fromMessage
        } else {
            fromError ?: fromMessage
        }
    }.getOrNull()
    if (parsed != null) return parsed
    val looksStructuredOrHtml =
        trimmed.startsWith("{") || trimmed.startsWith("[") || trimmed.startsWith("<")
    return if (!looksStructuredOrHtml && trimmed.length <= 200) trimmed else fallback
}

/**
 * Strict CP-2 detection for `403 profile_incomplete` on `generateStreamToken`.
 * Never matches empty 403 bodies or generic `"verif"` strings like `"App Check verification failed"`.
 */
fun isProfileIncompleteStreamError(
    statusCode: Int?,
    errorCode: String?,
    message: String?,
): Boolean {
    if (errorCode.equals("profile_incomplete", ignoreCase = true)) return true
    if (statusCode == 403) {
        val lower = message?.trim()?.lowercase().orEmpty()
        if (lower.isEmpty()) return false
        return "profile_incomplete" in lower ||
            "complete your profile" in lower ||
            "onboarding" in lower ||
            "verify your email" in lower ||
            "email verification" in lower ||
            "email not verified" in lower
    }
    return false
}

/**
 * Strict detection for `403 profile_incomplete` on `addRsvpToEvent` / Vino Bot RSVP.
 */
fun isProfileIncompleteRsvpError(
    statusCode: Int?,
    errorCode: String?,
    message: String?,
): Boolean {
    if (errorCode.equals("profile_incomplete", ignoreCase = true)) return true
    if (statusCode == 403) {
        val lower = message?.trim()?.lowercase().orEmpty()
        if (lower.isEmpty()) return false
        return "profile_incomplete" in lower ||
            "complete your profile" in lower ||
            "profile" in lower && ("verify" in lower || "incomplete" in lower || "complete" in lower)
    }
    return false
}

enum class VerificationErrorKind {
    RATE_LIMITED,
    SESSION_REVOKED,
    OFFLINE,
    OTHER,
}

data class MappedVerificationError(
    val kind: VerificationErrorKind,
    val userMessage: String,
)

/**
 * Maps Firebase Auth JS SDK verification error codes into actionable UX outcomes.
 */
fun mapFirebaseVerificationError(
    code: String?,
    message: String?,
    isOnline: Boolean,
    fallback: String = "Couldn't send verification email. Please try again.",
): MappedVerificationError {
    val normCode = code?.trim()?.lowercase().orEmpty()
    val normMsg = message?.trim().orEmpty()
    val lowerMsg = normMsg.lowercase()

    return when {
        normCode == "auth/too-many-requests" || "too-many-requests" in lowerMsg ->
            MappedVerificationError(
                kind = VerificationErrorKind.RATE_LIMITED,
                userMessage = "Too many verification emails requested. Please wait a few minutes and check your inbox (including spam).",
            )
        normCode in setOf(
            "auth/user-token-expired",
            "auth/user-disabled",
            "auth/user-not-found",
            "auth/invalid-user-token",
            "auth/id-token-revoked",
            "auth/id-token-expired",
        ) || "user-token-expired" in lowerMsg || "user-disabled" in lowerMsg ||
            "user-not-found" in lowerMsg || "invalid-user-token" in lowerMsg ||
            "id-token-revoked" in lowerMsg || "id-token-expired" in lowerMsg ->
            MappedVerificationError(
                kind = VerificationErrorKind.SESSION_REVOKED,
                userMessage = "Your session has expired. Please sign in again.",
            )
        normCode == "auth/email-mismatch" || "email-mismatch" in lowerMsg ->
            MappedVerificationError(
                kind = VerificationErrorKind.OTHER,
                userMessage = "Your account email appears out of sync. Please refresh the page or sign in again.",
            )
        !isOnline || normCode == "auth/network-request-failed" ||
            "network-request-failed" in lowerMsg ||
            "failed to fetch" in lowerMsg ||
            "fail to fetch" in lowerMsg ||
            "load failed" in lowerMsg ||
            "networkerror" in lowerMsg ->
            MappedVerificationError(
                kind = VerificationErrorKind.OFFLINE,
                userMessage = "An internet connection is required to send a verification email.",
            )
        else -> {
            val cleaned = normMsg
                .removePrefix("Firebase: ")
                .replace(Regex("\\s*\\(auth/[^)]+\\)\\.?$"), "")
                .trim()
                .takeIf { it.isNotEmpty() && !it.startsWith("{") }
                ?: fallback
            MappedVerificationError(
                kind = VerificationErrorKind.OTHER,
                userMessage = cleaned,
            )
        }
    }
}
