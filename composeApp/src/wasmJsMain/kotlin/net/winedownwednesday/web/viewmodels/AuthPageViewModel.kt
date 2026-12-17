package net.winedownwednesday.web.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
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
import kotlinx.coroutines.withTimeoutOrNull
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
import net.winedownwednesday.web.data.models.NotificationPreferences
import net.winedownwednesday.web.data.models.RSVPRequest
import net.winedownwednesday.web.data.models.RegistrationResponse
import net.winedownwednesday.web.data.models.UserProfileData
import net.winedownwednesday.web.data.cache.DraftStorage
import net.winedownwednesday.web.data.cache.LocalCacheStore
import net.winedownwednesday.web.data.models.PasskeyInfo
import net.winedownwednesday.web.data.models.PublicKeyCredentialCreationOptions
import net.winedownwednesday.web.data.network.ApiResult
import net.winedownwednesday.web.data.network.JsonInstanceProvider
import net.winedownwednesday.web.data.network.NetworkMonitor
import net.winedownwednesday.web.data.network.ProfileFetchResult
import net.winedownwednesday.web.data.repositories.AppRepository
import net.winedownwednesday.web.awaitWebAuthnBridgeReady
import net.winedownwednesday.web.myWebAuthnBridge
import net.winedownwednesday.web.signalAcceptedPasskeysBestEffort
import net.winedownwednesday.web.toBase64Url
import kotlinx.browser.localStorage
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.jetbrains.skia.Bitmap

data class BlockedUserInfo(
    val id: String,
    val name: String,
    val image: String
)

data class OnboardingDraftState(
    val currentStep: String = "WELCOME",
    val name: String = "",
    val phone: String = "",
    val profession: String = "",
    val company: String = "",
    val interestsText: String = "",
    val favoriteWinesText: String = "",
    val profileImageBitmap: Bitmap? = null,
    val profileImageUrl: String? = null,
    val removeProfileImage: Boolean = false,
    val isVerified: Boolean = false,
    val isPollingVerification: Boolean = false,
    val saveError: String? = null,
    val bitmapToCrop: Bitmap? = null,
    val seededForEmail: String? = null,
)

data class ProfileEditDraftState(
    val isEditing: Boolean = false,
    val name: String = "",
    val phone: String = "",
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
    val currentStep: String = "WELCOME",
    val name: String = "",
    val phone: String = "",
    val profession: String = "",
    val company: String = "",
    val interestsText: String = "",
    val favoriteWinesText: String = "",
    val removeProfileImage: Boolean = false,
)

