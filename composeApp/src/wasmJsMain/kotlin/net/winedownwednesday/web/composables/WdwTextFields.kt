package net.winedownwednesday.web.composables

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.TextFieldLabelScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import kotlinx.coroutines.flow.distinctUntilChanged
import net.winedownwednesday.web.NON_DIGIT_REGEX
import net.winedownwednesday.web.NanpInputTransformation
import net.winedownwednesday.web.NanpOutputTransformation
import net.winedownwednesday.web.ui.icons.WdwIcons

/**
 * State-based Material 3 [OutlinedSecureTextField] with built-in show/hide
 * password toggle (`TextObfuscationMode.RevealLastTyped` vs `Visible`).
 */
@Composable
fun WdwSecurePasswordField(
    state: TextFieldState,
    label: @Composable TextFieldLabelScope.() -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isError: Boolean = false,
    supportingText: (@Composable () -> Unit)? = null,
    imeAction: ImeAction = ImeAction.Done,
    onKeyboardAction: KeyboardActionHandler? = null,
    colors: TextFieldColors = OutlinedTextFieldDefaults.colors(),
) {
    var passwordVisible by remember { mutableStateOf(false) }

    OutlinedSecureTextField(
        state = state,
        label = label,
        enabled = enabled,
        isError = isError,
        supportingText = supportingText,
        textObfuscationMode = if (passwordVisible) {
            TextObfuscationMode.Visible
        } else {
            TextObfuscationMode.RevealLastTyped
        },
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Password,
            imeAction = imeAction,
        ),
        onKeyboardAction = onKeyboardAction,
        trailingIcon = {
            IconButton(
                onClick = { passwordVisible = !passwordVisible },
                enabled = enabled,
            ) {
                Icon(
                    imageVector = if (passwordVisible) {
                        WdwIcons.VisibilityOff
                    } else {
                        WdwIcons.Visibility
                    },
                    contentDescription = if (passwordVisible) {
                        "Hide password"
                    } else {
                        "Show password"
                    },
                )
            }
        },
        colors = colors,
        modifier = modifier,
    )
}

/**
 * State-based Material 3 [OutlinedTextField] for NANP phone numbers powered by
 * [NanpInputTransformation] and [NanpOutputTransformation], synchronized cleanly
 * with hoisted `phone` / `onPhoneChange` state.
 */
@Composable
fun WdwPhoneOutlinedTextField(
    phone: String,
    onPhoneChange: (String) -> Unit,
    label: @Composable TextFieldLabelScope.() -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isError: Boolean = false,
    supportingText: (@Composable () -> Unit)? = null,
    colors: TextFieldColors = OutlinedTextFieldDefaults.colors(),
) {
    val sanitizedInitial = remember {
        phone.replace(NON_DIGIT_REGEX, "").take(10)
    }
    val state = rememberTextFieldState(initialText = sanitizedInitial)
    val latestPhone by rememberUpdatedState(phone)
    val latestOnPhoneChange by rememberUpdatedState(onPhoneChange)

    // Sync external updates (e.g. profile load or reset) into TextFieldState
    LaunchedEffect(phone) {
        val externalDigits = phone.replace(NON_DIGIT_REGEX, "").take(10)
        if (state.text.toString() != externalDigits) {
            state.setTextAndPlaceCursorAtEnd(externalDigits)
        }
    }

    // Emit user edits back to caller
    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() }
            .distinctUntilChanged()
            .collect { digits ->
                if (digits != latestPhone) {
                    latestOnPhoneChange(digits)
                }
            }
    }

    OutlinedTextField(
        state = state,
        label = label,
        enabled = enabled,
        isError = isError,
        supportingText = supportingText,
        inputTransformation = NanpInputTransformation,
        outputTransformation = NanpOutputTransformation,
        lineLimits = TextFieldLineLimits.SingleLine,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        colors = colors,
        modifier = modifier,
    )
}

/**
 * State-based Material 3 [OutlinedTextField] wrapper synchronized cleanly with
 * hoisted `value` / `onValueChange` state via [rememberTextFieldState] and
 * [rememberUpdatedState]. Eliminates legacy value-based `OutlinedTextField`
 * cursor glitches across forms and dialogs.
 */
@Composable
fun WdwOutlinedTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    textStyle: TextStyle = LocalTextStyle.current,
    label: (@Composable TextFieldLabelScope.() -> Unit)? = null,
    placeholder: (@Composable () -> Unit)? = null,
    isError: Boolean = false,
    supportingText: (@Composable () -> Unit)? = null,
    inputTransformation: InputTransformation? = null,
    lineLimits: TextFieldLineLimits = TextFieldLineLimits.Default,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    interactionSource: MutableInteractionSource? = null,
    colors: TextFieldColors = OutlinedTextFieldDefaults.colors(),
) {
    val state = rememberTextFieldState(initialText = value)
    val latestValue by rememberUpdatedState(value)
    val latestOnValueChange by rememberUpdatedState(onValueChange)

    LaunchedEffect(value) {
        if (state.text.toString() != value) {
            state.setTextAndPlaceCursorAtEnd(value)
        }
    }

    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() }
            .distinctUntilChanged()
            .collect { current ->
                if (current != latestValue) {
                    latestOnValueChange(current)
                }
            }
    }

    OutlinedTextField(
        state = state,
        modifier = modifier,
        enabled = enabled,
        readOnly = readOnly,
        textStyle = textStyle,
        label = label,
        placeholder = placeholder,
        isError = isError,
        supportingText = supportingText,
        inputTransformation = inputTransformation,
        lineLimits = lineLimits,
        keyboardOptions = keyboardOptions,
        interactionSource = interactionSource,
        colors = colors,
    )
}
