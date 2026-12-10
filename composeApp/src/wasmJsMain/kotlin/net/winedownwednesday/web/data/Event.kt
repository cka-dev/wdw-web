package net.winedownwednesday.web.data

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonIgnoreUnknownKeys

@OptIn(ExperimentalSerializationApi::class)
@Serializable
@JsonIgnoreUnknownKeys
data class Event(
    val id: Long,                       // Long: Date.now() timestamps overflow Int
    val name: String = "",
    val date: String = "",
    val time: String? = null,
    val eventType: EventType = EventType.OTHER,
    val description: String = "",
    val imageUrl: String = "",
    val wineSelection: String? = null,
    val wineSelector: String? = null,
    val location: String = "",
    val additionalInfo: String? = null,
    val gallery: List<MediaItem> = emptyList(),
    val rsvpDeadline: String? = null,   // ISO date "YYYY-MM-DD"; null = no deadline
    val timezone: String? = null        // Optional IANA timezone (e.g. "America/New_York"); null defaults to America/New_York
)


