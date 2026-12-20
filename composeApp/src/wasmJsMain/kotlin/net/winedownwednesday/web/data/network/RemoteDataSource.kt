package net.winedownwednesday.web.data.network

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.headers
import net.winedownwednesday.web.data.network.CloudFunctionUrls.SERVER_URL
import io.ktor.http.isSuccess
import kotlin.math.ceil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.await
import net.winedownwednesday.web.BuildConfig
import net.winedownwednesday.web.FirebaseBridge
import net.winedownwednesday.web.extractFirebaseErrorCode
import net.winedownwednesday.web.extractFirebaseErrorMessage
import net.winedownwednesday.web.data.AboutItem
import net.winedownwednesday.web.data.Episode
import net.winedownwednesday.web.data.Event
import net.winedownwednesday.web.data.Member
import net.winedownwednesday.web.data.Wine
import net.winedownwednesday.web.data.models.AuthenticationResponse
import net.winedownwednesday.web.data.models.BlogPost
import net.winedownwednesday.web.data.models.BlogPostsResponse
import net.winedownwednesday.web.data.models.ChangePasswordRequest
import net.winedownwednesday.web.data.models.EmailPasswordRequest
import net.winedownwednesday.web.data.models.FcmInstanceRegistrationRequest
import net.winedownwednesday.web.data.models.FeaturedWinesResponse
import net.winedownwednesday.web.data.models.FirebaseAuthResponse
import net.winedownwednesday.web.data.models.InitialDataResponse
import net.winedownwednesday.web.data.models.PublicKeyCredentialCreationOptions
import net.winedownwednesday.web.data.models.PublicKeyCredentialRequestOptions
import net.winedownwednesday.web.data.models.CancelRsvpRequest
import net.winedownwednesday.web.data.models.RSVPRequest
import net.winedownwednesday.web.data.models.RegistrationOptionsRequest
import net.winedownwednesday.web.data.models.RegistrationResponse
import net.winedownwednesday.web.data.models.StreamTokenErrorResponse
import net.winedownwednesday.web.data.models.StreamTokenResponse
import net.winedownwednesday.web.data.models.UpdateUserProfileRequest
import net.winedownwednesday.web.data.models.UpdateUserProfileResponse
import net.winedownwednesday.web.data.models.UserProfileData
import net.winedownwednesday.web.data.models.UserProfileRequest
import net.winedownwednesday.web.data.models.VerifyAuthenticationRequest
import net.winedownwednesday.web.data.models.PasskeysResponse
import net.winedownwednesday.web.data.models.DeletePasskeyResponse
import net.winedownwednesday.web.utils.extractErrorCode
import net.winedownwednesday.web.utils.extractErrorMessage
import net.winedownwednesday.web.utils.isProfileIncompleteRsvpError
import net.winedownwednesday.web.utils.isProfileIncompleteStreamError
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

@JsFun("(msg) => console.error(msg)")
private external fun consoleError(msg: JsString)

/**
 * Synchronously reads the cached App Check token from the
 * JS bridge. Returns '' if the token isn't available yet.
 * The token is kept fresh by firebase-bridge.js
 * onTokenChanged listener.
 */
@JsFun(
    """() => {
    try {
        const bridge = window.wdwFirebaseBridge;
        return (bridge && bridge._lastAppCheckToken) || '';
    } catch(e) { return ''; }
}"""
)
private external fun jsGetCachedAppCheckToken(): JsString

@JsFun(
    """() => {
    try {
        const bridge = window.wdwFirebaseBridge;
        if (!bridge) return false;
        if (typeof bridge.isAppCheckSettled === 'function') {
            return bridge.isAppCheckSettled() === true;
        }
        return bridge.appCheckSettled === true;
    } catch(e) { return false; }
}"""
)
private external fun jsIsAppCheckSettled(): Boolean

@JsFun(
    """() => {
    try {
        const p = window.__wdwEarlyInitialDataPromise;
        if (!p) return null;
        window.__wdwEarlyInitialDataPromise = null;
        return p;
    } catch (_) { return null; }
}"""
)
private external fun jsConsumeEarlyInitialDataPromise(): kotlin.js.Promise<JsAny?>?

@JsFun("(obj) => (obj && typeof obj.status === 'number') ? obj.status : 0")
private external fun jsEarlyStatus(obj: JsAny): Int

@JsFun("(obj) => (obj && typeof obj.text === 'string') ? obj.text : ''")
private external fun jsEarlyText(obj: JsAny): JsString

@JsFun("(obj) => (obj && typeof obj.etag === 'string') ? obj.etag : ''")
private external fun jsEarlyEtag(obj: JsAny): JsString

@JsFun("(obj) => Boolean(obj && obj.failed === true)")
private external fun jsEarlyFailed(obj: JsAny): Boolean

@JsFun("(obj) => Boolean(obj && obj.nonJson === true)")
private external fun jsEarlyNonJson(obj: JsAny): Boolean

internal fun shouldConsumeEarlyInitialData(useCompact: Boolean): Boolean = useCompact

internal fun shouldAcceptEarly304(
    ifNoneMatch: String?,
    earlyEtag: String? = null,
): Boolean {
    if (ifNoneMatch.isNullOrBlank()) return false
    if (earlyEtag != null && earlyEtag != ifNoneMatch) return false
    return true
}

sealed class InitialDataFetchResult {
    data class Fresh(
        val data: InitialDataResponse,
        val rawJson: String,
        val etag: String?,
    ) : InitialDataFetchResult()

    data class NotModified(val etag: String?) : InitialDataFetchResult()
    data object Failed : InitialDataFetchResult()
}

sealed class ProfileFetchResult {
    data class Found(val profile: UserProfileData) : ProfileFetchResult()
    data object NotFound : ProfileFetchResult()
    data object NetworkError : ProfileFetchResult()
}

private sealed class IdTokenFetchResult {
    data class Success(val token: String) : IdTokenFetchResult()
    data object NoSession : IdTokenFetchResult()
    data class Revoked(val code: String, val message: String) : IdTokenFetchResult()
    data class TransientError(val code: String, val message: String) : IdTokenFetchResult()
}

