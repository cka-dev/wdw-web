package net.winedownwednesday.web.composables

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import net.winedownwednesday.web.ui.icons.WdwIcons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.vinceglb.filekit.dialogs.FileKitMode
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import io.github.vinceglb.filekit.readBytes
import kotlinx.browser.document
import kotlinx.browser.window
import kotlinx.coroutines.launch
import org.w3c.dom.events.Event
import kotlin.time.Instant
import net.winedownwednesday.web.utils.WdwDateClock
import net.winedownwednesday.web.utils.WdwLocalDate
import net.winedownwednesday.web.utils.computeOnboardingComplete
import net.winedownwednesday.web.utils.formatPhoneNumberForDisplay
import net.winedownwednesday.web.utils.formatResendCooldown
import net.winedownwednesday.web.utils.isNonUsPhoneNumber
import net.winedownwednesday.web.utils.normalizeNanpPhoneDigits
import net.winedownwednesday.web.utils.parseCommaSeparatedTags
import net.winedownwednesday.web.data.models.UserProfileData
import net.winedownwednesday.web.data.network.NetworkMonitor
import net.winedownwednesday.web.data.network.SendVerificationResult
import net.winedownwednesday.web.viewmodels.AuthPageViewModel
import net.winedownwednesday.web.viewmodels.ProfileEditDraftState
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import wdw_web.composeapp.generated.resources.Res
import wdw_web.composeapp.generated.resources.placeholder
import androidx.compose.ui.unit.sp

@JsFun("() => typeof document !== 'undefined' && document.visibilityState === 'visible'")
private external fun jsProfileDocumentVisible(): Boolean

