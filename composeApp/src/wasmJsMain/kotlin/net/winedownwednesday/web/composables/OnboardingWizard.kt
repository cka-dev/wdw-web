package net.winedownwednesday.web.composables

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.vinceglb.filekit.dialogs.FileKitMode
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import io.github.vinceglb.filekit.readBytes
import kotlinx.browser.document
import kotlinx.browser.window
import net.winedownwednesday.web.data.models.UserProfileData
import net.winedownwednesday.web.data.network.NetworkMonitor
import net.winedownwednesday.web.ui.icons.WdwIcons
import net.winedownwednesday.web.utils.ONBOARDING_TOTAL_STEPS
import net.winedownwednesday.web.utils.STEP_ABOUT_AND_TASTES
import net.winedownwednesday.web.utils.STEP_ESSENTIALS
import net.winedownwednesday.web.utils.STEP_PROFILE_PHOTO
import net.winedownwednesday.web.utils.STEP_VERIFY_EMAIL
import net.winedownwednesday.web.utils.canProceedFromStep
import net.winedownwednesday.web.utils.formatResendCooldown
import net.winedownwednesday.web.utils.isStepSkippable
import net.winedownwednesday.web.utils.normalizeNanpPhoneDigits
import net.winedownwednesday.web.utils.onboardingStepLabel
import net.winedownwednesday.web.viewmodels.AuthPageViewModel
import net.winedownwednesday.web.viewmodels.OnboardingDraftState
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.w3c.dom.events.Event
import wdw_web.composeapp.generated.resources.Res
import wdw_web.composeapp.generated.resources.wdw_new_logo

@JsFun("() => document.visibilityState === 'visible'")
private external fun jsIsDocumentVisible(): Boolean

/**
 * Canonical 4-step Streamlined Onboarding Wizard (`v1.8.1` mobile parity):
 *   0. Welcome & Essentials (Full Name + NANP Phone — required)
 *   1. Verify Email (Firebase Auth live reload + getIdToken(true) + 60s cooldown + visibility polling — required)
 *   2. About & Tastes (Profession, Company, Interests, Favorite Wines — optional, ONLY skippable step)
 *   3. Profile Photo (Choose/Change/Remove Photo + Finish — optional final step, NO Skip button)
 */
