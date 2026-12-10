package net.winedownwednesday.web.composables

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import net.winedownwednesday.web.data.models.UserProfileData
import net.winedownwednesday.web.viewmodels.AuthPageViewModel

enum class OnboardingStep {
    WELCOME,
    NAME,
    EMAIL_VERIFY,
    PHONE,
    ABOUT_YOU,
    INTERESTS,
    PHOTO,
    COMPLETE
}

@Composable
fun OnboardingWizard(
    profile: UserProfileData?,
    userEmail: String,
    onComplete: (UserProfileData, (Boolean) -> Unit) -> Unit,
    onEmailVerification: ((Boolean) -> Unit) -> Unit,
    viewModel: AuthPageViewModel
) {
    // Hoisted in AuthPageViewModel so step progress, form inputs, cropped avatar,
    // and verification polling survive tab switches, resizes, and reconnects (AUTH-03, AUTH-07).
    val draft by viewModel.onboardingDraft.collectAsStateWithLifecycle()
    val isSavingProfile by viewModel.isSavingProfile.collectAsStateWithLifecycle()
    val isSendingVerification by viewModel.isSendingVerificationEmail.collectAsStateWithLifecycle()

    LaunchedEffect(userEmail, profile?.email, profile?.isVerified, profile?.profileImageUrl) {
        viewModel.startOnboardingIfNeeded(profile, userEmail)
    }

    val currentStep = OnboardingStep.entries.firstOrNull { it.name == draft.currentStep }
        ?: OnboardingStep.WELCOME
    // Derive read-only email dynamically so late-arriving userEmail/profile never leaves it blank (AUTH-15).
    val email = profile?.email?.takeIf { it.isNotBlank() } ?: userEmail
    val isVerified = draft.isVerified || profile?.isVerified == true

    // Sequential, monotonic verification auto-polling (AUTH-15).
    if (currentStep == OnboardingStep.EMAIL_VERIFY &&
        draft.isPollingVerification &&
        !isVerified &&
        email.isNotBlank()
    ) {
        LaunchedEffect(email) {
            while (true) {
                delay(8000) // Poll every 8 seconds sequentially
                val verified = viewModel.awaitVerificationStatus(email)
                if (verified == true) {
                    viewModel.updateOnboardingDraft {
                        it.copy(isVerified = true, isPollingVerification = false)
                    }
                    break
                }
            }
        }
    }

    val steps = OnboardingStep.entries.toTypedArray()
    val currentIndex = steps.indexOf(currentStep)
    val totalSteps = steps.size - 2 // Don't count WELCOME and COMPLETE in progress

    val currentProgress = when (currentStep) {
        OnboardingStep.WELCOME -> 0
        OnboardingStep.COMPLETE -> totalSteps
        else -> currentIndex
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF2A2A2A)),
        shape = RoundedCornerShape(20.dp),
        elevation = CardDefaults.cardElevation(12.dp),
        border = androidx.compose.foundation.BorderStroke(
            1.dp, Color(0xFF3A3A3A)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(32.dp)
        ) {
            // Progress Bar (hidden on Welcome and Complete)
            if (currentStep != OnboardingStep.WELCOME && currentStep != OnboardingStep.COMPLETE) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for (i in 1..totalSteps) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(5.dp)
                                .background(
                                    color = if (i <= currentProgress)
                                        Color(0xFFFF7F33) else Color(0xFF444444),
                                    shape = RoundedCornerShape(3.dp)
                                )
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Step $currentProgress of $totalSteps",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF999999),
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(24.dp))
            }

            AnimatedContent(
                targetState = currentStep,
                transitionSpec = {
                    slideInHorizontally(
                        animationSpec = tween(300),
                        initialOffsetX = { fullWidth -> fullWidth }
                    ) + fadeIn() togetherWith slideOutHorizontally(
                        animationSpec = tween(300),
                        targetOffsetX = { fullWidth -> -fullWidth }
                    ) + fadeOut()
                },
                label = "WizardSteps"
            ) { step ->
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    when (step) {
                        OnboardingStep.WELCOME -> {
                            Spacer(modifier = Modifier.height(16.dp))
                            // Decorative accent bar
                            Box(
                                modifier = Modifier
                                    .width(48.dp)
                                    .height(4.dp)
                                    .background(
                                        Color(0xFFFF7F33),
                                        RoundedCornerShape(2.dp)
                                    )
                            )
                            Spacer(modifier = Modifier.height(24.dp))
                            Text(
                                text = "Welcome to Wine Down Wednesday!",
                                style = MaterialTheme.typography.headlineMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = "We're excited to have you join our community.\nLet's get your profile set up so other members can get to know you.",
                                color = Color(0xFFBBBBBB),
                                style = MaterialTheme.typography.bodyLarge,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                        
                        OnboardingStep.NAME -> {
                            Text(
                                text = "What's your name?",
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "This is how other members will know you.",
                                color = Color(0xFFCCCCCC),
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            WdwOutlinedTextField(
                                value = draft.name,
                                onValueChange = { value ->
                                    viewModel.updateOnboardingDraft { it.copy(name = value) }
                                },
                                label = { Text("Full Name *", color = Color.White) },
                                colors = OutlinedTextFieldDefaults.colors(
                                    cursorColor = Color(0xFFFF7F33),
                                    unfocusedContainerColor = Color.Transparent,
                                    focusedContainerColor = Color.Transparent,
                                    focusedBorderColor = Color(0xFFFF7F33),
                                    unfocusedBorderColor = Color(0xFF555555)
                                ),
                                modifier = Modifier.fillMaxWidth(),
                                lineLimits = androidx.compose.foundation.text.input.TextFieldLineLimits.SingleLine
                            )
                        }
                        
                        OnboardingStep.EMAIL_VERIFY -> {
                            Text(
                                text = "Verify your email",
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "We need to verify your email address to secure your account.",
                                color = Color(0xFFCCCCCC),
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            WdwOutlinedTextField(
                                value = email,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Email Address *", color = Color.White) },
                                colors = OutlinedTextFieldDefaults.colors(
                                    cursorColor = Color(0xFFFF7F33),
                                    unfocusedContainerColor = Color(0xFF333333),
                                    focusedContainerColor = Color(0xFF333333)
                                ),
                                modifier = Modifier.fillMaxWidth(),
                                lineLimits = androidx.compose.foundation.text.input.TextFieldLineLimits.SingleLine
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            
                            if (isVerified) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .background(
                                                Color(0xFF4CAF50),
                                                RoundedCornerShape(5.dp)
                                            )
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        "Email verified!",
                                        color = Color(0xFF4CAF50),
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            } else {
                                Button(
                                    enabled = !isSendingVerification,
                                    onClick = {
                                        val startEpoch = viewModel.sessionEpochFlow.value
                                        viewModel.updateOnboardingDraft { it.copy(saveError = null) }
                                        onEmailVerification { success ->
                                            if (viewModel.sessionEpochFlow.value != startEpoch) {
                                                return@onEmailVerification
                                            }
                                            if (success) {
                                                viewModel.updateOnboardingDraft {
                                                    it.copy(
                                                        isPollingVerification = true,
                                                        saveError = null,
                                                    )
                                                }
                                            } else {
                                                viewModel.updateOnboardingDraft {
                                                    it.copy(
                                                        isPollingVerification = false,
                                                        saveError = "Could not send verification email. Please check your connection and try again.",
                                                    )
                                                }
                                            }
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color(0xFFFF7F33)
                                    ),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    if (isSendingVerification) {
                                        CircularProgressIndicator(
                                            color = Color.White,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Sending...")
                                    } else {
                                        Text("Send Verification Link")
                                    }
                                }

                                if (draft.isPollingVerification) {
                                    Spacer(modifier = Modifier.height(16.dp))
                                    Card(
                                        colors = CardDefaults.cardColors(
                                            containerColor = Color(0xFF333333)
                                        ),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(20.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            CircularProgressIndicator(color = Color(0xFFFF7F33), modifier = Modifier.size(24.dp))
                                            Spacer(modifier = Modifier.height(8.dp))
                                            Text(
                                                "Waiting for verification...",
                                                color = Color.White,
                                                style = MaterialTheme.typography.bodySmall,
                                                textAlign = TextAlign.Center,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                            Text(
                                                "Check your inbox and click the link.",
                                                color = Color(0xFFCCCCCC),
                                                style = MaterialTheme.typography.bodySmall,
                                                textAlign = TextAlign.Center,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                            Spacer(modifier = Modifier.height(8.dp))
                                            TextButton(onClick = {
                                                viewModel.refreshVerificationStatus(email) { verified ->
                                                    // Monotonic update: never revert verified -> false (AUTH-15).
                                                    if (verified) {
                                                        viewModel.updateOnboardingDraft {
                                                            it.copy(
                                                                isVerified = true,
                                                                isPollingVerification = false,
                                                            )
                                                        }
                                                    }
                                                }
                                            }) {
                                                Text("I clicked it, check now", color = Color(0xFFFF7F33))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        
                        OnboardingStep.PHONE -> {
                            Text(
                                text = "What's your phone number?",
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "We need this to keep you in the loop about community events.",
                                color = Color(0xFFCCCCCC),
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            WdwPhoneOutlinedTextField(
                                phone = draft.phone,
                                onPhoneChange = { value ->
                                    viewModel.updateOnboardingDraft { it.copy(phone = value) }
                                },
                                label = { Text("Phone Number *", color = Color.White) },
                                colors = OutlinedTextFieldDefaults.colors(
                                    cursorColor = Color(0xFFFF7F33),
                                    unfocusedContainerColor = Color.Transparent,
                                    focusedContainerColor = Color.Transparent,
                                    focusedBorderColor = Color(0xFFFF7F33),
                                    unfocusedBorderColor = Color(0xFF555555),
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        
                        OnboardingStep.ABOUT_YOU -> {
                            Text(
                                text = "Tell us about yourself",
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Optional — skip anytime.",
                                color = Color(0xFFCCCCCC),
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            WdwOutlinedTextField(
                                value = draft.profession,
                                onValueChange = { value ->
                                    viewModel.updateOnboardingDraft { it.copy(profession = value) }
                                },
                                label = { Text("Profession", color = Color.White) },
                                colors = OutlinedTextFieldDefaults.colors(
                                    cursorColor = Color(0xFFFF7F33),
                                    unfocusedContainerColor = Color.Transparent,
                                    focusedContainerColor = Color.Transparent,
                                    focusedBorderColor = Color(0xFFFF7F33),
                                    unfocusedBorderColor = Color(0xFF555555)
                                ),
                                modifier = Modifier.fillMaxWidth(),
                                lineLimits = androidx.compose.foundation.text.input.TextFieldLineLimits.SingleLine
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            WdwOutlinedTextField(
                                value = draft.company,
                                onValueChange = { value ->
                                    viewModel.updateOnboardingDraft { it.copy(company = value) }
                                },
                                label = { Text("Company", color = Color.White) },
                                colors = OutlinedTextFieldDefaults.colors(
                                    cursorColor = Color(0xFFFF7F33),
                                    unfocusedContainerColor = Color.Transparent,
                                    focusedContainerColor = Color.Transparent,
                                    focusedBorderColor = Color(0xFFFF7F33),
                                    unfocusedBorderColor = Color(0xFF555555)
                                ),
                                modifier = Modifier.fillMaxWidth(),
                                lineLimits = androidx.compose.foundation.text.input.TextFieldLineLimits.SingleLine
                            )
                        }
                        
                        OnboardingStep.INTERESTS -> {
                            Text(
                                text = "What are your interests?",
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Optional — skip anytime.",
                                color = Color(0xFFCCCCCC),
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            WdwOutlinedTextField(
                                value = draft.interestsText,
                                onValueChange = { value ->
                                    viewModel.updateOnboardingDraft { it.copy(interestsText = value) }
                                },
                                label = { Text("Interests (comma-separated)", color = Color.White) },
                                colors = OutlinedTextFieldDefaults.colors(
                                    cursorColor = Color(0xFFFF7F33),
                                    unfocusedContainerColor = Color.Transparent,
                                    focusedContainerColor = Color.Transparent,
                                    focusedBorderColor = Color(0xFFFF7F33),
                                    unfocusedBorderColor = Color(0xFF555555)
                                ),
                                placeholder = { Text("Wine, Travel, Cooking", color = Color(0xFF666666)) },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            WdwOutlinedTextField(
                                value = draft.favoriteWinesText,
                                onValueChange = { value ->
                                    viewModel.updateOnboardingDraft { it.copy(favoriteWinesText = value) }
                                },
                                label = { Text("Favorite Wines (comma-separated)", color = Color.White) },
                                colors = OutlinedTextFieldDefaults.colors(
                                    cursorColor = Color(0xFFFF7F33),
                                    unfocusedContainerColor = Color.Transparent,
                                    focusedContainerColor = Color.Transparent,
                                    focusedBorderColor = Color(0xFFFF7F33),
                                    unfocusedBorderColor = Color(0xFF555555)
                                ),
                                placeholder = { Text("Cabernet, Merlot, Pinot Noir", color = Color(0xFF666666)) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        
                        OnboardingStep.PHOTO -> {
                            Text(
                                text = "Add a profile photo",
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Recommended — helps members recognize you.",
                                color = Color(0xFFCCCCCC),
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(24.dp))
                            ProfilePictureSection(
                                profileImageBitmap = draft.profileImageBitmap,
                                editMode = true,
                                onImageUploaded = { bmp ->
                                    viewModel.updateOnboardingDraft {
                                        it.copy(
                                            profileImageBitmap = bmp,
                                            profileImageUrl = null,
                                            removeProfileImage = false,
                                        )
                                    }
                                },
                                profileImageUrl = draft.profileImageUrl,
                                onImageRemoved = {
                                    viewModel.updateOnboardingDraft {
                                        it.copy(
                                            profileImageBitmap = null,
                                            profileImageUrl = null,
                                            removeProfileImage = true,
                                        )
                                    }
                                },
                                externalBitmapToCrop = draft.bitmapToCrop,
                                onExternalBitmapToCropChange = { bmp ->
                                    viewModel.updateOnboardingDraft { it.copy(bitmapToCrop = bmp) }
                                },
                                onDecodeImage = viewModel::launchProfileImageDecode,
                                enabled = !isSavingProfile,
                            )
                        }
                        
                        OnboardingStep.COMPLETE -> {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Spacer(modifier = Modifier.height(16.dp))
                                // Success circle
                                Box(
                                    modifier = Modifier
                                        .size(64.dp)
                                        .background(
                                            Color(0xFF4CAF50).copy(alpha = 0.15f),
                                            CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .background(
                                                Color(0xFF4CAF50),
                                                CircleShape
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "\u2713",
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.titleLarge
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(24.dp))
                                Text(
                                    text = "You're all set!",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "Your profile is complete.\nWelcome to the Wine Down Wednesday community!",
                                    color = Color(0xFFBBBBBB),
                                    style = MaterialTheme.typography.bodyLarge,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                            }
                        }
                    }
                }
            }
            
            Spacer(modifier = Modifier.height(24.dp))

            draft.saveError?.let { errorMsg ->
                Text(
                    text = errorMsg,
                    color = Color(0xFFFF6B6B),
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                )
            }

            // Navigation Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = when (currentStep) {
                    OnboardingStep.WELCOME, OnboardingStep.COMPLETE -> Arrangement.Center
                    else -> Arrangement.SpaceBetween
                },
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (currentStep != OnboardingStep.WELCOME && currentStep != OnboardingStep.COMPLETE) {
                    TextButton(
                        enabled = !isSavingProfile,
                        onClick = {
                            if (currentIndex > 0) {
                                viewModel.updateOnboardingDraft {
                                    it.copy(
                                        saveError = null,
                                        currentStep = steps[currentIndex - 1].name,
                                    )
                                }
                            }
                        }
                    ) {
                        Text("← Back", color = Color.White)
                    }
                }

                val isNextEnabled = when (currentStep) {
                    OnboardingStep.NAME -> draft.name.isNotBlank()
                    OnboardingStep.EMAIL_VERIFY -> isVerified
                    OnboardingStep.PHONE -> draft.phone.length == 10
                    else -> true
                }

                val nextButtonText = when (currentStep) {
                    OnboardingStep.WELCOME -> "Let's get started"
                    OnboardingStep.ABOUT_YOU -> if (draft.profession.isBlank() && draft.company.isBlank()) "Skip" else "Next →"
                    OnboardingStep.INTERESTS -> if (draft.interestsText.isBlank() && draft.favoriteWinesText.isBlank()) "Skip" else "Next →"
                    OnboardingStep.PHOTO -> if (draft.profileImageBitmap == null && draft.profileImageUrl == null) "Skip & Finish" else "Finish"
                    else -> "Next →"
                }

                if (currentStep != OnboardingStep.COMPLETE) {
                    val isSkip = nextButtonText.startsWith("Skip")
                    val buildUpdatedProfile: () -> UserProfileData = {
                        val baseProfile = profile ?: UserProfileData(
                            name = draft.name,
                            email = email,
                            phone = draft.phone.ifBlank { null },
                            aboutMe = null,
                        )
                        baseProfile.copy(
                            name = draft.name,
                            email = email,
                            phone = draft.phone.ifBlank { null },
                            aboutMe = profile?.aboutMe,
                            profileImageBitmap = draft.profileImageBitmap,
                            profileImageUrl = draft.profileImageUrl,
                            removeProfileImage = if (draft.removeProfileImage) true else null,
                            birthDate = profile?.birthDate,
                            isVerified = isVerified,
                            isMember = profile?.isMember ?: false,
                            hasPassword = profile?.hasPassword ?: false,
                            hasPasskey = profile?.hasPasskey ?: false,
                            eventRsvps = profile?.eventRsvps ?: emptyMap(),
                            blockedEmails = profile?.blockedEmails ?: emptyList(),
                            profession = draft.profession.ifBlank { null },
                            company = draft.company.ifBlank { null },
                            interests = draft.interestsText.split(",")
                                .map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty { null },
                            favoriteWines = draft.favoriteWinesText.split(",")
                                .map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty { null },
                        )
                    }

                    val handleAdvance: () -> Unit = {
                        viewModel.updateOnboardingDraft { it.copy(saveError = null) }
                        if (currentStep == OnboardingStep.WELCOME) {
                            viewModel.updateOnboardingDraft {
                                it.copy(currentStep = OnboardingStep.NAME.name)
                            }
                        } else if (currentIndex < steps.size - 2) {
                            viewModel.updateOnboardingDraft {
                                it.copy(currentStep = steps[currentIndex + 1].name)
                            }
                        } else if (currentStep == OnboardingStep.PHOTO && !isSavingProfile) {
                            val startEpoch = viewModel.sessionEpochFlow.value
                            onComplete(buildUpdatedProfile()) { success ->
                                if (viewModel.sessionEpochFlow.value != startEpoch) {
                                    return@onComplete
                                }
                                if (success) {
                                    viewModel.scheduleOnboardingCompletion()
                                } else {
                                    viewModel.updateOnboardingDraft {
                                        it.copy(
                                            saveError = "We couldn't save your profile. Please check your connection and try again."
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (isSkip) {
                        androidx.compose.material3.OutlinedButton(
                            onClick = handleAdvance,
                            enabled = isNextEnabled && !isSavingProfile,
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = Color(0xFFFF7F33)
                            ),
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp, Color(0xFFFF7F33).copy(alpha = 0.5f)
                            )
                        ) {
                            if (isSavingProfile) {
                                CircularProgressIndicator(
                                    color = Color(0xFFFF7F33),
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(text = "Saving...")
                            } else {
                                Text(text = nextButtonText)
                            }
                        }
                    } else {
                        Button(
                            onClick = handleAdvance,
                            enabled = isNextEnabled && !isSavingProfile,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFFF7F33)
                            )
                        ) {
                            if (isSavingProfile) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(text = "Saving...")
                            } else {
                                Text(text = nextButtonText)
                            }
                        }
                    }
                } else {
                    // Brief spinner on COMPLETE while redirecting to Home
                    CircularProgressIndicator(
                        color = Color(0xFFFF7F33),
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }
}
