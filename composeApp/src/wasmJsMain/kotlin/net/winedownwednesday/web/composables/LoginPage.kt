package net.winedownwednesday.web.composables

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.paint
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.winedownwednesday.web.ui.icons.WdwIcons
import net.winedownwednesday.web.utils.isValidEmailFormat
import net.winedownwednesday.web.utils.normalizeAuthEmail
import net.winedownwednesday.web.viewmodels.AuthPageViewModel
import net.winedownwednesday.web.viewmodels.LoginUIState

@Composable
fun LoginScreen(
    isCompactScreen: Boolean,
    onLoginSuccess: () -> Unit,
    viewModel: AuthPageViewModel,
    initialSignUp: Boolean = false,
) {
    val email by viewModel.email.collectAsStateWithLifecycle()
    val emailState = rememberTextFieldState(initialText = email)
    SyncExternalTextFieldState(
        state = emailState,
        externalValue = email,
        onValueChange = viewModel::setEmail,
    )
    var isRegistering by rememberSaveable(initialSignUp) { mutableStateOf(initialSignUp) }
    var isShowingPasswordOptions by rememberSaveable(initialSignUp) { mutableStateOf(false) }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(initialSignUp) {
        isRegistering = initialSignUp
        viewModel.checkIsNewUser(initialSignUp)
    }

    // Clear stale error banner when leaving the Login route (AUTH-17).
    DisposableEffect(viewModel) {
        onDispose {
            if (viewModel.uiState.value is LoginUIState.Error) {
                viewModel.resetToIdle()
            }
        }
    }

    // Single top-level UI-state side-effect handler (outside Crossfade) that
    // only vibrates on transitions into Error/Authenticated (AUTH-17).
    var lastHandledUiState by remember { mutableStateOf<LoginUIState>(LoginUIState.Idle) }
    LaunchedEffect(uiState) {
        if (uiState != lastHandledUiState) {
            lastHandledUiState = uiState
            when (uiState) {
                is LoginUIState.Error -> {
                    hapticVibratePattern(HapticPattern.ERROR, HapticCategory.ALERTS)
                }
                is LoginUIState.Authenticated -> {
                    hapticVibrate(HapticDuration.MEDIUM, HapticCategory.ALERTS)
                    onLoginSuccess()
                }
                else -> Unit
            }
        }
    }

    val isDark = LocalIsDarkTheme.current
    val isLoading = uiState is LoginUIState.Loading
    val accent = wdwAccentColor(isDark)
    val meshBackdrop = rememberWdwHeroMeshPainter(isDark = isDark)

    Surface(
        modifier = Modifier.fillMaxSize(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .paint(meshBackdrop, contentScale = ContentScale.FillBounds)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Card(
                    modifier = (if (isCompactScreen) {
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 420.dp)
                    } else {
                        Modifier
                            .width(440.dp)
                            .heightIn(min = 450.dp)
                    }).wdwGlowShadow(
                        shape = RoundedCornerShape(20.dp),
                        color = if (isDark) WdwBurgundy else Color(0xFF9C7B5C),
                        radius = 24.dp,
                        alpha = if (isDark) 0.32f else 0.16f,
                    ),
                    shape = RoundedCornerShape(20.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = if (isDark) 10.dp else 4.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Top segmented Sign In / Create Account switcher so newcomers
                        // immediately see how to join vs sign in.
                        WdwConnectedToggleGroup(
                            options = listOf("Sign In", "Create Account"),
                            selectedIndex = if (isRegistering) 1 else 0,
                            enabled = !isLoading,
                            onSelect = { idx ->
                                val nextReg = idx == 1
                                if (nextReg != isRegistering) {
                                    isRegistering = nextReg
                                    viewModel.checkIsNewUser(nextReg)
                                    viewModel.resetToIdle()
                                }
                            },
                        )

                        Spacer(modifier = Modifier.height(20.dp))

                        if (isRegistering) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = "What you unlock as a member",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = accent,
                                    )
                                    JoinBenefitRow("RSVP to Atlanta & community wine gatherings", accent)
                                    JoinBenefitRow("Rate, review & discover wines in The Cellar", accent)
                                    JoinBenefitRow("Join Bubbly Chat & Vino, our AI sommelier", accent)
                                }
                            }
                            Spacer(modifier = Modifier.height(18.dp))
                        }

                        Crossfade(targetState = isShowingPasswordOptions, label = "authMethod") { showingPassword ->
                            if (showingPassword) {
                                OtherSignInOptionsScreen(
                                    onBack = {
                                        isShowingPasswordOptions = false
                                        viewModel.resetToIdle()
                                    },
                                    viewModel = viewModel,
                                    onLoginSuccess = onLoginSuccess,
                                    emailState = emailState,
                                    isSignUpOverride = isRegistering,
                                    onIsSignUpChange = { next ->
                                        isRegistering = next
                                        viewModel.checkIsNewUser(next)
                                        viewModel.resetToIdle()
                                    },
                                )
                            } else {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = if (isRegistering)
                                            "Join with a Passkey" else
                                            "Sign In with Passkey",
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.headlineSmall,
                                        modifier = Modifier.semantics { heading() }
                                    )

                                    Text(
                                        text = if (isRegistering)
                                            "Fast, passwordless sign-up using Face ID, Touch ID, or device lock"
                                        else
                                            "Sign in instantly with your saved passkey",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.bodySmall,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(top = 6.dp)
                                    )

                                    Spacer(modifier = Modifier.height(20.dp))

                                    val rawEmail = emailState.text.toString()
                                    val normalizedEmail = normalizeAuthEmail(rawEmail)
                                    val isEmailValid = isValidEmailFormat(normalizedEmail)
                                    val showEmailError = rawEmail.trim().isNotEmpty() && !isEmailValid

                                    fun submitPasskey() {
                                        if (isLoading || !isEmailValid) return
                                        if (isRegistering) {
                                            viewModel.registerPasskeyV2(email = normalizedEmail)
                                        } else {
                                            viewModel.authenticateWithPasskeyV2(email = normalizedEmail)
                                        }
                                    }

                                    OutlinedTextField(
                                        state = emailState,
                                        label = { Text("Email") },
                                        lineLimits = TextFieldLineLimits.SingleLine,
                                        enabled = !isLoading,
                                        isError = showEmailError,
                                        supportingText = if (showEmailError) {
                                            {
                                                Text(
                                                    text = "Enter a valid email address",
                                                    color = wdwDangerColor(isDark),
                                                )
                                            }
                                        } else {
                                            null
                                        },
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Email,
                                            imeAction = ImeAction.Done,
                                        ),
                                        onKeyboardAction = { submitPasskey() },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .onKeyEvent { event ->
                                                if (event.type != KeyEventType.KeyDown || isLoading) {
                                                    return@onKeyEvent false
                                                }
                                                return@onKeyEvent if (event.key.keyCode == Key.Enter.keyCode) {
                                                    submitPasskey()
                                                    true
                                                } else {
                                                    false
                                                }
                                            },
                                        colors = wdwOutlinedTextFieldColors(isDark),
                                    )

                                    Spacer(modifier = Modifier.height(20.dp))

                                    Button(
                                        onClick = { submitPasskey() },
                                        enabled = !isLoading && isEmailValid,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = wdwBurgundyButtonColors(isDark),
                                    ) {
                                        Icon(
                                            imageVector = WdwIcons.Fingerprint,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = if (isRegistering) "Create Passkey Account" else "Continue with Passkey",
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(12.dp))

                                    OutlinedButton(
                                        onClick = {
                                            isShowingPasswordOptions = true
                                            viewModel.resetToIdle()
                                        },
                                        enabled = !isLoading,
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp),
                                    ) {
                                        Text(
                                            text = if (isRegistering)
                                                "Use Email & Password instead"
                                            else
                                                "Sign in with Email & Password",
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }

                                    when (val state = uiState) {
                                        is LoginUIState.Error -> {
                                            Text(
                                                text = state.message,
                                                color = wdwDangerColor(isDark),
                                                style = MaterialTheme.typography.bodySmall,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(top = 12.dp)
                                                    .background(
                                                        wdwDangerSurface(isDark),
                                                        RoundedCornerShape(8.dp)
                                                    )
                                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                                                    .semantics { liveRegion = LiveRegionMode.Polite },
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                        is LoginUIState.Loading -> {
                                            CircularProgressIndicator(
                                                modifier = Modifier.padding(top = 12.dp),
                                                color = accent
                                            )
                                        }
                                        else -> { /* Side effects handled in LaunchedEffect */ }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                LoginLegalLinksFooter()
            }
        }
    }
}

