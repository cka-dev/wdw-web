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
import androidx.compose.material3.DatePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.vinceglb.filekit.compose.rememberFilePickerLauncher
import io.github.vinceglb.filekit.core.PickerMode
import io.github.vinceglb.filekit.core.PickerType
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import net.winedownwednesday.web.NanpVisualTransformation
import net.winedownwednesday.web.data.models.UserProfileData
import net.winedownwednesday.web.data.network.NetworkMonitor
import net.winedownwednesday.web.formatPhoneNumber
import net.winedownwednesday.web.viewmodels.AuthPageViewModel
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import wdw_web.composeapp.generated.resources.Res
import wdw_web.composeapp.generated.resources.placeholder
import androidx.compose.ui.unit.sp

@Composable
fun ProfilePage(
    isCompactScreen: Boolean,
    onLogout: () -> Unit,
    isNewUser: Boolean,
    userEmail: String,
    viewModel: AuthPageViewModel,
    onNavigateToSettings: () -> Unit = {},
    onNavigateHome: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val userProfile by viewModel.profileData.collectAsStateWithLifecycle()
    val isProfileLoading by viewModel.isFetchingProfile.collectAsStateWithLifecycle()
    val profileFetchFailed by viewModel.profileFetchFailed.collectAsStateWithLifecycle()
    val isOnline by NetworkMonitor.isOnline.collectAsStateWithLifecycle()
    val isProfileSaving by viewModel.isSavingProfile.collectAsStateWithLifecycle()
    var editMode by remember { mutableStateOf(isNewUser) }
    // When profile data arrives and reveals the user hasn't completed
    // onboarding, auto-flip editMode so the wizard shows immediately
    // without requiring a manual "Edit Profile" click.
    LaunchedEffect(isNewUser) {
        if (isNewUser) editMode = true
    }
    var showSuccessToast by remember { mutableStateOf(false) }
    var showFailureToast by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()
    var showVerificationEmailToast by remember { mutableStateOf(false) }
    var showVerificationEmailFailureToast by remember { mutableStateOf(false) }

    val isDark = LocalIsDarkTheme.current
    val backgroundBrush = if (!isDark) Brush.verticalGradient(
        colors = listOf(
            Color(0xFFFFE08A),
            Color(0xFFD4AF37)
        )
    ) else null

    Surface(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .let { m ->
                    if (backgroundBrush != null) m.background(brush = backgroundBrush)
                    else m.background(MaterialTheme.colorScheme.background)
                }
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
                    color = if (isDark) MaterialTheme.colorScheme.onBackground else LightOnPrimaryContainer,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                Text(
                    text = if (editMode)
                        "Update your personal information"
                    else
                        "View and edit your personal details",
                    color = if (isDark) MaterialTheme.colorScheme.onBackground else LightOnPrimaryContainer,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(bottom = 16.dp)
                )

                Card(
                    shape = RoundedCornerShape(16.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = Color(0xFF343434)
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
                        // Single stable item key so the wizard is never
                        // destroyed/recreated on profile refresh. LocalFeatureFlags
                        // is read inside the item lambda which IS @Composable.
                        item(key = "profile_section") {
                            val flags = LocalFeatureFlags.current
                            if (editMode) {
                                if (flags.onboardingEnforcement && isNewUser && userProfile?.isOnboardingComplete != true) {
                                    OnboardingWizard(
                                        profile = userProfile,
                                        userEmail = userEmail,
                                        onComplete = { updatedProfile, onSaveResult ->
                                            viewModel.saveProfile(updatedProfile) { success ->
                                                onSaveResult(success)
                                                if (success) {
                                                    showSuccessToast = true
                                                    showFailureToast = false
                                                    // Brief delay so COMPLETE screen is visible, then exit editMode & go Home
                                                    coroutineScope.launch {
                                                        delay(1500)
                                                        editMode = false
                                                        onNavigateHome()
                                                    }
                                                } else {
                                                    showFailureToast = true
                                                    showSuccessToast = false
                                                }
                                                coroutineScope.launch {
                                                    delay(3500)
                                                    showSuccessToast = false
                                                    showFailureToast = false
                                                }
                                            }
                                        },
                                        onEmailVerification = {
                                            viewModel.sendVerificationEmail(userEmail) { success ->
                                                if (success) {
                                                    showVerificationEmailToast = true
                                                    coroutineScope.launch {
                                                        delay(3500)
                                                        showVerificationEmailToast = false
                                                    }
                                                } else {
                                                    showVerificationEmailFailureToast = true
                                                    coroutineScope.launch {
                                                        delay(3500)
                                                        showVerificationEmailFailureToast = false
                                                    }
                                                }
                                            }
                                        },
                                        viewModel = viewModel
                                    )
                                } else {
                                    ProfileEditSection(
                                        profile = userProfile,
                                        editMode = editMode,
                                        onSave = { updatedProfile ->
                                            viewModel.saveProfile(updatedProfile)
                                            { success ->
                                                if (success) {
                                                    editMode = false
                                                    showSuccessToast = true
                                                    showFailureToast = false
                                                } else {
                                                    showFailureToast = true
                                                    showSuccessToast = false
                                                }
                                                coroutineScope.launch {
                                                    delay(3500)
                                                    showSuccessToast = false
                                                    showFailureToast = false
                                                }
                                            }
                                        },
                                        onCancel = {
                                            editMode = false
                                        },
                                        isNewUser = isNewUser,
                                        userEmail = userEmail,
                                        onEmailVerification = {
                                            viewModel.sendVerificationEmail(userEmail) { success ->
                                                if (success) {
                                                    showVerificationEmailToast = true
                                                    coroutineScope.launch {
                                                        delay(3500)
                                                        showVerificationEmailToast = false
                                                    }
                                                } else {
                                                    showVerificationEmailFailureToast = true
                                                    coroutineScope.launch {
                                                        delay(3500)
                                                        showVerificationEmailFailureToast = false
                                                    }
                                                }
                                            }
                                        }
                                    )
                                }
                                // Only show the saving bar for the flat edit form,
                                // not the wizard (which has its own COMPLETE spinner).
                                val isWizardActive = flags.onboardingEnforcement &&
                                    isNewUser &&
                                    userProfile?.isOnboardingComplete != true
                                if (!isWizardActive) {
                                    AnimatedVisibility(visible = isProfileSaving) {
                                        Spacer(modifier = Modifier.height(16.dp))
                                        LinearProgressBar()
                                    }
                                }
                            } else {
                                val currentProfile = userProfile
                                if (currentProfile != null) {
                                    ProfileReadSection(
                                        profile = currentProfile,
                                        editMode = editMode,
                                        onEdit = { editMode = true },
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

                        item {
                            Spacer(modifier = Modifier.height(16.dp))
                        }

                        if (!editMode) {
                            item {
                                val canEditProfile = userProfile != null ||
                                    (isNewUser && !isProfileLoading && !profileFetchFailed)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Button(
                                        onClick = { editMode = true },
                                        enabled = canEditProfile,
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color(0xFFFF7F33),
                                            contentColor = Color.White
                                        )
                                    ) {
                                        Text("Edit Profile")
                                    }

                                    Button(
                                        onClick = onNavigateToSettings,
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color(0xFF555555),
                                            contentColor = Color.White
                                        )
                                    ) {
                                        Text("Settings")
                                    }

                                    Button(
                                        onClick = { onLogout() },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color.DarkGray,
                                            contentColor = Color.White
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

    if (showSuccessToast) {
        Toast(message = "Profile saved!")
    }
    if (showFailureToast) {
        Toast(message = "Error saving profile.")
    }

    if (showVerificationEmailToast) {
        Toast(message = "Verification email sent. Please check your inbox.")
    }

    if (showVerificationEmailFailureToast) {
        Toast(message = "Error sending verification email. Please try again.")
    }
}


@Composable
fun ProfileReadSection(
    profile: UserProfileData,
    editMode: Boolean,
    onEdit: () -> Unit,
    viewModel: AuthPageViewModel
) {
    val formattedPhone = formatPhoneNumber(profile.phone ?: "")

    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF2A2A2A)),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(8.dp),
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
                color = Color.White
            )

            Text(
                text = profile.email ?: "",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.LightGray
            )

            Text(
                text = formattedPhone,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.LightGray
            )

            if (!profile.birthDate.isNullOrEmpty()) {
                Text(
                    text = "Birth Date: ${profile.birthDate}",
                    color = Color.LightGray
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Verified:",
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.width(80.dp)
                )

                if (profile.isVerified == true) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Verified",
                        tint = Color(0xFF00FF00),
                    )
                } else {
                    Icon(
                        imageVector = WdwIcons.Cancel,
                        contentDescription = "Not Verified",
                        tint = Color(0xFFFF0000)
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Member:",
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.width(80.dp)
                )
                if (profile.isMember == true) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Member",
                        tint = Color(0xFF00FF00),
                    )
                } else {
                    Icon(
                        imageVector = WdwIcons.Cancel,
                        contentDescription = "Not Member",
                        tint = Color(0xFFFF0000)
                    )
                }
            }

            if (!profile.profession.isNullOrEmpty()) {
                Text(
                    text = "Profession: ${profile.profession}",
                    color = Color.LightGray
                )
            }

            if (!profile.company.isNullOrEmpty()) {
                Text(
                    text = "Company: ${profile.company}",
                    color = Color.LightGray
                )
            }

            if (!profile.interests.isNullOrEmpty()) {
                Text(
                    text = "Interests: ${profile.interests.joinToString(", ")}",
                    color = Color.LightGray
                )
            }

            if (!profile.favoriteWines.isNullOrEmpty()) {
                Text(
                    text = "Favorite Wines: ${profile.favoriteWines.joinToString(", ")}",
                    color = Color.LightGray
                )
            }

            Text(
                text = "About Me",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White
            )
            Text(
                text = profile.aboutMe ?: "",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.LightGray,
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


private val PROFILE_NUMERIC_REGEX = Regex("[^0-9]")

@Composable
fun ProfileEditSection(
    profile: UserProfileData?,
    editMode: Boolean,
    onSave: (UserProfileData) -> Unit,
    onCancel: () -> Unit,
    onEmailVerification: () -> Unit,
    isNewUser: Boolean,
    userEmail: String
) {
    val flags = LocalFeatureFlags.current
    val enforced = flags.onboardingEnforcement
    val numericRegex = PROFILE_NUMERIC_REGEX
    var name by remember(profile) { mutableStateOf(profile?.name ?: "") }
    var email by remember(profile) { mutableStateOf(profile?.email ?: userEmail) }
    var phone by remember(profile) { mutableStateOf(profile?.phone?.replace(
        numericRegex, "")?.take(10) ?: "") }
    var aboutMe by remember(profile) { mutableStateOf(profile?.aboutMe ?: "") }
    var profileImageBitmap by remember(profile) {
        mutableStateOf(profile?.profileImageBitmap)
    }
    var profileImageUrl by remember(profile) {
        mutableStateOf(profile?.profileImageUrl)
    }
    var removeProfileImage by remember(profile) {
        mutableStateOf(false)
    }
    var birthDate by remember(profile) { mutableStateOf(profile?.birthDate) }
    val isVerified by remember(profile) {
        mutableStateOf(profile?.isVerified ?: false)
    }
    val isMember by remember(profile) {
        mutableStateOf(profile?.isMember ?: false)
    }
    val hasPassword by remember(profile) {
        mutableStateOf(profile?.hasPassword ?: false)
    }
    val hasPasskey by remember(profile) {
        mutableStateOf(profile?.hasPasskey ?: false)
    }
    var profession by remember(profile) {
        mutableStateOf(profile?.profession ?: "")
    }
    var company by remember(profile) {
        mutableStateOf(profile?.company ?: "")
    }
    var interestsText by remember(profile) {
        mutableStateOf(
            profile?.interests?.joinToString(", ") ?: ""
        )
    }
    var favoriteWinesText by remember(profile) {
        mutableStateOf(
            profile?.favoriteWines?.joinToString(", ") ?: ""
        )
    }
    val showDatePicker = remember { mutableStateOf(false) }

    fun requiredLabel(label: String): String {
        return if (enforced) "$label *" else label
    }

    val baseProfile = profile ?: UserProfileData(
        name = name,
        email = email,
        phone = phone.ifBlank { null },
        aboutMe = aboutMe.ifBlank { null },
    )
    val updatedProfile = baseProfile.copy(
        name = name,
        email = email,
        phone = phone.ifBlank { null },
        aboutMe = aboutMe.ifBlank { null },
        profileImageBitmap = profileImageBitmap,
        profileImageUrl = profileImageUrl,
        removeProfileImage = if (removeProfileImage) true else null,
        birthDate = birthDate,
        isVerified = isVerified,
        isMember = isMember,
        hasPassword = hasPassword,
        hasPasskey = hasPasskey,
        eventRsvps = profile?.eventRsvps ?: emptyMap(),
        blockedEmails = profile?.blockedEmails ?: emptyList(),
        profession = profession.ifBlank { null },
        company = company.ifBlank { null },
        interests = interestsText.split(",")
            .map { it.trim() }.filter { it.isNotEmpty() }
            .ifEmpty { null },
        favoriteWines = favoriteWinesText.split(",")
            .map { it.trim() }.filter { it.isNotEmpty() }
            .ifEmpty { null },
    )

    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF2A2A2A)),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            ProfilePictureSection(
                profileImageBitmap = profileImageBitmap,
                editMode = editMode,
                onImageUploaded = {
                    profileImageBitmap = it
                    profileImageUrl = null  // Bitmap replaces URL
                    removeProfileImage = false
                },
                profileImageUrl = profileImageUrl,
                onImageRemoved = {
                    profileImageBitmap = null
                    profileImageUrl = null
                    removeProfileImage = true
                }
            )

            Spacer(modifier = Modifier.height(16.dp))

            // ── Personal Info Section ──
            Text(
                text = "Personal Info",
                style = MaterialTheme.typography.titleSmall,
                color = Color(0xFFFF7F33),
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Name *", color = Color.White) },
                isError = name.isBlank(),
                colors = TextFieldDefaults.colors(cursorColor = Color(0xFFFF7F33))
            )
            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = email,
                onValueChange = {},
                readOnly = true,
                label = { Text("Email *", color = Color.White) },
                colors = TextFieldDefaults.colors(cursorColor = Color(0xFFFF7F33))
            )
            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = phone,
                onValueChange = {
                    val stripped = numericRegex.replace(it, "")
                    phone = stripped.take(10)
                },
                label = { Text("Phone *", color = Color.White) },
                isError = phone.isBlank(),
                visualTransformation = NanpVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = TextFieldDefaults.colors(
                    cursorColor = Color(0xFFFF7F33),
                    unfocusedContainerColor = Color.Transparent,
                    focusedContainerColor = Color.Transparent
                )
            )


            Spacer(modifier = Modifier.height(8.dp))

            BirthDateField(
                birthDate = birthDate,
                onBirthDateChange = {
                    birthDate = it
                    showDatePicker.value = false
                },
                showDatePicker = showDatePicker
            )

            Spacer(modifier = Modifier.height(16.dp))

            // ── About You Section ──
            Text(
                text = "About You",
                style = MaterialTheme.typography.titleSmall,
                color = Color(0xFFFF7F33),
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = profession,
                onValueChange = { profession = it },
                label = { Text("Profession", color = Color.White) },
                colors = TextFieldDefaults.colors(cursorColor = Color(0xFFFF7F33))
            )
            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = company,
                onValueChange = { company = it },
                label = { Text("Company", color = Color.White) },
                colors = TextFieldDefaults.colors(cursorColor = Color(0xFFFF7F33))
            )
            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = interestsText,
                onValueChange = { interestsText = it },
                label = { Text("Interests (comma-separated)", color = Color.White) },
                colors = TextFieldDefaults.colors(cursorColor = Color(0xFFFF7F33)),
                placeholder = { Text("Wine, Travel, Cooking", color = Color.Gray) }
            )
            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = favoriteWinesText,
                onValueChange = { favoriteWinesText = it },
                label = { Text("Favorite Wines (comma-separated)", color = Color.White) },
                colors = TextFieldDefaults.colors(cursorColor = Color(0xFFFF7F33)),
                placeholder = { Text("Cabernet, Merlot, Pinot Noir", color = Color.Gray) }
            )
            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = aboutMe,
                onValueChange = { aboutMe = it },
                label = { Text("About Me", color = Color.White) },
                colors = TextFieldDefaults.colors(cursorColor = Color(0xFFFF7F33)),
                modifier = Modifier.heightIn(min = 80.dp)
            )

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Verified:",
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.width(80.dp)
                )

                if (isVerified) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Verified",
                        tint = Color(0xFF00FF00),
                    )
                } else {
                    Icon(
                        imageVector = WdwIcons.Cancel,
                        contentDescription = "Not Verified",
                        tint = Color(0xFFFF0000)
                    )
                    Button(
                        onClick = {
                            onEmailVerification()
                        },
                        colors = ButtonDefaults.buttonColors(
                            contentColor = Color.White
                        )
                    ) {
                        Text("Verify your email")
                    }
                }
            }

            if (enforced && !isVerified) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "⚠️ Email verification is required " +
                            "to access messaging and events",
                    color = Color(0xFFFFB74D),
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Member:",
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.width(80.dp)
                )
                if (isMember) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Member",
                        tint = Color(0xFF00FF00),
                    )
                } else {
                    Icon(
                        imageVector = WdwIcons.Cancel,
                        contentDescription = "Not Member",
                        tint = Color(0xFFFF0000)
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
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFFF7F33),
                        contentColor = Color.White
                    )
                ) {
                    Text("Save")
                }

                if (!enforced || !isNewUser) {
                    Button(
                        onClick = { onCancel() },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF333333),
                            contentColor = Color.White
                        )
                    ) {
                        Text(
                            text = if (isNewUser) "Skip for now" else "Discard Changes"
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BirthDateField(
    birthDate: String?,
    onBirthDateChange: (String?) -> Unit,
    showDatePicker: MutableState<Boolean>
) {
    val datePickerState = rememberDatePickerState()
    val selectedDate = remember { mutableStateOf(birthDate ?: "") }
    val source = remember { MutableInteractionSource() }

    LaunchedEffect(birthDate) {
        selectedDate.value = birthDate ?: ""
    }

    Box(
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Transparent)
                .clickable {
                    showDatePicker.value = true
                }
        ) {
            OutlinedTextField(
                value = selectedDate.value,
                onValueChange = {
                    selectedDate.value = it
                    onBirthDateChange(it)
                },
                label = { Text("Date of birth", color = Color.White) },
                placeholder = { Text("MM/DD/YYYY", color = Color.White) },
                readOnly = true,
                interactionSource = source,
                colors = TextFieldDefaults.colors(cursorColor = Color(0xFFFF7F33)),
            )
        }

        Button(
            onClick = {
                showDatePicker.value = true
            },
            modifier = Modifier.fillMaxSize(),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.Transparent,
            )
        ) {
            Text("")
        }

        if (showDatePicker.value) {
            AlertDialog(
                onDismissRequest = { showDatePicker.value = false },
                title = { Text("Select Date of Birth") },
                text = {
                    DatePicker(
                        state = datePickerState,
                        showModeToggle = true,
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            datePickerState.selectedDateMillis?.let { millis ->
                                val formattedDate = convertMillisToDate(millis)
                                selectedDate.value = formattedDate
                                onBirthDateChange(formattedDate)
                            }
                            showDatePicker.value = false
                        }
                    ) {
                        Text("Confirm")
                    }
                },
                dismissButton = {
                    Button(onClick = { showDatePicker.value = false }) {
                        Text("Cancel")
                    }
                }
            )
        }
    }
}