@Composable
fun ProfilePage(
    isCompactScreen: Boolean,
    onLogout: () -> Unit,
    isNewUser: Boolean,
    userEmail: String,
    viewModel: AuthPageViewModel,
    onNavigateToSettings: () -> Unit = {},
    onNavigateHome: () -> Unit = {},
    onOpenOnboarding: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val userProfile by viewModel.profileData.collectAsStateWithLifecycle()
    val isProfileLoading by viewModel.isFetchingProfile.collectAsStateWithLifecycle()
    val profileFetchFailed by viewModel.profileFetchFailed.collectAsStateWithLifecycle()
    val isOnline by NetworkMonitor.isOnline.collectAsStateWithLifecycle()
    val isProfileSaving by viewModel.isSavingProfile.collectAsStateWithLifecycle()
    val isSendingVerification by viewModel.isSendingVerificationEmail.collectAsStateWithLifecycle()
    val verificationCooldownSeconds by viewModel.profileResendCooldownSeconds.collectAsStateWithLifecycle()
    val isInitialLoadComplete by viewModel.initialLoadComplete.collectAsStateWithLifecycle()
    val editDraft by viewModel.profileEditDraft.collectAsStateWithLifecycle()
    val flags = LocalFeatureFlags.current
    val editMode = editDraft.isEditing

    // Live email verification sync on mount and when returning to the tab/window so users who
    // click their verification email outside the onboarding wizard see verified state immediately.
    DisposableEffect(viewModel) {
        viewModel.syncLiveEmailVerificationForProfile()
        val visibilityListener: (Event) -> Unit = {
            if (jsProfileDocumentVisible()) {
                viewModel.syncLiveEmailVerificationForProfile()
            }
        }
        val focusListener: (Event) -> Unit = {
            if (jsProfileDocumentVisible()) {
                viewModel.syncLiveEmailVerificationForProfile()
            }
        }
        document.addEventListener("visibilitychange", visibilityListener)
        window.addEventListener("focus", focusListener)
        onDispose {
            document.removeEventListener("visibilitychange", visibilityListener)
            window.removeEventListener("focus", focusListener)
        }
    }

    // Wait for initialLoadComplete (feature flags hydrated) before auto-opening
    // flat edit mode so onboardingEnforcement=true never races with default false (P3-AUTH-03).
    LaunchedEffect(isInitialLoadComplete, isNewUser, flags.onboardingEnforcement) {
        if (isInitialLoadComplete && isNewUser && !flags.onboardingEnforcement) {
            viewModel.maybeAutoBeginNewUserEdit(userProfile)
        }
    }

    // Consume one-shot post-onboarding redirect driven by viewModelScope if fired.
    val latestOnNavigateHome by rememberUpdatedState(onNavigateHome)
    LaunchedEffect(viewModel) {
        viewModel.onboardingRedirectHome.collect {
            latestOnNavigateHome()
        }
    }

    var toastSeq by remember { mutableStateOf(0) }
    var toastEvent by remember { mutableStateOf<Triple<Int, String, Boolean>?>(null) }
    fun showToast(message: String, isError: Boolean = false) {
        toastSeq++
        toastEvent = Triple(toastSeq, message, isError)
    }

    val isDark = LocalIsDarkTheme.current

    Surface(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(vertical = 32.dp, horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Your Profile",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                Text(
                    text = if (editMode)
                        "Update your personal information"
                    else
                        "View and edit your personal details",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(bottom = 16.dp)
                )

                Card(
                    shape = RoundedCornerShape(16.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = if (isDark) 8.dp else 2.dp),
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant,
                    ),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    modifier = if (isCompactScreen) {
                        Modifier.fillMaxWidth()
                    } else {
                        Modifier.width(450.dp)
                    }
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Single stable item key so profile editing survives refreshes.
                        item(key = "profile_section") {
                            if (editMode) {
                                ProfileEditSection(
                                    profile = userProfile,
                                    draft = editDraft,
                                    editMode = editMode,
                                    isSaving = isProfileSaving,
                                    isSendingVerification = isSendingVerification,
                                    isOnline = isOnline,
                                    verificationCooldownSeconds = verificationCooldownSeconds,
                                    onUpdateDraft = viewModel::updateProfileEditDraft,
                                    onDecodeImage = viewModel::launchProfileImageDecode,
                                    onSave = { updatedProfile ->
                                        val startEpoch = viewModel.sessionEpochFlow.value
                                        viewModel.saveProfile(
                                            updatedProfile,
                                            skipOptimisticUpdate = true,
                                        ) { success ->
                                            if (viewModel.sessionEpochFlow.value != startEpoch) {
                                                return@saveProfile
                                            }
                                            if (success) {
                                                viewModel.discardProfileEdit()
                                                showToast("Profile saved!")
                                            } else {
                                                showToast("Error saving profile.", isError = true)
                                            }
                                        }
                                    },
                                    onCancel = {
                                        viewModel.discardProfileEdit()
                                    },
                                    isNewUser = isNewUser,
                                    userEmail = userEmail,
                                    onEmailVerification = {
                                        if (!isOnline) {
                                            showToast(
                                                "An internet connection is required to send a verification email.",
                                                isError = true,
                                            )
                                        } else {
                                            val startEpoch = viewModel.sessionEpochFlow.value
                                            viewModel.sendVerificationEmail(userEmail) { result ->
                                                if (viewModel.sessionEpochFlow.value != startEpoch) {
                                                    return@sendVerificationEmail
                                                }
                                                when (result) {
                                                    is SendVerificationResult.Sent ->
                                                        showToast("Verification email sent. Please check your inbox.")
                                                    is SendVerificationResult.AlreadyVerified ->
                                                        showToast("Your email is already verified!")
                                                    is SendVerificationResult.RateLimited ->
                                                        showToast(result.message, isError = true)
                                                    is SendVerificationResult.SessionRevoked -> Unit
                                                    is SendVerificationResult.Error ->
                                                        showToast(result.message, isError = true)
                                                }
                                            }
                                        }
                                    }
                                )
                                AnimatedVisibility(visible = isProfileSaving) {
                                    Spacer(modifier = Modifier.height(16.dp))
                                    LinearProgressBar()
                                }
                            } else {
                                val currentProfile = userProfile
                                if (currentProfile != null &&
                                    (!isProfileLoading || currentProfile.isEffectivelyOnboardingComplete)
                                ) {
                                    if (flags.onboardingEnforcement && !currentProfile.isEffectivelyOnboardingComplete) {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = wdwAccentSurface(isDark),
                                            border = androidx.compose.foundation.BorderStroke(
                                                1.dp,
                                                wdwAccentColor(isDark).copy(alpha = 0.4f),
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(bottom = 14.dp),
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(14.dp),
                                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                Text(
                                                    text = "Finish setting up your profile",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                )
                                                Text(
                                                    text = "Complete your name, phone number, and email verification to unlock Event RSVPs and Bubbly Chat.",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                                Button(
                                                    onClick = onOpenOnboarding,
                                                    colors = wdwPrimaryButtonColors(isDark),
                                                    shape = RoundedCornerShape(10.dp),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .heightIn(min = 44.dp),
                                                ) {
                                                    Text("Continue Setup Wizard")
                                                }
                                            }
                                        }
                                    }
                                    ProfileReadSection(
                                        profile = currentProfile,
                                        editMode = editMode,
                                        onEdit = { viewModel.beginProfileEdit(currentProfile) },
                                        viewModel = viewModel
                                    )
                                } else if (isProfileLoading) {
                                    ProfileCardSkeleton()
                                } else if (profileFetchFailed) {
                                    OfflineOrErrorState(
                                        title = if (!isOnline) {
                                            "You're offline"
                                        } else {
                                            "Couldn't load your profile"
                                        },
                                        subtitle = if (!isOnline) {
                                            "Connect to the internet to load your profile details."
                                        } else {
                                            "Please check your connection and try again."
                                        },
                                        onRetry = {
                                            if (userEmail.isNotBlank()) {
                                                viewModel.fetchProfile(userEmail, force = true)
                                            }
                                        }
                                    )
                                } else {
                                    ProfileCardSkeleton()
                                }
                            }
                        }

                        item(key = "profile_spacer") {
                            Spacer(modifier = Modifier.height(16.dp))
                        }

                        if (!editMode) {
                            item(key = "profile_actions") {
                                val canEditProfile =
                                    (userProfile != null &&
                                        (!isProfileLoading || userProfile?.isEffectivelyOnboardingComplete == true)) ||
                                    (isNewUser && !isProfileLoading && !profileFetchFailed)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Button(
                                        onClick = { viewModel.beginProfileEdit(userProfile) },
                                        enabled = canEditProfile,
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = wdwPrimaryButtonColors()
                                    ) {
                                        Text("Edit Profile")
                                    }

                                    Button(
                                        onClick = onNavigateToSettings,
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                            contentColor = MaterialTheme.colorScheme.onSurface
                                        )
                                    ) {
                                        Text("Settings")
                                    }

                                    Button(
                                        onClick = { onLogout() },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                            contentColor = MaterialTheme.colorScheme.onSurface
                                        )
                                    ) {
                                        Text("Sign Out")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    toastEvent?.let { (seq, msg, isErr) ->
        key(seq) {
            Toast(
                message = msg,
                isError = isErr,
                onDismiss = {
                    if (toastEvent?.first == seq) toastEvent = null
                },
            )
        }
    }
}


@Composable
fun ProfileReadSection(
    profile: UserProfileData,
    editMode: Boolean,
    onEdit: () -> Unit,
    viewModel: AuthPageViewModel
) {
    val formattedPhone = formatPhoneNumberForDisplay(profile.phone)
    val statusSuccess = wdwSuccessColor()
    val statusFail = wdwDangerColor()

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ProfilePictureSection(
                profileImageBitmap = profile.profileImageBitmap,
                editMode = editMode,
                onImageUploaded = {},
                profileImageUrl = profile.profileImageUrl
            )

            Text(
                text = profile.name ?: "",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )

            Text(
                text = profile.email ?: "",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text(
                text = formattedPhone,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (!profile.birthDate.isNullOrEmpty()) {
                Text(
                    text = "Birth Date: ${profile.birthDate}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Verified:",
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.width(80.dp)
                )

                if (profile.isVerified == true) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Verified",
                        tint = statusSuccess,
                    )
                } else {
                    Icon(
                        imageVector = WdwIcons.Cancel,
                        contentDescription = "Not Verified",
                        tint = statusFail
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Member:",
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.width(80.dp)
                )
                if (profile.isMember == true) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Member",
                        tint = statusSuccess,
                    )
                } else {
                    Icon(
                        imageVector = WdwIcons.Cancel,
                        contentDescription = "Not Member",
                        tint = statusFail
                    )
                }
            }

            if (!profile.profession.isNullOrEmpty()) {
                Text(
                    text = "Profession: ${profile.profession}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (!profile.company.isNullOrEmpty()) {
                Text(
                    text = "Company: ${profile.company}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (!profile.interests.isNullOrEmpty()) {
                Text(
                    text = "Interests: ${profile.interests.joinToString(", ")}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (!profile.favoriteWines.isNullOrEmpty()) {
                Text(
                    text = "Favorite Wines: ${profile.favoriteWines.joinToString(", ")}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = "About Me",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = profile.aboutMe ?: "",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            if (editMode) {
                Button(onClick = onEdit) {
                    Text("Edit")
                }
            }
        }
    }
}


@Composable
fun ProfileEditSection(
    profile: UserProfileData?,
    draft: ProfileEditDraftState,
    editMode: Boolean,
    isSaving: Boolean,
    onUpdateDraft: ((ProfileEditDraftState) -> ProfileEditDraftState) -> Unit,
    onDecodeImage: (suspend () -> Bitmap, (Bitmap) -> Unit, (String) -> Unit) -> Unit,
    onSave: (UserProfileData) -> Unit,
    onCancel: () -> Unit,
    onEmailVerification: () -> Unit,
    isNewUser: Boolean,
    userEmail: String,
    isSendingVerification: Boolean = false,
    isOnline: Boolean = true,
    verificationCooldownSeconds: Int = 0,
) {
    val flags = LocalFeatureFlags.current
    val enforced = flags.onboardingEnforcement

    // Read-only server-owned fields directly from profile/userEmail so saving
    // never overwrites fresh server flags with stale cached copies (AUTH-19).
    val email = profile?.email?.takeIf { it.isNotBlank() } ?: userEmail
    val isVerified = profile?.isVerified ?: false
    val isMember = profile?.isMember ?: false
    val hasPassword = profile?.hasPassword ?: false
    val hasPasskey = profile?.hasPasskey ?: false

    val preserveNonUsPhone = isNonUsPhoneNumber(draft.initialPhoneRaw) &&
        (!draft.phoneEdited || isNonUsPhoneNumber(draft.phone))
    val effectivePhone = when {
        !draft.phoneEdited && isNonUsPhoneNumber(draft.initialPhoneRaw) ->
            draft.initialPhoneRaw?.trim()?.takeIf { it.isNotEmpty() }
        isNonUsPhoneNumber(draft.phone) ->
            draft.phone.trim().takeIf { it.isNotEmpty() }
        else ->
            normalizeNanpPhoneDigits(draft.phone).takeIf { it.isNotEmpty() }
    }
    val parsedInterests = parseCommaSeparatedTags(draft.interestsText)
    val parsedFavoriteWines = parseCommaSeparatedTags(draft.favoriteWinesText)
    val computedOnboarding = computeOnboardingComplete(
        existingComplete = profile?.isOnboardingComplete,
        name = draft.name,
        phone = effectivePhone,
        isVerified = isVerified,
    )

    val baseProfile = profile ?: UserProfileData(
        name = draft.name,
        email = email,
        phone = effectivePhone,
        aboutMe = draft.aboutMe.ifBlank { null },
    )
    val updatedProfile = baseProfile.copy(
        name = draft.name.trim(),
        email = email,
        phone = effectivePhone,
        aboutMe = draft.aboutMe.trim().ifBlank { null },
        profileImageBitmap = draft.profileImageBitmap,
        profileImageUrl = draft.profileImageUrl,
        removeProfileImage = if (draft.removeProfileImage) true else null,
        birthDate = draft.birthDate,
        isVerified = isVerified,
        isMember = isMember,
        hasPassword = hasPassword,
        hasPasskey = hasPasskey,
        isOnboardingComplete = computedOnboarding,
        eventRsvps = profile?.eventRsvps ?: emptyMap(),
        blockedEmails = profile?.blockedEmails ?: emptyList(),
        profession = draft.profession.trim().ifBlank { null },
        company = draft.company.trim().ifBlank { null },
        interests = parsedInterests,
        favoriteWines = parsedFavoriteWines,
    )

    val isDark = LocalIsDarkTheme.current
    val accent = wdwAccentColor(isDark)
    val fieldColors = wdwOutlinedTextFieldColors(isDark)
    val statusSuccess = wdwSuccessColor(isDark)
    val statusFail = wdwDangerColor(isDark)

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            ProfilePictureSection(
                profileImageBitmap = draft.profileImageBitmap,
                editMode = editMode,
                onImageUploaded = { bmp ->
                    onUpdateDraft {
                        it.copy(
                            profileImageBitmap = bmp,
                            profileImageUrl = null, // Bitmap replaces URL
                            removeProfileImage = false,
                        )
                    }
                },
                profileImageUrl = draft.profileImageUrl,
                onImageRemoved = {
                    onUpdateDraft {
                        it.copy(
                            profileImageBitmap = null,
                            profileImageUrl = null,
                            removeProfileImage = true,
                        )
                    }
                },
                externalBitmapToCrop = draft.bitmapToCrop,
                onExternalBitmapToCropChange = { bmp ->
                    onUpdateDraft { it.copy(bitmapToCrop = bmp) }
                },
                onDecodeImage = onDecodeImage,
                enabled = !isSaving,
            )

            Spacer(modifier = Modifier.height(16.dp))

            // ── Personal Info Section ──
            Text(
                text = "Personal Info",
                style = MaterialTheme.typography.titleSmall,
                color = accent,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))

            WdwOutlinedTextField(
                value = draft.name,
                onValueChange = { value -> onUpdateDraft { it.copy(name = value) } },
                label = { Text("Name *") },
                enabled = !isSaving,
                isError = draft.name.isBlank(),
                colors = fieldColors
            )
            Spacer(modifier = Modifier.height(8.dp))

            WdwOutlinedTextField(
                value = email,
                onValueChange = {},
                readOnly = true,
                label = { Text("Email *") },
                colors = fieldColors
            )
            Spacer(modifier = Modifier.height(8.dp))

            if (preserveNonUsPhone) {
                WdwOutlinedTextField(
                    value = draft.phone,
                    onValueChange = { value ->
                        onUpdateDraft { it.copy(phone = value, phoneEdited = true) }
                    },
                    label = { Text("Phone *") },
                    enabled = !isSaving,
                    isError = draft.phone.isBlank(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    colors = fieldColors,
                )
            } else {
                WdwPhoneOutlinedTextField(
                    phone = draft.phone,
                    onPhoneChange = { value ->
                        onUpdateDraft {
                            it.copy(
                                phone = normalizeNanpPhoneDigits(value),
                                phoneEdited = true,
                            )
                        }
                    },
                    label = { Text("Phone *") },
                    enabled = !isSaving,
                    isError = draft.phone.isBlank(),
                    colors = fieldColors,
                )
            }


            Spacer(modifier = Modifier.height(8.dp))

            BirthDateField(
                birthDate = draft.birthDate,
                onBirthDateChange = { value ->
                    onUpdateDraft { it.copy(birthDate = value, showDatePicker = false) }
                },
                showDatePicker = draft.showDatePicker,
                onShowDatePickerChange = { show ->
                    if (!isSaving) onUpdateDraft { it.copy(showDatePicker = show) }
                }
            )

            Spacer(modifier = Modifier.height(16.dp))

            // ── About You Section ──
            Text(
                text = "About You",
                style = MaterialTheme.typography.titleSmall,
                color = accent,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))

            WdwOutlinedTextField(
                value = draft.profession,
                onValueChange = { value -> onUpdateDraft { it.copy(profession = value) } },
                label = { Text("Profession") },
                enabled = !isSaving,
                colors = fieldColors
            )
            Spacer(modifier = Modifier.height(8.dp))

            WdwOutlinedTextField(
                value = draft.company,
                onValueChange = { value -> onUpdateDraft { it.copy(company = value) } },
                label = { Text("Company") },
                enabled = !isSaving,
                colors = fieldColors
            )
            Spacer(modifier = Modifier.height(8.dp))

            WdwOutlinedTextField(
                value = draft.interestsText,
                onValueChange = { value -> onUpdateDraft { it.copy(interestsText = value) } },
                label = { Text("Interests (comma-separated)") },
                enabled = !isSaving,
                colors = fieldColors,
                placeholder = { Text("Wine, Travel, Cooking") }
            )
            Spacer(modifier = Modifier.height(8.dp))

            WdwOutlinedTextField(
                value = draft.favoriteWinesText,
                onValueChange = { value -> onUpdateDraft { it.copy(favoriteWinesText = value) } },
                label = { Text("Favorite Wines (comma-separated)") },
                enabled = !isSaving,
                colors = fieldColors,
                placeholder = { Text("Cabernet, Merlot, Pinot Noir") }
            )
            Spacer(modifier = Modifier.height(8.dp))

            WdwOutlinedTextField(
                value = draft.aboutMe,
                onValueChange = { value -> onUpdateDraft { it.copy(aboutMe = value) } },
                label = { Text("About Me") },
                enabled = !isSaving,
                colors = fieldColors,
                modifier = Modifier.heightIn(min = 80.dp)
            )

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Verified:",
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.width(80.dp)
                )

                if (isVerified) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Verified",
                        tint = statusSuccess,
                    )
                } else {
                    Icon(
                        imageVector = WdwIcons.Cancel,
                        contentDescription = "Not Verified",
                        tint = statusFail
                    )
                    val verifyDisabled = isSendingVerification ||
                        isSaving ||
                        !isOnline ||
                        verificationCooldownSeconds > 0
                    Button(
                        onClick = {
                            if (isOnline && !verifyDisabled) {
                                onEmailVerification()
                            }
                        },
                        enabled = !verifyDisabled,
                        colors = wdwPrimaryButtonColors()
                    ) {
                        val verifyLabel = when {
                            isSendingVerification -> "Sending..."
                            verificationCooldownSeconds > 0 ->
                                "Resend in ${formatResendCooldown(verificationCooldownSeconds)}"
                            else -> "Verify your email"
                        }
                        Text(verifyLabel)
                    }
                }
            }

            if (enforced && !isVerified) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = wdwAccentSurface(isDark),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    ) {
                        Icon(
                            imageVector = WdwIcons.MarkEmailRead,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Email verification is required to access messaging and events",
                            color = accent,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Member:",
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.width(80.dp)
                )
                if (isMember) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Member",
                        tint = statusSuccess,
                    )
                } else {
                    Icon(
                        imageVector = WdwIcons.Cancel,
                        contentDescription = "Not Member",
                        tint = statusFail
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Button(
                    onClick = { onSave(updatedProfile) },
                    enabled = !isSaving,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    colors = wdwPrimaryButtonColors()
                ) {
                    Text(if (isSaving) "Saving..." else "Save")
                }

                Button(
                    onClick = { onCancel() },
                    enabled = !isSaving,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    )
                ) {
                    Text(
                        text = if (isNewUser && !enforced) "Skip for now" else "Discard Changes"
                    )
                }
            }
        }
    }
}

