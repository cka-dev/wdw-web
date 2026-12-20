package net.winedownwednesday.web.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.await
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import net.winedownwednesday.web.FirebaseBridge
import net.winedownwednesday.web.JsStreamUser
import net.winedownwednesday.web.PublicKeyCredential
import net.winedownwednesday.web.StreamBridge
import net.winedownwednesday.web.encodeBitmapToJpegBase64
import net.winedownwednesday.web.extractFirebaseErrorCode
import net.winedownwednesday.web.extractFirebaseErrorMessage
import net.winedownwednesday.web.isNotificationPermissionGranted
import net.winedownwednesday.web.toSafeFirebaseUser
import net.winedownwednesday.web.data.models.AuthenticationResponse
import net.winedownwednesday.web.data.models.ChangePasswordRequest
import net.winedownwednesday.web.data.models.EmailPasswordRequest
import net.winedownwednesday.web.data.models.FcmInstanceRegistrationRequest
import net.winedownwednesday.web.BuildConfig
import net.winedownwednesday.web.data.models.FirebaseAuthResponse
import net.winedownwednesday.web.data.models.NotificationPreferences
import net.winedownwednesday.web.data.models.RSVPRequest
import net.winedownwednesday.web.data.models.RegistrationResponse
import net.winedownwednesday.web.data.models.UpdateUserProfileRequest
import net.winedownwednesday.web.data.models.UserProfileData
import net.winedownwednesday.web.data.cache.DraftStorage
import net.winedownwednesday.web.data.cache.LocalCacheStore
import net.winedownwednesday.web.data.models.PasskeyInfo
import net.winedownwednesday.web.data.models.PublicKeyCredentialCreationOptions
import net.winedownwednesday.web.data.network.ApiResult
import net.winedownwednesday.web.data.network.JsonInstanceProvider
import net.winedownwednesday.web.data.network.NetworkMonitor
import net.winedownwednesday.web.data.network.ProfileFetchResult
import net.winedownwednesday.web.data.network.SendVerificationResult
import net.winedownwednesday.web.data.repositories.AppRepository
import net.winedownwednesday.web.awaitWebAuthnBridgeReady
import net.winedownwednesday.web.myWebAuthnBridge
import net.winedownwednesday.web.signalAcceptedPasskeysBestEffort
import net.winedownwednesday.web.toBase64Url
import net.winedownwednesday.web.utils.MAX_RESEND_COOLDOWN_SECONDS
import net.winedownwednesday.web.utils.ONBOARDING_TOTAL_STEPS
import net.winedownwednesday.web.utils.PASSKEY_PROMPT_COOLDOWN_MS
import net.winedownwednesday.web.utils.RESEND_COOLDOWN_SECONDS
import net.winedownwednesday.web.utils.STEP_ABOUT_AND_TASTES
import net.winedownwednesday.web.utils.STEP_ESSENTIALS
import net.winedownwednesday.web.utils.STEP_PROFILE_PHOTO
import net.winedownwednesday.web.utils.STEP_VERIFY_EMAIL
import net.winedownwednesday.web.utils.SemVer
import net.winedownwednesday.web.utils.VerificationErrorKind
import net.winedownwednesday.web.utils.computeInitialStep
import net.winedownwednesday.web.utils.computeOnboardingComplete
import net.winedownwednesday.web.utils.formatResendCooldown
import net.winedownwednesday.web.utils.isNonUsPhoneNumber
import net.winedownwednesday.web.utils.isValidEmailFormat
import net.winedownwednesday.web.utils.mapFirebaseVerificationError
import net.winedownwednesday.web.utils.normalizeAuthEmail
import net.winedownwednesday.web.utils.normalizeNanpPhoneDigits
import net.winedownwednesday.web.utils.parseCommaSeparatedTags
import net.winedownwednesday.web.utils.remainingCooldownSeconds
import net.winedownwednesday.web.utils.whatsNewSeenKey
import kotlinx.browser.localStorage
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.jetbrains.skia.Bitmap

@JsFun("() => Date.now()")
private external fun jsDateNowMs(): Double

data class BlockedUserInfo(
    val id: String,
    val name: String,
    val image: String
)

data class OnboardingDraftState(
    val currentStep: Int = STEP_ESSENTIALS,
    val name: String = "",
    val phone: String = "",
    val profession: String = "",
    val company: String = "",
    val interestsText: String = "",
    val favoriteWinesText: String = "",
    val userEmail: String = "",
    val profileImageBitmap: Bitmap? = null,
    val profileImageUrl: String? = null,
    val imageRemoved: Boolean = false,
    val emailVerified: Boolean = false,
    val verificationEmailSent: Boolean = false,
    val resendCooldownEndMs: Long = 0L,
    val resendCooldownSeconds: Int = 0,
    val isCheckingVerification: Boolean = false,
    val isVerificationEmailPending: Boolean = false,
    val isEncodingPhoto: Boolean = false,
    val isSubmitting: Boolean = false,
    val hasPrefilledProfile: Boolean = false,
    val errorMessage: String? = null,
    val bitmapToCrop: Bitmap? = null,
    val seededForEmail: String? = null,
) {
    val hasImage: Boolean
        get() = !imageRemoved && (profileImageBitmap != null || !profileImageUrl.isNullOrBlank())

    val isBusy: Boolean
        get() = isSubmitting || isEncodingPhoto
}

data class ProfileEditDraftState(
    val isEditing: Boolean = false,
    val name: String = "",
    val phone: String = "",
    val initialPhoneRaw: String? = null,
    val phoneEdited: Boolean = false,
    val aboutMe: String = "",
    val profileImageBitmap: Bitmap? = null,
    val profileImageUrl: String? = null,
    val removeProfileImage: Boolean = false,
    val birthDate: String? = null,
    val profession: String = "",
    val company: String = "",
    val interestsText: String = "",
    val favoriteWinesText: String = "",
    val showDatePicker: Boolean = false,
    val bitmapToCrop: Bitmap? = null,
)

@Serializable
private data class ProfileEditDraftSnapshot(
    val isEditing: Boolean = false,
    val name: String = "",
    val phone: String = "",
    val initialPhoneRaw: String? = null,
    val phoneEdited: Boolean = false,
    val aboutMe: String = "",
    val removeProfileImage: Boolean = false,
    val birthDate: String? = null,
    val profession: String = "",
    val company: String = "",
    val interestsText: String = "",
    val favoriteWinesText: String = "",
)

@Serializable
private data class OnboardingDraftSnapshot(
    val currentStep: Int = STEP_ESSENTIALS,
    val name: String = "",
    val phone: String = "",
    val profession: String = "",
    val company: String = "",
    val interestsText: String = "",
    val favoriteWinesText: String = "",
    val userEmail: String = "",
    val profileImageUrl: String? = null,
    val imageRemoved: Boolean = false,
    val verificationEmailSent: Boolean = false,
    val resendCooldownEndMs: Long = 0L,
    val hasPrefilledProfile: Boolean = false,
)

private val AUTH_VM_NON_DIGIT_REGEX = Regex("[^0-9]")
private val AUTH_DRAFT_JSON = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}
private const val SEEDED_FALLBACK_EMAIL = "__seeded__"
private const val ONBOARDING_SESSION_KEY_PREFIX = "wdw_onboarding_draft_"
private const val VERIFICATION_RELOAD_TIMEOUT_MS = 5_000L
private const val VERIFICATION_POLL_INTERVAL_MS = 8_000L
private const val FOCUS_CHECK_DEBOUNCE_MS = 2_000L

private enum class VerificationReloadOutcome {
    VERIFIED,
    UNVERIFIED,
    TRANSIENT_FAILURE,
    REVOKED,
}

