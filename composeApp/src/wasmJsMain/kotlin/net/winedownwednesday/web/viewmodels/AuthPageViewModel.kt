package net.winedownwednesday.web.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.await
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import net.winedownwednesday.web.FirebaseBridge
import net.winedownwednesday.web.FirebaseUser
import net.winedownwednesday.web.JsStreamUser
import net.winedownwednesday.web.PublicKeyCredential
import net.winedownwednesday.web.StreamBridge
import net.winedownwednesday.web.isNotificationPermissionGranted
import net.winedownwednesday.web.data.models.AuthenticationResponse
import net.winedownwednesday.web.data.models.ChangePasswordRequest
import net.winedownwednesday.web.data.models.EmailPasswordRequest
import net.winedownwednesday.web.data.models.FcmInstanceRegistrationRequest
import net.winedownwednesday.web.BuildConfig
import net.winedownwednesday.web.data.models.FirebaseAuthResponse
import net.winedownwednesday.web.data.models.RSVPRequest
import net.winedownwednesday.web.data.models.RegistrationResponse
import net.winedownwednesday.web.data.models.UserProfileData
import net.winedownwednesday.web.data.models.PasskeyInfo
import net.winedownwednesday.web.data.network.ApiResult
import net.winedownwednesday.web.data.repositories.AppRepository
import net.winedownwednesday.web.myWebAuthnBridge
import net.winedownwednesday.web.toBase64Url
import kotlinx.browser.localStorage
import kotlin.coroutines.resumeWithException

data class BlockedUserInfo(
    val id: String,
    val name: String,
    val image: String
)

