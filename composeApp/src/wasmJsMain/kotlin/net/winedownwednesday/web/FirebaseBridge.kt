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

external interface FbResponse: JsAny {
    val idToken: String
    val verified: Boolean
}

external interface FirebaseUser: JsAny {
    val uid: String
    val email: String?
}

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