class AuthPageViewModel(
    private val repository: AppRepository,
    internal var nowMsProvider: () -> Long = { jsDateNowMs().toLong() },
) : ViewModel() {
    private val _uiState = MutableStateFlow<LoginUIState>(LoginUIState.Idle)
    val uiState = _uiState.asStateFlow()

    private val _isAuthReady = MutableStateFlow(false)
    val isAuthReady: StateFlow<Boolean> = _isAuthReady.asStateFlow()

    private val _isNewUser = MutableStateFlow(false)
    val isNewUser = _isNewUser.asStateFlow()

    private val _email = MutableStateFlow("")
    val email = _email.asStateFlow()

    private val _currentUid = MutableStateFlow<String?>(null)
    val currentUid: StateFlow<String?> = _currentUid.asStateFlow()

    private val _didResolveProfile = MutableStateFlow(false)
    val didResolveProfile: StateFlow<Boolean> = _didResolveProfile.asStateFlow()

    private val _justLoggedIn = MutableStateFlow(false)
    val justLoggedIn: StateFlow<Boolean> = _justLoggedIn.asStateFlow()

    private val _completedOnboardingInThisSession = MutableStateFlow(false)
    val completedOnboardingInThisSession: StateFlow<Boolean> =
        _completedOnboardingInThisSession.asStateFlow()

    private val _armedPasskeyPromptAfterLogin = MutableStateFlow(false)
    val armedPasskeyPromptAfterLogin: StateFlow<Boolean> =
        _armedPasskeyPromptAfterLogin.asStateFlow()

    private val _isLoggingOutState = MutableStateFlow(false)
    val isLoggingOutState: StateFlow<Boolean> = _isLoggingOutState.asStateFlow()

    private val _sessionRevokedEvents = MutableSharedFlow<String>(
        replay = 0,
        extraBufferCapacity = 1,
    )
    val sessionRevokedEvents: SharedFlow<String> = _sessionRevokedEvents.asSharedFlow()

    private val _profileData = MutableStateFlow<UserProfileData?>(null)
    val profileData: StateFlow<UserProfileData?> = _profileData.asStateFlow()

    private val _fcmToken = MutableStateFlow<String?>(null)
    private val fcmToken: StateFlow<String?> = _fcmToken.asStateFlow()
    private var lastRegisteredFcmEmail: String? = null
    private var inFlightFcmEmail: String? = null
    private var inFlightProfileEmail: String? = null
    private var sessionEpoch: Long = 0L
    private val _sessionEpochFlow = MutableStateFlow(0L)
    val sessionEpochFlow: StateFlow<Long> = _sessionEpochFlow.asStateFlow()
    private var profileFetchSeq: Long = 0L
    private var profileSaveSeq: Long = 0L
    private var activeSaveCount: Int = 0
    private var profileFetchJob: Job? = null
    private var initAuthJob: Job? = null
    private var blockedResolveJob: Job? = null
    private var authJob: Job? = null
    private var profileImageDecodeJob: Job? = null
    private var profileImageDecodeSeq: Long = 0L
    private var onboardingCompleteJob: Job? = null
    private var verificationPollJob: Job? = null
    private var foregroundCheckJob: Job? = null
    private var manualCheckJob: Job? = null
    private var verificationSendJob: Job? = null
    private var profileVerificationSendJob: Job? = null
    private var profileVerificationSyncJob: Job? = null
    private var resendCooldownJob: Job? = null
    private var profileResendCooldownJob: Job? = null
    private var profileResendCooldownEndMs: Long = 0L
    private var isVerificationStepForegrounded: Boolean = false
    private var hasAttemptedAutoSendForSession: Boolean = false
    private var lastFocusVerificationCheckMs: Long = 0L
    private var isOnboardingSubmitLocked: Boolean = false
    private var unregisterNetworkReconnect: (() -> Unit)? = null
    private data class PasskeySignalPayload(
        val rpId: String,
        val userId: String,
        val acceptedIds: Set<String>,
    )

    private var fetchPasskeysJob: Job? = null
    private var fetchPasskeysSeq: Long = 0L
    private var passkeySignalJob: Job? = null
    private var passkeySignalSeq: Long = 0L
    private var lastSignaledPasskeyPayload: PasskeySignalPayload? = null
    private var inFlightPasskeySignalPayload: PasskeySignalPayload? = null
    private var passkeyRpId: String? = null
    private var passkeyUserId: String? = null
    private var authObserverRegistered: Boolean = false
    private var hasPerformedAnonymousBootCleanup: Boolean = false
    private var isSigningIn: Boolean = false
    private var wasAuthenticated: Boolean = false
    private var autoOpenedEditForNewUser: Boolean = false
    private var activeProfileEditEmailKey: String? = null

    val initialLoadComplete: StateFlow<Boolean> = repository.initialLoadComplete

    private val _onboardingRedirectHome = MutableSharedFlow<Unit>(
        replay = 0,
        extraBufferCapacity = 1,
    )
    val onboardingRedirectHome: SharedFlow<Unit> = _onboardingRedirectHome.asSharedFlow()

    private val _isSendingVerificationEmail = MutableStateFlow(false)
    val isSendingVerificationEmail: StateFlow<Boolean> = _isSendingVerificationEmail.asStateFlow()

    private val _profileResendCooldownSeconds = MutableStateFlow(0)
    val profileResendCooldownSeconds: StateFlow<Int> =
        _profileResendCooldownSeconds.asStateFlow()

    private fun Throwable.safeErrorMessage(fallback: String): String =
        message?.takeIf { it.isNotBlank() } ?: fallback

    private fun invalidateInFlightProfileFetch() {
        profileFetchSeq++
        profileFetchJob?.cancel()
        profileFetchJob = null
        inFlightProfileEmail = null
        _isFetchingProfile.value = false
    }

    private fun cancelProfileImageDecode() {
        profileImageDecodeSeq++
        profileImageDecodeJob?.cancel()
        profileImageDecodeJob = null
    }

    private fun invalidateInFlightPasskeyFetch() {
        fetchPasskeysSeq++
        fetchPasskeysJob?.cancel()
        fetchPasskeysJob = null
        _isLoadingPasskeys.value = false
    }

    private fun cancelPasskeySignalSync(resetDedup: Boolean = false) {
        passkeySignalSeq++
        passkeySignalJob?.cancel()
        passkeySignalJob = null
        inFlightPasskeySignalPayload = null
        if (resetDedup) {
            lastSignaledPasskeyPayload = null
        }
    }

    private fun schedulePasskeySignalSync(
        rpId: String?,
        userId: String?,
        acceptedIds: List<String>,
        epoch: Long,
    ) {
        if (epoch != sessionEpoch) return
        val cleanRpId = rpId?.trim().orEmpty()
        val cleanUserId = userId?.trim().orEmpty()
        if (cleanRpId.isEmpty() || cleanUserId.isEmpty()) return
        val payload = PasskeySignalPayload(
            rpId = cleanRpId,
            userId = cleanUserId,
            acceptedIds = acceptedIds.toSet(),
        )
        if (payload == lastSignaledPasskeyPayload ||
            (passkeySignalJob?.isActive == true && payload == inFlightPasskeySignalPayload)
        ) {
            return
        }
        val seq = ++passkeySignalSeq
        passkeySignalJob?.cancel()
        inFlightPasskeySignalPayload = payload
        passkeySignalJob = viewModelScope.launch {
            try {
                val dispatched = signalAcceptedPasskeysBestEffort(
                    rpId = cleanRpId,
                    userId = cleanUserId,
                    acceptedIds = acceptedIds,
                    shouldContinue = { epoch == sessionEpoch && seq == passkeySignalSeq },
                )
                if (dispatched && epoch == sessionEpoch && seq == passkeySignalSeq) {
                    lastSignaledPasskeyPayload = payload
                }
            } finally {
                if (seq == passkeySignalSeq) {
                    inFlightPasskeySignalPayload = null
                    passkeySignalJob = null
                }
            }
        }
    }

    private fun advanceSessionEpoch(): Long {
        sessionEpoch++
        _sessionEpochFlow.value = sessionEpoch
        return sessionEpoch
    }

    private fun beginSave() {
        activeSaveCount++
        _isSavingProfile.value = true
    }

    private fun endSave(epoch: Long) {
        if (epoch != sessionEpoch) return
        activeSaveCount = (activeSaveCount - 1).coerceAtLeast(0)
        _isSavingProfile.value = activeSaveCount > 0
    }

    private val _isOnboardingInProgress = MutableStateFlow(false)
    val isOnboardingInProgress: StateFlow<Boolean> = _isOnboardingInProgress.asStateFlow()

    private val _onboardingDraft = MutableStateFlow(OnboardingDraftState())
    val onboardingDraft: StateFlow<OnboardingDraftState> = _onboardingDraft.asStateFlow()

    private val _profileEditDraft = MutableStateFlow(ProfileEditDraftState())
    val profileEditDraft: StateFlow<ProfileEditDraftState> = _profileEditDraft.asStateFlow()

    private val _isDeletingAccount = MutableStateFlow(false)
    val isDeletingAccount: StateFlow<Boolean> = _isDeletingAccount.asStateFlow()

    private val _isSendingPasswordReset = MutableStateFlow(false)
    val isSendingPasswordReset: StateFlow<Boolean> = _isSendingPasswordReset.asStateFlow()

    private val _passwordResetSent = MutableStateFlow(false)
    val passwordResetSent: StateFlow<Boolean> = _passwordResetSent.asStateFlow()

    private val _passwordResetError = MutableStateFlow<String?>(null)
    val passwordResetError: StateFlow<String?> = _passwordResetError.asStateFlow()

    fun clearPasswordResetState() {
        _passwordResetSent.value = false
        _passwordResetError.value = null
    }

    private fun profileEditDraftKey(emailKey: String): String =
        "user:$emailKey:profile_edit"

    private fun resolveActiveUid(): String? =
        _currentUid.value?.trim()?.takeIf { it.isNotEmpty() }
            ?: runCatching { FirebaseBridge.getCurrentUser().toSafeFirebaseUser()?.uid }
                .getOrNull()?.trim()?.takeIf { it.isNotEmpty() }

    private fun resolveLiveAuthEmail(): String? =
        runCatching { FirebaseBridge.getCurrentUser().toSafeFirebaseUser()?.email }
            .getOrNull()?.trim()?.takeIf { it.isNotEmpty() }

    private fun resolveLiveAuthEmailVerified(): Boolean =
        runCatching { FirebaseBridge.getCurrentUser().toSafeFirebaseUser()?.emailVerified == true }
            .getOrDefault(false)

    private fun onboardingDraftSessionKey(
        explicitUid: String? = null,
        explicitEmail: String? = null,
    ): String? {
        val uid = explicitUid?.trim()?.takeIf { it.isNotEmpty() } ?: resolveActiveUid()
        if (uid != null) return "$ONBOARDING_SESSION_KEY_PREFIX$uid"
        val emailKey = resolveOnboardingEmailKey(explicitEmail) ?: return null
        return "${ONBOARDING_SESSION_KEY_PREFIX}email_$emailKey"
    }

    private fun resolveProfileEditEmailKey(explicitEmail: String? = null): String? {
        val raw = explicitEmail?.takeIf { it.isNotBlank() }
            ?: activeProfileEditEmailKey
            ?: _profileData.value?.email?.takeIf { it.isNotBlank() }
            ?: _email.value.takeIf { it.isNotBlank() }
        return DraftStorage.normalizeUserKey(raw)
    }

    private fun resolveOnboardingEmailKey(explicitEmail: String? = null): String? {
        val seeded = _onboardingDraft.value.seededForEmail
            ?.takeIf { it.isNotBlank() && it != SEEDED_FALLBACK_EMAIL }
        val raw = explicitEmail?.takeIf { it.isNotBlank() }
            ?: _onboardingDraft.value.userEmail.takeIf { it.isNotBlank() }
            ?: seeded
            ?: _profileData.value?.email?.takeIf { it.isNotBlank() }
            ?: _email.value.takeIf { it.isNotBlank() }
        return DraftStorage.normalizeUserKey(raw)
    }

    private fun loadProfileEditDraftSnapshot(emailKey: String): ProfileEditDraftSnapshot? {
        val key = profileEditDraftKey(emailKey)
        val raw = DraftStorage.loadString(key) ?: return null
        return try {
            AUTH_DRAFT_JSON.decodeFromString<ProfileEditDraftSnapshot>(raw)
        } catch (_: Throwable) {
            DraftStorage.remove(key)
            null
        }
    }

    private fun loadOnboardingDraftSnapshot(storageKey: String): OnboardingDraftSnapshot? {
        val raw = DraftStorage.loadRawSessionString(storageKey) ?: return null
        return try {
            AUTH_DRAFT_JSON.decodeFromString<OnboardingDraftSnapshot>(raw)
        } catch (_: Throwable) {
            DraftStorage.removeRawSession(storageKey)
            null
        }
    }

    private fun persistOrClearProfileEditDraft(
        draft: ProfileEditDraftState,
        explicitEmail: String? = null,
    ) {
        val emailKey = resolveProfileEditEmailKey(explicitEmail) ?: return
        val key = profileEditDraftKey(emailKey)
        if (!draft.isEditing) {
            DraftStorage.remove(key)
            return
        }
        activeProfileEditEmailKey = emailKey
        // Persist ONLY non-sensitive text/boolean fields (never Bitmap or passwords).
        val snapshot = ProfileEditDraftSnapshot(
            isEditing = draft.isEditing,
            name = draft.name,
            phone = draft.phone,
            initialPhoneRaw = draft.initialPhoneRaw,
            phoneEdited = draft.phoneEdited,
            aboutMe = draft.aboutMe,
            removeProfileImage = draft.removeProfileImage,
            birthDate = draft.birthDate,
            profession = draft.profession,
            company = draft.company,
            interestsText = draft.interestsText,
            favoriteWinesText = draft.favoriteWinesText,
        )
        try {
            DraftStorage.saveString(key, AUTH_DRAFT_JSON.encodeToString(snapshot))
        } catch (_: Throwable) {
            // Non-critical sessionStorage write failure
        }
    }

    private fun persistOrClearOnboardingDraft(
        draft: OnboardingDraftState,
        explicitEmail: String? = null,
    ) {
        val storageKey = onboardingDraftSessionKey(explicitEmail = explicitEmail) ?: return
        val clampedStep = draft.currentStep.coerceIn(0, ONBOARDING_TOTAL_STEPS - 1)
        // Persist ONLY non-sensitive text/boolean/metadata fields (NEVER profileImageBitmap base64!).
        val snapshot = OnboardingDraftSnapshot(
            currentStep = clampedStep,
            name = draft.name,
            phone = draft.phone,
            profession = draft.profession,
            company = draft.company,
            interestsText = draft.interestsText,
            favoriteWinesText = draft.favoriteWinesText,
            userEmail = draft.userEmail.ifBlank {
                explicitEmail ?: _email.value
            },
            profileImageUrl = draft.profileImageUrl,
            imageRemoved = draft.imageRemoved,
            verificationEmailSent = draft.verificationEmailSent,
            resendCooldownEndMs = draft.resendCooldownEndMs,
            hasPrefilledProfile = draft.hasPrefilledProfile,
        )
        try {
            DraftStorage.saveRawSessionString(storageKey, AUTH_DRAFT_JSON.encodeToString(snapshot))
        } catch (_: Throwable) {
            // Non-critical sessionStorage write failure (e.g. Safari private mode)
        }
    }

    private fun clearProfileEditDraftStorage(explicitEmail: String? = null) {
        val explicitKey = DraftStorage.normalizeUserKey(explicitEmail)
        if (explicitKey != null) {
            DraftStorage.remove(profileEditDraftKey(explicitKey))
        }
        val activeKey = resolveProfileEditEmailKey()
        if (activeKey != null && activeKey != explicitKey) {
            DraftStorage.remove(profileEditDraftKey(activeKey))
        }
    }

    private fun clearOnboardingDraftStorage(explicitEmail: String? = null) {
        onboardingDraftSessionKey(explicitEmail = explicitEmail)?.let {
            DraftStorage.removeRawSession(it)
        }
        DraftStorage.clearRawSessionPrefix(ONBOARDING_SESSION_KEY_PREFIX)
        val explicitKey = DraftStorage.normalizeUserKey(explicitEmail)
        if (explicitKey != null) {
            DraftStorage.remove("user:$explicitKey:onboarding")
        }
    }

    private fun hydrateProfileEditDraftIfPresent(
        userEmail: String?,
        profile: UserProfileData?,
    ): Boolean {
        val emailKey = DraftStorage.normalizeUserKey(
            profile?.email?.takeIf { it.isNotBlank() } ?: userEmail
        ) ?: return false

        val current = _profileEditDraft.value
        if (current.isEditing) {
            val serverAvatarUrl = profile?.profileImageUrl?.takeIf { it.isNotBlank() }
            if (serverAvatarUrl != null &&
                !current.removeProfileImage &&
                current.profileImageBitmap == null &&
                current.profileImageUrl.isNullOrBlank()
            ) {
                _profileEditDraft.update { it.copy(profileImageUrl = serverAvatarUrl) }
            }
            return true
        }

        val snapshot = loadProfileEditDraftSnapshot(emailKey) ?: return false
        if (!snapshot.isEditing) {
            DraftStorage.remove(profileEditDraftKey(emailKey))
            return false
        }

        activeProfileEditEmailKey = emailKey
        val restoredPhone = if (!snapshot.phoneEdited && isNonUsPhoneNumber(snapshot.initialPhoneRaw)) {
            snapshot.initialPhoneRaw.orEmpty()
        } else {
            normalizeNanpPhoneDigits(snapshot.phone)
        }
        _profileEditDraft.value = ProfileEditDraftState(
            isEditing = true,
            name = snapshot.name,
            phone = restoredPhone,
            initialPhoneRaw = snapshot.initialPhoneRaw ?: profile?.phone,
            phoneEdited = snapshot.phoneEdited,
            aboutMe = snapshot.aboutMe,
            profileImageBitmap = null,
            profileImageUrl = if (snapshot.removeProfileImage) null else profile?.profileImageUrl,
            removeProfileImage = snapshot.removeProfileImage,
            birthDate = snapshot.birthDate,
            profession = snapshot.profession,
            company = snapshot.company,
            interestsText = snapshot.interestsText,
            favoriteWinesText = snapshot.favoriteWinesText,
            showDatePicker = false,
            bitmapToCrop = null,
        )
        return true
    }

    private fun loadHydratedOnboardingDraft(
        effectiveEmail: String,
        profile: UserProfileData?,
    ): OnboardingDraftState? {
        val storageKey = onboardingDraftSessionKey(explicitEmail = effectiveEmail) ?: return null
        val snapshot = loadOnboardingDraftSnapshot(storageKey) ?: return null
        // Defense-in-depth owner check (CP-3): wipe mismatched drafts immediately.
        if (effectiveEmail.isNotBlank() &&
            snapshot.userEmail.isNotBlank() &&
            !snapshot.userEmail.equals(effectiveEmail, ignoreCase = true)
        ) {
            DraftStorage.removeRawSession(storageKey)
            return null
        }
        val clampedStep = snapshot.currentStep.coerceIn(0, ONBOARDING_TOTAL_STEPS - 1)
        val remaining = remainingCooldownSeconds(snapshot.resendCooldownEndMs, nowMsProvider())
        val effectiveAvatar = when {
            snapshot.imageRemoved -> null
            !snapshot.profileImageUrl.isNullOrBlank() -> snapshot.profileImageUrl
            else -> profile?.profileImageUrl
        }
        val verified = (profile?.isVerified == true) || resolveLiveAuthEmailVerified()
        val restored = OnboardingDraftState(
            currentStep = clampedStep,
            name = snapshot.name,
            phone = normalizeNanpPhoneDigits(snapshot.phone),
            profession = snapshot.profession,
            company = snapshot.company,
            interestsText = snapshot.interestsText,
            favoriteWinesText = snapshot.favoriteWinesText,
            userEmail = effectiveEmail.ifBlank { snapshot.userEmail },
            profileImageBitmap = null,
            profileImageUrl = effectiveAvatar,
            imageRemoved = snapshot.imageRemoved,
            emailVerified = verified,
            verificationEmailSent = snapshot.verificationEmailSent,
            resendCooldownEndMs = if (remaining > 0) snapshot.resendCooldownEndMs else 0L,
            resendCooldownSeconds = remaining,
            hasPrefilledProfile = snapshot.hasPrefilledProfile,
            errorMessage = null,
            bitmapToCrop = null,
            seededForEmail = effectiveEmail.ifBlank { SEEDED_FALLBACK_EMAIL },
        )
        if (remaining > 0) {
            startResendCooldownTimer(snapshot.resendCooldownEndMs)
        }
        return restored
    }

    private fun syncSeededOnboardingServerFields(
        profile: UserProfileData?,
        explicitEmail: String? = null,
    ) {
        val current = _onboardingDraft.value
        val refreshedEmail = resolveLiveAuthEmail()
            ?: profile?.email?.takeIf { it.isNotBlank() }
            ?: explicitEmail?.takeIf { it.isNotBlank() }
            ?: current.userEmail
        val liveVerified = (profile?.isVerified == true) || resolveLiveAuthEmailVerified()
        val serverAvatarUrl = profile?.profileImageUrl?.takeIf { it.isNotBlank() }
        val needsVerifiedSync = liveVerified && !current.emailVerified
        val needsEmailSync = refreshedEmail.isNotBlank() && refreshedEmail != current.userEmail
        val needsAvatarBackfill = serverAvatarUrl != null &&
            !current.imageRemoved &&
            current.profileImageBitmap == null &&
            current.profileImageUrl.isNullOrBlank()
        if (needsVerifiedSync || needsEmailSync || needsAvatarBackfill) {
            _onboardingDraft.update { draft ->
                draft.copy(
                    userEmail = if (needsEmailSync) refreshedEmail else draft.userEmail,
                    emailVerified = draft.emailVerified || liveVerified,
                    profileImageUrl = if (needsAvatarBackfill) serverAvatarUrl else draft.profileImageUrl,
                )
            }
            if (needsVerifiedSync) {
                stopVerificationPolling()
            }
        }
    }

    private fun hydrateOnboardingDraftIfPresent(
        userEmail: String?,
        profile: UserProfileData?,
    ) {
        val effectiveEmail = resolveLiveAuthEmail()
            ?: profile?.email?.takeIf { it.isNotBlank() }
            ?: userEmail?.takeIf { it.isNotBlank() }
            ?: return
        val current = _onboardingDraft.value
        if (current.hasPrefilledProfile &&
            current.seededForEmail != null &&
            current.seededForEmail.equals(effectiveEmail, ignoreCase = true)
        ) {
            syncSeededOnboardingServerFields(profile, effectiveEmail)
            return
        }
        val hydrated = loadHydratedOnboardingDraft(effectiveEmail, profile)
        if (hydrated != null) {
            _onboardingDraft.value = hydrated
        }
    }

    /**
     * Prefills the 4-step Onboarding Wizard from [profile] with `hasPrefilledProfile`
     * dirty-edit protection, `sessionStorage` reload recovery, email-owner verification,
     * and Smart Step Resume (`computeInitialStep`).
     */
    fun prefillOnboardingFromProfile(profile: UserProfileData?, userEmail: String) {
        _isOnboardingInProgress.value = true
        val effectiveEmail = resolveLiveAuthEmail()
            ?: profile?.email?.takeIf { it.isNotBlank() }
            ?: userEmail.trim()
        val current = _onboardingDraft.value

        // Owner mismatch guard on in-memory draft (CP-3)
        val hasOwnerMismatch = current.userEmail.isNotBlank() &&
            effectiveEmail.isNotBlank() &&
            !current.userEmail.equals(effectiveEmail, ignoreCase = true)
        if (hasOwnerMismatch) {
            stopAllOnboardingBackgroundTasks()
            hasAttemptedAutoSendForSession = false
            lastFocusVerificationCheckMs = 0L
            clearOnboardingDraftStorage(current.userEmail)
            _onboardingDraft.value = OnboardingDraftState()
        } else if (current.hasPrefilledProfile) {
            // Dirty-edit protection: NEVER overwrite user-edited fields or currentStep once prefilled.
            syncSeededOnboardingServerFields(profile, effectiveEmail)
            return
        } else if (current.seededForEmail != null &&
            (effectiveEmail.isBlank() ||
                current.seededForEmail.equals(effectiveEmail, ignoreCase = true))
        ) {
            // In-memory draft is already active for this user (e.g. brand-new user started with
            // profile == null and server profile later arrived). Merge server fields in place
            // without clobbering transient in-memory flags, errors, or chosen avatar bitmap.
            if (profile == null) {
                syncSeededOnboardingServerFields(null, effectiveEmail)
                return
            }
            val wasVerified = current.emailVerified
            val serverAvatarUrl = profile.profileImageUrl?.takeIf { it.isNotBlank() }
            val liveVerified = (profile.isVerified == true) || resolveLiveAuthEmailVerified()
            _onboardingDraft.update { draft ->
                val mergedName = draft.name.ifBlank { profile.name.orEmpty() }
                val mergedPhone = draft.phone.ifBlank { normalizeNanpPhoneDigits(profile.phone) }
                val mergedProf = draft.profession.ifBlank { profile.profession.orEmpty() }
                val mergedComp = draft.company.ifBlank { profile.company.orEmpty() }
                val mergedInterests = draft.interestsText.ifBlank {
                    profile.interests?.joinToString(", ").orEmpty()
                }
                val mergedWines = draft.favoriteWinesText.ifBlank {
                    profile.favoriteWines?.joinToString(", ").orEmpty()
                }
                val mergedVerified = draft.emailVerified || liveVerified
                val shouldSmartAdvance = draft.currentStep == STEP_ESSENTIALS &&
                    draft.name.isBlank() &&
                    draft.phone.isBlank()
                val nextStep = if (shouldSmartAdvance) {
                    computeInitialStep(
                        name = mergedName,
                        normalizedPhone = mergedPhone,
                        emailVerified = mergedVerified,
                        profession = mergedProf,
                        company = mergedComp,
                        interests = mergedInterests,
                        favoriteWines = mergedWines,
                    )
                } else {
                    draft.currentStep
                }
                val nextAvatarUrl = if (
                    serverAvatarUrl != null &&
                    !draft.imageRemoved &&
                    draft.profileImageBitmap == null &&
                    draft.profileImageUrl.isNullOrBlank()
                ) {
                    serverAvatarUrl
                } else {
                    draft.profileImageUrl
                }
                draft.copy(
                    currentStep = nextStep,
                    name = mergedName,
                    phone = mergedPhone,
                    profession = mergedProf,
                    company = mergedComp,
                    interestsText = mergedInterests,
                    favoriteWinesText = mergedWines,
                    userEmail = effectiveEmail.ifBlank { draft.userEmail },
                    profileImageUrl = nextAvatarUrl,
                    emailVerified = mergedVerified,
                    hasPrefilledProfile = true,
                )
            }
            if (!wasVerified && _onboardingDraft.value.emailVerified) {
                stopVerificationPolling()
            }
            persistOrClearOnboardingDraft(_onboardingDraft.value, explicitEmail = effectiveEmail)
            return
        }

        // Attempt sessionStorage reload hydration first
        val hydrated = if (effectiveEmail.isNotBlank()) {
            loadHydratedOnboardingDraft(effectiveEmail, profile)
        } else {
            null
        }
        if (hydrated != null) {
            val nextDraft = if (!hydrated.hasPrefilledProfile && hydrated.currentStep == STEP_ESSENTIALS && profile != null) {
                val mergedName = hydrated.name.ifBlank { profile.name.orEmpty() }
                val mergedPhone = hydrated.phone.ifBlank { normalizeNanpPhoneDigits(profile.phone) }
                val mergedProf = hydrated.profession.ifBlank { profile.profession.orEmpty() }
                val mergedComp = hydrated.company.ifBlank { profile.company.orEmpty() }
                val mergedInterests = hydrated.interestsText.ifBlank {
                    profile.interests?.joinToString(", ").orEmpty()
                }
                val mergedWines = hydrated.favoriteWinesText.ifBlank {
                    profile.favoriteWines?.joinToString(", ").orEmpty()
                }
                val mergedVerified = hydrated.emailVerified || (profile.isVerified == true)
                hydrated.copy(
                    currentStep = computeInitialStep(
                        name = mergedName,
                        normalizedPhone = mergedPhone,
                        emailVerified = mergedVerified,
                        profession = mergedProf,
                        company = mergedComp,
                        interests = mergedInterests,
                        favoriteWines = mergedWines,
                    ),
                    name = mergedName,
                    phone = mergedPhone,
                    profession = mergedProf,
                    company = mergedComp,
                    interestsText = mergedInterests,
                    favoriteWinesText = mergedWines,
                    emailVerified = mergedVerified,
                    hasPrefilledProfile = true,
                )
            } else {
                hydrated
            }
            _onboardingDraft.value = nextDraft
            persistOrClearOnboardingDraft(nextDraft, explicitEmail = effectiveEmail)
            return
        }

        val name = profile?.name.orEmpty()
        val normalizedPhone = normalizeNanpPhoneDigits(profile?.phone)
        val profession = profile?.profession.orEmpty()
        val company = profile?.company.orEmpty()
        val interests = profile?.interests?.joinToString(", ").orEmpty()
        val favoriteWines = profile?.favoriteWines?.joinToString(", ").orEmpty()
        val emailVerified = (profile?.isVerified == true) || resolveLiveAuthEmailVerified()
        val initialStep = if (profile != null || emailVerified) {
            computeInitialStep(
                name = name,
                normalizedPhone = normalizedPhone,
                emailVerified = emailVerified,
                profession = profession,
                company = company,
                interests = interests,
                favoriteWines = favoriteWines,
            )
        } else {
            STEP_ESSENTIALS
        }

        val freshDraft = OnboardingDraftState(
            currentStep = initialStep,
            name = name,
            phone = normalizedPhone,
            profession = profession,
            company = company,
            interestsText = interests,
            favoriteWinesText = favoriteWines,
            userEmail = effectiveEmail,
            profileImageBitmap = profile?.profileImageBitmap,
            profileImageUrl = profile?.profileImageUrl,
            imageRemoved = false,
            emailVerified = emailVerified,
            hasPrefilledProfile = (profile != null),
            errorMessage = null,
            bitmapToCrop = null,
            seededForEmail = effectiveEmail.ifBlank { SEEDED_FALLBACK_EMAIL },
        )
        _onboardingDraft.value = freshDraft
        persistOrClearOnboardingDraft(freshDraft, explicitEmail = effectiveEmail)
    }

    fun startOnboardingIfNeeded(profile: UserProfileData?, userEmail: String) {
        prefillOnboardingFromProfile(profile, userEmail)
    }

    fun updateOnboardingDraft(transform: (OnboardingDraftState) -> OnboardingDraftState) {
        _onboardingDraft.update(transform)
        persistOrClearOnboardingDraft(_onboardingDraft.value)
    }

    fun updateOnboardingName(value: String) = updateOnboardingDraft {
        it.copy(name = value, errorMessage = null)
    }

    fun updateOnboardingPhone(value: String) = updateOnboardingDraft {
        it.copy(phone = normalizeNanpPhoneDigits(value), errorMessage = null)
    }

    fun updateOnboardingProfession(value: String) = updateOnboardingDraft {
        it.copy(profession = value, errorMessage = null)
    }

    fun updateOnboardingCompany(value: String) = updateOnboardingDraft {
        it.copy(company = value, errorMessage = null)
    }

    fun updateOnboardingInterests(value: String) = updateOnboardingDraft {
        it.copy(interestsText = value, errorMessage = null)
    }

    fun updateOnboardingFavoriteWines(value: String) = updateOnboardingDraft {
        it.copy(favoriteWinesText = value, errorMessage = null)
    }

    fun clearOnboardingError() {
        _onboardingDraft.update { it.copy(errorMessage = null) }
    }

    fun setOnboardingEncodingPhoto(encoding: Boolean) {
        _onboardingDraft.update { it.copy(isEncodingPhoto = encoding) }
    }

    fun setOnboardingBitmapToCrop(bitmap: Bitmap?) {
        _onboardingDraft.update { draft ->
            // Guard: never open cropper overlay if user already navigated off Step 3.
            if (bitmap != null && draft.currentStep != STEP_PROFILE_PHOTO) {
                draft.copy(isEncodingPhoto = false, bitmapToCrop = null)
            } else {
                draft.copy(bitmapToCrop = bitmap, isEncodingPhoto = false)
            }
        }
    }

    /**
     * Stores a newly chosen/cropped avatar bitmap in memory while preserving any
     * existing server `profileImageUrl` untouched so a page reload never wipes it (A-4).
     */
    fun setOnboardingPhotoBitmap(bitmap: Bitmap) {
        updateOnboardingDraft { draft ->
            draft.copy(
                profileImageBitmap = bitmap,
                imageRemoved = false,
                bitmapToCrop = null,
                isEncodingPhoto = false,
                errorMessage = null,
            )
        }
    }

    fun removeOnboardingPhoto() {
        cancelProfileImageDecode()
        updateOnboardingDraft { draft ->
            draft.copy(
                profileImageBitmap = null,
                profileImageUrl = null,
                imageRemoved = true,
                bitmapToCrop = null,
                isEncodingPhoto = false,
                errorMessage = null,
            )
        }
    }

    fun goToOnboardingStep(step: Int) {
        val clamped = step.coerceIn(0, ONBOARDING_TOTAL_STEPS - 1)
        val prev = _onboardingDraft.value.currentStep
        if (prev == STEP_VERIFY_EMAIL && clamped != STEP_VERIFY_EMAIL) {
            stopVerificationPolling()
        }
        if (prev == STEP_PROFILE_PHOTO && clamped != STEP_PROFILE_PHOTO) {
            cancelProfileImageDecode()
        }
        updateOnboardingDraft {
            it.copy(
                currentStep = clamped,
                errorMessage = null,
                bitmapToCrop = if (clamped != STEP_PROFILE_PHOTO) null else it.bitmapToCrop,
                isEncodingPhoto = if (clamped != STEP_PROFILE_PHOTO) false else it.isEncodingPhoto,
            )
        }
    }

    fun nextOnboardingStep() {
        val next = (_onboardingDraft.value.currentStep + 1).coerceAtMost(ONBOARDING_TOTAL_STEPS - 1)
        goToOnboardingStep(next)
    }

    fun previousOnboardingStep() {
        val prev = (_onboardingDraft.value.currentStep - 1).coerceAtLeast(STEP_ESSENTIALS)
        goToOnboardingStep(prev)
    }

    fun stopVerificationPolling() {
        stopVerificationPollingInternal(excludeJob = null)
    }

    private fun stopVerificationPollingInternal(excludeJob: Job? = null) {
        isVerificationStepForegrounded = false
        if (verificationPollJob != null && verificationPollJob != excludeJob) {
            verificationPollJob?.cancel()
        }
        verificationPollJob = null
        if (foregroundCheckJob != null && foregroundCheckJob != excludeJob) {
            foregroundCheckJob?.cancel()
        }
        foregroundCheckJob = null
        if (manualCheckJob != null && manualCheckJob != excludeJob) {
            manualCheckJob?.cancel()
        }
        manualCheckJob = null
        _onboardingDraft.update { it.copy(isCheckingVerification = false) }
    }

    fun stopAllOnboardingBackgroundTasks() {
        stopAllOnboardingBackgroundTasksInternal(excludeJob = null)
    }

    private fun stopAllOnboardingBackgroundTasksInternal(excludeJob: Job? = null) {
        stopVerificationPollingInternal(excludeJob)
        if (verificationSendJob != null && verificationSendJob != excludeJob) {
            verificationSendJob?.cancel()
        }
        verificationSendJob = null
        _isSendingVerificationEmail.value = false
        if (resendCooldownJob != null && resendCooldownJob != excludeJob) {
            resendCooldownJob?.cancel()
        }
        resendCooldownJob = null
        cancelProfileImageDecode()
        val cancelledSubmit = onboardingCompleteJob != null && onboardingCompleteJob != excludeJob
        if (cancelledSubmit) {
            onboardingCompleteJob?.cancel()
            isOnboardingSubmitLocked = false
        }
        onboardingCompleteJob = null
        _onboardingDraft.update {
            it.copy(
                isCheckingVerification = false,
                isVerificationEmailPending = false,
                isSubmitting = if (cancelledSubmit) false else it.isSubmitting,
                isEncodingPhoto = false,
                bitmapToCrop = null,
            )
        }
    }

    private fun startResendCooldownTimer(endMs: Long) {
        resendCooldownJob?.cancel()
        val epoch = sessionEpoch
        val initialRemaining = remainingCooldownSeconds(endMs, nowMsProvider())
        _onboardingDraft.update {
            it.copy(
                resendCooldownEndMs = if (initialRemaining > 0) endMs else 0L,
                resendCooldownSeconds = initialRemaining,
            )
        }
        if (initialRemaining > 0 && endMs > profileResendCooldownEndMs) {
            startProfileResendCooldownTimer(endMs)
        }
        if (initialRemaining <= 0) return
        resendCooldownJob = viewModelScope.launch {
            while (epoch == sessionEpoch) {
                delay(1_000L)
                if (epoch != sessionEpoch) break
                val rem = remainingCooldownSeconds(endMs, nowMsProvider())
                _onboardingDraft.update {
                    it.copy(
                        resendCooldownSeconds = rem,
                        resendCooldownEndMs = if (rem > 0) endMs else 0L,
                    )
                }
                if (rem <= 0) break
            }
        }
    }

    private fun startProfileResendCooldownTimer(endMs: Long) {
        profileResendCooldownJob?.cancel()
        val epoch = sessionEpoch
        val initialRemaining = remainingCooldownSeconds(endMs, nowMsProvider())
        profileResendCooldownEndMs = if (initialRemaining > 0) endMs else 0L
        _profileResendCooldownSeconds.value = initialRemaining
        if (initialRemaining <= 0) return
        profileResendCooldownJob = viewModelScope.launch {
            while (epoch == sessionEpoch) {
                delay(1_000L)
                if (epoch != sessionEpoch) break
                val rem = remainingCooldownSeconds(endMs, nowMsProvider())
                profileResendCooldownEndMs = if (rem > 0) endMs else 0L
                _profileResendCooldownSeconds.value = rem
                if (rem <= 0) break
            }
        }
    }

    private suspend fun forceRefreshVerifiedIdToken(): Boolean {
        return try {
            val token = withTimeoutOrNull(VERIFICATION_RELOAD_TIMEOUT_MS) {
                FirebaseBridge.getIdToken(true).await<JsAny?>()?.toString()
            }
            !token.isNullOrBlank() && token != "null"
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            false
        }
    }

    private suspend fun handleVerificationSessionRevoked(message: String) {
        val currentJob = currentCoroutineContext()[Job]
        withContext(NonCancellable) {
            stopAllOnboardingBackgroundTasksInternal(excludeJob = currentJob)
            if (profileVerificationSendJob != null && profileVerificationSendJob != currentJob) {
                profileVerificationSendJob?.cancel()
            }
            profileVerificationSendJob = null
            if (profileVerificationSyncJob != null && profileVerificationSyncJob != currentJob) {
                profileVerificationSyncJob?.cancel()
            }
            profileVerificationSyncJob = null
            _onboardingDraft.update { it.copy(errorMessage = message) }
            _sessionRevokedEvents.tryEmit(message)
            logout()
        }
    }

    /**
     * Reloads live Firebase Auth verification state with a bounded 5s timeout.
     * Whenever `emailVerified == true` is observed, forces `getIdToken(true)` (CP-1)
     * and refreshes the Firestore profile.
     */
    private suspend fun performVerificationReload(
        userInitiated: Boolean,
        epoch: Long,
    ): VerificationReloadOutcome {
        if (!NetworkMonitor.isOnline.value) {
            if (userInitiated && epoch == sessionEpoch) {
                _onboardingDraft.update {
                    it.copy(
                        errorMessage = "You're offline. Reconnect to check your email verification status.",
                    )
                }
            }
            return VerificationReloadOutcome.TRANSIENT_FAILURE
        }
        val reloaded = try {
            withTimeoutOrNull(VERIFICATION_RELOAD_TIMEOUT_MS) {
                FirebaseBridge.reloadCurrentUser().await<JsAny?>().toSafeFirebaseUser()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            if (epoch != sessionEpoch) return VerificationReloadOutcome.TRANSIENT_FAILURE
            val mapped = mapFirebaseVerificationError(
                code = extractFirebaseErrorCode(t),
                message = extractFirebaseErrorMessage(t),
                isOnline = NetworkMonitor.isOnline.value,
                fallback = "Couldn't check verification status. Please try again.",
            )
            return if (mapped.kind == VerificationErrorKind.SESSION_REVOKED) {
                handleVerificationSessionRevoked(mapped.userMessage)
                VerificationReloadOutcome.REVOKED
            } else {
                if (userInitiated) {
                    _onboardingDraft.update { it.copy(errorMessage = mapped.userMessage) }
                }
                VerificationReloadOutcome.TRANSIENT_FAILURE
            }
        }

        if (epoch != sessionEpoch) return VerificationReloadOutcome.TRANSIENT_FAILURE
        val refreshedEmail = reloaded?.email?.takeIf { it.isNotBlank() }
        val isVerifiedNow = (reloaded?.emailVerified == true) || (_profileData.value?.isVerified == true)

        if (refreshedEmail != null) {
            _onboardingDraft.update { it.copy(userEmail = refreshedEmail) }
        }

        if (isVerifiedNow) {
            // Mandatory CP-1 JWT force refresh whenever emailVerified === true
            forceRefreshVerifiedIdToken()
            if (epoch != sessionEpoch) return VerificationReloadOutcome.TRANSIENT_FAILURE
            stopVerificationPollingInternal(excludeJob = currentCoroutineContext()[Job])
            _onboardingDraft.update {
                it.copy(
                    emailVerified = true,
                    errorMessage = null,
                    isCheckingVerification = false,
                )
            }
            persistOrClearOnboardingDraft(_onboardingDraft.value)
            _profileData.update { prof -> prof?.copy(isVerified = true) }
            val targetEmail = refreshedEmail ?: _onboardingDraft.value.userEmail.ifBlank { _email.value }
            if (targetEmail.isNotBlank()) {
                fetchProfile(targetEmail, force = true)
            }
            return VerificationReloadOutcome.VERIFIED
        }

        if (reloaded == null) {
            if (userInitiated && epoch == sessionEpoch) {
                _onboardingDraft.update {
                    it.copy(
                        errorMessage = "Verification check timed out. Please check your connection and try again.",
                    )
                }
            }
            return VerificationReloadOutcome.TRANSIENT_FAILURE
        }

        if (userInitiated && epoch == sessionEpoch) {
            _onboardingDraft.update {
                it.copy(
                    errorMessage = "Your email isn't verified yet. Click the link we sent to your inbox (check spam/junk), then click \"I've Verified\" again.",
                )
            }
        }
        return VerificationReloadOutcome.UNVERIFIED
    }

    fun checkVerificationNow(userInitiated: Boolean = true) {
        val draft = _onboardingDraft.value
        if (draft.isCheckingVerification || draft.emailVerified) return
        if (manualCheckJob?.isActive == true) return
        val epoch = sessionEpoch
        _onboardingDraft.update {
            it.copy(
                isCheckingVerification = true,
                errorMessage = if (userInitiated) null else it.errorMessage,
            )
        }
        manualCheckJob = viewModelScope.launch {
            try {
                performVerificationReload(userInitiated = userInitiated, epoch = epoch)
            } finally {
                val myJob = currentCoroutineContext()[Job]
                if (epoch == sessionEpoch && manualCheckJob == myJob) {
                    manualCheckJob = null
                    _onboardingDraft.update { it.copy(isCheckingVerification = false) }
                }
            }
        }
    }

    fun sendOnboardingVerificationEmail(auto: Boolean = false) {
        val draft = _onboardingDraft.value
        if (draft.isVerificationEmailPending ||
            _isSendingVerificationEmail.value ||
            draft.emailVerified ||
            verificationSendJob?.isActive == true
        ) {
            return
        }
        if (auto && hasAttemptedAutoSendForSession) {
            return
        }
        val currentRemaining = remainingCooldownSeconds(draft.resendCooldownEndMs, nowMsProvider())
        if (currentRemaining > 0) {
            startResendCooldownTimer(draft.resendCooldownEndMs)
            return
        }
        if (!NetworkMonitor.isOnline.value) {
            if (!auto) {
                _onboardingDraft.update {
                    it.copy(
                        errorMessage = "An internet connection is required to send a verification email.",
                    )
                }
            }
            return
        }
        val liveEmail = resolveLiveAuthEmail()?.takeIf { it.isNotBlank() }
        val targetEmail = liveEmail
            ?: draft.userEmail.takeIf { it.isNotBlank() }
            ?: _email.value
        if (auto) {
            hasAttemptedAutoSendForSession = true
        }
        _isSendingVerificationEmail.value = true
        _onboardingDraft.update {
            it.copy(
                userEmail = targetEmail.ifBlank { it.userEmail },
                isVerificationEmailPending = true,
                errorMessage = null,
            )
        }
        val epoch = sessionEpoch
        verificationSendJob = viewModelScope.launch {
            try {
                val result = withTimeoutOrNull(10_000L) {
                    repository.sendEmailVerification(targetEmail)
                }
                if (epoch != sessionEpoch) return@launch
                when (result) {
                    is SendVerificationResult.Sent -> {
                        val cooldownEnd = nowMsProvider() + RESEND_COOLDOWN_SECONDS * 1_000L
                        updateOnboardingDraft {
                            it.copy(
                                verificationEmailSent = true,
                                resendCooldownEndMs = cooldownEnd,
                                resendCooldownSeconds = RESEND_COOLDOWN_SECONDS,
                                errorMessage = null,
                            )
                        }
                        startResendCooldownTimer(cooldownEnd)
                    }
                    is SendVerificationResult.AlreadyVerified -> {
                        val outcome = performVerificationReload(userInitiated = false, epoch = epoch)
                        if (outcome != VerificationReloadOutcome.VERIFIED && epoch == sessionEpoch) {
                            // Authoritative server confirmation, but client Auth reload lagged/failed.
                            // Force-refresh token and query Firestore profile directly as fallback.
                            forceRefreshVerifiedIdToken()
                            if (epoch != sessionEpoch) return@launch
                            val syncedFromProfile = if (targetEmail.isNotBlank()) {
                                when (val profileRes = repository.fetchProfileResult(targetEmail)) {
                                    is ProfileFetchResult.Found -> {
                                        if (epoch != sessionEpoch) return@launch
                                        _profileData.value = profileRes.profile
                                        _profileFetchFailed.value = false
                                        _didResolveProfile.value = true
                                        LocalCacheStore.saveUserProfile(targetEmail, profileRes.profile)
                                        profileRes.profile.isVerified == true
                                    }
                                    else -> false
                                }
                            } else {
                                false
                            }
                            if (epoch != sessionEpoch) return@launch
                            if (syncedFromProfile) {
                                stopVerificationPollingInternal(excludeJob = currentCoroutineContext()[Job])
                                _onboardingDraft.update {
                                    it.copy(
                                        emailVerified = true,
                                        errorMessage = null,
                                        isCheckingVerification = false,
                                    )
                                }
                                persistOrClearOnboardingDraft(_onboardingDraft.value)
                            } else {
                                if (targetEmail.isNotBlank()) {
                                    fetchProfile(targetEmail, force = true)
                                }
                                _onboardingDraft.update {
                                    it.copy(
                                        errorMessage = "Your email is already verified, but we couldn't sync your session yet. Tap \"I've Verified\" in a moment to continue.",
                                    )
                                }
                            }
                        }
                    }
                    is SendVerificationResult.RateLimited -> {
                        val cooldownSecs = (result.retryAfterSeconds ?: RESEND_COOLDOWN_SECONDS)
                            .coerceIn(RESEND_COOLDOWN_SECONDS, MAX_RESEND_COOLDOWN_SECONDS)
                        val cooldownEnd = nowMsProvider() + cooldownSecs * 1_000L
                        updateOnboardingDraft {
                            it.copy(
                                resendCooldownEndMs = cooldownEnd,
                                resendCooldownSeconds = cooldownSecs,
                                errorMessage = result.message,
                            )
                        }
                        startResendCooldownTimer(cooldownEnd)
                    }
                    is SendVerificationResult.SessionRevoked -> {
                        val mapped = mapFirebaseVerificationError(
                            code = result.code ?: "auth/user-token-expired",
                            message = result.message,
                            isOnline = NetworkMonitor.isOnline.value,
                        )
                        handleVerificationSessionRevoked(mapped.userMessage)
                    }
                    is SendVerificationResult.Error -> {
                        val mapped = mapFirebaseVerificationError(
                            code = result.code,
                            message = result.message,
                            isOnline = NetworkMonitor.isOnline.value,
                        )
                        when (mapped.kind) {
                            VerificationErrorKind.RATE_LIMITED -> {
                                val cooldownEnd = nowMsProvider() + RESEND_COOLDOWN_SECONDS * 1_000L
                                updateOnboardingDraft {
                                    it.copy(
                                        resendCooldownEndMs = cooldownEnd,
                                        resendCooldownSeconds = RESEND_COOLDOWN_SECONDS,
                                        errorMessage = mapped.userMessage,
                                    )
                                }
                                startResendCooldownTimer(cooldownEnd)
                            }
                            VerificationErrorKind.SESSION_REVOKED -> {
                                handleVerificationSessionRevoked(mapped.userMessage)
                            }
                            else -> {
                                _onboardingDraft.update { it.copy(errorMessage = mapped.userMessage) }
                            }
                        }
                    }
                    null -> {
                        _onboardingDraft.update {
                            it.copy(errorMessage = "Verification email request timed out. Please try again.")
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                if (epoch != sessionEpoch) return@launch
                val mapped = mapFirebaseVerificationError(
                    code = extractFirebaseErrorCode(t),
                    message = extractFirebaseErrorMessage(t),
                    isOnline = NetworkMonitor.isOnline.value,
                )
                if (mapped.kind == VerificationErrorKind.SESSION_REVOKED) {
                    handleVerificationSessionRevoked(mapped.userMessage)
                } else {
                    _onboardingDraft.update { it.copy(errorMessage = mapped.userMessage) }
                }
            } finally {
                val myJob = currentCoroutineContext()[Job]
                if (epoch == sessionEpoch && verificationSendJob == myJob) {
                    verificationSendJob = null
                    _isSendingVerificationEmail.value = false
                    _onboardingDraft.update { it.copy(isVerificationEmailPending = false) }
                }
            }
        }
    }

    /**
     * Called when Step 1 mounts OR when the browser tab becomes visible/focused on Step 1.
     * Reloads live Firebase status first, auto-sends once per session if confirmed unverified,
     * and starts a deduplicated 8-second foreground polling loop.
     */
    fun onVerificationStepForegrounded(fromFocusEvent: Boolean = false) {
        isVerificationStepForegrounded = true
        val liveEmail = resolveLiveAuthEmail()
        if (!liveEmail.isNullOrBlank()) {
            _onboardingDraft.update { it.copy(userEmail = liveEmail) }
        }
        val initialDraft = _onboardingDraft.value
        if (initialDraft.emailVerified) return
        if (initialDraft.resendCooldownEndMs > 0L) {
            startResendCooldownTimer(initialDraft.resendCooldownEndMs)
        }
        val now = nowMsProvider()
        if (fromFocusEvent &&
            (foregroundCheckJob?.isActive == true ||
                (lastFocusVerificationCheckMs > 0L && now - lastFocusVerificationCheckMs < FOCUS_CHECK_DEBOUNCE_MS))
        ) {
            return
        }
        lastFocusVerificationCheckMs = now
        val epoch = sessionEpoch
        foregroundCheckJob?.cancel()
        foregroundCheckJob = viewModelScope.launch {
            try {
                var reloadOutcome: VerificationReloadOutcome? = null
                if (NetworkMonitor.isOnline.value) {
                    reloadOutcome = performVerificationReload(userInitiated = false, epoch = epoch)
                    if (reloadOutcome == VerificationReloadOutcome.VERIFIED ||
                        reloadOutcome == VerificationReloadOutcome.REVOKED ||
                        epoch != sessionEpoch
                    ) {
                        return@launch
                    }
                }
                val afterCheck = _onboardingDraft.value
                if (!isVerificationStepForegrounded ||
                    afterCheck.currentStep != STEP_VERIFY_EMAIL ||
                    afterCheck.emailVerified
                ) {
                    return@launch
                }
                val remaining = remainingCooldownSeconds(afterCheck.resendCooldownEndMs, nowMsProvider())
                if (reloadOutcome == VerificationReloadOutcome.UNVERIFIED &&
                    !hasAttemptedAutoSendForSession &&
                    !afterCheck.verificationEmailSent &&
                    remaining == 0 &&
                    !afterCheck.isVerificationEmailPending &&
                    NetworkMonitor.isOnline.value
                ) {
                    sendOnboardingVerificationEmail(auto = true)
                }
                if (isVerificationStepForegrounded &&
                    _onboardingDraft.value.currentStep == STEP_VERIFY_EMAIL &&
                    !_onboardingDraft.value.emailVerified
                ) {
                    startVerificationPollLoop(epoch)
                }
            } finally {
                if (epoch == sessionEpoch && foregroundCheckJob == currentCoroutineContext()[Job]) {
                    foregroundCheckJob = null
                }
            }
        }
    }

    fun onVerificationStepBackgrounded() {
        stopVerificationPolling()
    }

    private fun startVerificationPollLoop(epoch: Long) {
        if (verificationPollJob?.isActive == true) return
        verificationPollJob = viewModelScope.launch {
            try {
                while (epoch == sessionEpoch &&
                    isVerificationStepForegrounded &&
                    _onboardingDraft.value.currentStep == STEP_VERIFY_EMAIL &&
                    !_onboardingDraft.value.emailVerified
                ) {
                    delay(VERIFICATION_POLL_INTERVAL_MS)
                    if (epoch != sessionEpoch ||
                        !isVerificationStepForegrounded ||
                        _onboardingDraft.value.currentStep != STEP_VERIFY_EMAIL ||
                        _onboardingDraft.value.emailVerified
                    ) {
                        break
                    }
                    if (!NetworkMonitor.isOnline.value) continue
                    val outcome = performVerificationReload(userInitiated = false, epoch = epoch)
                    if (outcome == VerificationReloadOutcome.VERIFIED ||
                        outcome == VerificationReloadOutcome.REVOKED
                    ) {
                        break
                    }
                }
            } finally {
                if (epoch == sessionEpoch && verificationPollJob == currentCoroutineContext()[Job]) {
                    verificationPollJob = null
                }
            }
        }
    }

    /**
     * Submits the 4-step Onboarding Wizard with synchronous re-entrancy lock,
     * submit-time `emailVerified` guard, JWT force refresh, dedicated DTO,
     * post-save merge, and fresh-install What's New suppression before navigating Home.
     */
    fun completeOnboarding(onComplete: (Boolean) -> Unit = {}) {
        val current = _onboardingDraft.value
        if (isOnboardingSubmitLocked || current.isSubmitting || current.isEncodingPhoto) {
            return
        }
        isOnboardingSubmitLocked = true
        _onboardingDraft.update { it.copy(isSubmitting = true, errorMessage = null) }
        val epoch = sessionEpoch

        onboardingCompleteJob = viewModelScope.launch {
            try {
                val activeEmail = resolveLiveAuthEmail()
                    ?: current.userEmail.takeIf { it.isNotBlank() }
                    ?: _email.value.takeIf { it.isNotBlank() }
                if (activeEmail.isNullOrBlank()) {
                    handleVerificationSessionRevoked("Your session has expired. Please sign in again.")
                    onComplete(false)
                    return@launch
                }

                val trimmedName = _onboardingDraft.value.name.trim()
                val normalizedPhone = normalizeNanpPhoneDigits(_onboardingDraft.value.phone)
                if (trimmedName.isEmpty() || normalizedPhone.length != 10) {
                    _onboardingDraft.update {
                        it.copy(
                            currentStep = STEP_ESSENTIALS,
                            errorMessage = "Please enter your full name and a valid 10-digit phone number.",
                        )
                    }
                    onComplete(false)
                    return@launch
                }

                if (!NetworkMonitor.isOnline.value) {
                    _onboardingDraft.update {
                        it.copy(
                            errorMessage = "An internet connection is required to finish setting up your profile.",
                        )
                    }
                    onComplete(false)
                    return@launch
                }

                // Mandatory submit-time reload + email verification guard (A-2 & CP-1)
                var reloadTimedOut = false
                var reloadTransientError: String? = null
                val reloadedUser = try {
                    val result = withTimeoutOrNull(VERIFICATION_RELOAD_TIMEOUT_MS) {
                        FirebaseBridge.reloadCurrentUser().await<JsAny?>().toSafeFirebaseUser()
                    }
                    if (result == null) {
                        reloadTimedOut = true
                    }
                    result
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    if (epoch != sessionEpoch) {
                        onComplete(false)
                        return@launch
                    }
                    val mapped = mapFirebaseVerificationError(
                        code = extractFirebaseErrorCode(t),
                        message = extractFirebaseErrorMessage(t),
                        isOnline = NetworkMonitor.isOnline.value,
                        fallback = "Couldn't verify your session right now. Please try again.",
                    )
                    if (mapped.kind == VerificationErrorKind.SESSION_REVOKED) {
                        handleVerificationSessionRevoked(mapped.userMessage)
                        onComplete(false)
                        return@launch
                    }
                    reloadTransientError = mapped.userMessage
                    null
                }
                if (epoch != sessionEpoch) {
                    onComplete(false)
                    return@launch
                }

                val existingProfile = _profileData.value
                val liveVerified = reloadedUser?.emailVerified == true
                val verifiedNow = liveVerified || (existingProfile?.isVerified == true)
                if (!verifiedNow) {
                    if (reloadedUser == null && (reloadTimedOut || reloadTransientError != null)) {
                        // Transient reload timeout or network failure: keep user on current step
                        // with retryable guidance instead of reverting Step 3 -> Step 1.
                        _onboardingDraft.update {
                            it.copy(
                                errorMessage = reloadTransientError
                                    ?: "Verification check timed out. Please check your connection and try again.",
                            )
                        }
                        onComplete(false)
                        return@launch
                    }
                    _onboardingDraft.update {
                        it.copy(
                            currentStep = STEP_VERIFY_EMAIL,
                            emailVerified = false,
                            errorMessage = "Please verify your email address before completing your profile.",
                        )
                    }
                    persistOrClearOnboardingDraft(_onboardingDraft.value, explicitEmail = activeEmail)
                    onComplete(false)
                    return@launch
                }

                if (liveVerified) {
                    forceRefreshVerifiedIdToken()
                    if (epoch != sessionEpoch) {
                        onComplete(false)
                        return@launch
                    }
                }

                val latestDraft = _onboardingDraft.value
                val encodedBase64 = latestDraft.profileImageBitmap?.let { bmp ->
                    try {
                        encodeBitmapToJpegBase64(bmp, maxDim = 512, quality = 80)
                    } catch (_: Throwable) {
                        null
                    }
                }
                if (latestDraft.profileImageBitmap != null && encodedBase64 == null) {
                    _onboardingDraft.update {
                        it.copy(errorMessage = "Couldn't process that photo. Please try a different image.")
                    }
                    onComplete(false)
                    return@launch
                }

                val resolvedImageUrl = when {
                    latestDraft.imageRemoved -> null
                    encodedBase64 != null -> ""
                    else -> latestDraft.profileImageUrl
                }
                val parsedInterests = parseCommaSeparatedTags(latestDraft.interestsText)
                val parsedWines = parseCommaSeparatedTags(latestDraft.favoriteWinesText)
                val canonicalEmail = reloadedUser?.email?.trim()?.takeIf { it.isNotEmpty() }
                    ?: activeEmail

                val request = UpdateUserProfileRequest(
                    name = trimmedName,
                    email = canonicalEmail,
                    phone = normalizedPhone,
                    aboutMe = existingProfile?.aboutMe,
                    birthDate = existingProfile?.birthDate,
                    profession = latestDraft.profession.trim().ifBlank { null },
                    company = latestDraft.company.trim().ifBlank { null },
                    interests = parsedInterests,
                    favoriteWines = parsedWines,
                    profileImageBitmap = encodedBase64,
                    profileImageUrl = resolvedImageUrl,
                    removeProfileImage = if (latestDraft.imageRemoved) true else null,
                    isOnboardingComplete = true,
                    eventRsvps = existingProfile?.eventRsvps,
                    notificationPreferences = existingProfile?.notificationPreferences,
                )

                beginSave()
                val result = try {
                    repository.saveProfileToServer(request)
                } finally {
                    endSave(epoch)
                }
                if (epoch != sessionEpoch) {
                    onComplete(false)
                    return@launch
                }

                when (result) {
                    is ApiResult.Success -> {
                        val merged = mergeProfileSaveResponse(
                            existing = existingProfile,
                            sent = request,
                            server = result.data,
                            liveVerified = verifiedNow,
                        )
                        _profileData.value = merged
                        _profileFetchFailed.value = false
                        _didResolveProfile.value = true
                        LocalCacheStore.saveUserProfile(canonicalEmail, merged)

                        stopAllOnboardingBackgroundTasksInternal(excludeJob = currentCoroutineContext()[Job])
                        hasAttemptedAutoSendForSession = false
                        lastFocusVerificationCheckMs = 0L
                        clearOnboardingDraftStorage(canonicalEmail)
                        clearProfileEditDraftStorage(canonicalEmail)
                        activeProfileEditEmailKey = null
                        _profileEditDraft.value = ProfileEditDraftState()

                        // Fresh-install What's New suppression BEFORE navigating Home (zero race)
                        suppressWhatsNewForFreshOnboarding(resolveActiveUid())

                        _completedOnboardingInThisSession.value = true
                        _armedPasskeyPromptAfterLogin.value = false
                        _showPasskeyPromotion.value = false
                        _isOnboardingInProgress.value = false
                        _onboardingDraft.value = OnboardingDraftState()

                        // Refresh in background for any server-computed fields (member status, etc.)
                        fetchProfile(canonicalEmail, force = true)
                        _onboardingRedirectHome.tryEmit(Unit)
                        onComplete(true)
                    }
                    is ApiResult.Error -> {
                        _onboardingDraft.update {
                            it.copy(errorMessage = result.message)
                        }
                        onComplete(false)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                if (epoch == sessionEpoch) {
                    _onboardingDraft.update {
                        it.copy(
                            errorMessage = "We couldn't save your profile. Please check your connection and try again.",
                        )
                    }
                }
                onComplete(false)
            } finally {
                val myJob = currentCoroutineContext()[Job]
                if (epoch == sessionEpoch && (onboardingCompleteJob == myJob || onboardingCompleteJob == null)) {
                    if (onboardingCompleteJob == myJob) {
                        onboardingCompleteJob = null
                    }
                    isOnboardingSubmitLocked = false
                    _onboardingDraft.update { it.copy(isSubmitting = false) }
                }
            }
        }
    }

    private fun suppressWhatsNewForFreshOnboarding(uid: String?) {
        val key = whatsNewSeenKey(uid)
        val candidate = SemVer.maxCanonical(
            BuildConfig.VERSION,
            repository.whatsNew.value?.version,
        ) ?: BuildConfig.VERSION
        try {
            val existing = localStorage.getItem(key)
            val best = SemVer.maxCanonical(existing, candidate) ?: candidate
            localStorage.setItem(key, best)
        } catch (_: Throwable) {
            // Non-critical storage write
        }
    }

    fun finishOnboarding() {
        stopAllOnboardingBackgroundTasks()
        hasAttemptedAutoSendForSession = false
        lastFocusVerificationCheckMs = 0L
        clearOnboardingDraftStorage()
        clearProfileEditDraftStorage()
        activeProfileEditEmailKey = null
        _profileEditDraft.value = ProfileEditDraftState()
        _isOnboardingInProgress.value = false
        _onboardingDraft.value = OnboardingDraftState()
    }

    fun beginProfileEdit(profile: UserProfileData?) {
        if (_profileEditDraft.value.isEditing) return
        val effectiveEmail = profile?.email?.takeIf { it.isNotBlank() } ?: _email.value
        if (hydrateProfileEditDraftIfPresent(effectiveEmail, profile)) {
            return
        }
        activeProfileEditEmailKey = resolveProfileEditEmailKey(effectiveEmail)
        val rawPhone = profile?.phone
        val initialDisplayPhone = if (isNonUsPhoneNumber(rawPhone)) {
            rawPhone.orEmpty()
        } else {
            normalizeNanpPhoneDigits(rawPhone)
        }
        val freshDraft = ProfileEditDraftState(
            isEditing = true,
            name = profile?.name ?: "",
            phone = initialDisplayPhone,
            initialPhoneRaw = rawPhone,
            phoneEdited = false,
            aboutMe = profile?.aboutMe ?: "",
            profileImageBitmap = profile?.profileImageBitmap,
            profileImageUrl = profile?.profileImageUrl,
            removeProfileImage = false,
            birthDate = profile?.birthDate,
            profession = profile?.profession ?: "",
            company = profile?.company ?: "",
            interestsText = profile?.interests?.joinToString(", ") ?: "",
            favoriteWinesText = profile?.favoriteWines?.joinToString(", ") ?: "",
            showDatePicker = false,
            bitmapToCrop = null,
        )
        _profileEditDraft.value = freshDraft
        persistOrClearProfileEditDraft(freshDraft, explicitEmail = effectiveEmail)
    }

    fun maybeAutoBeginNewUserEdit(profile: UserProfileData?) {
        if (autoOpenedEditForNewUser || _profileEditDraft.value.isEditing) return
        autoOpenedEditForNewUser = true
        beginProfileEdit(profile)
    }

    fun updateProfileEditDraft(transform: (ProfileEditDraftState) -> ProfileEditDraftState) {
        _profileEditDraft.update(transform)
        persistOrClearProfileEditDraft(_profileEditDraft.value)
    }

    fun discardProfileEdit() {
        cancelProfileImageDecode()
        clearProfileEditDraftStorage()
        activeProfileEditEmailKey = null
        _profileEditDraft.value = ProfileEditDraftState()
    }

    fun launchProfileImageDecode(
        decode: suspend () -> Bitmap,
        onSuccess: (Bitmap) -> Unit,
        onError: (String) -> Unit,
    ) {
        profileImageDecodeJob?.cancel()
        val epoch = sessionEpoch
        val decodeSeq = ++profileImageDecodeSeq
        profileImageDecodeJob = viewModelScope.launch {
            try {
                val bitmap = decode()
                if (epoch == sessionEpoch && decodeSeq == profileImageDecodeSeq) {
                    onSuccess(bitmap)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                if (epoch == sessionEpoch && decodeSeq == profileImageDecodeSeq) {
                    onError("Could not open this image. Please choose a PNG, JPEG, or WebP photo.")
                }
            }
        }
    }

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

    fun consumeJustLoggedIn() {
        _justLoggedIn.value = false
    }

    /**
     * Hides the passkey promotion dialog after successful passkey setup
     * without permanently persisting dismissal in localStorage.
     */
    fun closePasskeyPromotion() {
        _showPasskeyPromotion.value = false
        _armedPasskeyPromptAfterLogin.value = false
    }

    /**
     * Dismisses Passkey Prompt with a 30-day UID-scoped cooldown ("Not Now").
     */
    fun dismissPasskeyPromotion() {
        _showPasskeyPromotion.value = false
        _armedPasskeyPromptAfterLogin.value = false
        markPasskeyPromoNotNow(resolveActiveUid(), _email.value)
    }

    /**
     * Permanently opts out of Passkey Prompt for this UID ("Don't ask again").
     */
    fun dismissPasskeyPromotionPermanently() {
        _showPasskeyPromotion.value = false
        _armedPasskeyPromptAfterLogin.value = false
        markPasskeyPromoDontAskAgain(resolveActiveUid(), _email.value)
    }

    fun isPasskeyPromptSuppressedByUser(): Boolean =
        hasPasskeyPromoSuppressed(resolveActiveUid(), _email.value)


    init {
        maybeInitFirebaseAuthOnBoot()

        unregisterNetworkReconnect = NetworkMonitor.onReconnect {
            if (!authObserverRegistered && !isSigningIn && authJob?.isActive != true) {
                maybeInitFirebaseAuthOnBoot()
            } else if (_uiState.value is LoginUIState.Authenticated) {
                val currentEmail = _email.value
                val shouldRefetch = _profileFetchFailed.value ||
                    (_profileData.value == null && !_isOnboardingInProgress.value)
                if (currentEmail.isNotBlank() && shouldRefetch) {
                    fetchProfile(userEmail = currentEmail, force = true)
                }
                if (isVerificationStepForegrounded &&
                    _onboardingDraft.value.currentStep == STEP_VERIFY_EMAIL &&
                    !_onboardingDraft.value.emailVerified
                ) {
                    onVerificationStepForegrounded()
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
        if (authObserverRegistered || isSigningIn || wasAuthenticated || authJob?.isActive == true) {
            return
        }
        if (initAuthJob?.isActive == true) return
        initAuthJob = viewModelScope.launch {
            try {
                val shouldCheckAuth = try {
                    FirebaseBridge.hasPersistedSession().await<JsBoolean>().toBoolean()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    true
                }
                // Re-check after suspend: an explicit sign-in may have started or
                // completed while hasPersistedSession() was checking IndexedDB.
                if (authObserverRegistered ||
                    isSigningIn ||
                    wasAuthenticated ||
                    authJob?.isActive == true
                ) {
                    return@launch
                }
                if (shouldCheckAuth) {
                    runFirebaseAuthInit()
                } else {
                    // Brand-new anonymous visitor: avoid downloading Firebase Auth SDK (64 KiB)
                    // until user actually opens login/sign-up. Purge any orphaned caches at most
                    // once without advancing sessionEpoch (so reconnect ticks never wipe anonymous
                    // UI state or freeze in-flight logins, P3-AUTH-02).
                    if (!hasPerformedAnonymousBootCleanup) {
                        hasPerformedAnonymousBootCleanup = true
                        repository.clearUserSessionCaches()
                        DraftStorage.clearAllUserDrafts()
                        LocalCacheStore.clearAllUserCaches()
                    }
                    _isAuthReady.value = true
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                _isAuthReady.value = true
            }
        }
    }

    private suspend fun runFirebaseAuthInit() {
        var bridgeReady = false
        try {
            FirebaseBridge.waitUntilInitialized().await<JsAny?>()
            bridgeReady = true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            _isAuthReady.value = true
        }

        if (!bridgeReady) return

        try {
            if (!authObserverRegistered) {
                authObserverRegistered = true
                // Firebase Auth invokes observeAuthState immediately with the
                // persisted user (or null), so we avoid a duplicate getCurrentUser fetch.
                observeAuthState()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            authObserverRegistered = false
            _isAuthReady.value = true
        }
    }

    private fun observeAuthState() {
        FirebaseBridge.observeAuthState { user ->
            viewModelScope.launch {
                try {
                    if (user != null) {
                        if (isSigningIn) {
                            // signInWithCustomToken owns profile fetch + Authenticated emission
                            // atomically so observers never race mid-sign-in (AUTH-01).
                            return@launch
                        }
                        val firebaseUser = user.toSafeFirebaseUser()
                        val userEmail = firebaseUser?.email
                        if (!userEmail.isNullOrBlank()) {
                            val prevEmail = _email.value
                            val isAccountSwitch = wasAuthenticated && prevEmail.isNotBlank() &&
                                !prevEmail.equals(userEmail, ignoreCase = true)
                            if (isAccountSwitch) {
                                clearSessionState()
                            }
                            wasAuthenticated = true
                            _currentUid.value = firebaseUser.uid?.takeIf { it.isNotBlank() }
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
                        if (isSigningIn) {
                            // Explicit sign-in is in flight (e.g. initial null callback fired
                            // immediately upon registering onAuthStateChanged). Never bump
                            // sessionEpoch or wipe in-flight sign-in state (AUTH-01).
                        } else if (wasAuthenticated ||
                            _uiState.value is LoginUIState.Authenticated ||
                            _profileData.value != null
                        ) {
                            clearSessionState()
                        } else {
                            // Cold boot with no authenticated user: purge any lingering IndexedDB PII
                            // without wiping an email the user already started typing on LoginScreen
                            // or aborting an in-flight auth attempt (AUTH-11).
                            repository.clearUserSessionCaches()
                            DraftStorage.clearAllUserDrafts()
                            LocalCacheStore.clearAllUserCaches()
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    // Guard against WasmJs JsException / storage errors so _isAuthReady settles
                } finally {
                    _isAuthReady.value = true
                }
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
                    if (epoch != sessionEpoch || fetchSeq != profileFetchSeq) return@launch
                    if (cached != null && _profileData.value == null) {
                        _profileData.value = cached.data
                        hydrateProfileEditDraftIfPresent(userEmail, cached.data)
                        if (!cached.data.isEffectivelyOnboardingComplete) {
                            hydrateOnboardingDraftIfPresent(userEmail, cached.data)
                        }
                    }
                }
                if (!NetworkMonitor.isOnline.value) {
                    if (epoch == sessionEpoch && fetchSeq == profileFetchSeq) {
                        val currentProfile = _profileData.value
                        _profileFetchFailed.value = (currentProfile == null)
                        if (currentProfile != null) {
                            _didResolveProfile.value = true
                            hydrateProfileEditDraftIfPresent(userEmail, currentProfile)
                            if (!currentProfile.isEffectivelyOnboardingComplete) {
                                hydrateOnboardingDraftIfPresent(userEmail, currentProfile)
                            }
                        }
                    }
                    return@launch
                }
                when (val result = repository.fetchProfileResult(userEmail)) {
                    is ProfileFetchResult.Found -> {
                        if (epoch != sessionEpoch || fetchSeq != profileFetchSeq) return@launch
                        val prev = _profileData.value
                        val mergedProfile = result.profile.copy(
                            isOnboardingComplete = result.profile.isOnboardingComplete
                                ?: prev?.isOnboardingComplete,
                            isVerified = (result.profile.isVerified == true) ||
                                (prev?.isVerified == true) ||
                                resolveLiveAuthEmailVerified(),
                        )
                        _profileData.value = mergedProfile
                        _profileFetchFailed.value = false
                        _didResolveProfile.value = true
                        LocalCacheStore.saveUserProfile(userEmail, mergedProfile)
                        hydrateProfileEditDraftIfPresent(userEmail, mergedProfile)
                        if (mergedProfile.isEffectivelyOnboardingComplete) {
                            if (!_isOnboardingInProgress.value) {
                                clearOnboardingDraftStorage(userEmail)
                            }
                        } else {
                            hydrateOnboardingDraftIfPresent(userEmail, mergedProfile)
                        }
                    }
                    is ProfileFetchResult.NotFound -> {
                        if (epoch != sessionEpoch || fetchSeq != profileFetchSeq) return@launch
                        _profileData.value = null
                        _profileFetchFailed.value = false
                        _didResolveProfile.value = true
                        hydrateProfileEditDraftIfPresent(userEmail, null)
                        hydrateOnboardingDraftIfPresent(userEmail, null)
                    }
                    is ProfileFetchResult.NetworkError -> {
                        if (epoch != sessionEpoch || fetchSeq != profileFetchSeq) return@launch
                        val currentProfile = _profileData.value
                        _profileFetchFailed.value = (currentProfile == null)
                        // A-1/I-1: Never set didResolveProfile = true on initial online fetch failure
                        // when currentProfile == null!
                        if (currentProfile != null) {
                            _didResolveProfile.value = true
                            hydrateProfileEditDraftIfPresent(userEmail, currentProfile)
                            if (!currentProfile.isEffectivelyOnboardingComplete) {
                                hydrateOnboardingDraftIfPresent(userEmail, currentProfile)
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                if (epoch == sessionEpoch && fetchSeq == profileFetchSeq) {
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

    private fun buildUpdateRequestFromProfile(
        profile: UserProfileData,
        existing: UserProfileData? = _profileData.value,
        overrideOnboardingComplete: Boolean? = null,
    ): UpdateUserProfileRequest {
        val encodedBase64 = profile.profileImageBitmap?.let { bmp ->
            runCatching { encodeBitmapToJpegBase64(bmp, maxDim = 512, quality = 80) }.getOrNull()
        }
        val imageRemoved = profile.removeProfileImage == true
        val resolvedImageUrl = when {
            imageRemoved -> null
            encodedBase64 != null -> ""
            else -> profile.profileImageUrl
        }
        val canonicalEmail = resolveLiveAuthEmail()
            ?: profile.email?.takeIf { it.isNotBlank() }
            ?: existing?.email?.takeIf { it.isNotBlank() }
            ?: _email.value
        val computedOnboarding = overrideOnboardingComplete ?: computeOnboardingComplete(
            existingComplete = existing?.isOnboardingComplete ?: profile.isOnboardingComplete,
            name = profile.name,
            phone = profile.phone,
            isVerified = (profile.isVerified == true) ||
                (existing?.isVerified == true) ||
                resolveLiveAuthEmailVerified(),
        )
        return UpdateUserProfileRequest(
            name = profile.name?.trim()?.ifBlank { null },
            email = canonicalEmail,
            phone = profile.phone?.trim()?.ifBlank { null },
            aboutMe = profile.aboutMe,
            birthDate = profile.birthDate,
            profession = profile.profession?.trim()?.ifBlank { null },
            company = profile.company?.trim()?.ifBlank { null },
            interests = profile.interests,
            favoriteWines = profile.favoriteWines,
            profileImageBitmap = encodedBase64,
            profileImageUrl = resolvedImageUrl,
            removeProfileImage = if (imageRemoved) true else null,
            isOnboardingComplete = computedOnboarding,
            eventRsvps = profile.eventRsvps ?: existing?.eventRsvps,
            notificationPreferences = profile.notificationPreferences
                ?: existing?.notificationPreferences,
        )
    }

    private fun mergeProfileSaveResponse(
        existing: UserProfileData?,
        sent: UpdateUserProfileRequest,
        server: UserProfileData?,
        liveVerified: Boolean,
    ): UserProfileData {
        val imageRemoved = sent.removeProfileImage == true
        val mergedAvatarUrl = when {
            imageRemoved -> null
            !server?.profileImageUrl.isNullOrBlank() -> server.profileImageUrl
            !sent.profileImageUrl.isNullOrBlank() -> sent.profileImageUrl
            else -> existing?.profileImageUrl
        }
        val mergedVerified = (server?.isVerified == true) ||
            (existing?.isVerified == true) ||
            liveVerified
        val mergedComplete = server?.isOnboardingComplete
            ?: server?.profileComplete
            ?: sent.isOnboardingComplete
            ?: existing?.isOnboardingComplete
        return UserProfileData(
            name = server?.name ?: sent.name,
            email = server?.email ?: sent.email ?: existing?.email,
            phone = server?.phone ?: sent.phone,
            aboutMe = if (sent.aboutMe == null && server?.aboutMe == null) null
                else server?.aboutMe ?: sent.aboutMe,
            profileImageBitmap = null,
            profileImageUrl = mergedAvatarUrl,
            removeProfileImage = null,
            birthDate = if (sent.birthDate == null && server?.birthDate == null) null
                else server?.birthDate ?: sent.birthDate,
            isVerified = mergedVerified,
            isMember = server?.isMember ?: existing?.isMember ?: false,
            hasPassword = server?.hasPassword ?: existing?.hasPassword ?: false,
            hasPasskey = server?.hasPasskey ?: existing?.hasPasskey ?: false,
            passkeyCount = if ((server?.passkeyCount ?: 0) > 0) {
                server?.passkeyCount ?: 0
            } else {
                existing?.passkeyCount ?: 0
            },
            passkeys = if (!server?.passkeys.isNullOrEmpty()) {
                server.passkeys
            } else {
                existing?.passkeys.orEmpty()
            },
            eventRsvps = server?.eventRsvps?.takeIf { it.isNotEmpty() }
                ?: sent.eventRsvps
                ?: existing?.eventRsvps
                ?: emptyMap(),
            blockedEmails = server?.blockedEmails?.takeIf { it.isNotEmpty() }
                ?: existing?.blockedEmails
                ?: emptyList(),
            profession = if (sent.profession == null && server?.profession == null) null
                else server?.profession ?: sent.profession,
            company = if (sent.company == null && server?.company == null) null
                else server?.company ?: sent.company,
            interests = if (sent.interests == null && server?.interests == null) null
                else server?.interests ?: sent.interests,
            favoriteWines = if (sent.favoriteWines == null && server?.favoriteWines == null) null
                else server?.favoriteWines ?: sent.favoriteWines,
            profileComplete = mergedComplete,
            isOnboardingComplete = mergedComplete,
            notificationPreferences = server?.notificationPreferences
                ?: sent.notificationPreferences
                ?: existing?.notificationPreferences
                ?: NotificationPreferences(),
        )
    }

    fun saveProfile(
        userProfileData: UserProfileData,
        skipOptimisticUpdate: Boolean = false,
        onResult: (Boolean) -> Unit
    ) {
        invalidateInFlightProfileFetch()
        cancelProfileImageDecode()
        val epoch = sessionEpoch
        val saveSeq = ++profileSaveSeq
        viewModelScope.launch {
            val previousProfile = _profileData.value
            val imageChanged = userProfileData.profileImageBitmap != null ||
                userProfileData.removeProfileImage == true
            val liveVerified = (userProfileData.isVerified == true) ||
                (previousProfile?.isVerified == true) ||
                resolveLiveAuthEmailVerified()
            val computedOnboarding = computeOnboardingComplete(
                existingComplete = previousProfile?.isOnboardingComplete
                    ?: userProfileData.isOnboardingComplete,
                name = userProfileData.name,
                phone = userProfileData.phone,
                isVerified = liveVerified,
            )
            val request = buildUpdateRequestFromProfile(
                profile = userProfileData,
                existing = previousProfile,
                overrideOnboardingComplete = computedOnboarding,
            )
            val shouldOptimisticallyUpdate = !imageChanged && !skipOptimisticUpdate
            val optimisticLocal = mergeProfileSaveResponse(
                existing = previousProfile,
                sent = request,
                server = null,
                liveVerified = liveVerified,
            )
            if (shouldOptimisticallyUpdate) {
                _profileData.value = optimisticLocal
            }
            beginSave()
            try {
                val result = repository.saveProfileToServer(request)
                val success = result is ApiResult.Success
                if (epoch != sessionEpoch) {
                    onResult(false)
                    return@launch
                }
                if (result is ApiResult.Success) {
                    invalidateInFlightProfileFetch()
                    val targetEmail = request.email
                        ?.takeIf { it.isNotBlank() }
                        ?: _email.value
                    clearProfileEditDraftStorage(targetEmail)
                    if (_isOnboardingInProgress.value) {
                        clearOnboardingDraftStorage(targetEmail)
                        activeProfileEditEmailKey = null
                        _profileEditDraft.value = ProfileEditDraftState()
                    }
                    val merged = mergeProfileSaveResponse(
                        existing = previousProfile,
                        sent = request,
                        server = result.data,
                        liveVerified = liveVerified,
                    )
                    if (imageChanged && targetEmail.isNotBlank() &&
                        result.data?.profileImageUrl.isNullOrBlank() &&
                        request.removeProfileImage != true
                    ) {
                        // Avoid flashing null avatar before refreshed URL arrives (AUTH-05).
                        val refreshed = try {
                            repository.fetchProfileResult(targetEmail)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Throwable) {
                            ProfileFetchResult.NetworkError
                        }
                        if (epoch != sessionEpoch) {
                            onResult(false)
                            return@launch
                        }
                        when (refreshed) {
                            is ProfileFetchResult.Found -> {
                                val cleanRefreshed = refreshed.profile.copy(
                                    profileImageBitmap = null,
                                    removeProfileImage = null,
                                    isOnboardingComplete = refreshed.profile.isOnboardingComplete
                                        ?: merged.isOnboardingComplete,
                                )
                                _profileData.value = cleanRefreshed
                                _profileFetchFailed.value = false
                                _didResolveProfile.value = true
                                LocalCacheStore.saveUserProfile(targetEmail, cleanRefreshed)
                            }
                            else -> {
                                _profileData.value = merged
                                _profileFetchFailed.value = false
                                _didResolveProfile.value = true
                                LocalCacheStore.saveUserProfile(targetEmail, merged)
                            }
                        }
                    } else {
                        _profileData.value = merged
                        _profileFetchFailed.value = false
                        _didResolveProfile.value = true
                        if (targetEmail.isNotBlank()) {
                            LocalCacheStore.saveUserProfile(targetEmail, merged)
                        }
                        if (targetEmail.isNotBlank() &&
                            merged.isEffectivelyOnboardingComplete &&
                            previousProfile?.isEffectivelyOnboardingComplete != true
                        ) {
                            fetchProfile(targetEmail, force = true)
                        }
                    }
                } else if (shouldOptimisticallyUpdate && saveSeq == profileSaveSeq) {
                    _profileData.value = previousProfile
                }
                if (epoch != sessionEpoch) {
                    onResult(false)
                    return@launch
                }
                onResult(success)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                if (epoch == sessionEpoch &&
                    shouldOptimisticallyUpdate &&
                    saveSeq == profileSaveSeq
                ) {
                    _profileData.value = previousProfile
                }
                onResult(false)
            } finally {
                endSave(epoch)
            }
        }
    }

    suspend fun signInWithCustomToken(token: String, email: String) {
        val normalizedEmail = normalizeAuthEmail(email)
        if (normalizedEmail.isBlank()) return
        // Clear any prior user's profile/blocked/IndexedDB caches before signing in,
        // while preserving the typed email so a failure doesn't erase the user's input (AUTH-11),
        // and without self-cancelling the calling authJob coroutine.
        clearSessionState(preserveEmail = normalizedEmail, cancelAuthJob = false)
        isSigningIn = true
        _uiState.value = LoginUIState.Loading
        val epoch = sessionEpoch
        val fetchSeq = ++profileFetchSeq
        inFlightProfileEmail = normalizedEmail
        _isFetchingProfile.value = true
        try {
            // Recover gracefully if initial boot happened offline before Firebase Auth loaded
            FirebaseBridge.waitUntilInitialized().await<JsAny?>()
            if (!authObserverRegistered) {
                authObserverRegistered = true
                observeAuthState()
            }
            if (epoch != sessionEpoch) return

            val signedInUser = FirebaseBridge.signInWithCustomToken(token)
                .await<JsAny?>().toSafeFirebaseUser()
            if (epoch != sessionEpoch) return
            wasAuthenticated = true
            _currentUid.value = signedInUser?.uid?.takeIf { it.isNotBlank() }
                ?: resolveActiveUid()

            val profileResult = try {
                repository.fetchProfileResult(normalizedEmail)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                ProfileFetchResult.NetworkError
            }
            when (profileResult) {
                is ProfileFetchResult.Found -> {
                    if (epoch != sessionEpoch) return
                    val merged = profileResult.profile.copy(
                        isVerified = (profileResult.profile.isVerified == true) ||
                            (signedInUser?.emailVerified == true),
                    )
                    _profileData.value = merged
                    _profileFetchFailed.value = false
                    _didResolveProfile.value = true
                    LocalCacheStore.saveUserProfile(normalizedEmail, merged)
                }
                is ProfileFetchResult.NotFound -> {
                    if (epoch != sessionEpoch) return
                    _profileData.value = null
                    _profileFetchFailed.value = false
                    _didResolveProfile.value = true
                }
                is ProfileFetchResult.NetworkError -> {
                    if (epoch != sessionEpoch) return
                    val cached = LocalCacheStore.loadUserProfile(normalizedEmail)
                    if (epoch != sessionEpoch) return
                    if (cached != null) {
                        _profileData.value = cached.data
                        _didResolveProfile.value = true
                    }
                    _profileFetchFailed.value = (_profileData.value == null)
                }
            }
            if (epoch != sessionEpoch) return
            setEmail(normalizedEmail)
            _justLoggedIn.value = true
            registerFcmTokenIfPermitted(normalizedEmail)
            _uiState.value = LoginUIState.Authenticated
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            if (epoch == sessionEpoch) {
                _uiState.value = LoginUIState.Error(
                    "Sign in failed: ${t.safeErrorMessage("Please try again.")}"
                )
            }
        } finally {
            if (epoch == sessionEpoch) {
                isSigningIn = false
            }
            if (fetchSeq == profileFetchSeq) {
                if (inFlightProfileEmail.equals(normalizedEmail, ignoreCase = true)) {
                    inFlightProfileEmail = null
                }
                _isFetchingProfile.value = false
            }
        }
    }

    fun registerPasskeyV2(email: String) {
        val normalizedEmail = normalizeAuthEmail(email)
        if (!isValidEmailFormat(normalizedEmail)) {
            _uiState.value = LoginUIState.Error("Enter a valid email address")
            return
        }
        if (_uiState.value is LoginUIState.Loading || authJob?.isActive == true) return
        val epoch = sessionEpoch
        authJob = viewModelScope.launch {
            _uiState.value = LoginUIState.Loading
            try {
                when (val result = repository.generatePasskeyRegistrationOptions(normalizedEmail)) {
                    is ApiResult.Error -> {
                        if (epoch == sessionEpoch) {
                            _uiState.value = LoginUIState.Error(result.message)
                        }
                    }
                    is ApiResult.Success -> {
                        if (epoch != sessionEpoch) return@launch
                        val options = result.data

                        cancelPasskeySignalSync()
                        val bridgeReady = awaitWebAuthnBridgeReady()
                        if (epoch != sessionEpoch) return@launch
                        if (!bridgeReady) {
                            throw IllegalStateException("Passkey bridge failed to load")
                        }
                        cancelPasskeySignalSync()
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
                            userVerification = options.authenticatorSelection.userVerification,
                            pubKeyCredParamsJson = encodePubKeyCredParams(options.pubKeyCredParams),
                        ).await<PublicKeyCredential>()

                        if (epoch != sessionEpoch) return@launch
                        val registrationResponse = credential.toRegistrationResponse()

                        val verificationResponse: ApiResult<FirebaseAuthResponse> =
                            repository.verifyPasskeyRegistrationWithToken(
                                registrationResponse, normalizedEmail)
                        if (epoch != sessionEpoch) return@launch
                        if (verificationResponse is ApiResult.Success) {
                            signInWithCustomToken(verificationResponse.data.token, normalizedEmail)
                        } else {
                            val msg = (verificationResponse as? ApiResult.Error)?.message
                                ?: "Passkey registration failed"
                            _uiState.value = LoginUIState.Error(msg)
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                if (epoch == sessionEpoch) {
                    _uiState.value = LoginUIState.Error(
                        "Error during registration: ${t.safeErrorMessage("Registration cancelled or failed")}"
                    )
                }
            }
        }
    }

    fun authenticateWithPasskeyV2(email: String) {
        val normalizedEmail = normalizeAuthEmail(email)
        if (!isValidEmailFormat(normalizedEmail)) {
            _uiState.value = LoginUIState.Error("Enter a valid email address")
            return
        }
        if (_uiState.value is LoginUIState.Loading || authJob?.isActive == true) return
        val epoch = sessionEpoch
        authJob = viewModelScope.launch {
            _uiState.value = LoginUIState.Loading
            try {
                when (val result = repository.generatePasskeyAuthenticationOptions(normalizedEmail)) {
                    is ApiResult.Error -> {
                        if (epoch == sessionEpoch) {
                            _uiState.value = LoginUIState.Error(result.message)
                        }
                    }
                    is ApiResult.Success -> {
                        if (epoch != sessionEpoch) return@launch
                        val options = result.data

                        cancelPasskeySignalSync()
                        val bridgeReady = awaitWebAuthnBridgeReady()
                        if (epoch != sessionEpoch) return@launch
                        if (!bridgeReady) {
                            throw IllegalStateException("Passkey bridge failed to load")
                        }
                        val allowCredentialIds = options.allowCredentials?.joinToString(
                            ",", "[", "]") {
                            "\"" + it.id.toBase64Url() + "\""
                        } ?: "[]"

                        cancelPasskeySignalSync()
                        val credential = myWebAuthnBridge.startAuthentication(
                            challenge = options.challenge,
                            rpId = options.rpId,
                            timeout = options.timeout ?: 60000,
                            userVerification = options.userVerification,
                            allowCredentialIds = allowCredentialIds
                        ).await<PublicKeyCredential>()

                        if (epoch != sessionEpoch) return@launch
                        val authenticationResponse = credential.toAuthenticationResponse()

                        val verificationResponse: ApiResult<FirebaseAuthResponse> =
                            repository.verifyPasskeyAuthenticationWithToken(
                                authenticationResponse, normalizedEmail)
                        if (epoch != sessionEpoch) return@launch
                        if (verificationResponse is ApiResult.Success) {
                            signInWithCustomToken(verificationResponse.data.token, normalizedEmail)
                        } else {
                            val msg = (verificationResponse as? ApiResult.Error)?.message
                                ?: "Passkey authentication failed"
                            _uiState.value = LoginUIState.Error(msg)
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                if (epoch == sessionEpoch) {
                    _uiState.value = LoginUIState.Error(
                        "Error during authentication: ${t.safeErrorMessage("Authentication cancelled or failed")}"
                    )
                }
            }
        }
    }

    fun registerWithEmailPassword(email: String, password: String) {
        val normalizedEmail = normalizeAuthEmail(email)
        if (!isValidEmailFormat(normalizedEmail)) {
            _uiState.value = LoginUIState.Error("Enter a valid email address")
            return
        }
        if (password.isBlank()) return
        if (_uiState.value is LoginUIState.Loading || authJob?.isActive == true) return
        val epoch = sessionEpoch
        authJob = viewModelScope.launch {
            _uiState.value = LoginUIState.Loading
            try {
                val result = repository.registerWithEmailPassword(
                    EmailPasswordRequest(normalizedEmail, password)
                )
                if (epoch != sessionEpoch) return@launch
                when (result) {
                    is ApiResult.Success -> {
                        signInWithCustomToken(result.data.token, normalizedEmail)
                    }
                    is ApiResult.Error -> {
                        _uiState.value = LoginUIState.Error(result.message)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                if (epoch == sessionEpoch) {
                    _uiState.value = LoginUIState.Error(t.safeErrorMessage("Registration failed. Please try again."))
                }
            }
        }
    }

    fun signInWithEmailPassword(email: String, password: String) {
        val normalizedEmail = normalizeAuthEmail(email)
        if (!isValidEmailFormat(normalizedEmail)) {
            _uiState.value = LoginUIState.Error("Enter a valid email address")
            return
        }
        if (password.isBlank()) return
        if (_uiState.value is LoginUIState.Loading || authJob?.isActive == true) return
        val epoch = sessionEpoch
        authJob = viewModelScope.launch {
            _uiState.value = LoginUIState.Loading
            try {
                val result = repository.signInWithEmailPassword(
                    EmailPasswordRequest(normalizedEmail, password)
                )
                if (epoch != sessionEpoch) return@launch
                when (result) {
                    is ApiResult.Success -> {
                        signInWithCustomToken(result.data.token, normalizedEmail)
                        // Arm Passkey Upgrade Prompt ONLY on returning password sign-in;
                        // AppNavigation evaluates strict startup interstitial priority & settle gate.
                        if (_uiState.value is LoginUIState.Authenticated) {
                            val profile = _profileData.value
                            val uid = resolveActiveUid()
                            if (!hasPasskeyPromoSuppressed(uid, normalizedEmail) &&
                                profile != null &&
                                profile.nonRestorePasskeyCount == 0
                            ) {
                                _armedPasskeyPromptAfterLogin.value = true
                                _showPasskeyPromotion.value = true
                            }
                        }
                    }
                    is ApiResult.Error -> {
                        _uiState.value = LoginUIState.Error(result.message)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                if (epoch == sessionEpoch) {
                    _uiState.value = LoginUIState.Error(t.safeErrorMessage("Sign in failed. Please try again."))
                }
            }
        }
    }

    fun linkPasswordToAccount(password: String, onResult: (Boolean) -> Unit) {
        val epoch = sessionEpoch
        val email = _email.value
        if (email.isBlank() || password.isBlank()) {
            onResult(false)
            return
        }
        viewModelScope.launch {
            try {
                val success = repository.linkPasswordToAccount(EmailPasswordRequest(email, password))
                if (epoch != sessionEpoch) {
                    onResult(false)
                    return@launch
                }
                if (success) {
                    fetchProfile(email, force = true)
                }
                onResult(success)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                onResult(false)
            }
        }
    }

    fun changePassword(
        currentPassword: String?,
        newPassword: String,
        onResult: (Boolean, String?) -> Unit
    ) {
        val epoch = sessionEpoch
        val email = _email.value
        if (email.isBlank()) {
            onResult(false, "Unable to identify your account email.")
            return
        }
        if (currentPassword.isNullOrBlank()) {
            onResult(false, "Current password is required.")
            return
        }
        if (newPassword.length < 6) {
            onResult(false, "New password must be at least 6 characters.")
            return
        }
        viewModelScope.launch {
            try {
                when (val result = repository.changePassword(
                    ChangePasswordRequest(
                        email = email,
                        oldPassword = currentPassword,
                        newPassword = newPassword,
                    )
                )) {
                    is ApiResult.Success -> {
                        if (epoch == sessionEpoch) onResult(true, null)
                        else onResult(false, null)
                    }
                    is ApiResult.Error -> {
                        if (epoch == sessionEpoch) onResult(false, result.message)
                        else onResult(false, null)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                if (epoch == sessionEpoch) onResult(false, t.message)
                else onResult(false, null)
            }
        }
    }

    fun sendPasswordResetEmail(email: String, onResult: (Boolean) -> Unit = {}) {
        val normalized = normalizeAuthEmail(email)
        if (!isValidEmailFormat(normalized)) {
            _passwordResetError.value = "Enter a valid email address"
            onResult(false)
            return
        }
        if (_isSendingPasswordReset.value) return
        val epoch = sessionEpoch
        viewModelScope.launch {
            _isSendingPasswordReset.value = true
            _passwordResetError.value = null
            _passwordResetSent.value = false
            try {
                val success = repository.sendPasswordResetEmail(normalized)
                if (epoch != sessionEpoch) {
                    onResult(false)
                    return@launch
                }
                if (success) {
                    _passwordResetSent.value = true
                } else {
                    _passwordResetError.value =
                        "Could not send reset email. Check the address and your connection."
                }
                onResult(success)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                if (epoch == sessionEpoch) {
                    _passwordResetError.value =
                        "Could not send reset email. Check the address and your connection."
                }
                onResult(false)
            } finally {
                if (epoch == sessionEpoch) {
                    _isSendingPasswordReset.value = false
                }
            }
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
        if (_uiState.value !is LoginUIState.Loading) {
            _uiState.value = LoginUIState.Idle
        }
    }

    fun checkIsNewUser(isNewUser: Boolean) {
        _isNewUser.value = isNewUser
    }

    private var isLoggingOut = false

    suspend fun logout() {
        if (isLoggingOut) return
        isLoggingOut = true
        _isLoggingOutState.value = true
        try {
            // Snapshot email/FCM token and clear local UI/session state immediately so
            // slow or offline FCM unregistration never leaves the user looking logged in (AUTH-20).
            val currentEmail = _email.value
            val currentToken = _fcmToken.value
            clearSessionState()
            val logoutEpoch = sessionEpoch

            if (NetworkMonitor.isOnline.value &&
                currentEmail.isNotBlank() &&
                !currentToken.isNullOrBlank()
            ) {
                try {
                    withTimeoutOrNull(1500L) {
                        unRegisterFcmInstanceId(
                            fcmToken = currentToken,
                            email = currentEmail
                        )
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                }
            }

            if (sessionEpoch == logoutEpoch) {
                try {
                    firebaseSignOut()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                }
            }
        } finally {
            isLoggingOut = false
            _isLoggingOutState.value = false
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

    fun restoreProfileSnapshot(
        snapshot: UserProfileData?,
        expectedEpoch: Long? = null,
    ) {
        if (snapshot == null) return
        if (_uiState.value !is LoginUIState.Authenticated) return
        if (expectedEpoch != null && expectedEpoch != sessionEpoch) return
        val currentProfile = _profileData.value
        val currentEmail = currentProfile?.email?.takeIf { it.isNotBlank() }
            ?: _email.value.takeIf { it.isNotBlank() }
        val snapshotEmail = snapshot.email?.takeIf { it.isNotBlank() }
        if (currentEmail != null &&
            snapshotEmail != null &&
            !currentEmail.equals(snapshotEmail, ignoreCase = true)
        ) {
            return
        }
        val pendingIdx = pendingRsvpRollbacks.indexOfLast {
            it.snapshot === snapshot || it.snapshot == snapshot
        }
        if (pendingIdx >= 0) {
            val entry = pendingRsvpRollbacks.removeAt(pendingIdx)
            _profileData.value = applyTargetedRsvpRollback(
                current = currentProfile ?: snapshot,
                eventId = entry.eventId,
                previousRsvp = entry.previousRsvp,
            )
        } else if (currentProfile != null) {
            _profileData.value = snapshot
        }
    }

    fun saveRsvpInProfile(
        rsvp: RSVPRequest,
        expectedEpoch: Long? = null,
        onResult: (Boolean) -> Unit
    ) {
        if (_uiState.value !is LoginUIState.Authenticated ||
            (expectedEpoch != null && expectedEpoch != sessionEpoch)
        ) {
            onResult(false)
            return
        }
        val oldProfile = _profileData.value ?: run {
            onResult(false)
            return
        }
        invalidateInFlightProfileFetch()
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
            beginSave()
            try {
                val success = repository.saveProfileToServer(
                    buildUpdateRequestFromProfile(updatedProfile, existing = oldProfile)
                ) is ApiResult.Success
                if (epoch != sessionEpoch) {
                    onResult(false)
                    return@launch
                }
                if (success) {
                    invalidateInFlightProfileFetch()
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
            } catch (_: Throwable) {
                if (epoch == sessionEpoch) {
                    _profileData.value = applyTargetedRsvpRollback(
                        current = _profileData.value,
                        eventId = rsvp.eventId,
                        previousRsvp = previousRsvp,
                    )
                }
                onResult(false)
            } finally {
                endSave(epoch)
            }
        }
    }

    fun removeRsvpFromProfile(
        eventId: Long,
        expectedEpoch: Long? = null,
        onResult: (Boolean) -> Unit
    ) {
        if (_uiState.value !is LoginUIState.Authenticated ||
            (expectedEpoch != null && expectedEpoch != sessionEpoch)
        ) {
            onResult(false)
            return
        }
        val oldProfile = _profileData.value ?: run {
            onResult(false)
            return
        }
        invalidateInFlightProfileFetch()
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
            beginSave()
            try {
                val success = repository.saveProfileToServer(
                    buildUpdateRequestFromProfile(updatedProfile, existing = oldProfile)
                ) is ApiResult.Success
                if (epoch != sessionEpoch) {
                    onResult(false)
                    return@launch
                }
                if (success) {
                    invalidateInFlightProfileFetch()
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
            } catch (_: Throwable) {
                if (epoch == sessionEpoch) {
                    _profileData.value = applyTargetedRsvpRollback(
                        current = _profileData.value,
                        eventId = eventId,
                        previousRsvp = previousRsvp,
                    )
                }
                onResult(false)
            } finally {
                endSave(epoch)
            }
        }
    }

    fun requestNotificationPermissionAndGetToken() {
        val epoch = sessionEpoch
        viewModelScope.launch {
            try {
                val permissionResultJsAny: JsAny? =
                    FirebaseBridge.requestNotificationPermission().await<JsAny?>()
                if (epoch != sessionEpoch) return@launch
                val permissionResult = permissionResultJsAny?.unsafeCast<JsAny>()

                if (permissionResult.toString() == "granted") {
                    getAndRegisterFcmToken()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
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
        val epoch = sessionEpoch
        if (targetEmail.isNotBlank()) {
            inFlightFcmEmail = targetEmail
        }
        viewModelScope.launch {
            try {
                val tokenJsAny: JsAny? = FirebaseBridge.getFcmToken().await<JsAny?>()
                if (epoch != sessionEpoch) return@launch
                val token = tokenJsAny?.unsafeCast<JsAny>()
                val tokenStr = token?.toString()
                if (token != null && !tokenStr.isNullOrBlank() && tokenStr != "null") {
                    _fcmToken.value = tokenStr
                    val currentEmail = targetEmail.ifBlank { email.value }
                    if (currentEmail.isNotBlank() && epoch == sessionEpoch) {
                        lastRegisteredFcmEmail = currentEmail
                        registerFcmInstanceId(tokenStr, currentEmail, epoch)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                println("[AuthVM] FCM token registration failed: ${t.message}")
            } finally {
                if (epoch == sessionEpoch &&
                    inFlightFcmEmail.equals(targetEmail, ignoreCase = true)
                ) {
                    inFlightFcmEmail = null
                }
            }
        }
    }

    private fun registerFcmInstanceId(token: String, emailAddr: String, epoch: Long) {
        viewModelScope.launch {
            if (epoch != sessionEpoch) return@launch
            try {
                val requestBody = FcmInstanceRegistrationRequest(
                    instanceId = token,
                    email = emailAddr,
                    platform = "web",
                    appVersion = BuildConfig.VERSION,
                    deviceModel = try { FirebaseBridge.getBrowserName() } catch (_: Throwable) { null },
                    osVersion = try { FirebaseBridge.getOsName() } catch (_: Throwable) { null },
                )
                val request = repository.registerFcmInstanceId(requestBody)
                if (!request) {
                    println("[AuthVM] registerFcmInstanceId returned false")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                println("[AuthVM] registerFcmInstanceId failed: ${t.message}")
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

    private suspend fun firebaseSignOut(): JsAny? =
        FirebaseBridge.signOut().await<JsAny?>()

    fun sendVerificationEmail(
        email: String,
        onResult: (SendVerificationResult) -> Unit,
    ) {
        val targetEmail = resolveLiveAuthEmail()?.takeIf { it.isNotBlank() }
            ?: email.trim().takeIf { it.isNotBlank() }
            ?: _email.value.trim()
        if (targetEmail.isBlank()) {
            onResult(
                SendVerificationResult.Error(
                    message = "No account email is available to verify.",
                )
            )
            return
        }
        if (!NetworkMonitor.isOnline.value) {
            onResult(
                SendVerificationResult.Error(
                    message = "An internet connection is required to send a verification email.",
                    code = "auth/network-request-failed",
                )
            )
            return
        }
        val currentRemaining = remainingCooldownSeconds(profileResendCooldownEndMs, nowMsProvider())
        if (currentRemaining > 0) {
            startProfileResendCooldownTimer(profileResendCooldownEndMs)
            onResult(
                SendVerificationResult.RateLimited(
                    retryAfterSeconds = currentRemaining,
                    message = "Please wait ${formatResendCooldown(currentRemaining)} before requesting another verification email.",
                )
            )
            return
        }
        if (_isSendingVerificationEmail.value || profileVerificationSendJob?.isActive == true) {
            return
        }
        _isSendingVerificationEmail.value = true
        val epoch = sessionEpoch
        profileVerificationSendJob = viewModelScope.launch {
            try {
                val result = withTimeoutOrNull(10_000L) {
                    repository.sendEmailVerification(targetEmail)
                }
                if (epoch != sessionEpoch) return@launch
                when (result) {
                    is SendVerificationResult.Sent -> {
                        val cooldownEnd = nowMsProvider() + RESEND_COOLDOWN_SECONDS * 1_000L
                        startProfileResendCooldownTimer(cooldownEnd)
                        onResult(SendVerificationResult.Sent)
                    }
                    is SendVerificationResult.AlreadyVerified -> {
                        val synced = syncLiveEmailVerificationForProfileInternal(
                            epoch = epoch,
                            fallbackEmail = targetEmail,
                        )
                        if (!synced && epoch == sessionEpoch) {
                            forceRefreshVerifiedIdToken()
                            if (epoch != sessionEpoch) return@launch
                            when (val profileRes = repository.fetchProfileResult(targetEmail)) {
                                is ProfileFetchResult.Found -> {
                                    if (epoch != sessionEpoch) return@launch
                                    _profileData.value = profileRes.profile
                                    _profileFetchFailed.value = false
                                    _didResolveProfile.value = true
                                    LocalCacheStore.saveUserProfile(targetEmail, profileRes.profile)
                                    if (profileRes.profile.isVerified == true) {
                                        _onboardingDraft.update { it.copy(emailVerified = true) }
                                    }
                                }
                                else -> fetchProfile(targetEmail, force = true)
                            }
                        }
                        if (epoch == sessionEpoch) {
                            onResult(SendVerificationResult.AlreadyVerified)
                        }
                    }
                    is SendVerificationResult.RateLimited -> {
                        val cooldownSecs = (result.retryAfterSeconds ?: RESEND_COOLDOWN_SECONDS)
                            .coerceIn(RESEND_COOLDOWN_SECONDS, MAX_RESEND_COOLDOWN_SECONDS)
                        val cooldownEnd = nowMsProvider() + cooldownSecs * 1_000L
                        startProfileResendCooldownTimer(cooldownEnd)
                        onResult(
                            SendVerificationResult.RateLimited(
                                retryAfterSeconds = cooldownSecs,
                                message = result.message,
                            )
                        )
                    }
                    is SendVerificationResult.SessionRevoked -> {
                        val mapped = mapFirebaseVerificationError(
                            code = result.code ?: "auth/user-token-expired",
                            message = result.message,
                            isOnline = NetworkMonitor.isOnline.value,
                        )
                        handleVerificationSessionRevoked(mapped.userMessage)
                        onResult(
                            SendVerificationResult.SessionRevoked(
                                code = result.code,
                                message = mapped.userMessage,
                            )
                        )
                    }
                    is SendVerificationResult.Error -> {
                        val mapped = mapFirebaseVerificationError(
                            code = result.code,
                            message = result.message,
                            isOnline = NetworkMonitor.isOnline.value,
                        )
                        when (mapped.kind) {
                            VerificationErrorKind.RATE_LIMITED -> {
                                val cooldownEnd = nowMsProvider() + RESEND_COOLDOWN_SECONDS * 1_000L
                                startProfileResendCooldownTimer(cooldownEnd)
                                onResult(
                                    SendVerificationResult.RateLimited(
                                        retryAfterSeconds = RESEND_COOLDOWN_SECONDS,
                                        message = mapped.userMessage,
                                    )
                                )
                            }
                            VerificationErrorKind.SESSION_REVOKED -> {
                                handleVerificationSessionRevoked(mapped.userMessage)
                                onResult(
                                    SendVerificationResult.SessionRevoked(
                                        code = result.code,
                                        message = mapped.userMessage,
                                    )
                                )
                            }
                            else -> onResult(
                                SendVerificationResult.Error(
                                    message = mapped.userMessage,
                                    code = result.code,
                                )
                            )
                        }
                    }
                    null -> onResult(
                        SendVerificationResult.Error(
                            message = "Verification email request timed out. Please try again.",
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                if (epoch != sessionEpoch) return@launch
                val mapped = mapFirebaseVerificationError(
                    code = extractFirebaseErrorCode(t),
                    message = extractFirebaseErrorMessage(t),
                    isOnline = NetworkMonitor.isOnline.value,
                )
                if (mapped.kind == VerificationErrorKind.SESSION_REVOKED) {
                    handleVerificationSessionRevoked(mapped.userMessage)
                    onResult(
                        SendVerificationResult.SessionRevoked(
                            code = extractFirebaseErrorCode(t),
                            message = mapped.userMessage,
                        )
                    )
                } else {
                    onResult(SendVerificationResult.Error(message = mapped.userMessage))
                }
            } finally {
                val myJob = currentCoroutineContext()[Job]
                if (epoch == sessionEpoch && profileVerificationSendJob == myJob) {
                    profileVerificationSendJob = null
                    _isSendingVerificationEmail.value = false
                }
            }
        }
    }

    /**
     * Reloads live Firebase Auth verification status on ProfilePage mount or
     * foreground return (`visibilitychange` / `window.focus`), deduplicated across
     * concurrent triggers, mapping session revocation cleanly, and force-refreshing
     * the JWT (`getIdToken(true)`) whenever `emailVerified === true` is observed (CP-1).
     */
    fun syncLiveEmailVerificationForProfile() {
        if (_uiState.value !is LoginUIState.Authenticated) return
        if (!NetworkMonitor.isOnline.value) return
        if (profileVerificationSyncJob?.isActive == true) return
        val epoch = sessionEpoch
        profileVerificationSyncJob = viewModelScope.launch {
            try {
                syncLiveEmailVerificationForProfileInternal(epoch = epoch)
            } finally {
                val myJob = currentCoroutineContext()[Job]
                if (epoch == sessionEpoch && profileVerificationSyncJob == myJob) {
                    profileVerificationSyncJob = null
                }
            }
        }
    }

    private suspend fun syncLiveEmailVerificationForProfileInternal(
        epoch: Long,
        fallbackEmail: String? = null,
    ): Boolean {
        val reloaded = try {
            withTimeoutOrNull(VERIFICATION_RELOAD_TIMEOUT_MS) {
                FirebaseBridge.reloadCurrentUser().await<JsAny?>().toSafeFirebaseUser()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            if (epoch != sessionEpoch) return false
            val mapped = mapFirebaseVerificationError(
                code = extractFirebaseErrorCode(t),
                message = extractFirebaseErrorMessage(t),
                isOnline = NetworkMonitor.isOnline.value,
                fallback = "Couldn't check verification status. Please try again.",
            )
            if (mapped.kind == VerificationErrorKind.SESSION_REVOKED) {
                handleVerificationSessionRevoked(mapped.userMessage)
            }
            return false
        }
        if (epoch != sessionEpoch) return false
        if (reloaded?.emailVerified == true) {
            forceRefreshVerifiedIdToken()
            if (epoch != sessionEpoch) return false
            val wasVerified = _profileData.value?.isVerified == true
            _profileData.update { prof -> prof?.copy(isVerified = true) }
            _onboardingDraft.update { it.copy(emailVerified = true) }
            val targetEmail = reloaded.email?.takeIf { it.isNotBlank() }
                ?: fallbackEmail?.takeIf { it.isNotBlank() }
                ?: _email.value
            if (!wasVerified && targetEmail.isNotBlank()) {
                fetchProfile(targetEmail, force = true)
            }
            return true
        }
        return false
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
            } catch (_: Throwable) {
                // Stream not connected — retain existing/raw-ID fallback
            }
        }
    }

    fun fetchBlockedUsers(forceRefresh: Boolean = false) {
        val epoch = sessionEpoch
        viewModelScope.launch {
            _isLoadingBlockedUsers.value = true
            try {
                val blockedIds = repository.getBlockedUsers(forceRefresh = forceRefresh)
                if (epoch != sessionEpoch) return@launch
                resolveBlockedUsers(blockedIds, epoch)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // Keep existing list on transient error
            } finally {
                if (epoch == sessionEpoch) {
                    _isLoadingBlockedUsers.value = false
                }
            }
        }
    }

    fun unblockUser(targetId: String, onResult: (Boolean) -> Unit) {
        if (_isUnblocking.value) {
            onResult(false)
            return
        }
        val epoch = sessionEpoch
        viewModelScope.launch {
            _isUnblocking.value = true
            try {
                val success = repository.unblockUser(targetId)
                if (success && epoch == sessionEpoch) {
                    _blockedUsers.update { list -> list.filter { it.id != targetId } }
                }
                if (epoch == sessionEpoch) onResult(success) else onResult(false)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                onResult(false)
            } finally {
                if (epoch == sessionEpoch) {
                    _isUnblocking.value = false
                }
            }
        }
    }

    internal fun detachForTest() {
        stopAllOnboardingBackgroundTasks()
        profileVerificationSendJob?.cancel()
        profileVerificationSendJob = null
        profileVerificationSyncJob?.cancel()
        profileVerificationSyncJob = null
        profileResendCooldownJob?.cancel()
        profileResendCooldownJob = null
        unregisterNetworkReconnect?.invoke()
        unregisterNetworkReconnect = null
    }

    override fun onCleared() {
        unregisterNetworkReconnect?.invoke()
        unregisterNetworkReconnect = null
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
    private suspend fun clearSessionState(
        preserveEmail: String = "",
        cancelAuthJob: Boolean = true,
    ) {
        val previousUid = resolveActiveUid()
        val previousEmail = _email.value
        advanceSessionEpoch()
        profileFetchSeq++
        profileSaveSeq++
        activeSaveCount = 0
        isSigningIn = false
        wasAuthenticated = false
        autoOpenedEditForNewUser = false
        isOnboardingSubmitLocked = false
        val currentJob = currentCoroutineContext()[Job]
        if (cancelAuthJob) {
            val activeJob = authJob
            if (activeJob != null && activeJob != currentJob) {
                activeJob.cancel()
            }
            authJob = null
        }
        profileFetchJob?.cancel()
        profileFetchJob = null
        initAuthJob?.cancel()
        initAuthJob = null
        blockedResolveJob?.cancel()
        blockedResolveJob = null
        stopAllOnboardingBackgroundTasksInternal(excludeJob = currentJob)
        if (profileVerificationSendJob != null && profileVerificationSendJob != currentJob) {
            profileVerificationSendJob?.cancel()
        }
        profileVerificationSendJob = null
        if (profileVerificationSyncJob != null && profileVerificationSyncJob != currentJob) {
            profileVerificationSyncJob?.cancel()
        }
        profileVerificationSyncJob = null
        if (profileResendCooldownJob != null && profileResendCooldownJob != currentJob) {
            profileResendCooldownJob?.cancel()
        }
        profileResendCooldownJob = null
        profileResendCooldownEndMs = 0L
        _profileResendCooldownSeconds.value = 0
        hasAttemptedAutoSendForSession = false
        lastFocusVerificationCheckMs = 0L
        invalidateInFlightPasskeyFetch()
        cancelPasskeySignalSync(resetDedup = true)
        pendingRsvpRollbacks.clear()
        _uiState.value = LoginUIState.Idle
        _isNewUser.value = false
        _email.value = preserveEmail
        _currentUid.value = null
        _didResolveProfile.value = false
        _justLoggedIn.value = false
        _completedOnboardingInThisSession.value = false
        _armedPasskeyPromptAfterLogin.value = false
        _profileData.value = null
        _profileFetchFailed.value = false
        _isFetchingProfile.value = false
        _isSavingProfile.value = false
        _isSendingVerificationEmail.value = false
        _isOnboardingInProgress.value = false
        _onboardingDraft.value = OnboardingDraftState()
        _profileEditDraft.value = ProfileEditDraftState()
        activeProfileEditEmailKey = null
        DraftStorage.clearAllUserDrafts()
        clearPerUserAndLegacyInterstitialStorage(previousUid, previousEmail)
        _isDeletingAccount.value = false
        _isSendingPasswordReset.value = false
        _passwordResetSent.value = false
        _passwordResetError.value = null
        _blockedUsers.value = emptyList()
        _isLoadingBlockedUsers.value = false
        _isUnblocking.value = false
        _fcmToken.value = null
        lastRegisteredFcmEmail = null
        inFlightFcmEmail = null
        inFlightProfileEmail = null
        repository.clearUserSessionCaches()
        _passkeys.value = emptyList()
        passkeyRpId = null
        passkeyUserId = null
        _passkeyError.value = null
        _showPasskeyPromotion.value = false
        _isLoadingPasskeys.value = false
        _isAddingPasskey.value = false
        LocalCacheStore.clearAllUserCaches()
    }

    private fun clearPerUserAndLegacyInterstitialStorage(uid: String?, email: String?) {
        try {
            val keysToRemove = mutableListOf<String>()
            val normEmail = email?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
            val cleanUid = uid?.trim()?.takeIf { it.isNotEmpty() }
            val len = localStorage.length
            for (i in 0 until len) {
                val k = localStorage.key(i) ?: continue
                val isLegacyUnscoped = k == "wdw_whats_new_seen_version" ||
                    (k.startsWith("event_promo_seen_") && k.removePrefix("event_promo_seen_").all(Char::isDigit)) ||
                    (k.startsWith("event_promo_urgency_seen_") && k.removePrefix("event_promo_urgency_seen_").all(Char::isDigit))
                val isCurrentUserPromo = (cleanUid != null && (
                    k.startsWith("wdw_event_promo_seen_${cleanUid}_") ||
                        k.startsWith("wdw_event_promo_urgency_seen_${cleanUid}_")
                    )) || (normEmail != null && (
                    k.startsWith("event_promo_seen_${normEmail}_") ||
                        k.startsWith("event_promo_urgency_seen_${normEmail}_")
                    ))
                if (isLegacyUnscoped || isCurrentUserPromo) {
                    keysToRemove.add(k)
                }
            }
            for (k in keysToRemove) {
                localStorage.removeItem(k)
            }
        } catch (_: Throwable) {
            // Non-critical storage cleanup
        }
    }

    fun deleteAccount(
        confirmPhrase: String,
        onComplete: (Boolean) -> Unit
    ) {
        if (_isDeletingAccount.value) return
        val epoch = sessionEpoch
        viewModelScope.launch {
            _isDeletingAccount.value = true
            try {
                val success = repository.deleteAccount(confirmPhrase)
                if (epoch != sessionEpoch) {
                    onComplete(false)
                    return@launch
                }
                // Caller triggers onLogout() once on success to sign out, disconnect Stream,
                // and clear all ViewModel caches without invoking logout twice.
                onComplete(success)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                if (epoch == sessionEpoch) onComplete(false)
            } finally {
                if (epoch == sessionEpoch) {
                    _isDeletingAccount.value = false
                }
            }
        }
    }

    private fun applyNotificationPreferenceKey(
        prefs: NotificationPreferences,
        key: String,
        value: Boolean?
    ): NotificationPreferences = when (key) {
        "eventReminders" -> prefs.copy(eventReminders = value)
        "chatMessages" -> prefs.copy(chatMessages = value)
        "communityUpdates" -> prefs.copy(communityUpdates = value)
        "rsvpConfirmations" -> prefs.copy(rsvpConfirmations = value)
        "marketing" -> prefs.copy(marketing = value)
        else -> prefs
    }

    fun updateNotificationPreference(key: String, value: Boolean) {
        val oldProfile = _profileData.value ?: return
        val oldPrefs = oldProfile.notificationPreferences ?: NotificationPreferences()
        val previousValue: Boolean? = when (key) {
            "eventReminders" -> oldPrefs.eventReminders
            "chatMessages" -> oldPrefs.chatMessages
            "communityUpdates" -> oldPrefs.communityUpdates
            "rsvpConfirmations" -> oldPrefs.rsvpConfirmations
            "marketing" -> oldPrefs.marketing
            else -> return
        }
        invalidateInFlightProfileFetch()
        val updatedProfile = oldProfile.copy(
            notificationPreferences = applyNotificationPreferenceKey(oldPrefs, key, value)
        )
        _profileData.value = updatedProfile
        val epoch = sessionEpoch
        viewModelScope.launch {
            beginSave()
            try {
                val success = repository.saveProfileToServer(
                    buildUpdateRequestFromProfile(updatedProfile, existing = oldProfile)
                ) is ApiResult.Success
                if (epoch != sessionEpoch) return@launch
                if (success) {
                    invalidateInFlightProfileFetch()
                    val latest = _profileData.value ?: updatedProfile
                    val latestPrefs = latest.notificationPreferences ?: NotificationPreferences()
                    val confirmed = latest.copy(
                        notificationPreferences = applyNotificationPreferenceKey(latestPrefs, key, value)
                    )
                    _profileData.value = confirmed
                    val targetEmail = confirmed.email?.takeIf { it.isNotBlank() } ?: _email.value
                    if (targetEmail.isNotBlank()) {
                        LocalCacheStore.saveUserProfile(targetEmail, confirmed)
                    }
                } else {
                    // Targeted per-key rollback guarded by epoch so logout/account switch
                    // never restores a previous user's PII (AUTH-02).
                    _profileData.update { current ->
                        current?.let { prof ->
                            val curPrefs = prof.notificationPreferences ?: NotificationPreferences()
                            prof.copy(
                                notificationPreferences = applyNotificationPreferenceKey(
                                    curPrefs, key, previousValue
                                )
                            )
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                if (epoch == sessionEpoch) {
                    _profileData.update { current ->
                        current?.let { prof ->
                            val curPrefs = prof.notificationPreferences ?: NotificationPreferences()
                            prof.copy(
                                notificationPreferences = applyNotificationPreferenceKey(
                                    curPrefs, key, previousValue
                                )
                            )
                        }
                    }
                }
            } finally {
                endSave(epoch)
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

    private val _isAddingPasskey =
        MutableStateFlow(false)
    val isAddingPasskey: StateFlow<Boolean> =
        _isAddingPasskey.asStateFlow()

    // Q2: surface passkey management errors to the UI
    private val _passkeyError = MutableStateFlow<String?>(null)
    val passkeyError: StateFlow<String?> = _passkeyError.asStateFlow()

    /** Clears any outstanding passkey operation error. */
    fun clearPasskeyError() { _passkeyError.value = null }

    fun fetchPasskeys(force: Boolean = false) {
        // Q3: deduplicate — skip if a fetch is already in flight unless forced
        if (!force && _isLoadingPasskeys.value) return
        fetchPasskeysJob?.cancel()
        val epoch = sessionEpoch
        val seq = ++fetchPasskeysSeq
        fetchPasskeysJob = viewModelScope.launch {
            _isLoadingPasskeys.value = true
            _passkeyError.value = null
            try {
                val result = repository.getPasskeys()
                if (epoch != sessionEpoch || seq != fetchPasskeysSeq) return@launch
                when (result) {
                    is ApiResult.Success -> {
                        _passkeys.value = result.data.passkeys
                        result.data.rpId?.let { passkeyRpId = it }
                        result.data.passkeyUserId?.let { passkeyUserId = it }
                        val syncRpId = result.data.rpId
                        val syncUserId = result.data.passkeyUserId
                        if (!syncRpId.isNullOrBlank() && !syncUserId.isNullOrBlank()) {
                            val acceptedIds = result.data.passkeys.map { it.id }
                            schedulePasskeySignalSync(
                                rpId = syncRpId,
                                userId = syncUserId,
                                acceptedIds = acceptedIds,
                                epoch = epoch,
                            )
                        }
                    }
                    is ApiResult.Error -> {
                        // Q2: surface instead of silently dropping
                        _passkeyError.value = result.message
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                if (epoch == sessionEpoch && seq == fetchPasskeysSeq) {
                    _passkeyError.value = t.safeErrorMessage("Failed to fetch passkeys")
                }
            } finally {
                if (epoch == sessionEpoch && seq == fetchPasskeysSeq) {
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
            _passkeyError.value = null
            try {
                val result = repository.deletePasskey(credentialId)
                if (epoch != sessionEpoch) {
                    onResult(false)
                    return@launch
                }
                when (result) {
                    is ApiResult.Success -> {
                        invalidateInFlightPasskeyFetch()
                        cancelPasskeySignalSync()
                        _passkeyError.value = null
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
                        result.data.rpId?.let { passkeyRpId = it }
                        result.data.passkeyUserId?.let { passkeyUserId = it }
                        val serverAcceptedIds = result.data.acceptedCredentialIds
                        val signalRpId = result.data.rpId ?: passkeyRpId
                        val signalUserId = result.data.passkeyUserId ?: passkeyUserId
                        // Full server refresh in the background
                        _email.value.let { fetchProfile(it, force = true) }
                        onResult(true)
                        // Run progressive Signal API sync detached after UI callback so a
                        // slow browser password manager never blocks dialog dismissal or
                        // races with logout. Only sync when server returned authoritative
                        // acceptedCredentialIds (never fall back to stale local state).
                        if (serverAcceptedIds != null &&
                            !signalRpId.isNullOrBlank() &&
                            !signalUserId.isNullOrBlank()
                        ) {
                            schedulePasskeySignalSync(
                                rpId = signalRpId,
                                userId = signalUserId,
                                acceptedIds = serverAcceptedIds,
                                epoch = epoch,
                            )
                        }
                    }
                    is ApiResult.Error -> {
                        // H1: don't clobber the global login state
                        // machine for a management-layer failure
                        _passkeyError.value = result.message
                        onResult(false)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                if (epoch == sessionEpoch) {
                    _passkeyError.value = t.safeErrorMessage(
                        "Failed to delete passkey. Please try again."
                    )
                }
                onResult(false)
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
            _passkeyError.value = null
            try {
                val result = repository.renamePasskey(credentialId, newLabel)
                if (epoch != sessionEpoch) {
                    onResult(false)
                    return@launch
                }
                when (result) {
                    is ApiResult.Success -> {
                        invalidateInFlightPasskeyFetch()
                        _passkeyError.value = null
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
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                if (epoch == sessionEpoch) {
                    _passkeyError.value = t.safeErrorMessage(
                        "Failed to rename passkey. Please try again."
                    )
                }
                onResult(false)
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
        if (_isAddingPasskey.value) return
        val epoch = sessionEpoch
        viewModelScope.launch {
            _isAddingPasskey.value = true
            _passkeyError.value = null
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
                        cancelPasskeySignalSync()
                        val bridgeReady = awaitWebAuthnBridgeReady()
                        if (epoch != sessionEpoch) {
                            onResult(false, null)
                            return@launch
                        }
                        if (!bridgeReady) {
                            _passkeyError.value = "Passkey bridge failed to load"
                            onResult(false, "Passkey bridge failed to load")
                            return@launch
                        }
                        cancelPasskeySignalSync()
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
                            userVerification = options.authenticatorSelection.userVerification,
                            pubKeyCredParamsJson = encodePubKeyCredParams(options.pubKeyCredParams),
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
                                // Refresh both profile and passkeys directly so Settings
                                // always reflects the newly added passkey without racing
                                // on _isLoadingPasskeys (AUTH-12).
                                fetchProfile(userEmail, force = true)
                                fetchPasskeys(force = true)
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
            } catch (t: Throwable) {
                if (epoch != sessionEpoch) {
                    onResult(false, null)
                    return@launch
                }
                val msg = t.safeErrorMessage("Passkey setup was cancelled or failed.")
                _passkeyError.value = msg  // Q2: surface error
                onResult(false, msg)
            } finally {
                if (epoch == sessionEpoch) {
                    _isAddingPasskey.value = false
                }
            }
        }
    }

    private fun encodePubKeyCredParams(
        params: List<PublicKeyCredentialCreationOptions.PubKeyCredParam>,
    ): String? {
        if (params.isEmpty()) return null
        return JsonInstanceProvider.json.encodeToString(
            ListSerializer(PublicKeyCredentialCreationOptions.PubKeyCredParam.serializer()),
            params,
        )
    }

    // ─── Passkey promo localStorage helpers (UID-scoped, 30-day cooldown + opt-out) ───

    private fun passkeyPromoScope(uid: String?, email: String?): String? =
        uid?.trim()?.takeIf { it.isNotEmpty() }
            ?: email?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }

    private fun passkeyDontAskKey(scope: String): String =
        "${PASSKEY_PROMPT_DONT_ASK_PREFIX}$scope"

    private fun passkeyDismissedAtKey(scope: String): String =
        "${PASSKEY_PROMPT_DISMISSED_AT_PREFIX}$scope"

    private fun legacyPasskeyPromoDismissedKey(email: String): String =
        "$PASSKEY_PROMO_DISMISSED_PREFIX${email.trim().lowercase()}"

    private fun hasPasskeyPromoSuppressed(uid: String?, email: String?): Boolean {
        val scope = passkeyPromoScope(uid, email) ?: return false
        return try {
            if (localStorage.getItem(passkeyDontAskKey(scope)) == "true") return true
            val dismissedAt = localStorage.getItem(passkeyDismissedAtKey(scope))?.toLongOrNull()
            if (dismissedAt != null && (nowMsProvider() - dismissedAt) < PASSKEY_PROMPT_COOLDOWN_MS) {
                return true
            }
            val cleanEmail = email?.trim()?.lowercase().orEmpty()
            cleanEmail.isNotEmpty() &&
                localStorage.getItem(legacyPasskeyPromoDismissedKey(cleanEmail)) == "true"
        } catch (_: Throwable) {
            false
        }
    }

    private fun markPasskeyPromoNotNow(uid: String?, email: String?) {
        val scope = passkeyPromoScope(uid, email) ?: return
        try {
            localStorage.setItem(passkeyDismissedAtKey(scope), nowMsProvider().toString())
        } catch (_: Throwable) {
            /* non-critical; ignore */
        }
    }

    private fun markPasskeyPromoDontAskAgain(uid: String?, email: String?) {
        val scope = passkeyPromoScope(uid, email) ?: return
        try {
            localStorage.setItem(passkeyDontAskKey(scope), "true")
        } catch (_: Throwable) {
            /* non-critical; ignore */
        }
    }

    companion object {
        private const val PASSKEY_PROMO_DISMISSED_PREFIX =
            "wdw_passkey_promo_dismissed:"
        private const val PASSKEY_PROMPT_DONT_ASK_PREFIX =
            "wdw_passkey_prompt_dont_ask_"
        private const val PASSKEY_PROMPT_DISMISSED_AT_PREFIX =
            "wdw_passkey_prompt_dismissed_at_"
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