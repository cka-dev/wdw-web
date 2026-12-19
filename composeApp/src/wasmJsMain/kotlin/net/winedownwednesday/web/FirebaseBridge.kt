package net.winedownwednesday.web

import kotlin.js.Promise

@JsName("wdwFirebaseBridge")
external object FirebaseBridge {
    fun initFirebase()

    fun requestNotificationPermission(): Promise<JsAny?>

    fun getFcmToken(): Promise<JsAny?>

    fun signInWithCustomToken(token: String): Promise<JsAny>
    fun signOut(): Promise<JsAny>
    fun getCurrentUser(): JsAny?
    fun reloadCurrentUser(): Promise<JsAny?>
    fun getIdToken(): Promise<JsString?>
    fun getIdToken(forceRefresh: Boolean): Promise<JsString?>
    fun observeAuthState(callback: (JsAny?) -> Unit)
    fun clearAuthObserver()
    fun hasPersistedSession(): Promise<JsBoolean>
    fun waitUntilInitialized(): Promise<JsAny>
    fun setupForegroundNotifications()
    fun sendEmailVerification(): Promise<JsAny?>
    fun getAppCheckToken(): Promise<JsString?>
    fun isAppCheckSettled(): Boolean
    fun whenAppCheckSettled(maxWaitMs: Int): Promise<JsAny?>

    fun getBrowserName(): String
    fun getOsName(): String
}

external interface FbResponse : JsAny {
    val idToken: String
    val verified: Boolean
}

external interface FirebaseUser : JsAny {
    val uid: String
    val email: String?
    val emailVerified: Boolean?
}

private val FIREBASE_BRACKET_CODE_REGEX = Regex("^\\[(auth/[a-z0-9-]+)]\\s*", RegexOption.IGNORE_CASE)
private val FIREBASE_PAREN_CODE_REGEX = Regex("\\((auth/[a-z0-9-]+)\\)", RegexOption.IGNORE_CASE)

/**
 * Extracts a Firebase JS SDK error code (e.g. `"auth/too-many-requests"`) from
 * a WasmJs `Throwable` thrown by [FirebaseBridge].
 */
fun extractFirebaseErrorCode(t: Throwable): String? {
    val msg = t.message.orEmpty()
    FIREBASE_BRACKET_CODE_REGEX.find(msg)?.groupValues?.getOrNull(1)?.let { return it }
    FIREBASE_PAREN_CODE_REGEX.find(msg)?.groupValues?.getOrNull(1)?.let { return it }
    return null
}

/**
 * Returns a clean error message stripped of our `[auth/...]` prefix.
 */
fun extractFirebaseErrorMessage(t: Throwable): String =
    t.message.orEmpty().replace(FIREBASE_BRACKET_CODE_REGEX, "").trim()

/**
 * Returns true if browser Notification permission is already "granted",
 * without triggering a permission prompt.
 */
@JsFun(
    """() => {
    try {
        return typeof Notification !== 'undefined' && Notification.permission === 'granted';
    } catch (e) { return false; }
}"""
)
external fun isNotificationPermissionGranted(): Boolean
