package net.winedownwednesday.web.data.cache

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.await
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import net.winedownwednesday.web.data.models.BlogPost
import net.winedownwednesday.web.data.models.InitialDataResponse
import net.winedownwednesday.web.data.models.UserProfileData
import net.winedownwednesday.web.data.models.WineReviewsResponse
import net.winedownwednesday.web.data.network.JsonInstanceProvider
import kotlin.js.Promise
import kotlin.time.Clock

@JsFun("(key) => (window.wdwCacheBridge ? window.wdwCacheBridge.get(key) : Promise.resolve(''))")
private external fun jsCacheGet(key: JsString): Promise<JsString?>

@JsFun("(key, value, etag, savedAt) => (window.wdwCacheBridge ? window.wdwCacheBridge.set(key, value, etag, savedAt) : Promise.resolve(false))")
private external fun jsCacheSet(
    key: JsString,
    value: JsString,
    etag: JsString,
    savedAt: Double,
): Promise<JsAny?>

@JsFun("(key) => (window.wdwCacheBridge ? window.wdwCacheBridge.remove(key) : Promise.resolve(false))")
private external fun jsCacheRemove(key: JsString): Promise<JsAny?>

@JsFun("(prefix) => (window.wdwCacheBridge ? window.wdwCacheBridge.removeByPrefix(prefix) : Promise.resolve(false))")
private external fun jsCacheRemoveByPrefix(prefix: JsString): Promise<JsAny?>

@Serializable
data class CacheEnvelope(
    val key: String = "",
    val value: String = "",
    val etag: String = "",
    val savedAt: Long = 0L,
)

data class CachedEntry<T>(
    val data: T,
    val etag: String?,
    val savedAtMs: Long,
) {
    fun isStale(maxAgeMs: Long, nowMs: Long = Clock.System.now().toEpochMilliseconds()): Boolean {
        if (savedAtMs <= 0L) return true
        return (nowMs - savedAtMs) > maxAgeMs
    }
}

/**
 * Persistent client-side cache backed by IndexedDB (`cache-bridge.js`) with
 * automatic fallback to `localStorage`.
 *
 * All user-scoped keys (`user_profile:`, `chat_`) are wiped on sign-out via
 * [clearAllUserCaches].
 */
object LocalCacheStore {
    const val KEY_INITIAL_DATA = "initial_data_v1"
    private const val PREFIX_BLOG_POST = "blog_post:"
    private const val PREFIX_WINE_REVIEWS = "wine_reviews:"
    private const val PREFIX_BLOG_SUMMARY = "blog_summary:"
    private const val PREFIX_USER_PROFILE = "user_profile:"
    private const val PREFIX_CHAT = "chat_"

    private val json = JsonInstanceProvider.json

    private fun nowMs(): Long = Clock.System.now().toEpochMilliseconds()

    private suspend fun readEnvelope(key: String): CacheEnvelope? {
        return try {
            val raw = jsCacheGet(key.toJsString()).await<JsString?>()?.toString()
            if (raw.isNullOrBlank()) return null
            json.decodeFromString<CacheEnvelope>(raw)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }
    }

    private suspend fun writeRaw(key: String, value: String, etag: String? = null) {
        try {
            jsCacheSet(
                key = key.toJsString(),
                value = value.toJsString(),
                etag = (etag ?: "").toJsString(),
                savedAt = nowMs().toDouble(),
            ).await<JsAny?>()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            // Non-critical cache write failure
        }
    }

    internal fun decodeInitialDataEnvelope(
        env: CacheEnvelope?,
    ): CachedEntry<InitialDataResponse>? {
        if (env == null || env.value.isBlank()) return null
        return try {
            val data = json.decodeFromString<InitialDataResponse>(env.value)
            CachedEntry(
                data = data,
                etag = env.etag.takeIf { it.isNotBlank() },
                savedAtMs = env.savedAt,
            )
        } catch (_: Throwable) {
            null
        }
    }

    suspend fun loadInitialData(): CachedEntry<InitialDataResponse>? {
        val env = readEnvelope(KEY_INITIAL_DATA)
        val decoded = decodeInitialDataEnvelope(env)
        if (decoded == null) {
            // Clear corrupt/blank payload and any orphaned localStorage ETag mirror
            removeKey(KEY_INITIAL_DATA)
        }
        return decoded
    }

