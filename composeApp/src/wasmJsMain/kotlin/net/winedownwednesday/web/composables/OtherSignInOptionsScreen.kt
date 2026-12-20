package net.winedownwednesday.web.composables

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import net.winedownwednesday.web.ui.icons.WdwIcons
import net.winedownwednesday.web.utils.MIN_SIGNUP_PASSWORD_LENGTH
import net.winedownwednesday.web.utils.isValidEmailFormat
import net.winedownwednesday.web.utils.normalizeAuthEmail
import net.winedownwednesday.web.viewmodels.AuthPageViewModel
import net.winedownwednesday.web.viewmodels.LoginUIState

@Composable
fun OtherSignInOptionsScreen(
    onBack: () -> Unit,
    viewModel: AuthPageViewModel,
    onLoginSuccess: () -> Unit,
    emailState: TextFieldState = rememberTextFieldState(initialText = viewModel.email.value),
    isSignUpOverride: Boolean? = null,
    onIsSignUpChange: ((Boolean) -> Unit)? = null,
) {
    var localIsSignUp by rememberSaveable { mutableStateOf(false) }
    val isSignUp = isSignUpOverride ?: localIsSignUp
    val setIsSignUp: (Boolean) -> Unit = { next ->
        if (onIsSignUpChange != null) onIsSignUpChange(next) else localIsSignUp = next
    }
    // Transient remember (never rememberSaveable) so cleartext passwords never enter
    // saved instance state or serialized bundles (A-8).
    val passwordState = remember { TextFieldState() }
    val confirmPasswordState = remember { TextFieldState() }
    var showForgotPasswordDialog by rememberSaveable { mutableStateOf(false) }
    var resetEmail by rememberSaveable { mutableStateOf("") }

    val passwordFocusRequester = remember { FocusRequester() }
    val confirmPasswordFocusRequester = remember { FocusRequester() }

    val isSendingReset by viewModel.isSendingPasswordReset.collectAsStateWithLifecycle()
    val resetEmailSent by viewModel.passwordResetSent.collectAsStateWithLifecycle()
    val resetError by viewModel.passwordResetError.collectAsStateWithLifecycle()

    val rawEmail = emailState.text.toString()
    val normalizedEmail = normalizeAuthEmail(rawEmail)
    val isEmailValid = isValidEmailFormat(normalizedEmail)
    val showEmailError = rawEmail.trim().isNotEmpty() && !isEmailValid

    val password = passwordState.text.toString()
    val confirmPassword = confirmPasswordState.text.toString()
    val isPasswordLongEnough = password.length >= MIN_SIGNUP_PASSWORD_LENGTH
    val showPasswordLengthError = isSignUp && password.isNotEmpty() && !isPasswordLongEnough
    val showPasswordMismatch = isSignUp && confirmPassword.isNotEmpty() && confirmPassword != password

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isLoading = uiState is LoginUIState.Loading
    val isDark = LocalIsDarkTheme.current
    val accent = wdwAccentColor(isDark)
    val fieldColors = wdwOutlinedTextFieldColors(isDark)
    val dangerColor = wdwDangerColor(isDark)
    val successColor = wdwSuccessColor(isDark)

    val canSubmit = !isLoading && isEmailValid && if (isSignUp) {
        isPasswordLongEnough && confirmPassword == password
    } else {
        password.isNotEmpty()
    }

    fun submit() {
        if (!canSubmit) return
        if (isSignUp) {
            viewModel.registerWithEmailPassword(normalizedEmail, password)
        } else {
            viewModel.signInWithEmailPassword(normalizedEmail, password)
        }
    }

    // Clear confirmPassword & stale error state whenever toggling Sign In <-> Create Account
    LaunchedEffect(isSignUp) {
        confirmPasswordState.edit { replace(0, length, "") }
        if (viewModel.uiState.value is LoginUIState.Error) {
            viewModel.resetToIdle()
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = if (isSignUp) "Create Account" else "Sign In with Password",
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.semantics { heading() }
        )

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
                        color = dangerColor,
                    )
                }
            } else {
                null
            },
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Email,
                imeAction = ImeAction.Next,
            ),
            onKeyboardAction = {
                try {
                    passwordFocusRequester.requestFocus()
                } catch (_: Throwable) {}
            },
            colors = fieldColors,
        )

        WdwSecurePasswordField(
            state = passwordState,
            label = { Text("Password") },
            enabled = !isLoading,
            isError = showPasswordLengthError,
            supportingText = if (isSignUp) {
                {
                    when {
                        password.isEmpty() -> {
                            Text(
                                text = "Minimum $MIN_SIGNUP_PASSWORD_LENGTH characters",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        !isPasswordLongEnough -> {
                            Text(
                                text = "Password must be at least $MIN_SIGNUP_PASSWORD_LENGTH characters",
                                color = dangerColor,
                            )
                        }
                        else -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = WdwIcons.CheckCircle,
                                    contentDescription = null,
                                    tint = successColor,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "At least $MIN_SIGNUP_PASSWORD_LENGTH characters",
                                    color = successColor,
                                )
                            }
                        }
                    }
                }
            } else {
                null
            },
            imeAction = if (isSignUp) ImeAction.Next else ImeAction.Done,
            onKeyboardAction = {
                if (isSignUp) {
                    try {
                        confirmPasswordFocusRequester.requestFocus()
                    } catch (_: Throwable) {}
                } else {
                    submit()
                }
            },
            visibilityResetKey = isSignUp,
            colors = fieldColors,
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(passwordFocusRequester),
        )

        if (isSignUp) {
            WdwSecurePasswordField(
                state = confirmPasswordState,
                label = { Text("Confirm Password") },
                enabled = !isLoading,
                isError = showPasswordMismatch,
                supportingText = if (showPasswordMismatch) {
                    {
                        Text(
                            text = "Passwords do not match",
                            color = dangerColor,
                        )
                    }
                } else {
                    null
                },
                imeAction = ImeAction.Done,
                onKeyboardAction = { submit() },
                visibilityResetKey = isSignUp,
                colors = fieldColors,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(confirmPasswordFocusRequester),
            )
        }

        if (!isSignUp) {
            TextButton(
                onClick = {
                    resetEmail = normalizedEmail
                    viewModel.clearPasswordResetState()
                    showForgotPasswordDialog = true
                },
                enabled = !isLoading,
                modifier = Modifier
                    .align(Alignment.End)
                    .heightIn(min = 44.dp),
            ) {
                Text("Forgot Password?", color = accent)
            }
        }

        Button(
            onClick = { submit() },
            enabled = canSubmit,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
            shape = RoundedCornerShape(12.dp),
            colors = wdwBurgundyButtonColors(isDark),
        ) {
            Text(
                text = if (isSignUp) "Create Account" else "Sign In",
                fontWeight = FontWeight.SemiBold,
            )
        }

        if (isSignUpOverride == null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isSignUp) "Already have an account?" else "Don't have an account?",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(
                    onClick = {
                        setIsSignUp(!isSignUp)
                        viewModel.resetToIdle()
                    },
                    enabled = !isLoading,
                    modifier = Modifier.heightIn(min = 44.dp),
                ) {
                    Text(if (isSignUp) "Sign In" else "Sign Up", color = accent)
                }
            }
        }

        TextButton(
            onClick = onBack,
            enabled = !isLoading,
            modifier = Modifier.heightIn(min = 44.dp),
        ) {
            Text(
                if (isSignUp) "Use Passkey instead" else "Back to Passkey Sign In",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        when (val state = uiState) {
            is LoginUIState.Error -> {
                Text(
                    text = state.message,
                    color = dangerColor,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier
                        .fillMaxWidth()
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
                CircularProgressIndicator(color = accent)
            }
            else -> {}
        }
    }

    if (showForgotPasswordDialog) {
        val normalizedResetEmail = normalizeAuthEmail(resetEmail)
        val isResetEmailValid = isValidEmailFormat(normalizedResetEmail)
        val showResetEmailError = resetEmail.trim().isNotEmpty() && !isResetEmailValid

        AlertDialog(
            onDismissRequest = {
                if (!isSendingReset) {
                    showForgotPasswordDialog = false
                    viewModel.clearPasswordResetState()
                }
            },
            title = { Text("Reset Password") },
            text = {
                Column {
                    if (!resetEmailSent) {
                        Text("Enter your email address to receive a password reset link.")
                        Spacer(modifier = Modifier.height(10.dp))
                        WdwOutlinedTextField(
                            value = resetEmail,
                            onValueChange = {
                                resetEmail = it
                                viewModel.clearPasswordResetState()
                            },
                            label = { Text("Email") },
                            enabled = !isSendingReset,
                            isError = showResetEmailError,
                            supportingText = if (showResetEmailError) {
                                {
                                    Text(
                                        text = "Enter a valid email address",
                                        color = dangerColor,
                                    )
                                }
                            } else {
                                null
                            },
                            lineLimits = TextFieldLineLimits.SingleLine,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Email,
                                imeAction = ImeAction.Done,
                            ),
                            onKeyboardAction = {
                                if (!isSendingReset && isResetEmailValid) {
                                    viewModel.sendPasswordResetEmail(normalizedResetEmail)
                                }
                            },
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (resetError != null) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = resetError.orEmpty(),
                                color = dangerColor,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    } else {
                        Text(
                            "If an account with a password exists for this email, a reset link has been sent. " +
                                "Passkey-only users can sign in with their passkey."
                        )
                    }
                }
            },
            confirmButton = {
                if (!resetEmailSent) {
                    Button(
                        onClick = {
                            viewModel.sendPasswordResetEmail(normalizedResetEmail)
                        },
                        enabled = !isSendingReset && isResetEmailValid,
                        colors = wdwBurgundyButtonColors(isDark),
                        modifier = Modifier.heightIn(min = 44.dp),
                    ) {
                        if (isSendingReset) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = Color.White,
                            )
                        } else {
                            Text("Send Email")
                        }
                    }
                } else {
                    Button(
                        onClick = {
                            showForgotPasswordDialog = false
                            viewModel.clearPasswordResetState()
                        },
                        colors = wdwBurgundyButtonColors(isDark),
                        modifier = Modifier.heightIn(min = 44.dp),
                    ) {
                        Text("Close")
                    }
                }
            },
            dismissButton = {
                if (!resetEmailSent) {
                    TextButton(
                        onClick = {
                            showForgotPasswordDialog = false
                            viewModel.clearPasswordResetState()
                        },
                        enabled = !isSendingReset,
                        modifier = Modifier.heightIn(min = 44.dp),
                    ) {
                        Text("Cancel")
                    }
                }
            }
        )
    }
}
