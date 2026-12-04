package net.winedownwednesday.web.data.network

import io.ktor.client.HttpClient
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

object JsonInstanceProvider {
    val json: Json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
        encodeDefaults = true
    }
}

object KtorClientInstance {
    val httpClient = HttpClient() {
        install(ContentNegotiation) {
            json(JsonInstanceProvider.json)
        }
    }
}