private fun convertMillisToDate(millis: Long): String {
    val instant = Instant.fromEpochMilliseconds(millis)
    // Material3 DatePicker stores calendar selections as UTC midnight timestamps
    val localDateTime = instant.toLocalDateTime(TimeZone.UTC)
    val date = localDateTime.date
    return buildString {
        append((date.month.ordinal + 1).toString().padStart(2, '0'))
        append("/")
        append(date.day.toString().padStart(2, '0'))
        append("/")
        append(date.year)
    }
}

@Composable
fun ProfilePictureSection(
    profileImageUrl: String?,
    profileImageBitmap: Bitmap?,
    editMode: Boolean,
    onImageUploaded: (Bitmap) -> Unit,
    onImageRemoved: (() -> Unit)? = null
) {
    val coroutineScope = rememberCoroutineScope()
    var showActionSheet by remember { mutableStateOf(false) }
    var showFullScreenViewer by remember { mutableStateOf(false) }
    var bitmapToCrop by remember { mutableStateOf<Bitmap?>(null) }
    var imageDecodeError by remember { mutableStateOf<String?>(null) }
    val hasExistingPhoto = !profileImageUrl.isNullOrEmpty() || profileImageBitmap != null

    Box(
        modifier = Modifier
            .size(100.dp)
            .clip(CircleShape)
    ) {
        val launcher = rememberFilePickerLauncher(
            mode = PickerMode.Single,
            type = PickerType.Image,
        ) { file ->
            if (file != null) {
                coroutineScope.launch {
                    try {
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
                        bitmapToCrop = bitmap
                    } catch (_: Throwable) {
                        imageDecodeError = "Could not open this image. Please choose a PNG, JPEG, or WebP photo."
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
                        bitmapToCrop = profileImageBitmap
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
                bitmapToCrop = null
            },
            onDismiss = { bitmapToCrop = null }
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
                    Text("View Photo", color = Color.White)
                }
                if (hasExistingBitmap) {
                    TextButton(
                        onClick = onCropExisting,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Crop Photo", color = Color.White)
                    }
                }
                TextButton(
                    onClick = onChooseNew,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Choose New Photo", color = Color.White)
                }
                TextButton(
                    onClick = onRemove,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Remove Photo", color = Color(0xFFFF5252))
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
    onLogout: () -> Unit
) {
    var showConfirm by remember { mutableStateOf(false) }
    var confirmText by remember { mutableStateOf("") }
    var isDeleting by remember { mutableStateOf(false) }
    val requiredPhrase = "DELETE MY ACCOUNT"

    Card(
        colors = CardDefaults.cardColors(
            containerColor = Color(0xFF2A1A1A)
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
                color = Color(0xFFFF6B6B),
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleSmall
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Permanently delete your account and all associated data. " +
                    "This action cannot be undone.",
                color = Color.Gray,
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(12.dp))

            if (!showConfirm) {
                Button(
                    onClick = { showConfirm = true },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF4A2020),
                        contentColor = Color(0xFFFF6B6B)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Delete My Account")
                }
            } else {
                Text(
                    "Type \"$requiredPhrase\" to confirm:",
                    color = Color.White,
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = confirmText,
                    onValueChange = { confirmText = it },
                    singleLine = true,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color(0xFF1A1A1A),
                        unfocusedContainerColor = Color(0xFF1A1A1A),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        cursorColor = Color(0xFFFF6B6B),
                        focusedIndicatorColor = Color(0xFFFF6B6B),
                        unfocusedIndicatorColor = Color(0xFF444444)
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = {
                            showConfirm = false
                            confirmText = ""
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.DarkGray,
                            contentColor = Color.White
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = {
                            isDeleting = true
                            viewModel.deleteAccount(confirmText) { success ->
                                isDeleting = false
                                if (success) {
                                    onLogout()
                                }
                            }
                        },
                        enabled = confirmText == requiredPhrase && !isDeleting,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFFF6B6B),
                            disabledContainerColor = Color(0xFF333333)
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            if (isDeleting) "Deleting..."
                            else "Delete Forever",
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}