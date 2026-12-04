package net.winedownwednesday.web.data

import kotlinx.serialization.Serializable

@Serializable
data class MediaItem(
    val id: Long = 0L,                  // Long: consistent with entity timestamp IDs
    val type: MediaType = MediaType.UNKNOWN,
    val thumbnailUrl: String? = null,
    val contentUrl: String? = null,
)
