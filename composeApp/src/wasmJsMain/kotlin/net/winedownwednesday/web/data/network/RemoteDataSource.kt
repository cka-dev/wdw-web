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
import kotlinx.coroutines.await
import net.winedownwednesday.web.BuildConfig
import net.winedownwednesday.web.FirebaseBridge
import net.winedownwednesday.web.data.AboutItem
import net.winedownwednesday.web.data.Episode
import net.winedownwednesday.web.data.Event
import net.winedownwednesday.web.data.Member
import net.winedownwednesday.web.data.Wine
import net.winedownwednesday.web.data.models.AuthenticationResponse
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
import net.winedownwednesday.web.data.models.UserProfileData
import net.winedownwednesday.web.data.models.UserProfileRequest
import net.winedownwednesday.web.data.models.VerifyAuthenticationRequest
import net.winedownwednesday.web.data.models.PasskeysResponse
import net.winedownwednesday.web.data.models.DeletePasskeyResponse
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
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

class RemoteDataSource (
    private val client: HttpClient
): ApiService {

    private fun logError(endpoint: String, e: Exception) {
        consoleError(
            "$TAG $endpoint failed: ${e.message}".toJsString()
        )
    }

    /**
     * Safely extracts the first non-blank string value for [keys] from a JSON object body.
     * Avoids crashing on mixed-type error payloads (arrays, numbers, booleans, nested objects).
     */
    private fun extractJsonField(body: String, vararg keys: String): String? {
        return try {
            val obj = JsonInstanceProvider.json.parseToJsonElement(body).jsonObject
            for (key in keys) {
                val value = obj[key]?.jsonPrimitive?.contentOrNull
                if (!value.isNullOrBlank()) return value
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Returns a valid Firebase ID token, or null if not signed in
     * or if the bridge returns null / blank / literal "null".
     */
    private suspend fun validIdToken(): String? {
        return try {
            FirebaseBridge.getIdToken()
                .await<JsAny?>()?.toString()
                ?.takeIf { it.isNotBlank() && it != "null" }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Returns the cached App Check token. If the token isn't
     * available yet (initFirebase still in progress), polls
     * with short delays for up to ~2 s, exiting immediately
     * once App Check initialization settles (success or failure).
     *
     * We cannot use Promise.await() here because the WASM
     * compiler crashes on it.  Polling + coroutine delay
     * yields the event loop so the JS-side token fetch can
     * complete.
     */
    private suspend fun appCheckToken(): String? {
        // Fast path — token already cached or App Check already settled
        val immediate = jsGetCachedAppCheckToken().toString()
        if (immediate.isNotEmpty()) return immediate
        if (jsIsAppCheckSettled()) return null

        // Slow path — wait for initFirebase App Check to settle
        repeat(10) {
            kotlinx.coroutines.delay(200)
            val t = jsGetCachedAppCheckToken().toString()
            if (t.isNotEmpty()) return t
            if (jsIsAppCheckSettled()) return null
        }
        return null
    }

    companion object {
        private const val TAG = "[RemoteDataSource]"
        private const val APP_CHECK_HEADER =
            "X-Firebase-AppCheck"
    }

    override suspend fun fetchInitialData(): InitialDataResponse? {
        return try {
            val act = appCheckToken()
            client.get("$SERVER_URL/getInitialData"){
                act?.let { header(APP_CHECK_HEADER, it) }
                headers {
                    append(HttpHeaders.Accept, ContentType.Application.Json.toString())
                }
            }.body()
        } catch (e: Exception) {
            logError("fetchInitialData", e)
            null
        }
    }

    override suspend fun fetchEpisodes(): List<Episode>? {
        return try {
            val act = appCheckToken()
            client.get("$SERVER_URL/getEpisodes"){
                act?.let { header(APP_CHECK_HEADER, it) }
                headers {
                    append(HttpHeaders.Accept, ContentType.Application.Json.toString())
                }
            }.body()
        } catch (e: Exception) {
            logError("fetchEpisodes", e)
            null
        }
    }

    override suspend fun fetchBlogPosts(): BlogPostsResponse? {
        return try {
            val act = appCheckToken()
            client.get("$SERVER_URL/getBlogPosts"){
                act?.let { header(APP_CHECK_HEADER, it) }
                headers {
                    append(HttpHeaders.Accept, ContentType.Application.Json.toString())
                }
            }.body()
        } catch (e: Exception) {
            logError("fetchBlogPosts", e)
            null
        }
    }

    override suspend fun fetchAboutItems(): List<AboutItem> {
        return try {
            val act = appCheckToken()
            client.get("$SERVER_URL/getAboutItems"){
                act?.let { header(APP_CHECK_HEADER, it) }
                headers {
                    append(HttpHeaders.Accept, ContentType.Application.Json.toString())
                }
            }.body()
        } catch (e: Exception) {
            logError("fetchAboutItems", e)
            listOf()
        }
    }

    override suspend fun fetchWines(): List<Wine>? {
        return try {
            val act = appCheckToken()
            client.get("$SERVER_URL/getWines"){
                act?.let { header(APP_CHECK_HEADER, it) }
                headers {
                    append(HttpHeaders.Accept, ContentType.Application.Json.toString())
                }
            }.body()
        } catch (e: Exception) {
            logError("fetchWines", e)
            null
        }
    }

    override suspend fun fetchFeaturedWines(): FeaturedWinesResponse? {
        return try {
            val act = appCheckToken()
            client.get("$SERVER_URL/getFeaturedWines"){
                act?.let { header(APP_CHECK_HEADER, it) }
                headers {
                    append(HttpHeaders.Accept, ContentType.Application.Json.toString())
                }
            }.body()
        } catch (e: Exception) {
            logError("fetchFeaturedWines", e)
            null
        }
    }

    override suspend fun fetchMembers(): List<Member>? {
        try {
            val act = appCheckToken()
            return client.get("$SERVER_URL/getMembers"){
                act?.let { header(APP_CHECK_HEADER, it) }
                headers {
                    append(HttpHeaders.Accept, ContentType.Application.Json.toString())
                }
            }.body()
        } catch (e: Exception) {
            logError("fetchMembers", e)
        }
        return listOf()
    }

    override suspend fun fetchEvents(): List<Event>? {
        return try {
            val act = appCheckToken()
            client.get("$SERVER_URL/getEvents"){
                act?.let { header(APP_CHECK_HEADER, it) }
                headers {
                    append(HttpHeaders.Accept, ContentType.Application.Json.toString())
                }
            }.body()
        } catch (e: Exception) {
            logError("fetchEvents", e)
            null
        }
    }

    override suspend fun fetchMemberSpotlight(): List<Member> {
        return try {
            val act = appCheckToken()
            val response = client.get("$SERVER_URL/getMemberSpotlight"){
                act?.let { header(APP_CHECK_HEADER, it) }
                headers {
                    append(HttpHeaders.Accept, ContentType.Application.Json.toString())
                }
            }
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
        } catch (e: Exception) {
            logError("fetchMemberSpotlight", e)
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
        } catch (e: Exception) {
            logError("generatePasskeyRegistrationOptions", e)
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
        } catch (e: Exception) {
            logError("generatePasskeyAuthenticationOptions", e)
            ApiResult.Error("Unknown error occurred")
        }
    }

    override suspend fun fetchUserProfile(userEmail: String): UserProfileData? {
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
                    return null
                }
                try {
                    JsonInstanceProvider.json.decodeFromString<UserProfileData>(jsonString)
                } catch (parseError: Exception) {
                    logError("fetchUserProfile", parseError)
                    null
                }
            } else {
                null
            }
        } catch (e: Exception) {
            logError("fetchUserProfile", e)
            null
        }
    }

    override suspend fun updateProfile(profileData: UserProfileData): Boolean {
        return try {
            val act = appCheckToken()
            val idToken = validIdToken()
            val response: HttpResponse = client.post("$SERVER_URL/updateUserProfile") {
                act?.let { header(APP_CHECK_HEADER, it) }
                idToken?.let { header(HttpHeaders.Authorization, "Bearer $it") }
                contentType(ContentType.Application.Json)
                setBody(profileData)
            }
            response.status.isSuccess()
        } catch (e: Exception) {
            logError("updateProfile", e)
            false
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
                val code = extractJsonField(body, "code", "error")
                val serverMsg = extractJsonField(body, "message", "error")
                val friendlyMessage = serverMsg ?: when (code) {
                    "GUEST_LIMIT_REACHED" ->
                        "You've reached the 3-event guest limit. Please accept your membership invitation to continue attending."
                    "MEMBERSHIP_PENDING" ->
                        "Your membership invitation is pending. Please complete your membership to register for events."
                    "PAST_EVENT" ->
                        "This event has already taken place and is no longer accepting RSVPs."
                    "RSVP_DEADLINE_PASSED" ->
                        "The RSVP deadline for this event has passed."
                    "profile_incomplete" ->
                        "Please complete your profile and verify your email before RSVPing."
                    else -> "Unable to submit RSVP. Please try again."
                }
                ApiResult.Error(message = friendlyMessage, code = code)
            }
        } catch (e: Exception) {
            logError("addRsvpToEvent", e)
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
        } catch (e: Exception) {
            logError("cancelRsvp", e)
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
        } catch (e: Exception) {
            logError("registerFcmInstanceId", e)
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
        } catch (e: Exception) {
            logError("unRegisterFcmInstanceId", e)
        }
        return false
    }

    override suspend fun sendEmailVerification(email: String): Boolean {
        try {
            val act = appCheckToken()
            val response = client.post("$SERVER_URL/sendEmailVerification") {
                act?.let { header(APP_CHECK_HEADER, it) }
                contentType(ContentType.Application.Json)
                setBody(mapOf("email" to email))
            }
            if (response.status.isSuccess()) {
                return true
            }
        } catch (e: Exception) {
            logError("sendEmailVerification", e)
        }
        return false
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
                    } catch (_: Exception) { "Passkey" }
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
        } catch (e: Exception) {
            logError("verifyPasskeyRegistrationWithToken", e)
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

        } catch (e: Exception) {
            logError("verifyPasskeyAuthenticationWithToken", e)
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
            } else {
                ApiResult.Error("Registration failed")
            }
        } catch (e: Exception) {
            logError("registerWithEmailPassword", e)
            ApiResult.Error("Registration failed")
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
            } else {
                ApiResult.Error("Sign in failed")
            }
        } catch (e: Exception) {
            logError("signInWithEmailPassword", e)
            ApiResult.Error("Sign in failed")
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
        } catch (e: Exception) {
            logError("linkPasswordToAccount", e)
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
        } catch (e: Exception) {
            logError("changePassword", e)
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
        } catch (e: Exception) {
            logError("sendPasswordResetEmail", e)
            false
        }
    }

    override suspend fun fetchStreamToken(): ApiResult<StreamTokenResponse> {
        return try {
            val act = appCheckToken()
            val idToken = validIdToken()
                ?: return ApiResult.Error("Please sign in again to connect to chat.")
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
                val errBody = try {
                    JsonInstanceProvider.json
                        .decodeFromString<StreamTokenErrorResponse>(response.bodyAsText())
                } catch (_: Exception) { null }
                val message = when {
                    response.status == HttpStatusCode.Forbidden &&
                        errBody?.error == "profile_incomplete" ->
                        errBody.message
                            ?: "Complete your profile and verify your email to access messaging."
                    response.status == HttpStatusCode.Forbidden ->
                        errBody?.message ?: errBody?.error
                            ?: "Complete your profile and verify your email to access messaging."
                    else ->
                        errBody?.message ?: errBody?.error ?: "Failed to fetch chat token"
                }
                ApiResult.Error(message)
            }
        } catch (e: Exception) {
            logError("fetchStreamToken", e)
            ApiResult.Error("Failed to fetch chat token")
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
        } catch (e: Exception) {
            logError("blockUser", e)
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
        } catch (e: Exception) {
            logError("unblockUser", e)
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
        } catch (e: Exception) {
            logError("flagUser", e)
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
        } catch (e: Exception) {
            logError("flagMessage", e)
            false
        }
    }

    override suspend fun getBlockedUsers(): List<String> {
        return try {
            val act = appCheckToken()
            val idToken = validIdToken() ?: return emptyList()
            val response: HttpResponse = client.get(
                "https://getblockedusers-iktff5ztia-uc.a.run.app"
            ) {
                act?.let { header(APP_CHECK_HEADER, it) }
                header(HttpHeaders.Authorization, "Bearer $idToken")
            }
            if (response.status.isSuccess()) {
                val body = response.body<kotlinx.serialization.json.JsonObject>()
                // Prefer blockedUserIds (Stream IDs) for client-side matching
                val arr = body["blockedUserIds"] as? kotlinx.serialization.json.JsonArray
                    ?: body["blockedEmails"] as? kotlinx.serialization.json.JsonArray
                arr?.mapNotNull {
                    (it as? kotlinx.serialization.json.JsonPrimitive)?.content
                } ?: emptyList()
            } else {
                emptyList()
            }
        } catch (e: Exception) {
            logError("getBlockedUsers", e)
            emptyList()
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
        } catch (e: Exception) {
            logError("deleteAccount", e)
            false
        }
    }

    // ─── Wine Reviews ─────────────────────────────────────────────────────────

    override suspend fun getWineReviews(wineId: Long):
            net.winedownwednesday.web.data.models.WineReviewsResponse? {
        return try {
            val act = appCheckToken()
            val response: HttpResponse = client.get(
                "$SERVER_URL/getWineReviews?wineId=$wineId"
            ) {
                act?.let { header(APP_CHECK_HEADER, it) }
            }
            if (response.status.isSuccess()) {
                response.body()
            } else null
        } catch (e: Exception) {
            logError("getWineReviews", e)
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
        } catch (e: Exception) {
            logError("getMyWineReview", e)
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
        } catch (e: Exception) {
            logError("submitWineReview", e)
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
        } catch (e: Exception) {
            logError("deleteMyWineReview", e)
            false
        }
    }

    override suspend fun flagWineReview(
        request: net.winedownwednesday.web.data.models.FlagReviewRequest
    ): Boolean {
        val act = appCheckToken()
        val idToken = validIdToken()
            ?: throw Exception("Please sign in to flag a review.")
        val response: HttpResponse = client.post(
            "$SERVER_URL/flagWineReview"
        ) {
            act?.let { header(APP_CHECK_HEADER, it) }
            header(HttpHeaders.Authorization, "Bearer $idToken")
            contentType(ContentType.Application.Json)
            setBody(request)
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
        } catch (e: Exception) {
            logError("getPasskeys", e)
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
        } catch (e: Exception) {
            logError("deletePasskey", e)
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
        } catch (e: Exception) {
            logError("renamePasskey", e)
            ApiResult.Error("Unknown error")
        }
    }

}

sealed class ApiResult<out T> {
    data class Success<out T>(val data: T) : ApiResult<T>()
    data class Error(val message: String, val code: String? = null) : ApiResult<Nothing>()
}