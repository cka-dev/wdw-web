package net.winedownwednesday.web.data.models

import kotlinx.serialization.Serializable
import net.winedownwednesday.web.ImageBitmapSerializer
import org.jetbrains.skia.Bitmap

@Serializable
data class NotificationPreferences(
    val eventReminders: Boolean? = true,
    val chatMessages: Boolean? = true,
    val communityUpdates: Boolean? = true,
    val rsvpConfirmations: Boolean? = true,
    val marketing: Boolean? = true,
)

@Serializable
data class UserProfileData(
    val name: String? = null,
    val email: String? = null,
    val phone: String? = null,
    val aboutMe: String? = null,
    // Client-local only: used to preview/stage an uploaded bitmap before upload.
    // The server never returns this field (always null after save).
    @Serializable(with = ImageBitmapSerializer::class)
    val profileImageBitmap: Bitmap? = null,
    val profileImageUrl: String? = null,
    val removeProfileImage: Boolean? = null,
    val birthDate: String? = null,
    val isVerified: Boolean? = false,
    val isMember: Boolean? = false,
    val hasPassword: Boolean = false,
    val hasPasskey: Boolean = false,
    val passkeyCount: Int = 0,
    val passkeys: List<PasskeyInfo> = emptyList(),
    val eventRsvps: Map<Long, RSVPRequest>? = emptyMap(),
    val blockedEmails: List<String>? = emptyList(),
    // ── Profile parity with Member model ──
    val profession: String? = null,
    val company: String? = null,
    val interests: List<String>? = null,
    val favoriteWines: List<String>? = null,
    // ── Onboarding ──
    val profileComplete: Boolean? = null,
    // MUST default to null (NEVER false!) so partial server responses never
    // revert an already-onboarded user (`true -> false`).
    val isOnboardingComplete: Boolean? = null,
    val notificationPreferences: NotificationPreferences? = NotificationPreferences(),
) {
    /**
     * Effective onboarding completion state: honors explicit server/merged
     * [isOnboardingComplete] (or [profileComplete]) when present, falling back
     * to local minimum requirements (name, email, phone, verified email).
     */
    val isEffectivelyOnboardingComplete: Boolean
        get() = isOnboardingComplete
            ?: profileComplete
            ?: (!name.isNullOrBlank() &&
                !email.isNullOrBlank() &&
                !phone.isNullOrBlank() &&
                isVerified == true)

    /**
     * Count of interactive user passkeys, excluding silent Android Restore
     * credentials labeled `"<Device> (Restore)"`.
     */
    val nonRestorePasskeyCount: Int
        get() = if (passkeys.isNotEmpty()) {
            passkeys.count { !it.label.endsWith(" (Restore)") }
        } else {
            passkeyCount
        }
}
