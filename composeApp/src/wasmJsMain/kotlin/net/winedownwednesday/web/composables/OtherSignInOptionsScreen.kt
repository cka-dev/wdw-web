package net.winedownwednesday.web.composables

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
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
    val passwordState = rememberTextFieldState()
    val confirmPasswordState = rememberTextFieldState()
    var passwordMismatchError by rememberSaveable { mutableStateOf(false) }
    var showForgotPasswordDialog by rememberSaveable { mutableStateOf(false) }
    var resetEmail by rememberSaveable { mutableStateOf("") }

    val isSendingReset by viewModel.isSendingPasswordReset.collectAsStateWithLifecycle()
    val resetEmailSent by viewModel.passwordResetSent.collectAsStateWithLifecycle()
    val resetError by viewModel.passwordResetError.collectAsStateWithLifecycle()

    val currentEmail = emailState.text.toString().trim()
    val password = passwordState.text.toString()
    val confirmPassword = confirmPasswordState.text.toString()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isLoading = uiState is LoginUIState.Loading
    val isDark = LocalIsDarkTheme.current
    val accent = wdwAccentColor(isDark)
    val fieldColors = wdwOutlinedTextFieldColors(isDark)

    LaunchedEffect(password, confirmPassword) {
        if (passwordMismatchError) {
            passwordMismatchError = false
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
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
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Email,
                imeAction = ImeAction.Next
            ),
            colors = fieldColors,
        )

        WdwSecurePasswordField(
            state = passwordState,
            label = { Text("Password") },
            enabled = !isLoading,
            imeAction = if (isSignUp) ImeAction.Next else ImeAction.Done,
            colors = fieldColors,
            modifier = Modifier.fillMaxWidth(),
        )

        if (isSignUp) {
            WdwSecurePasswordField(
                state = confirmPasswordState,
                label = { Text("Confirm Password") },
                enabled = !isLoading,
                imeAction = ImeAction.Done,
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        if (!isSignUp) {
            TextButton(
                onClick = {
                    resetEmail = currentEmail
                    viewModel.clearPasswordResetState()
                    showForgotPasswordDialog = true
                },
                enabled = !isLoading,
                modifier = Modifier.align(Alignment.End)
            ) {
                Text("Forgot Password?", color = accent)
            }
        }

        Button(
            onClick = {
                if (isSignUp) {
                    if (password == confirmPassword) {
                        passwordMismatchError = false
                        viewModel.registerWithEmailPassword(currentEmail, password)
                    } else {
                        passwordMismatchError = true
                    }
                } else {
                    passwordMismatchError = false
                    viewModel.signInWithEmailPassword(currentEmail, password)
                }
            },
            enabled = !isLoading && currentEmail.isNotBlank() && password.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = wdwBurgundyButtonColors()
        ) {
            Text(
                if (isSignUp) "Create Account" else "Sign In",
                fontWeight = FontWeight.SemiBold,
            )
        }

        if (passwordMismatchError) {
            Text(
                text = "Passwords do not match.",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center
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
                        passwordMismatchError = false
                        viewModel.resetToIdle()
                    },
                    enabled = !isLoading,
                ) {
                    Text(if (isSignUp) "Sign In" else "Sign Up", color = accent)
                }
            }
        }

        TextButton(
            onClick = onBack,
            enabled = !isLoading,
        ) {
            Text(
                if (isSignUp) "Use Passkey instead" else "Back to Passkey Sign In",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        when (uiState) {
            is LoginUIState.Error -> {
                Text(
                    (uiState as LoginUIState.Error).message,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
                            RoundedCornerShape(8.dp)
                        )
                        .padding(horizontal = 12.dp, vertical = 8.dp),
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
                        Spacer(modifier = Modifier.height(8.dp))
                        WdwOutlinedTextField(
                            value = resetEmail,
                            onValueChange = {
                                resetEmail = it
                                viewModel.clearPasswordResetState()
                            },
                            label = { Text("Email") },
                            enabled = !isSendingReset,
                            lineLimits = TextFieldLineLimits.SingleLine,
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (resetError != null) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = resetError ?: "",
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    } else {
                        Text("A password reset email has been sent to $resetEmail.")
                    }
                }
            },
            confirmButton = {
                if (!resetEmailSent) {
                    Button(
                        onClick = {
                            viewModel.sendPasswordResetEmail(resetEmail.trim())
                        },
                        enabled = !isSendingReset && resetEmail.isNotBlank(),
                        colors = wdwBurgundyButtonColors()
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
                        colors = wdwBurgundyButtonColors()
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
                    ) {
                        Text("Cancel")
                    }
                }
            }
        )
    }
}