class RemoteDataSource (
    private val client: HttpClient
): ApiService {

    private fun logError(endpoint: String, e: Throwable) {
        consoleError(
            "$TAG $endpoint failed: ${e.message}".toJsString()
        )
    }

    /**
     * Safely extracts the first non-blank primitive value for [keys] from a JSON object body.
     * Ignores nested objects/arrays instead of aborting so remaining keys are still inspected.
     */
    private fun extractJsonField(body: String, vararg keys: String): String? {
        return try {
            val obj = JsonInstanceProvider.json.parseToJsonElement(body) as? JsonObject
                ?: return null
            for (key in keys) {
                val value = (obj[key] as? JsonPrimitive)?.contentOrNull
                if (!value.isNullOrBlank()) return value
            }
            null
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Typed Firebase ID token fetch that distinguishes missing/revoked sessions
     * from transient network errors so offline or flaky connections never force logout.
     */
    private suspend fun fetchIdTokenTyped(forceRefresh: Boolean = false): IdTokenFetchResult {
        val currentUser = try {
            FirebaseBridge.getCurrentUser()
        } catch (_: Throwable) {
            null
        }
        if (currentUser == null) {
            return IdTokenFetchResult.NoSession
        }
        return try {
            val promise = if (forceRefresh) {
                FirebaseBridge.getIdToken(true)
            } else {
                FirebaseBridge.getIdToken()
            }
            val token = promise.await<JsAny?>()?.toString()
                ?.takeIf { it.isNotBlank() && it != "null" }
            if (token != null) {
                IdTokenFetchResult.Success(token)
            } else {
                val stillSignedIn = try {
                    FirebaseBridge.getCurrentUser() != null
                } catch (_: Throwable) {
                    false
                }
                if (!stillSignedIn) {
                    IdTokenFetchResult.NoSession
                } else {
                    IdTokenFetchResult.TransientError(
                        code = "auth/id-token-unavailable",
                        message = "Unable to refresh your session right now. Please try again.",
                    )
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            val extractedCode = extractFirebaseErrorCode(t)?.lowercase()
            val rawMsg = extractFirebaseErrorMessage(t)
            val lower = (t.message.orEmpty() + " " + extractedCode.orEmpty()).lowercase()
            when {
                extractedCode in REVOKED_AUTH_ERROR_CODES ||
                    "id-token-revoked" in lower ||
                    "user-disabled" in lower ||
                    "user-not-found" in lower ||
                    "user-token-expired" in lower ||
                    "invalid-user-token" in lower -> {
                    val code = extractedCode ?: when {
                        "user-disabled" in lower -> "auth/user-disabled"
                        "user-not-found" in lower -> "auth/user-not-found"
                        "id-token-revoked" in lower -> "auth/id-token-revoked"
                        "invalid-user-token" in lower -> "auth/invalid-user-token"
                        else -> "auth/user-token-expired"
                    }
                    IdTokenFetchResult.Revoked(
                        code = code,
                        message = "Your session has expired. Please sign in again.",
                    )
                }
                extractedCode == "auth/network-request-failed" ||
                    "network-request-failed" in lower ||
                    "failed to fetch" in lower ||
                    "fail to fetch" in lower ||
                    "load failed" in lower ||
                    "networkerror" in lower ||
                    "network" in lower -> {
                    IdTokenFetchResult.TransientError(
                        code = "auth/network-request-failed",
                        message = "An internet connection is required to send a verification email.",
                    )
                }
                else -> {
                    IdTokenFetchResult.TransientError(
                        code = extractedCode ?: "auth/id-token-error",
                        message = rawMsg.ifBlank {
                            "Unable to refresh your session right now. Please try again."
                        },
                    )
                }
            }
        }
    }

    /**
     * Returns a valid Firebase ID token, or null if not signed in
     * or if the bridge returns null / blank / literal "null".
     */
    private suspend fun validIdToken(forceRefresh: Boolean = false): String? {
        return try {
            val promise = if (forceRefresh) {
                FirebaseBridge.getIdToken(true)
            } else {
                FirebaseBridge.getIdToken()
            }
            promise.await<JsAny?>()?.toString()
                ?.takeIf { it.isNotBlank() && it != "null" }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Synchronously returns the cached App Check token (0 ms wait).
     * Used on public GET endpoints so initial content loads never stall
     * behind reCAPTCHA Enterprise initialization.
     */
    private fun cachedAppCheckTokenOrNull(): String? {
        return jsGetCachedAppCheckToken().toString().takeIf { it.isNotEmpty() }
    }

    /**
     * Returns the cached App Check token for authenticated/mutation endpoints.
     * Triggers lazy App Check initialization and waits via the JS bridge promise
     * (capped at 1500 ms, 0 polling) if App Check has not settled yet.
     */
    private suspend fun appCheckToken(): String? {
        val immediate = cachedAppCheckTokenOrNull()
        if (immediate != null) return immediate
        if (jsIsAppCheckSettled()) return null

        try {
            FirebaseBridge.whenAppCheckSettled(1500).await<JsAny?>()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            // Fall through to cached read
        }
        return cachedAppCheckTokenOrNull()
    }

    /**
     * Performs a public GET request, preferring same-origin `/api/...` on
     * production Firebase Hosting (zero CORS preflight + CDN edge cache) and
     * transparently falling back to [fallbackUrl] if the rewrite is absent or
     * returns non-JSON (e.g., before Hosting rules deploy).
     */
    private suspend fun getPublicJsonWithFallback(
        sameOriginPath: String,
        fallbackUrl: String,
        ifNoneMatch: String? = null,
        queryParams: Map<String, String> = emptyMap(),
        skipSameOrigin: Boolean = false,
    ): HttpResponse? {
        val act = cachedAppCheckTokenOrNull()
        if (!skipSameOrigin && CloudFunctionUrls.useSameOriginPublicApi()) {
            try {
                val resp = client.get(sameOriginPath) {
                    if (queryParams.isNotEmpty()) {
                        url {
                            queryParams.forEach { (k, v) -> parameters.append(k, v) }
                        }
                    }
                    act?.let { header(APP_CHECK_HEADER, it) }
                    if (!ifNoneMatch.isNullOrBlank()) {
                        header(HttpHeaders.IfNoneMatch, ifNoneMatch)
                    }
                    header(HttpHeaders.Accept, ContentType.Application.Json.toString())
                }
                if (resp.status == HttpStatusCode.NotModified) return resp
                val ct = resp.headers[HttpHeaders.ContentType].orEmpty().lowercase()
                if (resp.status.isSuccess() && ct.contains("application/json")) {
                    return resp
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // Fall through to direct Cloud Functions URL
            }
        }
        val resp = client.get(fallbackUrl) {
            if (queryParams.isNotEmpty()) {
                url {
                    queryParams.forEach { (k, v) -> parameters.append(k, v) }
                }
            }
            act?.let { header(APP_CHECK_HEADER, it) }
            if (!ifNoneMatch.isNullOrBlank()) {
                header(HttpHeaders.IfNoneMatch, ifNoneMatch)
            }
            header(HttpHeaders.Accept, ContentType.Application.Json.toString())
        }
        return resp
    }

    companion object {
        private const val TAG = "[RemoteDataSource]"
        private const val APP_CHECK_HEADER =
            "X-Firebase-AppCheck"
        private val REVOKED_AUTH_ERROR_CODES = setOf(
            "auth/id-token-revoked",
            "auth/user-disabled",
            "auth/user-not-found",
            "auth/user-token-expired",
            "auth/invalid-user-token",
        )
        private val TERMINAL_401_AUTH_CODES =
            REVOKED_AUTH_ERROR_CODES + "auth/id-token-expired"
    }

    /**
     * Fetches `/getInitialData` with optional `If-None-Match` ETag support and
     * consumes any speculative early fetch kicked off by `index.html` during
     * Wasm download.
     */
    suspend fun fetchInitialDataConditional(
        ifNoneMatch: String? = null,
        useCompact: Boolean = true,
    ): InitialDataFetchResult {
        var skipSameOriginRetry = false
        // Fast path: consume speculative compact fetch started in index.html <head>
        // only when caller also requested compact mode.
        if (shouldConsumeEarlyInitialData(useCompact)) {
            try {
                val earlyPromise = jsConsumeEarlyInitialDataPromise()
                if (earlyPromise != null) {
                    val earlyResult = earlyPromise.await<JsAny?>()
                    if (earlyResult != null) {
                        val status = jsEarlyStatus(earlyResult)
                        val etag = jsEarlyEtag(earlyResult).toString().takeIf { it.isNotBlank() }
                        val failed = jsEarlyFailed(earlyResult)
                        val nonJson = jsEarlyNonJson(earlyResult)
                        if (status == 304) {
                            // Reject early 304 when caller has no cached payload/ETag
                            // or when the early fetch's ETag differs from the hydrated cache's ETag.
                            if (shouldAcceptEarly304(ifNoneMatch, etag)) {
                                return InitialDataFetchResult.NotModified(etag ?: ifNoneMatch)
                            }
                        } else if (!failed && status in 200..299) {
                            val raw = jsEarlyText(earlyResult).toString()
                            if (raw.isNotBlank()) {
                                val parsed = JsonInstanceProvider.json
                                    .decodeFromString<InitialDataResponse>(raw)
                                return InitialDataFetchResult.Fresh(parsed, raw, etag)
                            }
                        } else if (failed) {
                            if (status == 404 || nonJson) {
                                // Same-origin /api rewrite absent or served SPA HTML;
                                // skip re-requesting /api/initialData and fall back directly.
                                skipSameOriginRetry = true
                            } else {
                                // Early fetch already failed against /api/initialData;
                                // avoid firing a duplicate request to the same failing endpoint.
                                return InitialDataFetchResult.Failed
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // Fall through to standard Ktor request
            }
        }

        return try {
            val query = if (useCompact) "?platform=web&compact=1" else "?platform=web"
            val response = getPublicJsonWithFallback(
                sameOriginPath = "${CloudFunctionUrls.API_INITIAL_DATA}$query",
                fallbackUrl = "$SERVER_URL/getInitialData$query",
                ifNoneMatch = ifNoneMatch,
                skipSameOrigin = skipSameOriginRetry,
            ) ?: return InitialDataFetchResult.Failed

            val respEtag = response.headers[HttpHeaders.ETag]?.takeIf { it.isNotBlank() }
            if (response.status == HttpStatusCode.NotModified) {
                return if (shouldAcceptEarly304(ifNoneMatch)) {
                    InitialDataFetchResult.NotModified(respEtag ?: ifNoneMatch)
                } else {
                    InitialDataFetchResult.Failed
                }
            }
            if (!response.status.isSuccess()) {
                return InitialDataFetchResult.Failed
            }
            val raw = response.bodyAsText()
            val parsed = JsonInstanceProvider.json.decodeFromString<InitialDataResponse>(raw)
            InitialDataFetchResult.Fresh(parsed, raw, respEtag)
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            logError("fetchInitialData", t)
            InitialDataFetchResult.Failed
        }
    }

    override suspend fun fetchInitialData(): InitialDataResponse? {
        return when (val result = fetchInitialDataConditional()) {
            is InitialDataFetchResult.Fresh -> result.data
            else -> null
        }
    }

    override suspend fun fetchEpisodes(): List<Episode>? {
        return try {
            val response = getPublicJsonWithFallback(
                sameOriginPath = CloudFunctionUrls.API_EPISODES,
                fallbackUrl = "$SERVER_URL/getEpisodes",
            ) ?: return null
            if (response.status.isSuccess()) response.body() else null
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            logError("fetchEpisodes", t)
            null
        }
    }

    override suspend fun fetchBlogPosts(): BlogPostsResponse? {
        return try {
            val response = getPublicJsonWithFallback(
                sameOriginPath = "${CloudFunctionUrls.API_BLOG_POSTS}?summaryOnly=1",
                fallbackUrl = "$SERVER_URL/getBlogPosts?summaryOnly=1",
            ) ?: return null
            if (response.status.isSuccess()) response.body() else null
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            logError("fetchBlogPosts", t)
            null
        }
    }

    override suspend fun fetchBlogPost(id: String): BlogPost? {
        return try {
            val response = getPublicJsonWithFallback(
                sameOriginPath = CloudFunctionUrls.API_BLOG_POST,
                fallbackUrl = "$SERVER_URL/getBlogPost",
                queryParams = mapOf("id" to id),
            ) ?: return null
            if (response.status.isSuccess()) response.body() else null
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            logError("fetchBlogPost", t)
            null
        }
    }

    override suspend fun fetchAboutItems(): List<AboutItem> {
        return try {
            val response = getPublicJsonWithFallback(
                sameOriginPath = CloudFunctionUrls.API_ABOUT_ITEMS,
                fallbackUrl = "$SERVER_URL/getAboutItems",
            ) ?: return listOf()
            if (response.status.isSuccess()) response.body() else listOf()
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            logError("fetchAboutItems", t)
            listOf()
        }
    }

    override suspend fun fetchWines(): List<Wine>? {
        return try {
            val response = getPublicJsonWithFallback(
                sameOriginPath = CloudFunctionUrls.API_WINES,
                fallbackUrl = "$SERVER_URL/getWines",
            ) ?: return null
            if (response.status.isSuccess()) response.body() else null
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            logError("fetchWines", t)
            null
        }
    }

    override suspend fun fetchFeaturedWines(): FeaturedWinesResponse? {
        return try {
            val response = getPublicJsonWithFallback(
                sameOriginPath = CloudFunctionUrls.API_FEATURED_WINES,
                fallbackUrl = "$SERVER_URL/getFeaturedWines",
            ) ?: return null
            if (response.status.isSuccess()) response.body() else null
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            logError("fetchFeaturedWines", t)
            null
        }
    }

    override suspend fun fetchMembers(): List<Member>? {
        try {
            val response = getPublicJsonWithFallback(
                sameOriginPath = CloudFunctionUrls.API_MEMBERS,
                fallbackUrl = "$SERVER_URL/getMembers",
            ) ?: return null
            if (response.status.isSuccess()) return response.body()
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            logError("fetchMembers", t)
        }
        return null
    }

    override suspend fun fetchEvents(): List<Event>? {
        return try {
            val response = getPublicJsonWithFallback(
                sameOriginPath = CloudFunctionUrls.API_EVENTS,
                fallbackUrl = "$SERVER_URL/getEvents",
            ) ?: return null
            if (response.status.isSuccess()) response.body() else null
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            logError("fetchEvents", t)
            null
        }
    }

    override suspend fun fetchMemberSpotlight(): List<Member> {
        return try {
            val response = getPublicJsonWithFallback(
                sameOriginPath = CloudFunctionUrls.API_MEMBER_SPOTLIGHT,
                fallbackUrl = "$SERVER_URL/getMemberSpotlight",
            ) ?: return emptyList()
            val bodyText = response.bodyAsText()
            val json = JsonInstanceProvider.json
            // Try parsing as array first (v2), fallback to single object (legacy)
            try {
                json.decodeFromString<List<Member>>(bodyText)
            } catch (_: Exception) {
                try {
                    val single = json.decodeFromString<Member>(bodyText)
                    listOf(single)
                } catch (_: Exception) {
                    emptyList()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            logError("fetchMemberSpotlight", t)
            emptyList()
        }
    }

    override suspend fun generatePasskeyRegistrationOptions(email: String):
            ApiResult<PublicKeyCredentialCreationOptions> {
        return try {
            val act = appCheckToken()
            // Include auth header if user is logged in
            // (needed for adding additional passkeys)
            val idToken = validIdToken()

            val response: HttpResponse = client.post(
                CloudFunctionUrls.GENERATE_PASSKEY_REGISTRATION) {
                act?.let { header(APP_CHECK_HEADER, it) }
                idToken?.let {
                    header(
                        HttpHeaders.Authorization,
                        "Bearer $it"
                    )
                }
                contentType(ContentType.Application.Json)
                setBody(RegistrationOptionsRequest(email))
            }
            if (!response.status.isSuccess()) {
                val msg = extractJsonField(response.bodyAsText(), "error", "message")
                ApiResult.Error(
                    msg ?: "Failed to generate registration options"
                )
            } else {
                val options: PublicKeyCredentialCreationOptions = response.body()
                ApiResult.Success(options)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            logError("generatePasskeyRegistrationOptions", t)
            ApiResult.Error("Unknown error occurred")
        }
    }

    override suspend fun generatePasskeyAuthenticationOptions(
        email: String
    ): ApiResult<PublicKeyCredentialRequestOptions> {
        return try {
            val act = appCheckToken()
            val response: HttpResponse = client.post(
                CloudFunctionUrls.GENERATE_PASSKEY_AUTH) {
                act?.let { header(APP_CHECK_HEADER, it) }
                contentType(ContentType.Application.Json)
                setBody(mapOf("email" to email))
            }
            if (!response.status.isSuccess()) {
                if (response.status == HttpStatusCode.NotFound) {
                    ApiResult.Error(
                        "No account found for this email." +
                        " Please check for typos or" +
                        " register a new account."
                    )
                } else if (response.status == HttpStatusCode.Conflict) {
                    val msg = extractJsonField(response.bodyAsText(), "message", "error")
                    ApiResult.Error(
                        msg ?: "This account does not have" +
                            " a passkey. Log in with your" +
                            " password, then add a passkey" +
                            " from Settings."
                    )
                } else {
                    ApiResult.Error(
                        "Failed to generate" +
                        " authentication options"
                    )
                }
            } else {
                val options: PublicKeyCredentialRequestOptions = response.body()
                ApiResult.Success(options)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            logError("generatePasskeyAuthenticationOptions", t)
            ApiResult.Error("Unknown error occurred")
        }
    }

    suspend fun fetchUserProfileResult(userEmail: String): ProfileFetchResult {
        return try {
            val act = appCheckToken()
            val idToken = validIdToken()
            val response = client.post("$SERVER_URL/fetchUserProfile"){
                act?.let { header(APP_CHECK_HEADER, it) }
                idToken?.let { header(HttpHeaders.Authorization, "Bearer $it") }
                contentType(ContentType.Application.Json)
                header("x-user-email", userEmail)
                url { parameters.append("email", userEmail) }
                setBody(
                    UserProfileRequest(
                        email = userEmail,
                        platform = "web",
                        appVersion = BuildConfig.VERSION
                    )
                )
            }
            if (response.status.isSuccess()) {
                val jsonString = response.bodyAsText().trim()
                if (jsonString.isEmpty() || jsonString == "null") {
                    return ProfileFetchResult.NotFound
                }
                try {
                    val profile = JsonInstanceProvider.json
                        .decodeFromString<UserProfileData>(jsonString)
                    ProfileFetchResult.Found(profile)
                } catch (parseError: Exception) {
                    logError("fetchUserProfile", parseError)
                    ProfileFetchResult.NetworkError
                }
            } else {
                ProfileFetchResult.NetworkError
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            logError("fetchUserProfile", t)
            ProfileFetchResult.NetworkError
        }
    }

    override suspend fun fetchUserProfile(userEmail: String): UserProfileData? {
        return when (val res = fetchUserProfileResult(userEmail)) {
            is ProfileFetchResult.Found -> res.profile
            else -> null
        }
    }

    override suspend fun updateProfile(
        request: UpdateUserProfileRequest
    ): ApiResult<UserProfileData?> {
        return try {
            val act = appCheckToken()
            val idToken = validIdToken()
            val response: HttpResponse = client.post("$SERVER_URL/updateUserProfile") {
                act?.let { header(APP_CHECK_HEADER, it) }
                idToken?.let { header(HttpHeaders.Authorization, "Bearer $it") }
                contentType(ContentType.Application.Json)
                setBody(request)
            }
            val rawBody = response.bodyAsText()
            if (response.status.isSuccess()) {
                val parsed = runCatching {
                    JsonInstanceProvider.json
                        .decodeFromString<UpdateUserProfileResponse>(rawBody)
                        .data
                }.getOrNull()
                ApiResult.Success(parsed)
            } else {
                val code = extractErrorCode(rawBody)
                val msg = extractErrorMessage(
                    rawBody,
                    "We couldn't save your profile. Please check your connection and try again.",
                )
                ApiResult.Error(message = msg, code = code)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            logError("updateProfile", t)
            ApiResult.Error("We couldn't save your profile. Please check your connection and try again.")
        }
    }

    override suspend fun addRsvpToEvent(rsvp: RSVPRequest): ApiResult<Unit> {
        return try {
            val act = appCheckToken()
            val idToken = validIdToken()
            val response: HttpResponse = client.post("$SERVER_URL/addRsvpToEvent") {
                act?.let { header(APP_CHECK_HEADER, it) }
                idToken?.let {
                    header(HttpHeaders.Authorization, "Bearer $it")
                }
                contentType(ContentType.Application.Json)
                setBody(rsvp)
            }
            if (response.status.isSuccess()) {
                ApiResult.Success(Unit)
            } else {
                val body = response.bodyAsText()
                val rawCode = extractErrorCode(body) ?: extractJsonField(body, "code", "error")
                val serverMsg = extractErrorMessage(body, "")
                    .takeIf { it.isNotBlank() && !it.equals("profile_incomplete", ignoreCase = true) }
                val isProfileInc = isProfileIncompleteRsvpError(
                    statusCode = response.status.value,
                    errorCode = rawCode,
                    message = serverMsg ?: body,
                )
                val normalizedCode = when {
                    isProfileInc -> "profile_incomplete"
                    else -> rawCode?.uppercase()?.takeIf {
                        it in setOf(
                            "GUEST_LIMIT_REACHED",
                            "MEMBERSHIP_PENDING",
                            "PAST_EVENT",
                            "RSVP_DEADLINE_PASSED",
                        )
                    } ?: rawCode
                }
                val friendlyMessage = when (normalizedCode) {
                    "profile_incomplete" ->
                        serverMsg ?: "Please complete your profile and verify your email before registering for events."
                    "GUEST_LIMIT_REACHED" ->
                        "You've attended 3 events as a guest. Accept your membership to continue RSVP'ing."
                    "MEMBERSHIP_PENDING" ->
                        "Your membership invitation is pending. Complete it to RSVP."
                    "PAST_EVENT" ->
                        "This event has already taken place and is no longer accepting RSVPs."
                    "RSVP_DEADLINE_PASSED" ->
                        "The RSVP deadline for this event has passed."
                    else -> serverMsg ?: "Unable to submit RSVP. Please try again."
                }
                ApiResult.Error(message = friendlyMessage, code = normalizedCode)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            logError("addRsvpToEvent", t)
            ApiResult.Error("Network error while submitting RSVP. Please try again.")
        }
    }

    override suspend fun cancelRsvp(eventId: Long, email: String): Boolean {
        return try {
            val act = appCheckToken()
            val idToken = validIdToken()
            val response: HttpResponse = client.post("$SERVER_URL/cancelRsvp") {
                act?.let { header(APP_CHECK_HEADER, it) }
                idToken?.let {
                    header(HttpHeaders.Authorization, "Bearer $it")
                }
                contentType(ContentType.Application.Json)
                setBody(CancelRsvpRequest(eventId = eventId, email = email))
            }
            response.status.isSuccess()
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            logError("cancelRsvp", t)
            false
        }
    }

    override suspend fun registerFcmInstanceId(request: FcmInstanceRegistrationRequest): Boolean
    {
        try {
            val act = appCheckToken()
            val idToken = validIdToken()
            val response = client.post("$SERVER_URL/registerFcmInstanceId") {
                act?.let { header(APP_CHECK_HEADER, it) }
                idToken?.let {
                    header(HttpHeaders.Authorization, "Bearer $it")
                }
                contentType(ContentType.Application.Json)
                setBody(request)
            }
            if (response.status.isSuccess()) {
                return true
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            logError("registerFcmInstanceId", t)
        }
        return false
    }

    override suspend fun unRegisterFcmInstanceId(request: FcmInstanceRegistrationRequest): Boolean
    {
        try {
            val act = appCheckToken()
            val idToken = validIdToken()
            val response = client.post("$SERVER_URL/unRegisterFcmInstanceId") {
                act?.let { header(APP_CHECK_HEADER, it) }
                idToken?.let {
                    header(HttpHeaders.Authorization, "Bearer $it")
                }
                contentType(ContentType.Application.Json)
                setBody(request)
            }
            if (response.status.isSuccess()) {
                return true
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            logError("unRegisterFcmInstanceId", t)
        }
        return false
    }

    override suspend fun sendEmailVerification(email: String): SendVerificationResult {
        return try {
            val initialToken = when (val tokenRes = fetchIdTokenTyped(forceRefresh = false)) {
                is IdTokenFetchResult.Success -> tokenRes.token
                is IdTokenFetchResult.NoSession -> return SendVerificationResult.SessionRevoked(
                    code = "auth/user-token-expired",
                    message = "Your session has expired. Please sign in again.",
                )
                is IdTokenFetchResult.Revoked -> return SendVerificationResult.SessionRevoked(
                    code = tokenRes.code,
                    message = tokenRes.message,
                )
                is IdTokenFetchResult.TransientError -> return SendVerificationResult.Error(
                    message = tokenRes.message,
                    code = tokenRes.code,
                )
            }
            val act = appCheckToken()

            suspend fun postVerification(token: String): HttpResponse =
                client.post("$SERVER_URL/sendEmailVerification") {
                    act?.let { header(APP_CHECK_HEADER, it) }
                    header(HttpHeaders.Authorization, "Bearer $token")
                    contentType(ContentType.Application.Json)
                    setBody(
                        buildJsonObject {
                            if (email.isNotBlank()) {
                                put("email", email)
                            }
                        }
                    )
                }

            var response = postVerification(initialToken)
            if (response.status == HttpStatusCode.Unauthorized) {
                val refreshedToken = when (val refreshRes = fetchIdTokenTyped(forceRefresh = true)) {
                    is IdTokenFetchResult.Success -> refreshRes.token
                    is IdTokenFetchResult.NoSession -> return SendVerificationResult.SessionRevoked(
                        code = "auth/user-token-expired",
                        message = "Your session has expired. Please sign in again.",
                    )
                    is IdTokenFetchResult.Revoked -> return SendVerificationResult.SessionRevoked(
                        code = refreshRes.code,
                        message = refreshRes.message,
                    )
                    is IdTokenFetchResult.TransientError -> return SendVerificationResult.Error(
                        message = refreshRes.message,
                        code = refreshRes.code,
                    )
                }
                response = postVerification(refreshedToken)
            }

            val text = response.bodyAsText()
            when {
                response.status.isSuccess() -> {
                    val alreadyVerified = extractJsonField(text, "alreadyVerified")
                        ?.equals("true", ignoreCase = true) == true
                    val sent = extractJsonField(text, "sent")
                        ?.equals("true", ignoreCase = true) == true
                    when {
                        alreadyVerified -> SendVerificationResult.AlreadyVerified
                        sent -> SendVerificationResult.Sent
                        else -> {
                            val code = extractErrorCode(text) ?: extractJsonField(text, "code")
                            val msg = extractErrorMessage(
                                text,
                                "Couldn't send verification email. Please try again.",
                            )
                            SendVerificationResult.Error(message = msg, code = code)
                        }
                    }
                }
                response.status == HttpStatusCode.TooManyRequests -> {
                    val retryAfterHeader = response.headers[HttpHeaders.RetryAfter]
                        ?.trim()
                        ?.toIntOrNull()
                        ?.takeIf { it > 0 }
                    val retryAfterSecs = extractJsonField(text, "retryAfter")
                        ?.trim()
                        ?.toDoubleOrNull()
                        ?.let { ceil(it).toInt() }
                        ?.takeIf { it > 0 }
                    val retryAfterMsSecs = extractJsonField(text, "retryAfterMs")
                        ?.trim()
                        ?.toDoubleOrNull()
                        ?.let { ceil(it / 1000.0).toInt() }
                        ?.takeIf { it > 0 }
                    val retryAfter = retryAfterHeader ?: retryAfterSecs ?: retryAfterMsSecs
                    val msg = extractErrorMessage(
                        text,
                        "Too many verification emails requested. Please wait a few minutes and check your inbox (including spam).",
                    )
                    SendVerificationResult.RateLimited(
                        retryAfterSeconds = retryAfter,
                        message = msg,
                    )
                }
                response.status == HttpStatusCode.Unauthorized -> {
                    val code = extractErrorCode(text) ?: extractJsonField(text, "code")
                    val normCode = code?.trim()?.lowercase()
                    val msg = extractErrorMessage(
                        text,
                        "Your session has expired. Please sign in again.",
                    )
                    val lowerMsg = msg.lowercase()
                    val isRevokedOrExpired = normCode in TERMINAL_401_AUTH_CODES ||
                        "id-token-revoked" in lowerMsg ||
                        "user-disabled" in lowerMsg ||
                        "user-not-found" in lowerMsg ||
                        "user-token-expired" in lowerMsg ||
                        "invalid-user-token" in lowerMsg ||
                        "id-token-expired" in lowerMsg
                    if (isRevokedOrExpired) {
                        SendVerificationResult.SessionRevoked(code = code, message = msg)
                    } else {
                        SendVerificationResult.Error(
                            message = extractErrorMessage(
                                text,
                                "Couldn't verify your session right now. Please try again.",
                            ),
                            code = code,
                        )
                    }
                }
                else -> {
                    val code = extractErrorCode(text) ?: extractJsonField(text, "code")
                    val msg = extractErrorMessage(
                        text,
                        "Couldn't send verification email. Please try again.",
                    )
                    SendVerificationResult.Error(message = msg, code = code)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            logError("sendEmailVerification", t)
            val raw = t.message.orEmpty()
            val lower = raw.lowercase()
            if ("failed to fetch" in lower ||
                "fail to fetch" in lower ||
                "load failed" in lower ||
                "networkerror" in lower ||
                "network-request-failed" in lower
            ) {
                SendVerificationResult.Error(
                    message = "An internet connection is required to send a verification email.",
                    code = "auth/network-request-failed",
                )
            } else {
                SendVerificationResult.Error(
                    message = raw.takeIf { it.isNotBlank() }
                        ?: "Couldn't send verification email. Please try again.",
                )
            }
        }
    }

    override suspend fun verifyPasskeyRegistrationWithToken(
        credential: RegistrationResponse, email: String): ApiResult<FirebaseAuthResponse> {
        return try {
            val act = appCheckToken()
            // Optionally attach the Firebase ID token.
            // Required when the user is already logged in and is
            // adding an additional passkey (server requiresToken=true).
            // Safe to omit for the very first passkey registration
            // (server createToken internally in that path).
            val idToken = validIdToken()

            val response: HttpResponse = client.post(
                CloudFunctionUrls.VERIFY_PASSKEY_REGISTRATION_WITH_TOKEN
            ) {
                act?.let { header(APP_CHECK_HEADER, it) }
                idToken?.let {
                    header(HttpHeaders.Authorization, "Bearer $it")
                }
                contentType(ContentType.Application.Json)
                setBody(buildJsonObject {
                    put(
                        "credential",
                        JsonInstanceProvider.json
                            .encodeToJsonElement(
                                RegistrationResponse
                                    .serializer(),
                                credential,
                            )
                    )
                    put("email", email)
                    val browserLabel = try {
                        FirebaseBridge.getBrowserName()
                    } catch (_: Throwable) { "Passkey" }
                    put("label", browserLabel)
                    put("platform", "web")
                })
            }
            if (response.status.isSuccess()) {
                val authResponse: FirebaseAuthResponse = response.body()
                ApiResult.Success(authResponse)
            } else {
                val errorMsg = extractJsonField(response.bodyAsText(), "error", "message")
                ApiResult.Error(
                    errorMsg ?: "Passkey registration failed"
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            logError("verifyPasskeyRegistrationWithToken", t)
            ApiResult.Error("Unknown error during registration verification")
        }
    }


    override suspend fun verifyPasskeyAuthenticationWithToken(
        credential: AuthenticationResponse, email: String): ApiResult<FirebaseAuthResponse> {
        return try {
            val act = appCheckToken()
            val response: HttpResponse = client.post(
                "https://verifypasskeyauthenticationwithfirebaseauth-iktff5ztia-uc.a.run.app"
            ) {
                act?.let { header(APP_CHECK_HEADER, it) }
                contentType(ContentType.Application.Json)
                setBody(VerifyAuthenticationRequest(credential, email))
            }

            if (response.status.isSuccess()) {
                val authResponse : FirebaseAuthResponse = response.body()
                ApiResult.Success(authResponse)
            }
            else{
                ApiResult.Error("Passkey auth failed")
            }

        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            logError("verifyPasskeyAuthenticationWithToken", t)
            ApiResult.Error("Unknown error during authentication verification")
        }
    }

    override suspend fun registerWithEmailPassword(
        request: EmailPasswordRequest
    ): ApiResult<FirebaseAuthResponse> {
        return try {
            val act = appCheckToken()
            val response: HttpResponse =
                client.post("$SERVER_URL/registerWithEmailPassword")
                {
                    act?.let { header(APP_CHECK_HEADER, it) }
                    contentType(ContentType.Application.Json)
                    setBody(request)
            }
            if (response.status.isSuccess()) {
                ApiResult.Success(response.body())
            } else if (response.status == HttpStatusCode.Conflict) {
                ApiResult.Error(
                    "An account already exists with that email. Please log in.",
                    code = "account_exists",
                )
            } else {
                val body = response.bodyAsText()
                ApiResult.Error(
                    message = extractErrorMessage(body, "Registration failed. Please try again."),
                    code = extractErrorCode(body),
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            logError("registerWithEmailPassword", t)
            ApiResult.Error("Registration failed. Please try again.")
        }
    }

    override suspend fun signInWithEmailPassword(
        request: EmailPasswordRequest): ApiResult<FirebaseAuthResponse>
    {
        return try {
            val act = appCheckToken()
            val response: HttpResponse = client
                .post("$SERVER_URL/signInWithEmailPassword") {
                    act?.let { header(APP_CHECK_HEADER, it) }
                    contentType(ContentType.Application.Json)
                    setBody(request)
            }
            if (response.status.isSuccess()) {
                ApiResult.Success(response.body())
            } else if (response.status == HttpStatusCode.Unauthorized) {
                ApiResult.Error(
                    "Incorrect email or password.",
                    code = "invalid_credentials",
                )
            } else {
                val body = response.bodyAsText()
                ApiResult.Error(
                    message = extractErrorMessage(body, "Sign in failed. Please try again."),
                    code = extractErrorCode(body),
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            logError("signInWithEmailPassword", t)
            ApiResult.Error("Sign in failed. Please try again.")
        }
    }

    override suspend fun linkPasswordToAccount(request: EmailPasswordRequest): Boolean {
        return try {
            val act = appCheckToken()
            val idToken = validIdToken()
            val response: HttpResponse = client
                .post("$SERVER_URL/linkPasswordToAccount") {
                    act?.let { header(APP_CHECK_HEADER, it) }
                    idToken?.let { header(HttpHeaders.Authorization, "Bearer $it") }
                    contentType(ContentType.Application.Json)
                    setBody(request)
            }
            response.status.isSuccess()
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            logError("linkPasswordToAccount", t)
            false
        }
    }

    override suspend fun changePassword(request: ChangePasswordRequest): ApiResult<Unit> {
        return try {
            val act = appCheckToken()
            val idToken = validIdToken()
            val response: HttpResponse = client.post("$SERVER_URL/changePassword") {
                act?.let { header(APP_CHECK_HEADER, it) }
                idToken?.let { header(HttpHeaders.Authorization, "Bearer $it") }
                contentType(ContentType.Application.Json)
                setBody(request)
            }
            if (response.status.isSuccess()) {
                ApiResult.Success(Unit)
            } else {
                val msg = extractJsonField(response.bodyAsText(), "error", "message")
                ApiResult.Error(
                    msg ?: "Failed to update password. Please verify your current password and try again."
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            logError("changePassword", t)
            ApiResult.Error("Unable to update password right now. Please try again.")
        }
    }

    override suspend fun sendPasswordResetEmail(email: String): Boolean {
        return try {
            val act = appCheckToken()
            val response: HttpResponse = client
                .post("$SERVER_URL/sendPasswordResetEmail") {
                    act?.let { header(APP_CHECK_HEADER, it) }
                    contentType(ContentType.Application.Json)
                    setBody(mapOf("email" to email))
            }
            response.status.isSuccess()
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            logError("sendPasswordResetEmail", t)
            false
        }
    }

    override suspend fun fetchStreamToken(
        forceRefresh: Boolean
    ): ApiResult<StreamTokenResponse> {
        return try {
            val act = appCheckToken()
            val currentUser = try {
                FirebaseBridge.getCurrentUser()
            } catch (_: Throwable) {
                null
            }
            if (currentUser == null) {
                return ApiResult.Error(
                    "Please sign in again to connect to chat.",
                    code = "no_session",
                )
            }
            val idToken = try {
                val promise = if (forceRefresh) {
                    FirebaseBridge.getIdToken(true)
                } else {
                    FirebaseBridge.getIdToken()
                }
                promise.await<JsAny?>()?.toString()
                    ?.takeIf { it.isNotBlank() && it != "null" }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                val raw = t.message.orEmpty().lowercase()
                val errCode = when {
                    raw.contains("network-request-failed") ||
                        raw.contains("network") ||
                        raw.contains("failed to fetch") -> "network_error"
                    raw.contains("user-disabled") -> "user_disabled"
                    raw.contains("id-token-revoked") ||
                        raw.contains("user-token-expired") ||
                        raw.contains("invalid-user-token") -> "token_revoked"
                    else -> "id_token_error"
                }
                logError("fetchStreamToken.getIdToken", t)
                return ApiResult.Error(
                    if (errCode == "network_error") {
                        "Unable to refresh chat session right now."
                    } else {
                        "Please sign in again to connect to chat."
                    },
                    code = errCode,
                )
            } ?: return ApiResult.Error(
                "Please sign in again to connect to chat.",
                code = "no_session",
            )
            val response: HttpResponse = client
                .post("https://generatestreamtoken-iktff5ztia-uc.a.run.app") {
                    act?.let { header(APP_CHECK_HEADER, it) }
                    header(HttpHeaders.Authorization, "Bearer $idToken")
                    contentType(ContentType.Application.Json)
                    setBody(
                        mapOf(
                            "platform" to "web",
                            "appVersion" to BuildConfig.VERSION,
                        )
                    )
                }
            if (response.status.isSuccess()) {
                ApiResult.Success(response.body())
            } else {
                val rawBody = response.bodyAsText()
                val errBody = try {
                    JsonInstanceProvider.json
                        .decodeFromString<StreamTokenErrorResponse>(rawBody)
                } catch (_: Exception) { null }
                val parsedCode = extractErrorCode(rawBody) ?: errBody?.code ?: errBody?.error
                val parsedMessage = extractErrorMessage(rawBody, "")
                    .takeIf { it.isNotBlank() }
                    ?: errBody?.message?.takeIf { it.isNotBlank() }
                val isProfileInc = isProfileIncompleteStreamError(
                    statusCode = response.status.value,
                    errorCode = parsedCode,
                    message = parsedMessage,
                )
                val message = when {
                    isProfileInc ->
                        parsedMessage
                            ?.takeIf { !it.equals("profile_incomplete", ignoreCase = true) }
                            ?: "Please complete your profile and verify your email to chat with other members."
                    response.status == HttpStatusCode.Forbidden ->
                        parsedMessage ?: "Unable to connect to chat right now. Please try again."
                    response.status == HttpStatusCode.Unauthorized ->
                        "Your chat session expired. Please sign in again."
                    else ->
                        parsedMessage ?: "Failed to fetch chat token"
                }
                val errCode = when {
                    isProfileInc -> "profile_incomplete"
                    response.status == HttpStatusCode.Forbidden ->
                        parsedCode ?: "forbidden"
                    response.status == HttpStatusCode.Unauthorized ->
                        parsedCode ?: "unauthorized"
                    response.status == HttpStatusCode.TooManyRequests -> "rate_limited"
                    response.status.value >= 500 ->
                        parsedCode ?: "server_error"
                    else -> parsedCode
                }
                ApiResult.Error(message, code = errCode)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            logError("fetchStreamToken", t)
            ApiResult.Error("Failed to fetch chat token", code = "network_error")
        }
    }

    // ─── Moderation ─────────────────────────────────────────────────────────

    override suspend fun blockUser(targetEmail: String): Boolean {
        return try {
            val act = appCheckToken()
            val idToken = validIdToken() ?: return false
            val targetKey = if (targetEmail.contains("@")) "targetEmail" else "targetUserId"
            val response: HttpResponse = client.post(
                "https://blockuser-iktff5ztia-uc.a.run.app"
            ) {
                act?.let { header(APP_CHECK_HEADER, it) }
                header(HttpHeaders.Authorization, "Bearer $idToken")
                contentType(ContentType.Application.Json)
                setBody(mapOf(targetKey to targetEmail))
            }
            response.status.isSuccess()
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            logError("blockUser", t)
            false
        }
    }

    override suspend fun unblockUser(targetEmail: String): Boolean {
        return try {
            val act = appCheckToken()
            val idToken = validIdToken() ?: return false
            val targetKey = if (targetEmail.contains("@")) "targetEmail" else "targetUserId"
            val response: HttpResponse = client.post(
                "https://unblockuser-iktff5ztia-uc.a.run.app"
            ) {
                act?.let { header(APP_CHECK_HEADER, it) }
                header(HttpHeaders.Authorization, "Bearer $idToken")
                contentType(ContentType.Application.Json)
                setBody(mapOf(targetKey to targetEmail))
            }
            response.status.isSuccess()
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            logError("unblockUser", t)
            false
        }
    }

    override suspend fun flagUser(
        targetEmail: String,
        reason: String?,
        category: String
    ): Boolean {
        return try {
            val act = appCheckToken()
            val idToken = validIdToken() ?: return false
            val targetKey = if (targetEmail.contains("@")) "targetEmail" else "targetUserId"
            val response: HttpResponse = client.post(
                "https://flaguser-iktff5ztia-uc.a.run.app"
            ) {
                act?.let { header(APP_CHECK_HEADER, it) }
                header(HttpHeaders.Authorization, "Bearer $idToken")
                contentType(ContentType.Application.Json)
                setBody(mapOf(
                    targetKey to targetEmail,
                    "reason" to (reason ?: ""),
                    "category" to category
                ))
            }
            response.status.isSuccess()
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            logError("flagUser", t)
            false
        }
    }

    override suspend fun flagMessage(
        messageId: String,
        reason: String?,
        category: String
    ): Boolean {
        return try {
            val act = appCheckToken()
            val idToken = validIdToken() ?: return false
            val response: HttpResponse = client.post(
                "https://flagmessage-iktff5ztia-uc.a.run.app"
            ) {
                act?.let { header(APP_CHECK_HEADER, it) }
                header(HttpHeaders.Authorization, "Bearer $idToken")
                contentType(ContentType.Application.Json)
                setBody(mapOf(
                    "messageId" to messageId,
                    "reason" to (reason ?: ""),
                    "category" to category
                ))
            }
            response.status.isSuccess()
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            logError("flagMessage", t)
            false
        }
    }

    override suspend fun getBlockedUsers(): ApiResult<List<String>> {
        return try {
            val act = appCheckToken()
            val idToken = validIdToken()
                ?: return ApiResult.Error("Please sign in to load blocked users.")
            val response: HttpResponse = client.get(
                "https://getblockedusers-iktff5ztia-uc.a.run.app"
            ) {
                act?.let { header(APP_CHECK_HEADER, it) }
                header(HttpHeaders.Authorization, "Bearer $idToken")
            }
            if (response.status.isSuccess()) {
                val body = response.body<JsonObject>()
                // Prefer blockedUserIds (Stream IDs) for client-side matching
                val arr = body["blockedUserIds"] as? JsonArray
                    ?: body["blockedEmails"] as? JsonArray
                val ids = arr?.mapNotNull {
                    (it as? JsonPrimitive)?.content
                } ?: emptyList()
                ApiResult.Success(ids)
            } else {
                ApiResult.Error("Failed to fetch blocked users (${response.status.value})")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            logError("getBlockedUsers", t)
            ApiResult.Error("Network error while fetching blocked users")
        }
    }

    override suspend fun deleteAccount(
        confirmPhrase: String
    ): Boolean {
        return try {
            val act = appCheckToken()
            val idToken = validIdToken() ?: return false
            val response: HttpResponse = client.post(
                "https://deleteaccount-iktff5ztia-uc.a.run.app"
            ) {
                act?.let { header(APP_CHECK_HEADER, it) }
                header(
                    HttpHeaders.Authorization,
                    "Bearer $idToken")
                contentType(ContentType.Application.Json)
                setBody(
                    kotlinx.serialization.json.buildJsonObject {
                        put("confirmPhrase",
                            kotlinx.serialization.json.JsonPrimitive(
                                confirmPhrase))
                    }.toString()
                )
            }
            response.status.isSuccess()
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            logError("deleteAccount", t)
            false
        }
    }

    // ─── Wine Reviews ─────────────────────────────────────────────────────────

    override suspend fun getWineReviews(wineId: Long):
            net.winedownwednesday.web.data.models.WineReviewsResponse? {
        return try {
            val response = getPublicJsonWithFallback(
                sameOriginPath = "${CloudFunctionUrls.API_WINE_REVIEWS}?wineId=$wineId",
                fallbackUrl = "$SERVER_URL/getWineReviews?wineId=$wineId",
            ) ?: return null
            if (response.status.isSuccess()) {
                response.body()
            } else null
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            logError("getWineReviews", t)
            null
        }
    }

    override suspend fun getMyWineReview(wineId: Long):
            net.winedownwednesday.web.data.models.WineReview? {
        return try {
            val act = appCheckToken()
            val idToken = validIdToken() ?: return null
            val response: HttpResponse = client.get(
                "$SERVER_URL/getMyWineReview?wineId=$wineId"
            ) {
                act?.let { header(APP_CHECK_HEADER, it) }
                header(HttpHeaders.Authorization, "Bearer $idToken")
            }
            if (response.status.isSuccess()) {
                val text = response.bodyAsText().trim()
                if (text == "null" || text.isBlank()) null
                else JsonInstanceProvider.json.decodeFromString(text)
            } else null
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            logError("getMyWineReview", t)
            null
        }
    }

    override suspend fun submitWineReview(
        request: net.winedownwednesday.web.data.models.SubmitReviewRequest
    ): Boolean {
        return try {
            val act = appCheckToken()
            val idToken = validIdToken() ?: return false
            val response: HttpResponse = client.post(
                "$SERVER_URL/submitWineReview"
            ) {
                act?.let { header(APP_CHECK_HEADER, it) }
                header(HttpHeaders.Authorization, "Bearer $idToken")
                contentType(ContentType.Application.Json)
                setBody(request)
            }
            response.status.isSuccess()
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            logError("submitWineReview", t)
            false
        }
    }

    override suspend fun deleteMyWineReview(wineId: Long): Boolean {
        return try {
            val act = appCheckToken()
            val idToken = validIdToken() ?: return false
            val response: HttpResponse = client.post(
                "$SERVER_URL/deleteMyWineReview"
            ) {
                act?.let { header(APP_CHECK_HEADER, it) }
                header(HttpHeaders.Authorization, "Bearer $idToken")
                contentType(ContentType.Application.Json)
                setBody(mapOf("wineId" to wineId))
            }
            response.status.isSuccess()
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            logError("deleteMyWineReview", t)
            false
        }
    }

    override suspend fun flagWineReview(
        request: net.winedownwednesday.web.data.models.FlagReviewRequest
    ): Boolean {
        val act = appCheckToken()
        val idToken = validIdToken()
            ?: throw Exception("Please sign in to flag a review.")
        val response: HttpResponse = try {
            client.post(
                "$SERVER_URL/flagWineReview"
            ) {
                act?.let { header(APP_CHECK_HEADER, it) }
                header(HttpHeaders.Authorization, "Bearer $idToken")
                contentType(ContentType.Application.Json)
                setBody(request)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logError("flagWineReview", e)
            throw e
        } catch (t: Throwable) {
            logError("flagWineReview", t)
            throw Exception(t.message ?: "Network error while flagging review.", t)
        }
        if (!response.status.isSuccess()) {
            val body = response.bodyAsText()
            val msg = extractJsonField(body, "error", "message")
            throw Exception(msg ?: "Failed to flag review (${response.status.value})")
        }
        return true
    }

    // ─── Passkey Management ─────────────────────────────────────────────

    override suspend fun getPasskeys():
            ApiResult<PasskeysResponse> {
        return try {
            val act = appCheckToken()
            val idToken = validIdToken()
                ?: return ApiResult.Error("Please sign in to manage passkeys.")
            val response: HttpResponse = client.get(
                CloudFunctionUrls.GET_PASSKEYS
            ) {
                act?.let { header(APP_CHECK_HEADER, it) }
                header(
                    HttpHeaders.Authorization,
                    "Bearer $idToken"
                )
            }
            if (response.status.isSuccess()) {
                ApiResult.Success(response.body())
            } else {
                val msg = extractJsonField(response.bodyAsText(), "error", "message")
                ApiResult.Error(
                    msg ?: "Failed to fetch passkeys"
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            logError("getPasskeys", t)
            ApiResult.Error("Unknown error")
        }
    }

    override suspend fun deletePasskey(
        credentialId: String
    ): ApiResult<DeletePasskeyResponse> {
        return try {
            val act = appCheckToken()
            val idToken = validIdToken()
                ?: return ApiResult.Error("Please sign in to manage passkeys.")
            val response: HttpResponse = client.post(
                CloudFunctionUrls.DELETE_PASSKEY
            ) {
                act?.let { header(APP_CHECK_HEADER, it) }
                header(
                    HttpHeaders.Authorization,
                    "Bearer $idToken"
                )
                contentType(ContentType.Application.Json)
                setBody(mapOf("credentialId" to credentialId))
            }
            if (response.status.isSuccess()) {
                ApiResult.Success(response.body())
            } else {
                val msg = extractJsonField(response.bodyAsText(), "error", "message")
                ApiResult.Error(
                    msg ?: "Failed to delete passkey"
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            logError("deletePasskey", t)
            ApiResult.Error("Unknown error")
        }
    }

    override suspend fun renamePasskey(
        credentialId: String, label: String
    ): ApiResult<Unit> {
        return try {
            val act = appCheckToken()
            val idToken = validIdToken()
                ?: return ApiResult.Error("Please sign in to manage passkeys.")
            val response: HttpResponse = client.post(
                CloudFunctionUrls.RENAME_PASSKEY
            ) {
                act?.let { header(APP_CHECK_HEADER, it) }
                header(
                    HttpHeaders.Authorization,
                    "Bearer $idToken"
                )
                contentType(ContentType.Application.Json)
                setBody(mapOf(
                    "credentialId" to credentialId,
                    "label" to label,
                ))
            }
            if (response.status.isSuccess()) {
                ApiResult.Success(Unit)
            } else {
                val msg = extractJsonField(response.bodyAsText(), "error", "message")
                ApiResult.Error(
                    msg ?: "Failed to rename passkey"
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            logError("renamePasskey", t)
            ApiResult.Error("Unknown error")
        }
    }

}

sealed class ApiResult<out T> {
    data class Success<out T>(val data: T) : ApiResult<T>()
    data class Error(val message: String, val code: String? = null) : ApiResult<Nothing>()
}

sealed class SendVerificationResult {
    data object Sent : SendVerificationResult()
    data object AlreadyVerified : SendVerificationResult()
    data class RateLimited(
        val retryAfterSeconds: Int? = null,
        val message: String = "Too many verification emails requested. Please wait a few minutes and check your inbox (including spam).",
    ) : SendVerificationResult()
    data class SessionRevoked(
        val code: String? = null,
        val message: String = "Your session has expired. Please sign in again.",
    ) : SendVerificationResult()
    data class Error(
        val message: String,
        val code: String? = null,
    ) : SendVerificationResult()
}