@Composable
fun OnboardingWizardScreen(
    profile: UserProfileData?,
    userEmail: String,
    viewModel: AuthPageViewModel,
    onFinishLater: () -> Unit,
    onSignOut: () -> Unit,
    onCompleted: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val draft by viewModel.onboardingDraft.collectAsStateWithLifecycle()
    val isOnline by NetworkMonitor.isOnline.collectAsStateWithLifecycle()
    val isLoggingOut by viewModel.isLoggingOutState.collectAsStateWithLifecycle()
    val isDark = LocalIsDarkTheme.current
    val accent = wdwAccentColor(isDark)
    val danger = wdwDangerColor(isDark)
    val isBusy = draft.isBusy || isLoggingOut
    var showSignOutConfirm by remember { mutableStateOf(false) }

    // Prefill once with dirty-edit protection & Smart Step Resume.
    LaunchedEffect(userEmail, profile?.email, profile?.isVerified, profile?.profileImageUrl) {
        viewModel.prefillOnboardingFromProfile(profile, userEmail)
    }

    // Consume one-shot completion redirect so navigating away mid-save still finishes cleanly.
    val latestOnCompleted by rememberUpdatedState(onCompleted)
    LaunchedEffect(viewModel) {
        viewModel.onboardingRedirectHome.collect {
            latestOnCompleted()
        }
    }

    // Cancel background tasks on unmount.
    DisposableEffect(viewModel) {
        onDispose {
            viewModel.stopAllOnboardingBackgroundTasks()
        }
    }

    // Hoist Step 1 visibilitychange + window.focus observer OUTSIDE AnimatedContent so
    // rapid 1 -> 0 -> 1 step animations never let an exiting composable kill active polling (A-3/I-7).
    val isOnVerifyStep = draft.currentStep == STEP_VERIFY_EMAIL
    DisposableEffect(viewModel, isOnVerifyStep) {
        if (!isOnVerifyStep) {
            viewModel.onVerificationStepBackgrounded()
            onDispose { }
        } else {
            if (jsIsDocumentVisible()) {
                viewModel.onVerificationStepForegrounded()
            }
            val visibilityListener: (Event) -> Unit = {
                if (jsIsDocumentVisible()) {
                    viewModel.onVerificationStepForegrounded()
                } else {
                    viewModel.onVerificationStepBackgrounded()
                }
            }
            val focusListener: (Event) -> Unit = {
                if (jsIsDocumentVisible()) {
                    viewModel.onVerificationStepForegrounded(fromFocusEvent = true)
                }
            }
            document.addEventListener("visibilitychange", visibilityListener)
            window.addEventListener("focus", focusListener)
            onDispose {
                document.removeEventListener("visibilitychange", visibilityListener)
                window.removeEventListener("focus", focusListener)
                viewModel.onVerificationStepBackgrounded()
            }
        }
    }

    // Escape closes Sign Out confirmation dialog when not busy.
    WdwOverlayEscapeHandler(
        enabled = showSignOutConfirm && !isBusy,
        priority = 45,
        onDismiss = { showSignOutConfirm = false },
    )

    val hasActiveOverlay = showSignOutConfirm || draft.bitmapToCrop != null
    val canProceed = canProceedFromStep(
        step = draft.currentStep,
        name = draft.name,
        phone = draft.phone,
        emailVerified = draft.emailVerified,
    )
    val stepIsSkippable = isStepSkippable(draft.currentStep)

    val handlePrimaryAdvance: () -> Unit = {
        if (!isBusy && canProceed) {
            if (draft.currentStep < STEP_PROFILE_PHOTO) {
                viewModel.nextOnboardingStep()
            } else {
                viewModel.completeOnboarding()
            }
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = modifier
            .fillMaxSize()
            .then(
                if (hasActiveOverlay) {
                    Modifier.semantics { hideFromAccessibility() }
                } else {
                    Modifier
                }
            ),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // ── Scrollable Centered Wizard Content ──────────────────────────────
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 560.dp)
                        .fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // Persistent Header Escape Hatches (>= 44x44dp targets)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(
                            enabled = !isBusy,
                            onClick = {
                                viewModel.stopAllOnboardingBackgroundTasks()
                                onFinishLater()
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier.heightIn(min = 44.dp),
                        ) {
                            Text(
                                text = "Finish Later",
                                color = if (isBusy) {
                                    wdwDisabledButtonText(isDark)
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                fontWeight = FontWeight.Medium,
                            )
                        }

                        TextButton(
                            enabled = !isBusy,
                            onClick = { showSignOutConfirm = true },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier.heightIn(min = 44.dp),
                        ) {
                            if (isLoggingOut) {
                                CircularProgressIndicator(
                                    color = danger,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Signing Out…",
                                    color = danger,
                                    fontWeight = FontWeight.Medium,
                                )
                            } else {
                                Text(
                                    text = "Sign Out",
                                    color = if (isBusy) wdwDisabledButtonText(isDark) else danger,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    // Progress Bar
                    OnboardingProgressBar(
                        currentStep = draft.currentStep,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Spacer(Modifier.height(24.dp))

                    // Live-region error banner
                    draft.errorMessage?.let { errorMsg ->
                        OnboardingErrorBanner(
                            message = errorMsg,
                            enabled = !isBusy,
                            onDismiss = { viewModel.clearOnboardingError() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 20.dp),
                        )
                    }

                    // Non-swipeable animated step transitions
                    AnimatedContent(
                        targetState = draft.currentStep,
                        transitionSpec = {
                            val forward = targetState >= initialState
                            slideInHorizontally(
                                animationSpec = tween(260),
                                initialOffsetX = { width -> if (forward) width / 3 else -width / 3 },
                            ) + fadeIn(tween(220)) togetherWith slideOutHorizontally(
                                animationSpec = tween(220),
                                targetOffsetX = { width -> if (forward) -width / 3 else width / 3 },
                            ) + fadeOut(tween(180))
                        },
                        label = "OnboardingWizardSteps",
                    ) { step ->
                        when (step) {
                            STEP_ESSENTIALS -> EssentialsStep(
                                draft = draft,
                                isBusy = isBusy,
                                isDark = isDark,
                                onNameChange = viewModel::updateOnboardingName,
                                onPhoneChange = viewModel::updateOnboardingPhone,
                                onSubmitStep = handlePrimaryAdvance,
                            )
                            STEP_VERIFY_EMAIL -> EmailVerificationStep(
                                draft = draft,
                                fallbackEmail = userEmail,
                                isOnline = isOnline,
                                isBusy = isBusy,
                                isDark = isDark,
                                accent = accent,
                                onCheckNow = { viewModel.checkVerificationNow(userInitiated = true) },
                                onSendOrResend = { viewModel.sendOnboardingVerificationEmail(auto = false) },
                            )
                            STEP_ABOUT_AND_TASTES -> AboutAndTastesStep(
                                draft = draft,
                                isBusy = isBusy,
                                isDark = isDark,
                                accent = accent,
                                onProfessionChange = viewModel::updateOnboardingProfession,
                                onCompanyChange = viewModel::updateOnboardingCompany,
                                onInterestsChange = viewModel::updateOnboardingInterests,
                                onFavoriteWinesChange = viewModel::updateOnboardingFavoriteWines,
                                onSubmitStep = handlePrimaryAdvance,
                            )
                            else -> ProfilePhotoStep(
                                draft = draft,
                                isBusy = isBusy,
                                isDark = isDark,
                                accent = accent,
                                danger = danger,
                                viewModel = viewModel,
                            )
                        }
                    }

                    Spacer(Modifier.height(24.dp))
                }
            }

            // ── Full-Bleed Wizard Bottom Bar ────────────────────────────────────
            WizardBottomBar(
                currentStep = draft.currentStep,
                canProceed = canProceed,
                isSkippable = stepIsSkippable,
                isSubmitting = draft.isSubmitting,
                isBusy = isBusy,
                isDark = isDark,
                onBack = { viewModel.previousOnboardingStep() },
                onSkip = { viewModel.nextOnboardingStep() },
                onPrimary = handlePrimaryAdvance,
            )
        }
    }

    // ── Image Cropper Overlay (Step 3 only) ────────────────────────────────────
    draft.bitmapToCrop?.let { rawBitmap ->
        ImageCropperDialog(
            sourceBitmap = rawBitmap,
            onCropped = { cropped ->
                viewModel.setOnboardingPhotoBitmap(cropped)
            },
            onDismiss = {
                viewModel.setOnboardingBitmapToCrop(null)
            },
        )
    }

    // ── Sign Out Confirmation Modal ────────────────────────────────────────────
    if (showSignOutConfirm) {
        WdwModalDialog(
            onDismissRequest = { if (!isBusy) showSignOutConfirm = false },
            maxWidth = 420.dp,
            showCrest = false,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    text = "Sign Out?",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    text = "You can sign back in anytime to finish setting up your profile.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        enabled = !isBusy,
                        onClick = { showSignOutConfirm = false },
                        modifier = Modifier.heightIn(min = 44.dp),
                    ) {
                        Text(
                            text = "Cancel",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        enabled = !isBusy,
                        onClick = {
                            showSignOutConfirm = false
                            viewModel.stopAllOnboardingBackgroundTasks()
                            onSignOut()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = danger,
                            contentColor = Color.White,
                            disabledContainerColor = wdwDisabledButtonFill(isDark),
                            disabledContentColor = wdwDisabledButtonText(isDark),
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.heightIn(min = 44.dp),
                    ) {
                        Text(
                            text = "Sign Out",
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OnboardingProgressBar(
    currentStep: Int,
    modifier: Modifier = Modifier,
) {
    val clamped = currentStep.coerceIn(0, ONBOARDING_TOTAL_STEPS - 1)
    val label = onboardingStepLabel(clamped)
    val targetFraction = (clamped + 1).toFloat() / ONBOARDING_TOTAL_STEPS.toFloat()
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = tween(260),
        label = "OnboardingProgress",
    )

    Column(
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = "Onboarding progress"
            stateDescription = "Step ${clamped + 1} of $ONBOARDING_TOTAL_STEPS, $label"
        },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Step ${clamped + 1} of $ONBOARDING_TOTAL_STEPS",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = wdwAccentColor(),
                fontWeight = FontWeight.SemiBold,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animatedFraction)
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(WdwOrange),
            )
        }
    }
}

@Composable
private fun OnboardingErrorBanner(
    message: String,
    enabled: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isDark = LocalIsDarkTheme.current
    val danger = wdwDangerColor(isDark)
    Surface(
        color = wdwDangerSurface(isDark),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, danger.copy(alpha = 0.45f)),
        modifier = modifier.semantics {
            liveRegion = LiveRegionMode.Polite
        },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = message,
                color = danger,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                enabled = enabled,
                onClick = onDismiss,
                modifier = Modifier.size(44.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Dismiss error",
                    tint = danger,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun EssentialsStep(
    draft: OnboardingDraftState,
    isBusy: Boolean,
    isDark: Boolean,
    onNameChange: (String) -> Unit,
    onPhoneChange: (String) -> Unit,
    onSubmitStep: () -> Unit,
) {
    val fieldColors = wdwOutlinedTextFieldColors(isDark)
    val phoneFocusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val digits = normalizeNanpPhoneDigits(draft.phone)
    val isPhoneIncomplete = digits.isNotEmpty() && digits.length < 10
    val isPhoneValid = digits.length == 10

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            painter = painterResource(Res.drawable.wdw_new_logo),
            contentDescription = "Wine Down Wednesday",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(76.dp)
                .clip(CircleShape)
                .border(2.dp, WdwOrange, CircleShape),
        )
        Spacer(Modifier.height(20.dp))
        Text(
            text = "Welcome to Wine Down Wednesday",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { heading() },
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Let's set up the essentials so you can RSVP to gatherings, join Bubbly Chat, and discover great wines.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(24.dp))

        WdwOutlinedTextField(
            value = draft.name,
            onValueChange = onNameChange,
            label = { Text("Full Name") },
            placeholder = { Text("e.g. Jordan Taylor") },
            supportingText = { Text("First and last name (used for event check-in)") },
            enabled = !isBusy,
            lineLimits = TextFieldLineLimits.SingleLine,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                imeAction = ImeAction.Next,
            ),
            onKeyboardAction = KeyboardActionHandler {
                phoneFocusRequester.requestFocus()
            },
            colors = fieldColors,
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(Modifier.height(16.dp))

        WdwPhoneOutlinedTextField(
            phone = draft.phone,
            onPhoneChange = onPhoneChange,
            label = { Text("Phone Number") },
            placeholder = { Text("(555) 123-4567") },
            enabled = !isBusy,
            isError = isPhoneIncomplete,
            supportingText = {
                when {
                    isPhoneIncomplete -> Text(
                        text = "Enter a 10-digit US/Canada number (${digits.length}/10)",
                        color = wdwDangerColor(isDark),
                    )
                    isPhoneValid -> Text(
                        text = "Looks good!",
                        color = wdwSuccessColor(isDark),
                    )
                    else -> Text("10-digit US/Canada number — only visible to organizers")
                }
            },
            imeAction = ImeAction.Done,
            onKeyboardAction = KeyboardActionHandler {
                focusManager.clearFocus()
                if (canProceedFromStep(STEP_ESSENTIALS, draft.name, draft.phone, draft.emailVerified) && !isBusy) {
                    onSubmitStep()
                }
            },
            colors = fieldColors,
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(phoneFocusRequester),
        )
    }
}

@Composable
private fun EmailVerificationStep(
    draft: OnboardingDraftState,
    fallbackEmail: String,
    isOnline: Boolean,
    isBusy: Boolean,
    isDark: Boolean,
    accent: Color,
    onCheckNow: () -> Unit,
    onSendOrResend: () -> Unit,
) {
    val displayEmail = draft.userEmail.ifBlank { fallbackEmail }
    val successColor = wdwSuccessColor(isDark)

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(
                    if (draft.emailVerified) wdwSuccessSurface(isDark)
                    else wdwAccentSurface(isDark)
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (draft.emailVerified) WdwIcons.MarkEmailRead else Icons.Default.Email,
                contentDescription = null,
                tint = if (draft.emailVerified) successColor else accent,
                modifier = Modifier.size(32.dp),
            )
        }

        Spacer(Modifier.height(20.dp))

        Text(
            text = if (draft.emailVerified) "Email Verified!" else "Verify your email",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { heading() },
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = if (draft.emailVerified) {
                "You're all set. Click Next to continue."
            } else {
                "Required — click the verification link we send to your inbox to unlock messaging and event RSVPs."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )

        if (displayEmail.isNotBlank()) {
            Spacer(Modifier.height(16.dp))
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Email,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = displayEmail,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }

        Spacer(Modifier.height(20.dp))

        if (draft.emailVerified) {
            Surface(
                color = wdwSuccessSurface(isDark),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, successColor.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { liveRegion = LiveRegionMode.Polite },
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = WdwIcons.CheckCircle,
                        contentDescription = null,
                        tint = successColor,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Email verified successfully",
                        color = successColor,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        } else {
            if (!isOnline) {
                Surface(
                    color = wdwAccentSurface(isDark),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                ) {
                    Text(
                        text = "You're offline. Reconnect to send or check email verification.",
                        color = accent,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                }
            }

            // Primary "I've Verified" check CTA
            Button(
                enabled = !draft.isCheckingVerification && isOnline && !isBusy,
                onClick = onCheckNow,
                colors = wdwPrimaryButtonColors(isDark),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                if (draft.isCheckingVerification) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Checking…", fontWeight = FontWeight.SemiBold)
                } else {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("I've Verified", fontWeight = FontWeight.SemiBold)
                }
            }

            Spacer(Modifier.height(12.dp))

            // Secondary Send / Resend CTA with 60s cooldown
            val resendDisabled = draft.isVerificationEmailPending ||
                draft.resendCooldownSeconds > 0 ||
                !isOnline ||
                isBusy
            OutlinedButton(
                enabled = !resendDisabled,
                onClick = onSendOrResend,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(
                    1.dp,
                    if (resendDisabled) MaterialTheme.colorScheme.outlineVariant else accent,
                ),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = accent,
                    disabledContentColor = wdwDisabledButtonText(isDark),
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                if (draft.isVerificationEmailPending) {
                    CircularProgressIndicator(
                        color = accent,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Sending…", fontWeight = FontWeight.SemiBold)
                } else {
                    val label = when {
                        draft.resendCooldownSeconds > 0 ->
                            "Resend in ${formatResendCooldown(draft.resendCooldownSeconds)}"
                        draft.verificationEmailSent -> "Resend Verification Email"
                        else -> "Send Verification Email"
                    }
                    Text(label, fontWeight = FontWeight.SemiBold)
                }
            }

            if (draft.verificationEmailSent) {
                Spacer(Modifier.height(16.dp))
                Surface(
                    color = wdwAccentSurface(isDark),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.3f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { liveRegion = LiveRegionMode.Polite },
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CircularProgressIndicator(
                                color = accent,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "Waiting for verification…",
                                color = accent,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        Text(
                            text = "Check your inbox (and spam folder) and click the verification link. We'll detect it automatically when you return.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AboutAndTastesStep(
    draft: OnboardingDraftState,
    isBusy: Boolean,
    isDark: Boolean,
    accent: Color,
    onProfessionChange: (String) -> Unit,
    onCompanyChange: (String) -> Unit,
    onInterestsChange: (String) -> Unit,
    onFavoriteWinesChange: (String) -> Unit,
    onSubmitStep: () -> Unit,
) {
    val fieldColors = wdwOutlinedTextFieldColors(isDark)
    val companyFocus = remember { FocusRequester() }
    val interestsFocus = remember { FocusRequester() }
    val winesFocus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(wdwAccentSurface(isDark)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = WdwIcons.WineBar,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(32.dp),
            )
        }
        Spacer(Modifier.height(20.dp))
        Text(
            text = "About & Tastes",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { heading() },
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Optional — helps members get to know you and your palate.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(24.dp))

        WdwOutlinedTextField(
            value = draft.profession,
            onValueChange = onProfessionChange,
            label = { Text("Profession") },
            placeholder = { Text("e.g. Software Engineer") },
            enabled = !isBusy,
            lineLimits = TextFieldLineLimits.SingleLine,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = ImeAction.Next),
            onKeyboardAction = KeyboardActionHandler { companyFocus.requestFocus() },
            colors = fieldColors,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(14.dp))

        WdwOutlinedTextField(
            value = draft.company,
            onValueChange = onCompanyChange,
            label = { Text("Company") },
            placeholder = { Text("e.g. Acme Inc.") },
            enabled = !isBusy,
            lineLimits = TextFieldLineLimits.SingleLine,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = ImeAction.Next),
            onKeyboardAction = KeyboardActionHandler { interestsFocus.requestFocus() },
            colors = fieldColors,
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(companyFocus),
        )
        Spacer(Modifier.height(14.dp))

        WdwOutlinedTextField(
            value = draft.interestsText,
            onValueChange = onInterestsChange,
            label = { Text("Interests") },
            placeholder = { Text("e.g. Travel, Jazz, Cooking") },
            supportingText = { Text("Separate with commas") },
            enabled = !isBusy,
            lineLimits = TextFieldLineLimits.SingleLine,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = ImeAction.Next),
            onKeyboardAction = KeyboardActionHandler { winesFocus.requestFocus() },
            colors = fieldColors,
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(interestsFocus),
        )
        Spacer(Modifier.height(14.dp))

        WdwOutlinedTextField(
            value = draft.favoriteWinesText,
            onValueChange = onFavoriteWinesChange,
            label = { Text("Favorite Wines") },
            placeholder = { Text("e.g. Pinot Noir, Chardonnay, Malbec") },
            supportingText = { Text("Separate with commas") },
            enabled = !isBusy,
            lineLimits = TextFieldLineLimits.SingleLine,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = ImeAction.Done),
            onKeyboardAction = KeyboardActionHandler {
                focusManager.clearFocus()
                onSubmitStep()
            },
            colors = fieldColors,
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(winesFocus),
        )
    }
}

@Composable
private fun ProfilePhotoStep(
    draft: OnboardingDraftState,
    isBusy: Boolean,
    isDark: Boolean,
    accent: Color,
    danger: Color,
    viewModel: AuthPageViewModel,
) {
    val successColor = wdwSuccessColor(isDark)
    val hasPhoto = draft.hasImage
    val pickerLauncher = rememberFilePickerLauncher(
        mode = FileKitMode.Single,
        type = FileKitType.Image,
    ) { file ->
        if (file == null) return@rememberFilePickerLauncher
        viewModel.setOnboardingEncodingPhoto(true)
        viewModel.clearOnboardingError()
        viewModel.launchProfileImageDecode(
            decode = {
                val bytes = file.readBytes()
                val skiaImage = Image.makeFromEncoded(bytes)
                val bmp = Bitmap().apply {
                    allocPixels(
                        ImageInfo.makeN32Premul(skiaImage.width, skiaImage.height)
                    )
                }
                skiaImage.readPixels(bmp, 0, 0)
                bmp
            },
            onSuccess = { bmp ->
                viewModel.setOnboardingBitmapToCrop(bmp)
            },
            onError = {
                viewModel.setOnboardingEncodingPhoto(false)
                viewModel.updateOnboardingDraft {
                    it.copy(
                        isEncodingPhoto = false,
                        errorMessage = "Couldn't process that photo. Please try a different image.",
                    )
                }
            },
        )
    }

    val avatarDescription = if (hasPhoto) "Change profile photo" else "Choose profile photo"

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(wdwAccentSurface(isDark)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Default.Person,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(32.dp),
            )
        }
        Spacer(Modifier.height(20.dp))
        Text(
            text = "Profile Photo",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { heading() },
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Optional — helps members recognize you at gatherings. Tap Finish to save with or without a photo.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(28.dp))

        // Circular Avatar Picker (132dp, single AddAPhoto icon when empty, no duplicate overlay)
        Box(
            modifier = Modifier
                .size(132.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .border(
                    width = 2.dp,
                    color = if (hasPhoto) WdwOrange else MaterialTheme.colorScheme.outlineVariant,
                    shape = CircleShape,
                )
                .semantics {
                    role = Role.Button
                    contentDescription = avatarDescription
                }
                .clickable(
                    enabled = !isBusy,
                    onClickLabel = avatarDescription,
                ) {
                    pickerLauncher.launch()
                },
            contentAlignment = Alignment.Center,
        ) {
            when {
                draft.profileImageBitmap != null -> {
                    val previewBitmap = remember(draft.profileImageBitmap) {
                        draft.profileImageBitmap.asComposeImageBitmap()
                    }
                    Image(
                        bitmap = previewBitmap,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                !draft.imageRemoved && !draft.profileImageUrl.isNullOrBlank() -> {
                    WdwAsyncImage(
                        url = draft.profileImageUrl,
                        contentDescription = null,
                        decodeWidthPx = 320,
                        decodeHeightPx = 320,
                        cacheTag = "avatar320",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                else -> {
                    Icon(
                        imageVector = WdwIcons.AddAPhoto,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(44.dp),
                    )
                }
            }

            if (draft.isEncodingPhoto) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        if (draft.isEncodingPhoto) {
            Text(
                text = "Processing photo…",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
        } else if (hasPhoto) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = WdwIcons.CheckCircle,
                    contentDescription = null,
                    tint = successColor,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "Photo added",
                    color = successColor,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Spacer(Modifier.height(16.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    enabled = !isBusy,
                    onClick = { pickerLauncher.launch() },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(
                        1.dp,
                        if (isBusy) MaterialTheme.colorScheme.outlineVariant else accent,
                    ),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = accent,
                        disabledContentColor = wdwDisabledButtonText(isDark),
                    ),
                    modifier = Modifier.heightIn(min = 44.dp),
                ) {
                    Text("Change Photo", fontWeight = FontWeight.SemiBold)
                }

                TextButton(
                    enabled = !isBusy,
                    onClick = { viewModel.removeOnboardingPhoto() },
                    modifier = Modifier.heightIn(min = 44.dp),
                ) {
                    Icon(
                        imageVector = WdwIcons.DeleteOutline,
                        contentDescription = null,
                        tint = if (isBusy) wdwDisabledButtonText(isDark) else danger,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Remove Photo",
                        color = if (isBusy) wdwDisabledButtonText(isDark) else danger,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        } else {
            Text(
                text = "Click the circle to choose a photo, or click Finish to complete setup.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(16.dp))
            OutlinedButton(
                enabled = !isBusy,
                onClick = { pickerLauncher.launch() },
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(
                    1.dp,
                    if (isBusy) MaterialTheme.colorScheme.outlineVariant else accent,
                ),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = accent,
                    disabledContentColor = wdwDisabledButtonText(isDark),
                ),
                modifier = Modifier.heightIn(min = 44.dp),
            ) {
                Text("Choose Photo", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun WizardBottomBar(
    currentStep: Int,
    canProceed: Boolean,
    isSkippable: Boolean,
    isSubmitting: Boolean,
    isBusy: Boolean,
    isDark: Boolean,
    onBack: () -> Unit,
    onSkip: () -> Unit,
    onPrimary: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    modifier = Modifier
                        .widthIn(max = 560.dp)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Back button on Steps 1..3
                    if (currentStep > STEP_ESSENTIALS) {
                        TextButton(
                            enabled = !isBusy,
                            onClick = onBack,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier.heightIn(min = 44.dp),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = null,
                                tint = if (isBusy) {
                                    wdwDisabledButtonText(isDark)
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Back",
                                color = if (isBusy) {
                                    wdwDisabledButtonText(isDark)
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    } else {
                        Spacer(Modifier.width(1.dp))
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // Skip button ONLY on Step 2 (About & Tastes) — NEVER Step 3!
                        if (isSkippable) {
                            TextButton(
                                enabled = !isBusy,
                                onClick = onSkip,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                modifier = Modifier.heightIn(min = 44.dp),
                            ) {
                                Text(
                                    text = "Skip",
                                    color = if (isBusy) {
                                        wdwDisabledButtonText(isDark)
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }

                        val isFinalStep = currentStep == STEP_PROFILE_PHOTO
                        Button(
                            enabled = canProceed && !isBusy,
                            onClick = onPrimary,
                            colors = wdwPrimaryButtonColors(isDark),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
                            modifier = Modifier.heightIn(min = 44.dp),
                        ) {
                            if (isSubmitting) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Saving…", fontWeight = FontWeight.SemiBold)
                            } else {
                                Text(
                                    text = if (isFinalStep) "Finish" else "Next",
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