private val BIRTH_MONTH_NAMES = listOf(
    "January", "February", "March", "April", "May", "June",
    "July", "August", "September", "October", "November", "December"
)

@Composable
fun BirthDateField(
    birthDate: String?,
    onBirthDateChange: (String?) -> Unit,
    showDatePicker: Boolean,
    onShowDatePickerChange: (Boolean) -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val currentYear = remember { WdwDateClock.currentYear().coerceIn(2024, 2100) }
    val years = remember(currentYear) { (currentYear downTo 1900).toList() }

    val seededDate = remember(birthDate, currentYear) {
        parseDateToUtcMillis(birthDate)
            ?.let { WdwDateClock.utcDateTimeFromMillis(it).date }
            ?: WdwLocalDate(year = (currentYear - 30).coerceIn(1900, currentYear), monthNumber = 1, dayOfMonth = 1)
    }

    var selectedYear by remember { mutableIntStateOf(seededDate.year) }
    var selectedMonth by remember { mutableIntStateOf(seededDate.monthNumber) }
    var selectedDay by remember { mutableIntStateOf(seededDate.dayOfMonth) }
    var monthExpanded by remember { mutableStateOf(false) }
    var dayExpanded by remember { mutableStateOf(false) }
    var yearExpanded by remember { mutableStateOf(false) }

    // Reseed selection whenever opened so cancelled selections never
    // stick and an existing birthDate is always highlighted (AUTH-19).
    LaunchedEffect(showDatePicker, birthDate) {
        if (showDatePicker) {
            val initial = parseDateToUtcMillis(birthDate)
                ?.let { WdwDateClock.utcDateTimeFromMillis(it).date }
                ?: WdwLocalDate(year = (currentYear - 30).coerceIn(1900, currentYear), monthNumber = 1, dayOfMonth = 1)
            selectedYear = initial.year.coerceIn(1900, currentYear)
            selectedMonth = initial.monthNumber.coerceIn(1, 12)
            selectedDay = initial.dayOfMonth.coerceIn(1, WdwLocalDate.daysInMonth(selectedYear, selectedMonth))
            monthExpanded = false
            dayExpanded = false
            yearExpanded = false
        }
    }

    Box(
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Transparent)
                .clickable {
                    onShowDatePickerChange(true)
                }
        ) {
            WdwOutlinedTextField(
                value = birthDate ?: "",
                onValueChange = { onBirthDateChange(it) },
                label = { Text("Date of birth") },
                placeholder = { Text("MM/DD/YYYY") },
                readOnly = true,
                interactionSource = source,
                colors = wdwOutlinedTextFieldColors(),
            )
        }

        Button(
            onClick = {
                onShowDatePickerChange(true)
            },
            modifier = Modifier.fillMaxSize(),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.Transparent,
            )
        ) {
            Text("")
        }

        if (showDatePicker) {
            val maxDay = WdwLocalDate.daysInMonth(selectedYear, selectedMonth)
            val clampedDay = selectedDay.coerceIn(1, maxDay)
            if (clampedDay != selectedDay) {
                selectedDay = clampedDay
            }
            AlertDialog(
                onDismissRequest = { onShowDatePickerChange(false) },
                title = { Text("Select Date of Birth") },
                text = {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "${BIRTH_MONTH_NAMES[selectedMonth - 1]} $clampedDay, $selectedYear",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = wdwAccentColor()
                        )
                        // Month selector
                        Box(modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { monthExpanded = true },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Month: ${BIRTH_MONTH_NAMES[selectedMonth - 1]}")
                            }
                            DropdownMenu(
                                expanded = monthExpanded,
                                onDismissRequest = { monthExpanded = false },
                                modifier = Modifier.heightIn(max = 280.dp)
                            ) {
                                BIRTH_MONTH_NAMES.forEachIndexed { idx, label ->
                                    DropdownMenuItem(
                                        text = { Text(label) },
                                        onClick = {
                                            selectedMonth = idx + 1
                                            val limit = WdwLocalDate.daysInMonth(selectedYear, selectedMonth)
                                            if (selectedDay > limit) selectedDay = limit
                                            monthExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                        // Day & Year selectors side by side
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                OutlinedButton(
                                    onClick = { dayExpanded = true },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Day: $clampedDay")
                                }
                                DropdownMenu(
                                    expanded = dayExpanded,
                                    onDismissRequest = { dayExpanded = false },
                                    modifier = Modifier.heightIn(max = 260.dp)
                                ) {
                                    for (d in 1..maxDay) {
                                        DropdownMenuItem(
                                            text = { Text(d.toString()) },
                                            onClick = {
                                                selectedDay = d
                                                dayExpanded = false
                                            }
                                        )
                                    }
                                }
                            }
                            Box(modifier = Modifier.weight(1f)) {
                                OutlinedButton(
                                    onClick = { yearExpanded = true },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Year: $selectedYear")
                                }
                                DropdownMenu(
                                    expanded = yearExpanded,
                                    onDismissRequest = { yearExpanded = false },
                                    modifier = Modifier.heightIn(max = 260.dp)
                                ) {
                                    years.forEach { y ->
                                        DropdownMenuItem(
                                            text = { Text(y.toString()) },
                                            onClick = {
                                                selectedYear = y
                                                val limit = WdwLocalDate.daysInMonth(selectedYear, selectedMonth)
                                                if (selectedDay > limit) selectedDay = limit
                                                yearExpanded = false
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val formatted = buildString {
                                append(selectedMonth.toString().padStart(2, '0'))
                                append("/")
                                append(clampedDay.toString().padStart(2, '0'))
                                append("/")
                                append(selectedYear)
                            }
                            onBirthDateChange(formatted)
                            onShowDatePickerChange(false)
                        }
                    ) {
                        Text("Confirm")
                    }
                },
                dismissButton = {
                    Button(onClick = { onShowDatePickerChange(false) }) {
                        Text("Cancel")
                    }
                }
            )
        }
    }
}

internal fun parseDateToUtcMillis(dateStr: String?): Long? {
    if (dateStr.isNullOrBlank()) return null
    val parts = dateStr.trim().split("/")
    if (parts.size != 3) return null
    val month = parts[0].toIntOrNull() ?: return null
    val day = parts[1].toIntOrNull() ?: return null
    val year = parts[2].toIntOrNull() ?: return null
    if (month !in 1..12 || day !in 1..31 || year !in 1900..2100) return null
    val iso = buildString {
        append(year.toString().padStart(4, '0'))
        append('-')
        append(month.toString().padStart(2, '0'))
        append('-')
        append(day.toString().padStart(2, '0'))
        append("T00:00:00Z")
    }
    return runCatching { Instant.parse(iso).toEpochMilliseconds() }.getOrNull()
}

@Composable
fun ProfilePictureSection(
    profileImageUrl: String?,
    profileImageBitmap: Bitmap?,
    editMode: Boolean,
    onImageUploaded: (Bitmap) -> Unit,
    onImageRemoved: (() -> Unit)? = null,
    externalBitmapToCrop: Bitmap? = null,
    onExternalBitmapToCropChange: ((Bitmap?) -> Unit)? = null,
    onDecodeImage: ((suspend () -> Bitmap, (Bitmap) -> Unit, (String) -> Unit) -> Unit)? = null,
    enabled: Boolean = true,
) {
    val coroutineScope = rememberCoroutineScope()
    var showActionSheet by rememberSaveable { mutableStateOf(false) }
    var showFullScreenViewer by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(enabled) {
        if (!enabled) {
            showActionSheet = false
        }
    }
    var localBitmapToCrop by remember { mutableStateOf<Bitmap?>(null) }
    val bitmapToCrop = if (onExternalBitmapToCropChange != null) {
        externalBitmapToCrop
    } else {
        localBitmapToCrop
    }
    val setBitmapToCrop: (Bitmap?) -> Unit = { bmp ->
        if (onExternalBitmapToCropChange != null) {
            onExternalBitmapToCropChange(bmp)
        } else {
            localBitmapToCrop = bmp
        }
    }
    var imageDecodeError by rememberSaveable { mutableStateOf<String?>(null) }
    val hasExistingPhoto = !profileImageUrl.isNullOrEmpty() || profileImageBitmap != null

    Box(
        modifier = Modifier
            .size(100.dp)
            .clip(CircleShape)
    ) {
        val launcher = rememberFilePickerLauncher(
            mode = FileKitMode.Single,
            type = FileKitType.Image,
        ) { file ->
            if (file != null) {
                val decodeAction: suspend () -> Bitmap = {
                    val bytes = file.readBytes()
                    val skiaImage = Image.makeFromEncoded(bytes)
                    val bitmap = Bitmap().apply {
                        allocPixels(
                            ImageInfo.makeN32Premul(
                                skiaImage.width,
                                skiaImage.height
                            )
                        )
                    }
                    skiaImage.readPixels(bitmap, 0, 0)
                    bitmap
                }
                if (onDecodeImage != null) {
                    onDecodeImage(
                        decodeAction,
                        { bmp -> setBitmapToCrop(bmp) },
                        { err -> imageDecodeError = err },
                    )
                } else {
                    coroutineScope.launch {
                        try {
                            setBitmapToCrop(decodeAction())
                        } catch (_: Throwable) {
                            imageDecodeError = "Could not open this image. Please choose a PNG, JPEG, or WebP photo."
                        }
                    }
                }
            }
        }

        if (!profileImageUrl.isNullOrEmpty()) {
            WdwAsyncImage(
                url = profileImageUrl,
                contentDescription = "Profile Picture",
                decodeWidthPx = 320,
                decodeHeightPx = 320,
                cacheTag = "avatar320",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            if (profileImageBitmap != null) {
                val composeBitmap = remember(profileImageBitmap) {
                    profileImageBitmap.asComposeImageBitmap()
                }
                androidx.compose.foundation.Image(
                    bitmap = composeBitmap,
                    contentDescription = "Profile Picture",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                androidx.compose.foundation.Image(
                    painter = painterResource(Res.drawable.placeholder),
                    contentDescription = "Profile Picture Placeholder",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }
        }

        if (editMode) {
            Button(
                onClick = {
                    if (hasExistingPhoto) {
                        showActionSheet = true
                    } else {
                        launcher.launch()
                    }
                },
                enabled = enabled,
                modifier = Modifier.fillMaxSize(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.Black.copy(alpha = 0.4f),
                    contentColor = Color.White
                )
            ) {
                Text(
                    if (hasExistingPhoto) "Edit" else "Add",
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }

        // Action Sheet popup
        if (showActionSheet) {
            ProfilePhotoActionSheet(
                onViewPhoto = {
                    showActionSheet = false
                    showFullScreenViewer = true
                },
                onCropExisting = {
                    showActionSheet = false
                    if (profileImageBitmap != null) {
                        setBitmapToCrop(profileImageBitmap)
                    }
                },
                onChooseNew = {
                    showActionSheet = false
                    launcher.launch()
                },
                onRemove = {
                    showActionSheet = false
                    onImageRemoved?.invoke()
                },
                onDismiss = { showActionSheet = false },
                hasExistingPhoto = hasExistingPhoto,
                hasExistingBitmap = profileImageBitmap != null
            )
        }
    }

    // Full-screen photo viewer
    if (showFullScreenViewer) {
        FullScreenPhotoViewer(
            profileImageUrl = profileImageUrl,
            profileImageBitmap = profileImageBitmap,
            onDismiss = { showFullScreenViewer = false }
        )
    }

    // Image cropper
    bitmapToCrop?.let { bitmap ->
        ImageCropperDialog(
            sourceBitmap = bitmap,
            onCropped = { croppedBitmap ->
                onImageUploaded(croppedBitmap)
                setBitmapToCrop(null)
            },
            onDismiss = { setBitmapToCrop(null) }
        )
    }

    imageDecodeError?.let { errorMessage ->
        AlertDialog(
            onDismissRequest = { imageDecodeError = null },
            title = { Text("Unsupported Image") },
            text = { Text(errorMessage) },
            confirmButton = {
                Button(onClick = { imageDecodeError = null }) {
                    Text("OK")
                }
            }
        )
    }
}

@Composable
private fun ProfilePhotoActionSheet(
    onViewPhoto: () -> Unit,
    onCropExisting: () -> Unit,
    onChooseNew: () -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
    hasExistingPhoto: Boolean,
    hasExistingBitmap: Boolean
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Profile Photo") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    onClick = onViewPhoto,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("View Photo", color = MaterialTheme.colorScheme.onSurface)
                }
                if (hasExistingBitmap) {
                    TextButton(
                        onClick = onCropExisting,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Crop Photo", color = MaterialTheme.colorScheme.onSurface)
                    }
                }
                TextButton(
                    onClick = onChooseNew,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Choose New Photo", color = MaterialTheme.colorScheme.onSurface)
                }
                TextButton(
                    onClick = onRemove,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Remove Photo", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun FullScreenPhotoViewer(
    profileImageUrl: String?,
    profileImageBitmap: Bitmap?,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Profile Photo") },
        text = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(400.dp),
                contentAlignment = Alignment.Center
            ) {
                if (!profileImageUrl.isNullOrEmpty()) {
                    WdwAsyncImage(
                        url = profileImageUrl,
                        contentDescription = "Profile Picture Full Screen",
                        decodeWidthPx = 1200,
                        decodeHeightPx = 1200,
                        scale = coil3.size.Scale.FIT,
                        cacheTag = "full1200",
                        contentScale = ContentScale.Fit,
                        placeholderColor = Color.Transparent,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else if (profileImageBitmap != null) {
                    val composeBitmap = remember(profileImageBitmap) {
                        profileImageBitmap.asComposeImageBitmap()
                    }
                    androidx.compose.foundation.Image(
                        bitmap = composeBitmap,
                        contentDescription = "Profile Picture Full Screen",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

// ─── Delete Account Section ─────────────────────────────────────────────────

@Composable
fun DeleteAccountSection(
    viewModel: AuthPageViewModel,
    onLogout: () -> Unit,
    showConfirm: Boolean? = null,
    onShowConfirmChange: ((Boolean) -> Unit)? = null,
    confirmText: String? = null,
    onConfirmTextChange: ((String) -> Unit)? = null,
    deleteError: String? = null,
    onDeleteErrorChange: ((String?) -> Unit)? = null,
    confirmFieldModifier: Modifier = Modifier,
) {
    var localShowConfirm by rememberSaveable { mutableStateOf(false) }
    var localConfirmText by rememberSaveable { mutableStateOf("") }
    var localDeleteError by rememberSaveable { mutableStateOf<String?>(null) }
    val activeShowConfirm = showConfirm ?: localShowConfirm
    val activeConfirmText = confirmText ?: localConfirmText
    val activeDeleteError = if (onDeleteErrorChange != null) deleteError else localDeleteError
    val setShowConfirm: (Boolean) -> Unit = { v ->
        if (onShowConfirmChange != null) onShowConfirmChange(v) else localShowConfirm = v
    }
    val setConfirmText: (String) -> Unit = { v ->
        if (onConfirmTextChange != null) onConfirmTextChange(v) else localConfirmText = v
    }
    val setDeleteError: (String?) -> Unit = { v ->
        if (onDeleteErrorChange != null) onDeleteErrorChange(v) else localDeleteError = v
    }
    val isDeleting by viewModel.isDeletingAccount.collectAsStateWithLifecycle()
    val requiredPhrase = "DELETE MY ACCOUNT"

    val dangerColor = MaterialTheme.colorScheme.error
    val dangerContainer = MaterialTheme.colorScheme.errorContainer
    val onDangerContainer = MaterialTheme.colorScheme.onErrorContainer

    Card(
        colors = CardDefaults.cardColors(
            containerColor = dangerContainer.copy(alpha = if (LocalIsDarkTheme.current) 0.55f else 0.7f)
        ),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Text(
                "Danger Zone",
                color = dangerColor,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleSmall
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Permanently delete your account and all associated data. " +
                    "This action cannot be undone.",
                color = onDangerContainer.copy(alpha = 0.8f),
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(12.dp))

            if (!activeShowConfirm) {
                Button(
                    onClick = {
                        setDeleteError(null)
                        setShowConfirm(true)
                    },
                    enabled = !isDeleting,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = dangerColor,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Delete My Account")
                }
            } else {
                Text(
                    "Type \"$requiredPhrase\" to confirm:",
                    color = onDangerContainer,
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(8.dp))
                WdwOutlinedTextField(
                    value = activeConfirmText,
                    onValueChange = {
                        setConfirmText(it)
                        setDeleteError(null)
                    },
                    enabled = !isDeleting,
                    lineLimits = androidx.compose.foundation.text.input.TextFieldLineLimits.SingleLine,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                        cursorColor = dangerColor,
                        focusedBorderColor = dangerColor,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline
                    ),
                    modifier = confirmFieldModifier.fillMaxWidth()
                )
                if (activeDeleteError != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = activeDeleteError,
                        color = dangerColor,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                dangerColor.copy(alpha = 0.14f),
                                RoundedCornerShape(8.dp)
                            )
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = {
                            setShowConfirm(false)
                            setConfirmText("")
                            setDeleteError(null)
                        },
                        enabled = !isDeleting,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = {
                            setDeleteError(null)
                            viewModel.deleteAccount(activeConfirmText) { success ->
                                if (success) {
                                    setShowConfirm(false)
                                    setConfirmText("")
                                    onLogout()
                                } else {
                                    setDeleteError(
                                        "Could not delete your account. Please check your connection and try again."
                                    )
                                }
                            }
                        },
                        enabled = activeConfirmText == requiredPhrase && !isDeleting,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = dangerColor,
                            contentColor = MaterialTheme.colorScheme.onError,
                            disabledContainerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f),
                            disabledContentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.42f),
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            if (isDeleting) "Deleting..."
                            else "Delete Forever"
                        )
                    }
                }
            }
        }
    }
}