private val AUTH_VM_NON_DIGIT_REGEX = Regex("[^0-9]")
private val AUTH_DRAFT_JSON = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}
private const val SEEDED_FALLBACK_EMAIL = "__seeded__"
private val RESTORABLE_ONBOARDING_STEPS = setOf(
    "WELCOME",
    "NAME",
    "EMAIL_VERIFY",
    "PHONE",
    "ABOUT_YOU",
    "INTERESTS",
    "PHOTO",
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

    private fun onboardingDraftKey(emailKey: String): String =
        "user:$emailKey:onboarding"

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

    private fun loadOnboardingDraftSnapshot(emailKey: String): OnboardingDraftSnapshot? {
        val key = onboardingDraftKey(emailKey)
        val raw = DraftStorage.loadString(key) ?: return null
        return try {
            AUTH_DRAFT_JSON.decodeFromString<OnboardingDraftSnapshot>(raw)
        } catch (_: Throwable) {
            DraftStorage.remove(key)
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
        val emailKey = resolveOnboardingEmailKey(explicitEmail) ?: return
        val key = onboardingDraftKey(emailKey)
        if (draft.currentStep !in RESTORABLE_ONBOARDING_STEPS) {
            DraftStorage.remove(key)
            return
        }
        // Persist ONLY non-sensitive text/boolean fields (never Bitmap or passwords).
        val snapshot = OnboardingDraftSnapshot(
            currentStep = draft.currentStep,
            name = draft.name,
            phone = draft.phone,
            profession = draft.profession,
            company = draft.company,
            interestsText = draft.interestsText,
            favoriteWinesText = draft.favoriteWinesText,
            removeProfileImage = draft.removeProfileImage,
        )
        try {
            DraftStorage.saveString(key, AUTH_DRAFT_JSON.encodeToString(snapshot))
        } catch (_: Throwable) {
            // Non-critical sessionStorage write failure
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
        val explicitKey = DraftStorage.normalizeUserKey(explicitEmail)
        if (explicitKey != null) {
            DraftStorage.remove(onboardingDraftKey(explicitKey))
        }
        val activeKey = resolveOnboardingEmailKey()
        if (activeKey != null && activeKey != explicitKey) {
            DraftStorage.remove(onboardingDraftKey(activeKey))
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
            // Preserve unsaved edits; only backfill server avatar URL if none is set
            // and the user has not picked a new bitmap or removed their photo.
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
        _profileEditDraft.value = ProfileEditDraftState(
            isEditing = true,
            name = snapshot.name,
            phone = snapshot.phone.replace(AUTH_VM_NON_DIGIT_REGEX, "").take(10),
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
        emailKey: String,
        effectiveEmail: String,
        profile: UserProfileData?,
    ): OnboardingDraftState? {
        val snapshot = loadOnboardingDraftSnapshot(emailKey) ?: return null
        if (snapshot.currentStep !in RESTORABLE_ONBOARDING_STEPS) {
            DraftStorage.remove(onboardingDraftKey(emailKey))
            return null
        }
        return OnboardingDraftState(
            currentStep = snapshot.currentStep,
            name = snapshot.name,
            phone = snapshot.phone.replace(AUTH_VM_NON_DIGIT_REGEX, "").take(10),
            profession = snapshot.profession,
            company = snapshot.company,
            interestsText = snapshot.interestsText,
            favoriteWinesText = snapshot.favoriteWinesText,
            profileImageBitmap = null,
            profileImageUrl = if (snapshot.removeProfileImage) null else profile?.profileImageUrl,
            removeProfileImage = snapshot.removeProfileImage,
            isVerified = profile?.isVerified == true,
            isPollingVerification = false,
            saveError = null,
            bitmapToCrop = null,
            seededForEmail = effectiveEmail.ifBlank { SEEDED_FALLBACK_EMAIL },
        )
    }

    private fun syncSeededOnboardingServerFields(profile: UserProfileData?) {
        val current = _onboardingDraft.value
        val serverVerified = profile?.isVerified == true
        val serverAvatarUrl = profile?.profileImageUrl?.takeIf { it.isNotBlank() }
        val needsVerifiedSync = serverVerified && !current.isVerified
        val needsAvatarBackfill = serverAvatarUrl != null &&
            !current.removeProfileImage &&
            current.profileImageBitmap == null &&
            current.profileImageUrl.isNullOrBlank()
        if (needsVerifiedSync || needsAvatarBackfill) {
            _onboardingDraft.update { draft ->
                draft.copy(
                    isVerified = draft.isVerified || serverVerified,
                    isPollingVerification = if (serverVerified) false else draft.isPollingVerification,
                    profileImageUrl = if (needsAvatarBackfill) serverAvatarUrl else draft.profileImageUrl,
                )
            }
        }
    }

    private fun hydrateOnboardingDraftIfPresent(
        userEmail: String?,
        profile: UserProfileData?,
    ) {
        val effectiveEmail = profile?.email?.takeIf { it.isNotBlank() }
            ?: userEmail?.takeIf { it.isNotBlank() }
            ?: return
        val emailKey = DraftStorage.normalizeUserKey(effectiveEmail) ?: return
        val current = _onboardingDraft.value
        if (current.seededForEmail != null &&
            current.seededForEmail.equals(effectiveEmail, ignoreCase = true)
        ) {
            syncSeededOnboardingServerFields(profile)
            return
        }
        val hydrated = loadHydratedOnboardingDraft(emailKey, effectiveEmail, profile)
        if (hydrated != null) {
            _onboardingDraft.value = hydrated
            if (profile == null || !profile.isOnboardingComplete) {
                _isOnboardingInProgress.value = true
            }
        }
    }

    fun startOnboardingIfNeeded(profile: UserProfileData?, userEmail: String) {
        _isOnboardingInProgress.value = true
        val effectiveEmail = profile?.email?.takeIf { it.isNotBlank() } ?: userEmail
        val current = _onboardingDraft.value
        if (current.seededForEmail != null &&
            (effectiveEmail.isBlank() || current.seededForEmail.equals(effectiveEmail, ignoreCase = true))
        ) {
            syncSeededOnboardingServerFields(profile)
            return
        }
        val emailKey = DraftStorage.normalizeUserKey(effectiveEmail)
        val hydrated = if (emailKey != null) {
            loadHydratedOnboardingDraft(emailKey, effectiveEmail, profile)
        } else {
            null
        }
        if (hydrated != null) {
            _onboardingDraft.value = hydrated
            return
        }
        val freshDraft = OnboardingDraftState(
            currentStep = "WELCOME",
            name = profile?.name ?: "",
            phone = profile?.phone?.replace(AUTH_VM_NON_DIGIT_REGEX, "")?.take(10) ?: "",
            profession = profile?.profession ?: "",
            company = profile?.company ?: "",
            interestsText = profile?.interests?.joinToString(", ") ?: "",
            favoriteWinesText = profile?.favoriteWines?.joinToString(", ") ?: "",
            profileImageBitmap = profile?.profileImageBitmap,
            profileImageUrl = profile?.profileImageUrl,
            removeProfileImage = false,
            isVerified = profile?.isVerified == true,
            isPollingVerification = false,
            saveError = null,
            bitmapToCrop = null,
            seededForEmail = effectiveEmail.ifBlank { SEEDED_FALLBACK_EMAIL },
        )
        _onboardingDraft.value = freshDraft
        persistOrClearOnboardingDraft(freshDraft, explicitEmail = effectiveEmail)
    }

    fun updateOnboardingDraft(transform: (OnboardingDraftState) -> OnboardingDraftState) {
        _onboardingDraft.update(transform)
        persistOrClearOnboardingDraft(_onboardingDraft.value)
    }

    fun scheduleOnboardingCompletion() {
        val epoch = sessionEpoch
        cancelProfileImageDecode()
        onboardingCompleteJob?.cancel()
        clearOnboardingDraftStorage()
        clearProfileEditDraftStorage()
        activeProfileEditEmailKey = null
        _profileEditDraft.value = ProfileEditDraftState()
        _onboardingDraft.update {
            it.copy(
                currentStep = "COMPLETE",
                saveError = null,
                bitmapToCrop = null,
            )
        }
        onboardingCompleteJob = viewModelScope.launch {
            delay(1500L)
            if (epoch != sessionEpoch) return@launch
            finishOnboarding()
            if (_onboardingRedirectHome.subscriptionCount.value > 0) {
                _onboardingRedirectHome.tryEmit(Unit)
            }
        }
    }

    fun finishOnboarding() {
        cancelProfileImageDecode()
        onboardingCompleteJob?.cancel()
        onboardingCompleteJob = null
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
        val freshDraft = ProfileEditDraftState(
            isEditing = true,
            name = profile?.name ?: "",
            phone = profile?.phone?.replace(AUTH_VM_NON_DIGIT_REGEX, "")?.take(10) ?: "",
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

    /**
     * Hides the passkey promotion dialog after successful passkey setup
     * without permanently persisting dismissal in localStorage.
     */
    fun closePasskeyPromotion() {
        _showPasskeyPromotion.value = false
    }

    fun dismissPasskeyPromotion() {
        _showPasskeyPromotion.value = false
        markPasskeyPromoDismissed(_email.value) // Scoped per user
    }


    init {
        maybeInitFirebaseAuthOnBoot()

        NetworkMonitor.onReconnect {
            if (!authObserverRegistered && !isSigningIn && authJob?.isActive != true) {
                maybeInitFirebaseAuthOnBoot()
            } else if (_uiState.value is LoginUIState.Authenticated) {
                val currentEmail = _email.value
                val shouldRefetch = _profileFetchFailed.value ||
                    (_profileData.value == null && !_isOnboardingInProgress.value)
                if (currentEmail.isNotBlank() && shouldRefetch) {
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
                        val firebaseUser = user.toFirebaseUser()
                        val userEmail = firebaseUser.email
                        if (!userEmail.isNullOrBlank()) {
                            val prevEmail = _email.value
                            val isAccountSwitch = wasAuthenticated && prevEmail.isNotBlank() &&
                                !prevEmail.equals(userEmail, ignoreCase = true)
                            if (isAccountSwitch) {
                                clearSessionState()
                            }
                            wasAuthenticated = true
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
                        if (!cached.data.isOnboardingComplete) {
                            hydrateOnboardingDraftIfPresent(userEmail, cached.data)
                        }
                    }
                }
                if (!NetworkMonitor.isOnline.value) {
                    if (epoch == sessionEpoch && fetchSeq == profileFetchSeq) {
                        val currentProfile = _profileData.value
                        _profileFetchFailed.value = (currentProfile == null)
                        if (currentProfile != null) {
                            hydrateProfileEditDraftIfPresent(userEmail, currentProfile)
                            if (!currentProfile.isOnboardingComplete) {
                                hydrateOnboardingDraftIfPresent(userEmail, currentProfile)
                            }
                        }
                    }
                    return@launch
                }
                when (val result = repository.fetchProfileResult(userEmail)) {
                    is ProfileFetchResult.Found -> {
                        if (epoch != sessionEpoch || fetchSeq != profileFetchSeq) return@launch
                        _profileData.value = result.profile
                        _profileFetchFailed.value = false
                        LocalCacheStore.saveUserProfile(userEmail, result.profile)
                        hydrateProfileEditDraftIfPresent(userEmail, result.profile)
                        if (result.profile.isOnboardingComplete) {
                            if (!_isOnboardingInProgress.value) {
                                clearOnboardingDraftStorage(userEmail)
                            }
                        } else {
                            hydrateOnboardingDraftIfPresent(userEmail, result.profile)
                        }
                    }
                    is ProfileFetchResult.NotFound -> {
                        if (epoch != sessionEpoch || fetchSeq != profileFetchSeq) return@launch
                        _profileData.value = null
                        _profileFetchFailed.value = false
                        hydrateProfileEditDraftIfPresent(userEmail, null)
                        hydrateOnboardingDraftIfPresent(userEmail, null)
                    }
                    is ProfileFetchResult.NetworkError -> {
                        if (epoch != sessionEpoch || fetchSeq != profileFetchSeq) return@launch
                        val currentProfile = _profileData.value
                        _profileFetchFailed.value = (currentProfile == null)
                        if (currentProfile != null) {
                            hydrateProfileEditDraftIfPresent(userEmail, currentProfile)
                            if (!currentProfile.isOnboardingComplete) {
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
            val shouldOptimisticallyUpdate = !imageChanged && !skipOptimisticUpdate
            val optimisticLocal = userProfileData.copy(
                profileImageBitmap = null,
                removeProfileImage = null,
                profileImageUrl = when {
                    userProfileData.removeProfileImage == true -> null
                    userProfileData.profileImageBitmap != null ->
                        previousProfile?.profileImageUrl ?: userProfileData.profileImageUrl
                    else -> userProfileData.profileImageUrl
                },
            )
            if (shouldOptimisticallyUpdate) {
                _profileData.value = optimisticLocal
            }
            beginSave()
            try {
                val success = repository.saveProfileToServer(userProfileData)
                if (epoch != sessionEpoch) {
                    onResult(false)
                    return@launch
                }
                if (success) {
                    invalidateInFlightProfileFetch()
                    val targetEmail = userProfileData.email
                        ?.takeIf { it.isNotBlank() }
                        ?: _email.value
                    clearProfileEditDraftStorage(targetEmail)
                    if (_isOnboardingInProgress.value) {
                        clearOnboardingDraftStorage(targetEmail)
                        activeProfileEditEmailKey = null
                        _profileEditDraft.value = ProfileEditDraftState()
                    }
                    if (imageChanged && targetEmail.isNotBlank()) {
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
                                )
                                _profileData.value = cleanRefreshed
                                _profileFetchFailed.value = false
                                LocalCacheStore.saveUserProfile(targetEmail, cleanRefreshed)
                            }
                            else -> {
                                _profileData.value = optimisticLocal
                                _profileFetchFailed.value = false
                                LocalCacheStore.saveUserProfile(targetEmail, optimisticLocal)
                            }
                        }
                    } else {
                        _profileData.value = optimisticLocal
                        _profileFetchFailed.value = false
                        if (targetEmail.isNotBlank()) {
                            LocalCacheStore.saveUserProfile(targetEmail, optimisticLocal)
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
        if (email.isBlank()) return
        // Clear any prior user's profile/blocked/IndexedDB caches before signing in,
        // while preserving the typed email so a failure doesn't erase the user's input (AUTH-11),
        // and without self-cancelling the calling authJob coroutine.
        clearSessionState(preserveEmail = email, cancelAuthJob = false)
        isSigningIn = true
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
            wasAuthenticated = true

            val profileResult = try {
                repository.fetchProfileResult(email)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                ProfileFetchResult.NetworkError
            }
            when (profileResult) {
                is ProfileFetchResult.Found -> {
                    if (epoch != sessionEpoch) return
                    _profileData.value = profileResult.profile
                    _profileFetchFailed.value = false
                    LocalCacheStore.saveUserProfile(email, profileResult.profile)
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
                if (inFlightProfileEmail.equals(email, ignoreCase = true)) {
                    inFlightProfileEmail = null
                }
                _isFetchingProfile.value = false
            }
        }
    }

    fun registerPasskeyV2(email: String) {
        if (email.isBlank()) {
            _uiState.value = LoginUIState.Error("Email is required")
            return
        }
        if (_uiState.value is LoginUIState.Loading || authJob?.isActive == true) return
        val epoch = sessionEpoch
        authJob = viewModelScope.launch {
            _uiState.value = LoginUIState.Loading
            try {
                when (val result = repository.generatePasskeyRegistrationOptions(email)) {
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
                                registrationResponse, email)
                        if (epoch != sessionEpoch) return@launch
                        if (verificationResponse is ApiResult.Success) {
                            signInWithCustomToken(verificationResponse.data.token, email)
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
        if (email.isBlank()) {
            _uiState.value = LoginUIState.Error("Email is required")
            return
        }
        if (_uiState.value is LoginUIState.Loading || authJob?.isActive == true) return
        val epoch = sessionEpoch
        authJob = viewModelScope.launch {
            _uiState.value = LoginUIState.Loading
            try {
                when (val result = repository.generatePasskeyAuthenticationOptions(email)) {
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
                                authenticationResponse, email)
                        if (epoch != sessionEpoch) return@launch
                        if (verificationResponse is ApiResult.Success) {
                            signInWithCustomToken(verificationResponse.data.token, email)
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
        if (email.isBlank() || password.isBlank()) return
        if (_uiState.value is LoginUIState.Loading || authJob?.isActive == true) return
        val epoch = sessionEpoch
        authJob = viewModelScope.launch {
            _uiState.value = LoginUIState.Loading
            try {
                val result = repository.registerWithEmailPassword(EmailPasswordRequest(email, password))
                if (epoch != sessionEpoch) return@launch
                when (result) {
                    is ApiResult.Success -> {
                        signInWithCustomToken(result.data.token, email)
                    }
                    is ApiResult.Error -> {
                        _uiState.value = LoginUIState.Error(result.message)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                if (epoch == sessionEpoch) {
                    _uiState.value = LoginUIState.Error(t.safeErrorMessage("Registration failed"))
                }
            }
        }
    }

    fun signInWithEmailPassword(email: String, password: String) {
        if (email.isBlank() || password.isBlank()) return
        if (_uiState.value is LoginUIState.Loading || authJob?.isActive == true) return
        val epoch = sessionEpoch
        authJob = viewModelScope.launch {
            _uiState.value = LoginUIState.Loading
            try {
                val result = repository.signInWithEmailPassword(EmailPasswordRequest(email, password))
                if (epoch != sessionEpoch) return@launch
                when (result) {
                    is ApiResult.Success -> {
                        signInWithCustomToken(result.data.token, email)
                        // M3: guard — only promote when sign-in fully succeeded
                        // M1: skip when user has already dismissed the dialog
                        if (_uiState.value is LoginUIState.Authenticated) {
                            val profile = _profileData.value
                            if (!hasPasskeyPromoDismissed(email) &&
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
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                if (epoch == sessionEpoch) {
                    _uiState.value = LoginUIState.Error(t.safeErrorMessage("Sign in failed"))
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
        val trimmed = email.trim()
        if (trimmed.isBlank()) {
            _passwordResetError.value = "Please enter your email address."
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
                val success = repository.sendPasswordResetEmail(trimmed)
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
                val success = repository.saveProfileToServer(updatedProfile)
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
                val success = repository.saveProfileToServer(updatedProfile)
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

    fun sendVerificationEmail(email: String, onResult: (Boolean) -> Unit) {
        if (email.isBlank()) {
            onResult(false)
            return
        }
        if (_isSendingVerificationEmail.value) return
        val epoch = sessionEpoch
        viewModelScope.launch {
            _isSendingVerificationEmail.value = true
            try {
                FirebaseBridge.sendEmailVerification().await<JsAny?>()
                if (epoch == sessionEpoch) onResult(true) else onResult(false)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                onResult(false)
            } finally {
                if (epoch == sessionEpoch) {
                    _isSendingVerificationEmail.value = false
                }
            }
        }
    }

    /**
     * Suspends while checking server-side verification status.
     * Returns `true` if verified, `false` if definitively not verified, or `null`
     * on network error / session change so callers never revert a verified state (AUTH-15).
     */
    suspend fun awaitVerificationStatus(email: String): Boolean? {
        if (email.isBlank()) return null
        val epoch = sessionEpoch
        return try {
            when (val result = repository.fetchProfileResult(email)) {
                is ProfileFetchResult.Found -> {
                    if (epoch != sessionEpoch) return null
                    _profileData.value = result.profile
                    _profileFetchFailed.value = false
                    LocalCacheStore.saveUserProfile(email, result.profile)
                    val verified = result.profile.isVerified == true
                    if (verified) {
                        _onboardingDraft.update {
                            it.copy(isVerified = true, isPollingVerification = false)
                        }
                    }
                    verified
                }
                is ProfileFetchResult.NotFound -> {
                    if (epoch != sessionEpoch) return null
                    _profileData.value = null
                    _profileFetchFailed.value = false
                    false
                }
                is ProfileFetchResult.NetworkError -> {
                    if (epoch == sessionEpoch) {
                        _profileFetchFailed.value = (_profileData.value == null)
                    }
                    null
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            if (epoch == sessionEpoch) {
                _profileFetchFailed.value = (_profileData.value == null)
            }
            null
        }
    }

    fun refreshVerificationStatus(email: String, onResult: (Boolean) -> Unit) {
        if (email.isBlank()) {
            onResult(false)
            return
        }
        viewModelScope.launch {
            val verified = awaitVerificationStatus(email)
            onResult(verified == true)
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
    private suspend fun clearSessionState(
        preserveEmail: String = "",
        cancelAuthJob: Boolean = true,
    ) {
        advanceSessionEpoch()
        profileFetchSeq++
        profileSaveSeq++
        activeSaveCount = 0
        isSigningIn = false
        wasAuthenticated = false
        autoOpenedEditForNewUser = false
        if (cancelAuthJob) {
            val activeJob = authJob
            if (activeJob != null && activeJob != currentCoroutineContext()[Job]) {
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
        cancelProfileImageDecode()
        onboardingCompleteJob?.cancel()
        onboardingCompleteJob = null
        invalidateInFlightPasskeyFetch()
        cancelPasskeySignalSync(resetDedup = true)
        pendingRsvpRollbacks.clear()
        _uiState.value = LoginUIState.Idle
        _isNewUser.value = false
        _email.value = preserveEmail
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
                val success = repository.saveProfileToServer(updatedProfile)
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

    // ─── Passkey promo localStorage helpers ─────────────────────────────

    private fun passkeyPromoDismissedKey(email: String): String =
        "$PASSKEY_PROMO_DISMISSED_PREFIX${email.trim().lowercase()}"

    /**
     * Returns true if this specific user has previously tapped "Not now" on the
     * passkey promotion dialog (persisted per user in localStorage).
     */
    private fun hasPasskeyPromoDismissed(email: String): Boolean {
        if (email.isBlank()) return false
        return try {
            localStorage.getItem(passkeyPromoDismissedKey(email)) == "true"
        } catch (_: Throwable) { false }
    }

    /**
     * Persists the dismissal choice per user to localStorage so the dialog
     * does not appear again on future sign-ins for this account without
     * suppressing prompts for other users on a shared browser.
     */
    private fun markPasskeyPromoDismissed(email: String) {
        if (email.isBlank()) return
        try {
            localStorage.setItem(
                passkeyPromoDismissedKey(email), "true"
            )
        } catch (_: Throwable) { /* non-critical; ignore */ }
    }

    companion object {
        private const val PASSKEY_PROMO_DISMISSED_PREFIX =
            "wdw_passkey_promo_dismissed:"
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