class AuthPageViewModel(
    private val repository: AppRepository
) : ViewModel() {
    private val _uiState = MutableStateFlow<LoginUIState>(LoginUIState.Idle)
    val uiState = _uiState.asStateFlow()

    private val _isAuthReady = MutableStateFlow(false)
    val isAuthReady: StateFlow<Boolean> = _isAuthReady.asStateFlow()

    private val _isNewUser = MutableStateFlow(false)
    val isNewUser = _isNewUser.asStateFlow()

    private val _email = MutableStateFlow("")
    val email = _email.asStateFlow()

    private val _profileData = MutableStateFlow<UserProfileData?>(null)
    val profileData: StateFlow<UserProfileData?> = _profileData.asStateFlow()

    private val _fcmToken = MutableStateFlow<String?>(null)
    private val fcmToken: StateFlow<String?> = _fcmToken.asStateFlow()
    private var lastRegisteredFcmEmail: String? = null

    private val _isFetchingProfile = MutableStateFlow(false)
    val isFetchingProfile: StateFlow<Boolean> = _isFetchingProfile.asStateFlow()

    private val _isSavingProfile = MutableStateFlow(false)
    val isSavingProfile: StateFlow<Boolean> = _isSavingProfile.asStateFlow()

    private val _blockedUsers = MutableStateFlow<List<BlockedUserInfo>>(emptyList())
    val blockedUsers: StateFlow<List<BlockedUserInfo>> = _blockedUsers.asStateFlow()

    private val _isUnblocking = MutableStateFlow(false)
    val isUnblocking: StateFlow<Boolean> = _isUnblocking.asStateFlow()

    // Passkey promotion: shown after password login
    // when the user has no passkeys.
    private val _showPasskeyPromotion =
        MutableStateFlow(false)
    val showPasskeyPromotion: StateFlow<Boolean> =
        _showPasskeyPromotion.asStateFlow()

    fun dismissPasskeyPromotion() {
        _showPasskeyPromotion.value = false
        markPasskeyPromoDismissed()  // M1: persist "Not now" across sessions
    }


    init {
        viewModelScope.launch {
            var bridgeReady = false
            try {
                FirebaseBridge.waitUntilInitialized().await<JsAny?>()
                bridgeReady = true
            } catch (_: Exception) {
                _isAuthReady.value = true
            }

            if (!bridgeReady) return@launch

            try {
                observeAuthState()
            } catch (_: Exception) {
                _isAuthReady.value = true
            }

            try {
                FirebaseBridge.getCurrentUser()?.let { user ->
                    val firebaseUser = user.toFirebaseUser()
                    val userEmail = firebaseUser.email
                    if (!userEmail.isNullOrBlank()) {
                        setEmail(userEmail)
                        fetchProfile(userEmail = userEmail)
                        registerFcmTokenIfPermitted(userEmail)
                        _uiState.value = LoginUIState.Authenticated
                        _isAuthReady.value = true
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    private fun observeAuthState() {
        FirebaseBridge.observeAuthState { user ->
            viewModelScope.launch {
                if (user != null) {
                    val firebaseUser = user.toFirebaseUser()
                    val userEmail = firebaseUser.email
                    if (!userEmail.isNullOrBlank()) {
                        setEmail(userEmail)
                        if (_profileData.value == null) {
                            fetchProfile(userEmail = userEmail)
                        }
                        registerFcmTokenIfPermitted(userEmail)
                        _uiState.value = LoginUIState.Authenticated
                    }
                } else {
                    if (_uiState.value is LoginUIState.Authenticated) {
                        clearSessionState()
                    }
                }
                _isAuthReady.value = true
            }
        }
    }

    fun fetchProfile(userEmail: String) {
        if (userEmail.isBlank()) return
        viewModelScope.launch {
            _isFetchingProfile.value = true
            try {
                val profile = repository.fetchProfileFromServer(userEmail)
                _profileData.value = profile
            } catch (e: Exception) {
            } finally {
                _isFetchingProfile.value = false
            }
        }
    }

    fun saveProfile(userProfileData: UserProfileData, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            _isSavingProfile.value = true
            try {
                val imageChanged = userProfileData.profileImageBitmap != null ||
                    userProfileData.removeProfileImage == true
                val success = repository.saveProfileToServer(userProfileData)
                if (success) {
                    val cleanedLocal = userProfileData.copy(
                        profileImageBitmap = null,
                        removeProfileImage = null,
                        profileImageUrl = if (userProfileData.removeProfileImage == true) {
                            null
                        } else {
                            userProfileData.profileImageUrl
                        },
                    )
                    _profileData.value = cleanedLocal
                    if (imageChanged) {
                        val targetEmail = userProfileData.email
                            ?.takeIf { it.isNotBlank() }
                            ?: _email.value
                        if (targetEmail.isNotBlank()) {
                            val refreshed = try {
                                repository.fetchProfileFromServer(targetEmail)
                            } catch (_: Exception) { null }
                            if (refreshed != null) {
                                _profileData.value = refreshed.copy(
                                    profileImageBitmap = null,
                                    removeProfileImage = null,
                                )
                            }
                        }
                    }
                }
                onResult(success)
            } catch (e: Exception) {
                onResult(false)
            } finally {
                _isSavingProfile.value = false
            }
        }
    }

    suspend fun signInWithCustomToken(token: String, email: String) {
        if (email.isBlank()) return
        try {
            FirebaseBridge.signInWithCustomToken(token).await<JsAny?>()
            val profile = repository.fetchProfileFromServer(email)
            _profileData.value = profile
            setEmail(email)
            registerFcmTokenIfPermitted(email)
            _uiState.value = LoginUIState.Authenticated
        } catch (e: Exception) {
            _uiState.value = LoginUIState.Error("Sign in failed: ${e.message}")
        }
    }

    fun registerPasskeyV2(email: String){
        if (email.isBlank()) {
            _uiState.value = LoginUIState.Error("Email is required")
            return
        }
        viewModelScope.launch {
            _uiState.value = LoginUIState.Loading

            when (val result = repository.generatePasskeyRegistrationOptions(email)) {
                is ApiResult.Error -> {
                    _uiState.value = LoginUIState.Error(result.message)
                }
                is ApiResult.Success -> {
                    val options = result.data

                    try {
                        val credential = myWebAuthnBridge.startRegistration(
                            challenge = options.challenge,
                            rpId = options.rp.id,
                            rpName = options.rp.name,
                            userId = options.user.id,
                            userName = options.user.name,
                            userDisplayName = options.user.displayName,
                            timeout = options.timeout ?: 60000,
                            attestationType = options.attestation,
                            authenticatorAttachment =
                            options.authenticatorSelection.authenticatorAttachment,
                            residentKey = options.authenticatorSelection.residentKey,
                            requireResidentKey = options.authenticatorSelection.requireResidentKey,
                            userVerification = options.authenticatorSelection.userVerification
                        ).await<PublicKeyCredential>()

                        val registrationResponse = try {
                            credential.toRegistrationResponse()
                        } catch (e: Exception) {
                            throw e
                        }

                        val verificationResponse: ApiResult<FirebaseAuthResponse> =
                            repository.verifyPasskeyRegistrationWithToken(
                                registrationResponse, email)
                        if (verificationResponse is ApiResult.Success) {
                            signInWithCustomToken(verificationResponse.data.token, email)
                        } else {
                            val msg = (verificationResponse as? ApiResult.Error)?.message ?: "Passkey registration failed"
                            _uiState.value = LoginUIState.Error(msg)
                        }
                    } catch (e: Exception) {
                        _uiState.value = LoginUIState.Error(
                            "Error during registration: ${e.message}")
                    }
                }
            }
        }
    }

    fun authenticateWithPasskeyV2(email: String) {
        if (email.isBlank()) {
            _uiState.value = LoginUIState.Error("Email is required")
            return
        }
        viewModelScope.launch {
            _uiState.value = LoginUIState.Loading

            when (val result = repository.generatePasskeyAuthenticationOptions(email)) {
                is ApiResult.Error -> {
                    _uiState.value = LoginUIState.Error(result.message)
                }
                is ApiResult.Success -> {
                    val options = result.data

                    val allowCredentialIds = options.allowCredentials?.joinToString(
                        ",", "[", "]") {
                        "\"" + it.id.toBase64Url() + "\""
                    } ?: "[]"

                    try {
                        val credential = myWebAuthnBridge.startAuthentication(
                            challenge = options.challenge,
                            rpId = options.rpId,
                            timeout = options.timeout ?: 60000,
                            userVerification = options.userVerification,
                            allowCredentialIds = allowCredentialIds
                        ).await<PublicKeyCredential>()

                        val authenticationResponse = try {
                            credential.toAuthenticationResponse()
                        } catch (e: Exception) {
                            throw e
                        }

                        val verificationResponse: ApiResult<FirebaseAuthResponse> =
                            repository.verifyPasskeyAuthenticationWithToken(
                                authenticationResponse, email)
                        if (verificationResponse is ApiResult.Success) {
                            signInWithCustomToken(verificationResponse.data.token, email)
                        } else {
                            val msg = (verificationResponse as? ApiResult.Error)?.message ?: "Passkey authentication failed"
                            _uiState.value = LoginUIState.Error(msg)
                        }
                    } catch (e: Exception) {
                        _uiState.value = LoginUIState.Error(
                            "Error during authentication: ${e.message}")
                    }
                }
            }
        }
    }

    fun registerWithEmailPassword(email: String, password: String) {
        if (email.isBlank() || password.isBlank()) return
        viewModelScope.launch {
            _uiState.value = LoginUIState.Loading
            val result = repository.registerWithEmailPassword(EmailPasswordRequest(email, password))
            when (result) {
                is ApiResult.Success -> {
                    signInWithCustomToken(result.data.token, email)
                }
                is ApiResult.Error -> {
                    _uiState.value = LoginUIState.Error(result.message)
                }
            }
        }
    }

    fun signInWithEmailPassword(email: String, password: String) {
        if (email.isBlank() || password.isBlank()) return
        viewModelScope.launch {
            _uiState.value = LoginUIState.Loading
            val result = repository.signInWithEmailPassword(EmailPasswordRequest(email, password))
            when (result) {
                is ApiResult.Success -> {
                    signInWithCustomToken(result.data.token, email)
                    // M3: guard — only promote when sign-in fully succeeded
                    // M1: skip when user has already dismissed the dialog
                    if (_uiState.value is LoginUIState.Authenticated) {
                        val profile = _profileData.value
                        if (!hasPasskeyPromoDismissed() &&
                            profile != null &&
                            profile.passkeyCount == 0 &&
                            !profile.hasPasskey
                        ) {
                            _showPasskeyPromotion.value = true
                        }
                    }
                }
                is ApiResult.Error -> {
                    _uiState.value = LoginUIState.Error(result.message)
                }
            }
        }
    }

    fun linkPasswordToAccount(password: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val email = _email.value
            if (email.isBlank() || password.isBlank()) {
                onResult(false)
                return@launch
            }
            val success = repository.linkPasswordToAccount(EmailPasswordRequest(email, password))
            if (success) {
                fetchProfile(email)
            }
            onResult(success)
        }
    }

    fun changePassword(
        currentPassword: String?,
        newPassword: String,
        onResult: (Boolean, String?) -> Unit
    ) {
        viewModelScope.launch {
            val email = _email.value
            if (email.isBlank()) {
                onResult(false, "Unable to identify your account email.")
                return@launch
            }
            if (currentPassword.isNullOrBlank()) {
                onResult(false, "Current password is required.")
                return@launch
            }
            if (newPassword.length < 6) {
                onResult(false, "New password must be at least 6 characters.")
                return@launch
            }
            when (val result = repository.changePassword(
                ChangePasswordRequest(
                    email = email,
                    oldPassword = currentPassword,
                    newPassword = newPassword,
                )
            )) {
                is ApiResult.Success -> onResult(true, null)
                is ApiResult.Error -> onResult(false, result.message)
            }
        }
    }

    fun sendPasswordResetEmail(email: String, onResult: (Boolean) -> Unit) {
        if (email.isBlank()) {
            onResult(false)
            return
        }
        viewModelScope.launch {
            val success = repository.sendPasswordResetEmail(email)
            onResult(success)
        }
    }

    @Suppress("UNCHECKED_CAST_TO_EXTERNAL_INTERFACE")
    private fun JsAny.toRegistrationResponse(): RegistrationResponse {
        val credential = this as? PublicKeyCredential ?: run {
            throw IllegalStateException(
                "Expected PublicKeyCredential but was ${this::class.simpleName}")
        }

        val response = credential.response

        return RegistrationResponse(
            id = credential.id,
            rawId = credential.rawId.toBase64Url(),
            type = "public-key",
            response = RegistrationResponse.ResponseData(
                clientDataJSON = response.clientDataJSON.toBase64Url(),
                attestationObject = response.attestationObject?.toBase64Url() ?: ""
            )
        )
    }

    private fun JsAny.toAuthenticationResponse(): AuthenticationResponse {
        val credential = this.unsafeCast<PublicKeyCredential>()

        val response = credential.response
        if (response.authenticatorData == null || response.signature == null) {
            throw IllegalStateException("AuthenticatorResponse is null")
        }

        val authenticationResponse=
            try {
                AuthenticationResponse(
                    id = credential.id,
                    rawId = credential.rawId.toBase64Url(),
                    type = "public-key",
                    response = AuthenticationResponse.ResponseData(
                        clientDataJSON = response.clientDataJSON.toBase64Url(),
                        authenticatorData = response.authenticatorData?.toBase64Url() ?: "",
                        signature = response.signature?.toBase64Url() ?: "",
                        userHandle = response.userHandle?.toBase64Url(),
                    ),
                )
            } catch (e: Exception) {
                throw e
            }

        return authenticationResponse
    }

    fun resetToIdle() {
        _uiState.value = LoginUIState.Idle
    }

    fun checkIsNewUser(isNewUser: Boolean) {
        _isNewUser.value = isNewUser
    }

    private var isLoggingOut = false

    suspend fun logout() {
        if (isLoggingOut) return
        isLoggingOut = true
        try {
            try {
                val currentEmail = email.value
                val currentToken = fcmToken.value
                if (!currentEmail.isNullOrBlank() && !currentToken.isNullOrBlank()) {
                    unRegisterFcmInstanceId(
                        fcmToken = currentToken,
                        email = currentEmail
                    )
                }
            } catch (_: Exception) {
            }

            try {
                firebaseSignOut()
            } catch (_: Exception) {
            }

            clearSessionState()
        } finally {
            isLoggingOut = false
        }
    }

    fun setEmail(email: String) {
        _email.value = email
    }

    fun hasUserRsvped(eventId: Long?): Boolean {
        val currentProfile = _profileData.value ?: return false
        if (eventId == null) return false
        return currentProfile.eventRsvps?.containsKey(eventId) ?: false
    }

    fun getRsvpForEvent(eventId: Long?): RSVPRequest? {
        if (eventId == null) return null
        return _profileData.value?.eventRsvps?.get(eventId)
    }

    fun saveRsvpInProfile(
        rsvp: RSVPRequest,
        onResult: (Boolean) -> Unit
    ) {
        val oldProfile = _profileData.value ?: run {
            onResult(false)
            return
        }
        val newMap = (oldProfile.eventRsvps ?: emptyMap()).toMutableMap().apply {
            put(rsvp.eventId, rsvp)
        }
        val updatedProfile = oldProfile.copy(eventRsvps = newMap)
        _profileData.value = updatedProfile
        try {
            saveProfile(updatedProfile) { success ->
                if (!success) {
                    _profileData.value = oldProfile
                }
                onResult(success)
            }
        } catch (_: Exception) {
            _profileData.value = oldProfile
            onResult(false)
        }
    }

    fun removeRsvpFromProfile(
        eventId: Long,
        onResult: (Boolean) -> Unit
    ) {
        val oldProfile = _profileData.value ?: run {
            onResult(false)
            return
        }
        val newMap = (oldProfile.eventRsvps ?: emptyMap()).toMutableMap().apply {
            remove(eventId)
        }
        val updatedProfile = oldProfile.copy(eventRsvps = newMap)
        _profileData.value = updatedProfile
        try {
            saveProfile(updatedProfile) { success ->
                if (!success) {
                    _profileData.value = oldProfile
                }
                onResult(success)
            }
        } catch (_: Exception) {
            _profileData.value = oldProfile
            onResult(false)
        }
    }

    fun requestNotificationPermissionAndGetToken() {
        viewModelScope.launch {
            try {
                val permissionResultJsAny: JsAny? =
                    FirebaseBridge.requestNotificationPermission().await<JsString?>()
                val permissionResult = permissionResultJsAny?.unsafeCast<JsAny>()

                if (permissionResult.toString() == "granted") {
                    getAndRegisterFcmToken()
                } else {
                }
            } catch (e: Exception) {
            }
        }
    }

    /**
     * Registers the browser's FCM token with Firestore ONLY if notification
     * permission is already granted (never triggers a browser permission prompt).
     */
    private fun registerFcmTokenIfPermitted(emailAddr: String) {
        if (emailAddr.isBlank()) return
        if (!isNotificationPermissionGranted()) return
        if (lastRegisteredFcmEmail == emailAddr && !_fcmToken.value.isNullOrBlank()) {
            return
        }
        getAndRegisterFcmToken(emailAddr)
    }

    private fun getAndRegisterFcmToken(emailOverride: String? = null) {
        viewModelScope.launch {
            try {
                val tokenJsAny: JsAny? = FirebaseBridge.getFcmToken().await<JsAny?>()
                val token = tokenJsAny?.unsafeCast<JsAny>()
                val tokenStr = token?.toString()
                if (token != null && !tokenStr.isNullOrBlank() && tokenStr != "null") {
                    _fcmToken.value = tokenStr
                    val currentEmail = emailOverride?.takeIf { it.isNotBlank() } ?: email.value
                    if (currentEmail.isNotBlank()) {
                        lastRegisteredFcmEmail = currentEmail
                        registerFcmInstanceId(tokenStr, currentEmail)
                    }
                }
            } catch (e: Exception) {
                println("[AuthVM] FCM token registration failed: ${e.message}")
            }
        }
    }

    private fun registerFcmInstanceId(token: String, emailAddr: String) {
        viewModelScope.launch {
            val requestBody = FcmInstanceRegistrationRequest(
                instanceId = token,
                email = emailAddr,
                platform = "web",
                appVersion = BuildConfig.VERSION,
                deviceModel = try { FirebaseBridge.getBrowserName() } catch (_: Exception) { null },
                osVersion = try { FirebaseBridge.getOsName() } catch (_: Exception) { null },
            )
            val request= repository.registerFcmInstanceId(requestBody)
            if (!request) {
                println("[AuthVM] registerFcmInstanceId returned false")
            }
        }
    }

    private suspend fun unRegisterFcmInstanceId(fcmToken: String, email: String) {
        if (fcmToken.isBlank() || email.isBlank()) return
        val requestBody = FcmInstanceRegistrationRequest(
            instanceId = fcmToken,
            email = email
        )
        val request = repository.unRegisterFcmInstanceId(requestBody)
        if (!request) {
            println("[AuthVM] unRegisterFcmInstanceId returned false")
        }
    }

    private suspend fun firebaseSignOut(): JsAny? = suspendCancellableCoroutine { continuation ->
        FirebaseBridge.signOut().then(
            onFulfilled = { result: JsAny? ->
                continuation.resumeWith(Result.success(result))
                null
            },
            onRejected = { error ->
                val exception = Exception("Firebase sign out failed: $error")
                continuation.resumeWithException(exception)
                null
            }
        ).catch { error ->
            val exception = Exception("Error processing Firebase sign out Promise: $error")
            continuation.resumeWithException(exception)
            null
        }

        continuation.invokeOnCancellation {
        }
    }

    fun sendVerificationEmail(email: String, onResult: (Boolean) -> Unit) {
        if (email.isBlank()) {
            onResult(false)
            return
        }
        viewModelScope.launch {
            try {
                FirebaseBridge.sendEmailVerification().await<JsAny?>()
                onResult(true)
            } catch (e: Exception) {
                onResult(false)
            }
        }
    }

    fun refreshVerificationStatus(email: String, onResult: (Boolean) -> Unit) {
        if (email.isBlank()) {
            onResult(false)
            return
        }
        viewModelScope.launch {
            try {
                val profile = repository.fetchProfileFromServer(email)
                _profileData.value = profile
                val verified = profile?.isVerified == true
                onResult(verified)
            } catch (e: Exception) {
                onResult(false)
            }
        }
    }

    fun fetchBlockedUsers() {
        viewModelScope.launch {
            try {
                val blockedIds = repository.getBlockedUsers()
                if (blockedIds.isEmpty()) {
                    _blockedUsers.value = emptyList()
                    return@launch
                }
                // Resolve IDs to display names via Stream; fall back to raw IDs
                // whenever Stream is not yet connected or an ID cannot be resolved.
                try {
                    val csv = blockedIds.joinToString(",")
                    val streamUsers = StreamBridge.queryUsersByIds(csv)
                        .await<JsArray<JsStreamUser>>()
                    val resolvedById = (0 until streamUsers.length).mapNotNull { i ->
                        streamUsers[i]?.let { u ->
                            u.id to BlockedUserInfo(
                                id = u.id,
                                name = u.name.ifBlank { u.id },
                                image = u.image
                            )
                        }
                    }.toMap()
                    _blockedUsers.value = blockedIds.map { id ->
                        resolvedById[id] ?: BlockedUserInfo(id = id, name = id, image = "")
                    }
                } catch (_: Exception) {
                    // Stream not connected — fall back to raw IDs
                    _blockedUsers.value = blockedIds.map {
                        BlockedUserInfo(id = it, name = it, image = "")
                    }
                }
            } catch (_: Exception) { }
        }
    }

    fun unblockUser(targetId: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            _isUnblocking.value = true
            try {
                val success = repository.unblockUser(targetId)
                if (success) {
                    _blockedUsers.update { list -> list.filter { it.id != targetId } }
                }
                onResult(success)
            } catch (_: Exception) {
                onResult(false)
            } finally {
                _isUnblocking.value = false
            }
        }
    }

    private fun JsAny.toFirebaseUser(): FirebaseUser = this.unsafeCast<FirebaseUser>()

    override fun onCleared() {
        super.onCleared()
        // Note: we intentionally do NOT sign out here.
        // Firebase auth session should persist across ViewModel GC;
        // only an explicit call to logout() should end the session.
    }

    /**
     * Resets all user-specific state to defaults.
     * Called on explicit logout and when Firebase Auth
     * detects the user signed out externally.
     */
    private fun clearSessionState() {
        _uiState.value = LoginUIState.Idle
        _email.value = ""
        _profileData.value = null
        _blockedUsers.value = emptyList()
        _fcmToken.value = null
        lastRegisteredFcmEmail = null
        _passkeys.value = emptyList()
        _passkeyError.value = null
        _showPasskeyPromotion.value = false
        _isLoadingPasskeys.value = false
    }

    fun deleteAccount(
        confirmPhrase: String,
        onComplete: (Boolean) -> Unit
    ) {
        viewModelScope.launch {
            val success = repository.deleteAccount(confirmPhrase)
            // Caller triggers onLogout() once on success to sign out, disconnect Stream,
            // and clear all ViewModel caches without invoking logout twice.
            onComplete(success)
        }
    }

    fun updateNotificationPreference(key: String, value: Boolean) {
        val oldProfile = _profileData.value ?: return
        val currentPrefs = oldProfile.notificationPreferences ?: net.winedownwednesday.web.data.models.NotificationPreferences()
        
        val newPrefs = when (key) {
            "eventReminders" -> currentPrefs.copy(eventReminders = value)
            "chatMessages" -> currentPrefs.copy(chatMessages = value)
            "communityUpdates" -> currentPrefs.copy(communityUpdates = value)
            "rsvpConfirmations" -> currentPrefs.copy(rsvpConfirmations = value)
            "marketing" -> currentPrefs.copy(marketing = value)
            else -> currentPrefs
        }
        
        val updatedProfile = oldProfile.copy(notificationPreferences = newPrefs)
        _profileData.value = updatedProfile
        
        saveProfile(updatedProfile) { success ->
            if (!success) {
                // Revert on failure
                _profileData.value = oldProfile
            }
        }
    }

    // ─── Passkey Management ─────────────────────────────────────────────

    private val _passkeys =
        MutableStateFlow<List<PasskeyInfo>>(emptyList())
    val passkeys: StateFlow<List<PasskeyInfo>> =
        _passkeys.asStateFlow()

    private val _isLoadingPasskeys =
        MutableStateFlow(false)
    val isLoadingPasskeys: StateFlow<Boolean> =
        _isLoadingPasskeys.asStateFlow()

    // Q2: surface passkey management errors to the UI
    private val _passkeyError = MutableStateFlow<String?>(null)
    val passkeyError: StateFlow<String?> = _passkeyError.asStateFlow()

    /** Clears any outstanding passkey operation error. */
    fun clearPasskeyError() { _passkeyError.value = null }

    fun fetchPasskeys() {
        // Q3: deduplicate — skip if a fetch is already in flight
        if (_isLoadingPasskeys.value) return
        viewModelScope.launch {
            _isLoadingPasskeys.value = true
            _passkeyError.value = null
            when (val result = repository.getPasskeys()) {
                is ApiResult.Success -> {
                    _passkeys.value = result.data.passkeys
                }
                is ApiResult.Error -> {
                    // Q2: surface instead of silently dropping
                    _passkeyError.value = result.message
                }
            }
            _isLoadingPasskeys.value = false
        }
    }

    fun deletePasskey(
        credentialId: String,
        onResult: (Boolean) -> Unit
    ) {
        viewModelScope.launch {
            when (val result =
                repository.deletePasskey(credentialId)) {
                is ApiResult.Success -> {
                    _passkeys.update { list ->
                        list.filter { it.id != credentialId }
                    }
                    // Use the authoritative server-returned count
                    // instead of computing locally (handles stale
                    // profile edge case).
                    val serverCount = result.data.passkeyCount
                    _profileData.update { profile ->
                        profile?.copy(
                            passkeyCount = serverCount,
                            hasPasskey = serverCount > 0,
                        )
                    }
                    // Full server refresh in the background
                    _email.value.let { fetchProfile(it) }
                    onResult(true)
                }
                is ApiResult.Error -> {
                    // H1: don't clobber the global login state
                    // machine for a management-layer failure
                    _passkeyError.value = result.message
                    onResult(false)
                }
            }
        }
    }

    fun renamePasskey(
        credentialId: String,
        newLabel: String,
        onResult: (Boolean) -> Unit
    ) {
        viewModelScope.launch {
            when (val result = repository.renamePasskey(
                credentialId, newLabel)) {
                is ApiResult.Success -> {
                    _passkeys.update { list ->
                        list.map { pk ->
                            if (pk.id == credentialId)
                                pk.copy(label = newLabel)
                            else pk
                        }
                    }
                    onResult(true)
                }
                is ApiResult.Error -> {
                    // H1: don't clobber the global login state
                    // machine for a management-layer failure
                    _passkeyError.value = result.message
                    onResult(false)
                }
            }
        }
    }

    /**
     * Register an additional passkey (from Settings or post-login dialog).
     * Does NOT update the global _uiState to Loading so the user remains logged in.
     * After success, refreshes the profile and passkey list, and notifies the caller.
     */
    fun addAdditionalPasskey(
        onResult: (Boolean, String?) -> Unit = { _, _ -> }
    ) {
        val userEmail = _email.value
        if (userEmail.isBlank()) {
            onResult(false, "Email is required")
            return
        }
        viewModelScope.launch {
            _isLoadingPasskeys.value = true
            when (val result = repository.generatePasskeyRegistrationOptions(userEmail)) {
                is ApiResult.Error -> {
                    // Q2: surface via passkeyError
                    _passkeyError.value = result.message
                    onResult(false, result.message)
                    _isLoadingPasskeys.value = false
                }
                is ApiResult.Success -> {
                    val options = result.data
                    try {
                        val credential = myWebAuthnBridge.startRegistration(
                            challenge = options.challenge,
                            rpId = options.rp.id,
                            rpName = options.rp.name,
                            userId = options.user.id,
                            userName = options.user.name,
                            userDisplayName = options.user.displayName,
                            timeout = options.timeout ?: 60000,
                            attestationType = options.attestation,
                            authenticatorAttachment =
                            options.authenticatorSelection.authenticatorAttachment,
                            residentKey = options.authenticatorSelection.residentKey,
                            requireResidentKey = options.authenticatorSelection.requireResidentKey,
                            userVerification = options.authenticatorSelection.userVerification
                        ).await<PublicKeyCredential>()

                        val registrationResponse = credential.toRegistrationResponse()

                        val verificationResponse =
                            repository.verifyPasskeyRegistrationWithToken(
                                registrationResponse,
                                userEmail
                            )
                        when (verificationResponse) {
                            is ApiResult.Success -> {
                                // Refresh profile — the LaunchedEffect
                                // in SecuritySection auto-fetches passkeys
                                // when passkeyCount changes.
                                fetchProfile(userEmail)
                                onResult(true, null)
                            }
                            is ApiResult.Error -> {
                                _passkeyError.value =
                                    verificationResponse.message
                                onResult(false, verificationResponse.message)
                            }
                        }
                    } catch (e: Exception) {
                        val msg = e.message ?: "Unknown registration error"
                        _passkeyError.value = msg  // Q2: surface error
                        onResult(false, msg)
                    } finally {
                        _isLoadingPasskeys.value = false
                    }
                }
            }
        }
    }

    // ─── Passkey promo localStorage helpers ─────────────────────────────

    /**
     * Returns true if the user has previously tapped "Not now" on the
     * passkey promotion dialog (persisted in localStorage).
     */
    private fun hasPasskeyPromoDismissed(): Boolean =
        try {
            localStorage.getItem(PASSKEY_PROMO_DISMISSED_KEY) == "true"
        } catch (_: Exception) { false }

    /**
     * Persists the dismissal choice to localStorage so the dialog
     * does not appear again on future sign-ins.
     */
    private fun markPasskeyPromoDismissed() {
        try {
            localStorage.setItem(
                PASSKEY_PROMO_DISMISSED_KEY, "true"
            )
        } catch (_: Exception) { /* non-critical; ignore */ }
    }

    companion object {
        private const val PASSKEY_PROMO_DISMISSED_KEY =
            "wdw_passkey_promo_dismissed"
    }

}

sealed class LoginUIState {
    data object Idle : LoginUIState()
    data object Loading : LoginUIState()
    data object Authenticated : LoginUIState()
    data class Error(val message: String) : LoginUIState()
}