@Composable
internal fun LoginLegalLinksFooter(
    onOpenUrl: (String) -> Unit = ::openLegalUrl,
) {
    val mutedColor = MaterialTheme.colorScheme.onSurfaceVariant
    val linkColor = wdwAccentColor()
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    ) {
        Text(
            text = "When you sign in or create an account, you agree to our Terms of Use and Privacy Policy.",
            color = mutedColor,
            fontSize = 12.sp,
            textAlign = TextAlign.Center,
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Privacy Policy",
                color = linkColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .semantics { contentDescription = "Open Privacy Policy" }
                    .clickable(
                        role = Role.Button,
                        onClickLabel = "Open Privacy Policy",
                    ) { onOpenUrl(PRIVACY_POLICY_URL) },
            )
            Text(text = "·", color = mutedColor, fontSize = 12.sp)
            Text(
                text = "Terms of Use",
                color = linkColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .semantics { contentDescription = "Open Terms of Use" }
                    .clickable(
                        role = Role.Button,
                        onClickLabel = "Open Terms of Use",
                    ) { onOpenUrl(TERMS_OF_USE_URL) },
            )
            Text(text = "·", color = mutedColor, fontSize = 12.sp)
            Text(
                text = "Delete Account",
                color = linkColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .semantics { contentDescription = "Open Account & Data Deletion" }
                    .clickable(
                        role = Role.Button,
                        onClickLabel = "Open Account & Data Deletion",
                    ) { onOpenUrl(DELETE_ACCOUNT_URL) },
            )
        }
    }
}

@Composable
private fun JoinBenefitRow(text: String, accent: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = Icons.Default.Check,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
