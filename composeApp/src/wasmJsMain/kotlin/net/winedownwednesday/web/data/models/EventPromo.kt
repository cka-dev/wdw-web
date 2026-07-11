package net.winedownwednesday.web.data.models

import kotlinx.serialization.Serializable

/**
 * Server-driven event promotional interstitial data.
 * Included in the getInitialData response when an active promo exists.
 * Null when no promo is configured, disabled, or expired.
 */
@Serializable
data class EventPromo(
    val eventId: Long = 0,
    val heroImageUrl: String = "",
    val tagline: String = "",
    val ctaText: String = "RSVP Now",
    val promoEndDate: String = "",
    val eventName: String = "",
    val eventDate: String = "",
    val eventLocation: String = "",
    val eventImageUrl: String = "",
)