    suspend fun saveInitialData(rawJson: String, etag: String?) {
        if (rawJson.isBlank()) return
        writeRaw(KEY_INITIAL_DATA, rawJson, etag)
    }

    suspend fun touchInitialDataTimestamp(etag: String?) {
        val existing = readEnvelope(KEY_INITIAL_DATA) ?: return
        if (existing.value.isBlank()) return
        writeRaw(KEY_INITIAL_DATA, existing.value, etag ?: existing.etag)
    }

    suspend fun loadBlogPost(postId: String): CachedEntry<BlogPost>? {
        val env = readEnvelope("$PREFIX_BLOG_POST$postId") ?: return null
        if (env.value.isBlank()) return null
        return try {
            val post = json.decodeFromString<BlogPost>(env.value)
            CachedEntry(post, env.etag.takeIf { it.isNotBlank() }, env.savedAt)
        } catch (_: Throwable) {
            null
        }
    }

    suspend fun saveBlogPost(post: BlogPost) {
        if (post.id.isBlank()) return
        try {
            writeRaw("$PREFIX_BLOG_POST${post.id}", json.encodeToString(post))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {}
    }

    suspend fun loadBlogSummary(postId: String): String? {
        return readEnvelope("$PREFIX_BLOG_SUMMARY$postId")?.value?.takeIf { it.isNotBlank() }
    }

    suspend fun saveBlogSummary(postId: String, summary: String) {
        if (postId.isBlank() || summary.isBlank()) return
        writeRaw("$PREFIX_BLOG_SUMMARY$postId", summary)
    }

    suspend fun loadWineReviews(wineId: Long): CachedEntry<WineReviewsResponse>? {
        val env = readEnvelope("$PREFIX_WINE_REVIEWS$wineId") ?: return null
        if (env.value.isBlank()) return null
        return try {
            val resp = json.decodeFromString<WineReviewsResponse>(env.value)
            CachedEntry(resp, env.etag.takeIf { it.isNotBlank() }, env.savedAt)
        } catch (_: Throwable) {
            null
        }
    }

    suspend fun saveWineReviews(wineId: Long, response: WineReviewsResponse) {
        try {
            writeRaw("$PREFIX_WINE_REVIEWS$wineId", json.encodeToString(response))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {}
    }

    suspend fun loadUserProfile(email: String): CachedEntry<UserProfileData>? {
        val norm = email.trim().lowercase()
        if (norm.isBlank()) return null
        val env = readEnvelope("$PREFIX_USER_PROFILE$norm") ?: return null
        if (env.value.isBlank()) return null
        return try {
            val profile = json.decodeFromString<UserProfileData>(env.value)
            CachedEntry(profile, null, env.savedAt)
        } catch (_: Throwable) {
            null
        }
    }

    suspend fun saveUserProfile(email: String, profile: UserProfileData) {
        val norm = email.trim().lowercase()
        if (norm.isBlank()) return
        try {
            // Strip transient client-local bitmap before persisting
            val safe = profile.copy(profileImageBitmap = null, removeProfileImage = null)
            writeRaw("$PREFIX_USER_PROFILE$norm", json.encodeToString(safe))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {}
    }

    suspend fun loadChatJson(userId: String, bucket: String): String? {
        if (userId.isBlank()) return null
        return readEnvelope("${PREFIX_CHAT}${userId}:$bucket")?.value?.takeIf { it.isNotBlank() }
    }

    suspend fun saveChatJson(userId: String, bucket: String, rawJson: String) {
        if (userId.isBlank() || rawJson.isBlank()) return
        writeRaw("${PREFIX_CHAT}${userId}:$bucket", rawJson)
    }

    suspend fun clearAllUserCaches() {
        try {
            jsCacheRemoveByPrefix(PREFIX_USER_PROFILE.toJsString()).await<JsAny?>()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {}
        try {
            jsCacheRemoveByPrefix(PREFIX_CHAT.toJsString()).await<JsAny?>()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {}
    }

    suspend fun removeKey(key: String) {
        try {
            jsCacheRemove(key.toJsString()).await<JsAny?>()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {}
    }
}
