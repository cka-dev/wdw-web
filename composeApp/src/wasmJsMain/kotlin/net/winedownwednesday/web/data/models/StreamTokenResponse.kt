package net.winedownwednesday.web.data.models

import kotlinx.serialization.Serializable

@Serializable
data class StreamTokenResponse(
    val token: String,
    val userId: String,
    val apiKey: String,
    val email: String? = null,
    val isTestUser: Boolean = false,
    val expiresAt: String? = null
)

@Serializable
data class StreamTokenErrorResponse(
    val error: String? = null,
    val code: String? = null,
    val message: String? = null,
    val missing: List<String>? = null
)
