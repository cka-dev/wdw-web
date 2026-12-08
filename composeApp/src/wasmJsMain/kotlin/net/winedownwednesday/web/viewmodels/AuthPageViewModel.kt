package net.winedownwednesday.web.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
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
import net.winedownwednesday.web.data.cache.LocalCacheStore
import net.winedownwednesday.web.data.models.PasskeyInfo
import net.winedownwednesday.web.data.network.ApiResult
import net.winedownwednesday.web.data.network.NetworkMonitor
import net.winedownwednesday.web.data.network.ProfileFetchResult
import net.winedownwednesday.web.data.repositories.AppRepository
import net.winedownwednesday.web.awaitWebAuthnBridgeReady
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
    private var inFlightFcmEmail: String? = null
    private var inFlightProfileEmail: String? = null
    private var sessionEpoch: Long = 0L
    private var profileFetchSeq: Long = 0L
    private var profileFetchJob: Job? = null
    private var initAuthJob: Job? = null
    private var blockedResolveJob: Job? = null
    private var authObserverRegistered: Boolean = false

    private data class PendingRsvpRollback(
        val snapshot: UserProfileData,
        val eventId: Long,
        val previousRsvp: RSVPRequest?,
    )
    private val pendingRsvpRollbacks = mutableListOf<PendingRsvpRollback>()

    private val _isFetchingProfile = MutableStateFlow(false)
    val isFetchingProfile: StateFlow<Boolean> = _isFetchingProfile.asStateFlow()

    /** True when the last profile fetch failed due to offline/network error (not 200 null). */
    private val _profileFetchFailed = MutableStateFlow(false)
    val profileFetchFailed: StateFlow<Boolean> = _profileFetchFailed.asStateFlow()

    private val _isSavingProfile = MutableStateFlow(false)
    val isSavingProfile: StateFlow<Boolean> = _isSavingProfile.asStateFlow()

    private val _blockedUsers = MutableStateFlow<List<BlockedUserInfo>>(emptyList())
    val blockedUsers: StateFlow<List<BlockedUserInfo>> = _blockedUsers.asStateFlow()

    private val _isUnblocking = MutableStateFlow(false)
    val isUnblocking: StateFlow<Boolean> = _isUnblocking.asStateFlow()

    private val _isLoadingBlockedUsers = MutableStateFlow(false)
    val isLoadingBlockedUsers: StateFlow<Boolean> = _isLoadingBlockedUsers.asStateFlow()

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
        maybeInitFirebaseAuthOnBoot()

        NetworkMonitor.onReconnect {
            if (!authObserverRegistered) {
                maybeInitFirebaseAuthOnBoot()
            } else if (_uiState.value is LoginUIState.Authenticated) {
                val currentEmail = _email.value
                if (currentEmail.isNotBlank() &&
                    (_profileFetchFailed.value || _profileData.value == null)
                ) {
                    fetchProfile(userEmail = currentEmail, force = true)
                }
            }
        }

        // Keep Settings blocked-users UI synced with repository state (e.g. blocks/unblocks in Chat)
        viewModelScope.launch {
            repository.blockedUsers.collect { blockedIds ->
                val epoch = sessionEpoch
                if (blockedIds == null) {
                    blockedResolveJob?.cancel()
                    _blockedUsers.value = emptyList()
                } else {
                    resolveBlockedUsers(blockedIds, epoch)
                }
            }
        }
    }

    private fun maybeInitFirebaseAuthOnBoot() {
        if (authObserverRegistered) return
        if (initAuthJob?.isActive == true) return
        initAuthJob = viewModelScope.launch {
            val shouldCheckAuth = try {
                FirebaseBridge.hasPersistedSession().await<JsBoolean>().toBoolean()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                true
            }
            if (shouldCheckAuth) {
                initAuthJob = null
                ensureFirebaseAuthInitialized()
            } else {
                // Brand-new anonymous visitor: avoid downloading Firebase Auth SDK (64 KiB)
                // until user actually opens login/sign-up, while still clearing any orphaned caches.
                sessionEpoch++
                repository.clearUserSessionCaches()
                LocalCacheStore.clearAllUserCaches()
                _isAuthReady.value = true
            }
        }
    }

    private fun ensureFirebaseAuthInitialized() {
        if (authObserverRegistered) return
        if (initAuthJob?.isActive == true) return
        initAuthJob = viewModelScope.launch {
            var bridgeReady = false
            try {
                FirebaseBridge.waitUntilInitialized().await<JsAny?>()
                bridgeReady = true
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _isAuthReady.value = true
            }

            if (!bridgeReady) return@launch

            try {
                if (!authObserverRegistered) {
                    authObserverRegistered = true
                    // Firebase Auth invokes observeAuthState immediately with the
                    // persisted user (or null), so we avoid a duplicate getCurrentUser fetch.
                    observeAuthState()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                authObserverRegistered = false
                _isAuthReady.value = true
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
                        val prevEmail = _email.value
                        val isAccountSwitch = prevEmail.isNotBlank() &&
                            !prevEmail.equals(userEmail, ignoreCase = true)
                        if (isAccountSwitch) {
                            clearSessionState()
                        }
                        setEmail(userEmail)
                        if (_profileData.value == null &&
                            !inFlightProfileEmail.equals(userEmail, ignoreCase = true)
                        ) {
                            // Sets _isFetchingProfile = true synchronously before Authenticated
                            // is emitted so AppNavigation never flashes isNewUser = true.
                            fetchProfile(userEmail = userEmail)
                        }
                        registerFcmTokenIfPermitted(userEmail)
                        _uiState.value = LoginUIState.Authenticated
                    }
                } else {
                    if (_uiState.value is LoginUIState.Authenticated ||
                        _profileData.value != null ||
                        _email.value.isNotBlank()
                    ) {
                        clearSessionState()
                    } else {
                        // Even on cold boot from Idle (e.g. session revoked while tab closed),
                        // wipe any lingering user_profile:* / chat_* PII from IndexedDB.
                        sessionEpoch++
                        repository.clearUserSessionCaches()
                        LocalCacheStore.clearAllUserCaches()
                    }
                }
                _isAuthReady.value = true
            }
        }
    }

    fun fetchProfile(userEmail: String, force: Boolean = false) {
        if (userEmail.isBlank()) return
        if (!force &&
            _isFetchingProfile.value &&
            inFlightProfileEmail.equals(userEmail, ignoreCase = true)
        ) {
            return
        }
        profileFetchJob?.cancel()
        val epoch = sessionEpoch
        val fetchSeq = ++profileFetchSeq
        inFlightProfileEmail = userEmail
        // Set synchronously BEFORE launching so observers never see
        // (Authenticated && !isFetchingProfile && profile == null).
        _isFetchingProfile.value = true
        profileFetchJob = viewModelScope.launch {
            try {
                // Hydrate cached profile immediately for instant/offline UX
                if (_profileData.value == null) {
                    val cached = LocalCacheStore.loadUserProfile(userEmail)
                    if (epoch != sessionEpoch) return@launch
                    if (cached != null && _profileData.value == null) {
                        _profileData.value = cached.data
                    }
                }
                if (!NetworkMonitor.isOnline.value) {
                    if (epoch == sessionEpoch) {
                        _profileFetchFailed.value = (_profileData.value == null)
                    }
                    return@launch
                }
                when (val result = repository.fetchProfileResult(userEmail)) {
                    is ProfileFetchResult.Found -> {
                        if (epoch != sessionEpoch) return@launch
                        _profileData.value = result.profile
                        _profileFetchFailed.value = false
                        LocalCacheStore.saveUserProfile(userEmail, result.profile)
                    }
                    is ProfileFetchResult.NotFound -> {
                        if (epoch != sessionEpoch) return@launch
                        _profileData.value = null
                        _profileFetchFailed.value = false
                    }
                    is ProfileFetchResult.NetworkError -> {
                        if (epoch != sessionEpoch) return@launch
                        _profileFetchFailed.value = (_profileData.value == null)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (epoch == sessionEpoch) {
                    _profileFetchFailed.value = (_profileData.value == null)
                }
            } finally {
                if (epoch == sessionEpoch && fetchSeq == profileFetchSeq) {
                    inFlightProfileEmail = null
                    _isFetchingProfile.value = false
                }
            }
        }
    }

    fun saveProfile(userProfileData: UserProfileData, onResult: (Boolean) -> Unit) {
        val epoch = sessionEpoch
        viewModelScope.launch {
            val previousProfile = _profileData.value
            val imageChanged = userProfileData.profileImageBitmap != null ||
                userProfileData.removeProfileImage == true
            val optimisticLocal = userProfileData.copy(
                profileImageBitmap = null,
                removeProfileImage = null,
                profileImageUrl = if (userProfileData.removeProfileImage == true) {
                    null
                } else {
                    userProfileData.profileImageUrl
                },
            )
            if (!imageChanged) {
                _profileData.value = optimisticLocal
            }
            _isSavingProfile.value = true
            try {
                val success = repository.saveProfileToServer(userProfileData)
                if (epoch != sessionEpoch) {
                    onResult(false)
                    return@launch
                }
                if (success) {
                    _profileData.value = optimisticLocal
                    _profileFetchFailed.value = false
                    val targetEmail = userProfileData.email
                        ?.takeIf { it.isNotBlank() }
                        ?: _email.value
                    if (targetEmail.isNotBlank()) {
                        LocalCacheStore.saveUserProfile(targetEmail, optimisticLocal)
                    }
                    if (imageChanged && targetEmail.isNotBlank()) {
                        when (val refreshed = repository.fetchProfileResult(targetEmail)) {
                            is ProfileFetchResult.Found -> {
                                if (epoch == sessionEpoch) {
                                    val cleanRefreshed = refreshed.profile.copy(
                                        profileImageBitmap = null,
                                        removeProfileImage = null,
                                    )
                                    _profileData.value = cleanRefreshed
                                    LocalCacheStore.saveUserProfile(targetEmail, cleanRefreshed)
                                }
                            }
                            else -> Unit
                        }
                    }
                } else if (!imageChanged) {
                    _profileData.value = previousProfile
                }
                onResult(success)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (epoch == sessionEpoch && !imageChanged) {
                    _profileData.value = previousProfile
                }
                onResult(false)
            } finally {
                if (epoch == sessionEpoch) {
                    _isSavingProfile.value = false
                }
            }
        }
    }

    suspend fun signInWithCustomToken(token: String, email: String) {
        if (email.isBlank()) return
        // Clear any prior user's profile/blocked/IndexedDB caches before signing in
        clearSessionState()
        _uiState.value = LoginUIState.Loading
        val epoch = sessionEpoch
        val fetchSeq = ++profileFetchSeq
        inFlightProfileEmail = email
        _isFetchingProfile.value = true
        try {
            // Recover gracefully if initial boot happened offline before Firebase Auth loaded
            FirebaseBridge.waitUntilInitialized().await<JsAny?>()
            if (!authObserverRegistered) {
                authObserverRegistered = true
                observeAuthState()
            }
            if (epoch != sessionEpoch) return

            FirebaseBridge.signInWithCustomToken(token).await<JsAny?>()
            if (epoch != sessionEpoch) return

            when (val res = repository.fetchProfileResult(email)) {
                is ProfileFetchResult.Found -> {
                    if (epoch != sessionEpoch) return
                    _profileData.value = res.profile
                    _profileFetchFailed.value = false
                    LocalCacheStore.saveUserProfile(email, res.profile)
                }
                is ProfileFetchResult.NotFound -> {
                    if (epoch != sessionEpoch) return
                    _profileData.value = null
                    _profileFetchFailed.value = false
                }
                is ProfileFetchResult.NetworkError -> {
                    if (epoch != sessionEpoch) return
                    val cached = LocalCacheStore.loadUserProfile(email)
                    if (epoch != sessionEpoch) return
                    if (cached != null) _profileData.value = cached.data
                    _profileFetchFailed.value = (_profileData.value == null)
                }
            }
            if (epoch != sessionEpoch) return
            setEmail(email)
            registerFcmTokenIfPermitted(email)
            _uiState.value = LoginUIState.Authenticated
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (epoch == sessionEpoch) {
                _uiState.value = LoginUIState.Error("Sign in failed: ${e.message}")
            }
        } finally {
            if (epoch == sessionEpoch && fetchSeq == profileFetchSeq) {
                inFlightProfileEmail = null
                _isFetchingProfile.value = false
            }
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
                        if (!awaitWebAuthnBridgeReady()) {
                            throw IllegalStateException("Passkey bridge failed to load")
                        }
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

                    try {
                        if (!awaitWebAuthnBridgeReady()) {
                            throw IllegalStateException("Passkey bridge failed to load")
                        }
                        val allowCredentialIds = options.allowCredentials?.joinToString(
                            ",", "[", "]") {
                            "\"" + it.id.toBase64Url() + "\""
                        } ?: "[]"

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

    /**
     * Optimistically records an RSVP in memory only (persisting to [LocalCacheStore]
     * only after server confirmation in [saveRsvpInProfile]). Returns the previous
     * profile snapshot token for targeted per-eventId rollback if the server rejects.
     */
    fun applyOptimisticRsvp(rsvp: RSVPRequest): UserProfileData? {
        val prev = _profileData.value ?: return null
        pendingRsvpRollbacks.add(
            PendingRsvpRollback(
                snapshot = prev,
                eventId = rsvp.eventId,
                previousRsvp = prev.eventRsvps?.get(rsvp.eventId),
            )
        )
        val newMap = (prev.eventRsvps ?: emptyMap()).toMutableMap().apply {
            put(rsvp.eventId, rsvp)
        }
        _profileData.value = prev.copy(eventRsvps = newMap)
        return prev
    }

    /**
     * Optimistically removes an RSVP in memory only (persisting to [LocalCacheStore]
     * only after server confirmation in [removeRsvpFromProfile]). Returns the previous
     * profile snapshot token for targeted per-eventId rollback if the server rejects.
     */
    fun applyOptimisticCancelRsvp(eventId: Long): UserProfileData? {
        val prev = _profileData.value ?: return null
        pendingRsvpRollbacks.add(
            PendingRsvpRollback(
                snapshot = prev,
                eventId = eventId,
                previousRsvp = prev.eventRsvps?.get(eventId),
            )
        )
        val newMap = (prev.eventRsvps ?: emptyMap()).toMutableMap().apply {
            remove(eventId)
        }
        _profileData.value = prev.copy(eventRsvps = newMap)
        return prev
    }

    fun restoreProfileSnapshot(snapshot: UserProfileData?) {
        if (snapshot == null) return
        val pendingIdx = pendingRsvpRollbacks.indexOfLast {
            it.snapshot === snapshot || it.snapshot == snapshot
        }
        if (pendingIdx >= 0) {
            val entry = pendingRsvpRollbacks.removeAt(pendingIdx)
            _profileData.value = applyTargetedRsvpRollback(
                current = _profileData.value ?: snapshot,
                eventId = entry.eventId,
                previousRsvp = entry.previousRsvp,
            )
        } else {
            _profileData.value = snapshot
        }
    }

    fun saveRsvpInProfile(
        rsvp: RSVPRequest,
        onResult: (Boolean) -> Unit
    ) {
        val oldProfile = _profileData.value ?: run {
            onResult(false)
            return
        }
        val pendingIdx = pendingRsvpRollbacks.indexOfLast { it.eventId == rsvp.eventId }
        val previousRsvp = if (pendingIdx >= 0) {
            pendingRsvpRollbacks.removeAt(pendingIdx).previousRsvp
        } else {
            oldProfile.eventRsvps?.get(rsvp.eventId)
        }
        val newMap = (oldProfile.eventRsvps ?: emptyMap()).toMutableMap().apply {
            put(rsvp.eventId, rsvp)
        }
        val updatedProfile = oldProfile.copy(eventRsvps = newMap)
        _profileData.value = updatedProfile
        val epoch = sessionEpoch
        viewModelScope.launch {
            _isSavingProfile.value = true
            try {
                val success = repository.saveProfileToServer(updatedProfile)
                if (epoch != sessionEpoch) {
                    onResult(false)
                    return@launch
                }
                if (success) {
                    val latest = _profileData.value ?: updatedProfile
                    val confirmedMap = (latest.eventRsvps ?: emptyMap()).toMutableMap().apply {
                        put(rsvp.eventId, rsvp)
                    }
                    val confirmed = latest.copy(eventRsvps = confirmedMap)
                    _profileData.value = confirmed
                    val targetEmail = confirmed.email?.takeIf { it.isNotBlank() } ?: _email.value
                    if (targetEmail.isNotBlank()) {
                        LocalCacheStore.saveUserProfile(targetEmail, confirmed)
                    }
                } else {
                    _profileData.value = applyTargetedRsvpRollback(
                        current = _profileData.value,
                        eventId = rsvp.eventId,
                        previousRsvp = previousRsvp,
                    )
                }
                onResult(success)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (epoch == sessionEpoch) {
                    _profileData.value = applyTargetedRsvpRollback(
                        current = _profileData.value,
                        eventId = rsvp.eventId,
                        previousRsvp = previousRsvp,
                    )
                }
                onResult(false)
            } finally {
                if (epoch == sessionEpoch) {
                    _isSavingProfile.value = false
                }
            }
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
        val pendingIdx = pendingRsvpRollbacks.indexOfLast { it.eventId == eventId }
        val previousRsvp = if (pendingIdx >= 0) {
            pendingRsvpRollbacks.removeAt(pendingIdx).previousRsvp
        } else {
            oldProfile.eventRsvps?.get(eventId)
        }
        val newMap = (oldProfile.eventRsvps ?: emptyMap()).toMutableMap().apply {
            remove(eventId)
        }
        val updatedProfile = oldProfile.copy(eventRsvps = newMap)
        _profileData.value = updatedProfile
        val epoch = sessionEpoch
        viewModelScope.launch {
            _isSavingProfile.value = true
            try {
                val success = repository.saveProfileToServer(updatedProfile)
                if (epoch != sessionEpoch) {
                    onResult(false)
                    return@launch
                }
                if (success) {
                    val latest = _profileData.value ?: updatedProfile
                    val confirmedMap = (latest.eventRsvps ?: emptyMap()).toMutableMap().apply {
                        remove(eventId)
                    }
                    val confirmed = latest.copy(eventRsvps = confirmedMap)
                    _profileData.value = confirmed
                    val targetEmail = confirmed.email?.takeIf { it.isNotBlank() } ?: _email.value
                    if (targetEmail.isNotBlank()) {
                        LocalCacheStore.saveUserProfile(targetEmail, confirmed)
                    }
                } else {
                    _profileData.value = applyTargetedRsvpRollback(
                        current = _profileData.value,
                        eventId = eventId,
                        previousRsvp = previousRsvp,
                    )
                }
                onResult(success)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (epoch == sessionEpoch) {
                    _profileData.value = applyTargetedRsvpRollback(
                        current = _profileData.value,
                        eventId = eventId,
                        previousRsvp = previousRsvp,
                    )
                }
                onResult(false)
            } finally {
                if (epoch == sessionEpoch) {
                    _isSavingProfile.value = false
                }
            }
        }
    }

    fun requestNotificationPermissionAndGetToken() {
        viewModelScope.launch {
            try {
                val permissionResultJsAny: JsAny? =
                    FirebaseBridge.requestNotificationPermission().await<JsAny?>()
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
        if (lastRegisteredFcmEmail.equals(emailAddr, ignoreCase = true) &&
            !_fcmToken.value.isNullOrBlank()
        ) {
            return
        }
        if (inFlightFcmEmail.equals(emailAddr, ignoreCase = true)) {
            return
        }
        getAndRegisterFcmToken(emailAddr)
    }

    private fun getAndRegisterFcmToken(emailOverride: String? = null) {
        val targetEmail = emailOverride?.takeIf { it.isNotBlank() } ?: email.value
        if (targetEmail.isNotBlank()) {
            inFlightFcmEmail = targetEmail
        }
        viewModelScope.launch {
            try {
                val tokenJsAny: JsAny? = FirebaseBridge.getFcmToken().await<JsAny?>()
                val token = tokenJsAny?.unsafeCast<JsAny>()
                val tokenStr = token?.toString()
                if (token != null && !tokenStr.isNullOrBlank() && tokenStr != "null") {
                    _fcmToken.value = tokenStr
                    val currentEmail = targetEmail.ifBlank { email.value }
                    if (currentEmail.isNotBlank()) {
                        lastRegisteredFcmEmail = currentEmail
                        registerFcmInstanceId(tokenStr, currentEmail)
                    }
                }
            } catch (e: Exception) {
                println("[AuthVM] FCM token registration failed: ${e.message}")
            } finally {
                if (inFlightFcmEmail.equals(targetEmail, ignoreCase = true)) {
                    inFlightFcmEmail = null
                }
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
        val epoch = sessionEpoch
        viewModelScope.launch {
            try {
                when (val result = repository.fetchProfileResult(email)) {
                    is ProfileFetchResult.Found -> {
                        if (epoch != sessionEpoch) {
                            onResult(false)
                            return@launch
                        }
                        _profileData.value = result.profile
                        _profileFetchFailed.value = false
                        LocalCacheStore.saveUserProfile(email, result.profile)
                        onResult(result.profile.isVerified == true)
                    }
                    is ProfileFetchResult.NotFound -> {
                        if (epoch != sessionEpoch) {
                            onResult(false)
                            return@launch
                        }
                        _profileData.value = null
                        _profileFetchFailed.value = false
                        onResult(false)
                    }
                    is ProfileFetchResult.NetworkError -> {
                        if (epoch == sessionEpoch) {
                            _profileFetchFailed.value = (_profileData.value == null)
                        }
                        onResult(false)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (epoch == sessionEpoch) {
                    _profileFetchFailed.value = (_profileData.value == null)
                }
                onResult(false)
            }
        }
    }

    private fun resolveBlockedUsers(blockedIds: List<String>, epoch: Long) {
        blockedResolveJob?.cancel()
        if (blockedIds.isEmpty()) {
            _blockedUsers.value = emptyList()
            return
        }
        val existingById = _blockedUsers.value.associateBy { it.id }
        _blockedUsers.value = blockedIds.map { id ->
            existingById[id] ?: BlockedUserInfo(id = id, name = id, image = "")
        }
        blockedResolveJob = viewModelScope.launch {
            try {
                val csv = blockedIds.joinToString(",")
                val streamUsers = StreamBridge.queryUsersByIds(csv)
                    .await<JsArray<JsStreamUser>>()
                if (epoch != sessionEpoch) return@launch
                val latestIds = repository.blockedUsers.value
                if (latestIds != null && latestIds != blockedIds) return@launch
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
                    resolvedById[id]
                        ?: existingById[id]
                        ?: BlockedUserInfo(id = id, name = id, image = "")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Stream not connected — retain existing/raw-ID fallback
            }
        }
    }

    fun fetchBlockedUsers() {
        val epoch = sessionEpoch
        viewModelScope.launch {
            _isLoadingBlockedUsers.value = true
            try {
                val blockedIds = repository.getBlockedUsers()
                if (epoch != sessionEpoch) return@launch
                resolveBlockedUsers(blockedIds, epoch)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Keep existing list on transient error
            } finally {
                if (epoch == sessionEpoch) {
                    _isLoadingBlockedUsers.value = false
                }
            }
        }
    }

    fun unblockUser(targetId: String, onResult: (Boolean) -> Unit) {
        val epoch = sessionEpoch
        viewModelScope.launch {
            _isUnblocking.value = true
            try {
                val success = repository.unblockUser(targetId)
                if (success && epoch == sessionEpoch) {
                    _blockedUsers.update { list -> list.filter { it.id != targetId } }
                }
                onResult(success)
            } catch (_: Exception) {
                onResult(false)
            } finally {
                if (epoch == sessionEpoch) {
                    _isUnblocking.value = false
                }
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
     * Resets all user-specific state to defaults and awaits persistent PII cache purge.
     * Called on explicit logout, account switches, and when Firebase Auth
     * detects the user signed out externally.
     */
    private suspend fun clearSessionState() {
        sessionEpoch++
        profileFetchSeq++
        profileFetchJob?.cancel()
        profileFetchJob = null
        blockedResolveJob?.cancel()
        blockedResolveJob = null
        pendingRsvpRollbacks.clear()
        _uiState.value = LoginUIState.Idle
        _email.value = ""
        _profileData.value = null
        _profileFetchFailed.value = false
        _isFetchingProfile.value = false
        _isSavingProfile.value = false
        _blockedUsers.value = emptyList()
        _isLoadingBlockedUsers.value = false
        _isUnblocking.value = false
        _fcmToken.value = null
        lastRegisteredFcmEmail = null
        inFlightFcmEmail = null
        inFlightProfileEmail = null
        repository.clearUserSessionCaches()
        _passkeys.value = emptyList()
        _passkeyError.value = null
        _showPasskeyPromotion.value = false
        _isLoadingPasskeys.value = false
        LocalCacheStore.clearAllUserCaches()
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
        val epoch = sessionEpoch
        viewModelScope.launch {
            _isLoadingPasskeys.value = true
            _passkeyError.value = null
            try {
                val result = repository.getPasskeys()
                if (epoch != sessionEpoch) return@launch
                when (result) {
                    is ApiResult.Success -> {
                        _passkeys.value = result.data.passkeys
                    }
                    is ApiResult.Error -> {
                        // Q2: surface instead of silently dropping
                        _passkeyError.value = result.message
                    }
                }
            } finally {
                if (epoch == sessionEpoch) {
                    _isLoadingPasskeys.value = false
                }
            }
        }
    }

    fun deletePasskey(
        credentialId: String,
        onResult: (Boolean) -> Unit
    ) {
        val epoch = sessionEpoch
        viewModelScope.launch {
            val result = repository.deletePasskey(credentialId)
            if (epoch != sessionEpoch) {
                onResult(false)
                return@launch
            }
            when (result) {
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
        val epoch = sessionEpoch
        viewModelScope.launch {
            val result = repository.renamePasskey(credentialId, newLabel)
            if (epoch != sessionEpoch) {
                onResult(false)
                return@launch
            }
            when (result) {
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
        val epoch = sessionEpoch
        viewModelScope.launch {
            _isLoadingPasskeys.value = true
            try {
                val result = repository.generatePasskeyRegistrationOptions(userEmail)
                if (epoch != sessionEpoch) {
                    onResult(false, null)
                    return@launch
                }
                when (result) {
                    is ApiResult.Error -> {
                        // Q2: surface via passkeyError
                        _passkeyError.value = result.message
                        onResult(false, result.message)
                    }
                    is ApiResult.Success -> {
                        val options = result.data
                        if (!awaitWebAuthnBridgeReady()) {
                            _passkeyError.value = "Passkey bridge failed to load"
                            onResult(false, "Passkey bridge failed to load")
                            return@launch
                        }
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

                        if (epoch != sessionEpoch) {
                            onResult(false, null)
                            return@launch
                        }

                        val registrationResponse = credential.toRegistrationResponse()

                        val verificationResponse =
                            repository.verifyPasskeyRegistrationWithToken(
                                registrationResponse,
                                userEmail
                            )
                        if (epoch != sessionEpoch) {
                            onResult(false, null)
                            return@launch
                        }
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
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (epoch != sessionEpoch) {
                    onResult(false, null)
                    return@launch
                }
                val msg = e.message ?: "Unknown registration error"
                _passkeyError.value = msg  // Q2: surface error
                onResult(false, msg)
            } finally {
                if (epoch == sessionEpoch) {
                    _isLoadingPasskeys.value = false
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

internal fun applyTargetedRsvpRollback(
    current: UserProfileData?,
    eventId: Long,
    previousRsvp: RSVPRequest?,
): UserProfileData? {
    if (current == null) return null
    val patchedMap = (current.eventRsvps ?: emptyMap()).toMutableMap().apply {
        if (previousRsvp != null) {
            put(eventId, previousRsvp)
        } else {
            remove(eventId)
        }
    }
    return current.copy(eventRsvps = patchedMap)
}