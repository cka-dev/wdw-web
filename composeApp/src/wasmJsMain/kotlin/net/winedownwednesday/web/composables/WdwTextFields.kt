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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import kotlinx.coroutines.flow.distinctUntilChanged
import net.winedownwednesday.web.NanpInputTransformation
import net.winedownwednesday.web.NanpOutputTransformation
import net.winedownwednesday.web.sanitizeNanpDigits
import net.winedownwednesday.web.ui.icons.WdwIcons

/**
 * Synchronizes a state-based [TextFieldState] with hoisted `externalValue` /
 * `onValueChange` without clobbering faster subsequent keystrokes or jumping
 * the cursor on lagging state echoes.
 */
@Composable
internal fun SyncExternalTextFieldState(
    state: TextFieldState,
    externalValue: String,
    onValueChange: (String) -> Unit,
    normalizeExternal: (String) -> String = { it },
) {
    val normalizedExternal = normalizeExternal(externalValue)
    val latestExternal by rememberUpdatedState(normalizedExternal)
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    val pendingEmitted = remember(state) { ArrayDeque<String>() }
    var pendingVersion by remember(state) { mutableIntStateOf(0) }

    LaunchedEffect(state, normalizedExternal) {
        val echoIdx = pendingEmitted.lastIndexOf(normalizedExternal)
        if (echoIdx >= 0) {
            repeat(echoIdx + 1) { pendingEmitted.removeFirst() }
        } else {
            pendingEmitted.clear()
            if (state.text.toString() != normalizedExternal) {
                state.setTextAndPlaceCursorAtEnd(normalizedExternal)
            }
        }
    }

    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() }
            .distinctUntilChanged()
            .collect { current ->
                val lastKnown = pendingEmitted.lastOrNull() ?: latestExternal
                if (current != lastKnown) {
                    if (pendingEmitted.size >= 32) {
                        pendingEmitted.removeFirst()
                    }
                    pendingEmitted.addLast(current)
                    pendingVersion += 1
                    latestOnValueChange(current)
                }
            }
    }

    // Reconcile once frames settle without a matching external echo:
    //  1) Clear stale coalesced entries when state returns to normalizedExternal
    //     (e.g. rapid "" -> "a" -> "" conflated by StateFlow) so a later
    //     programmatic set to "a" is never misclassified as a lagging echo.
    //  2) Snap state back to latestExternal when caller rejected/clamped an edit
    //     (e.g. numeric range guard) or external StateFlow reset back to its
    //     pre-edit value before Compose observed the intermediate emit.
    LaunchedEffect(state, pendingVersion, normalizedExternal) {
        if (pendingEmitted.isEmpty()) return@LaunchedEffect
        withFrameNanos { }
        if (state.text.toString() == latestExternal &&
            pendingEmitted.lastOrNull() == latestExternal
        ) {
            pendingEmitted.clear()
            return@LaunchedEffect
        }
        withFrameNanos { }
        if (pendingEmitted.isNotEmpty() && state.text.toString() != latestExternal) {
            pendingEmitted.clear()
            state.setTextAndPlaceCursorAtEnd(latestExternal)
        } else if (state.text.toString() == latestExternal &&
            pendingEmitted.lastOrNull() == latestExternal
        ) {
            pendingEmitted.clear()
        }
    }
}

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
    visibilityResetKey: Any? = Unit,
) {
    var passwordVisible by remember(visibilityResetKey) { mutableStateOf(false) }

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
                modifier = Modifier.size(44.dp),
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
    placeholder: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    isError: Boolean = false,
    supportingText: (@Composable () -> Unit)? = null,
    imeAction: ImeAction = ImeAction.Default,
    onKeyboardAction: KeyboardActionHandler? = null,
    colors: TextFieldColors = OutlinedTextFieldDefaults.colors(),
) {
    val sanitizedInitial = remember {
        sanitizeNanpDigits(phone)
    }
    val state = rememberTextFieldState(initialText = sanitizedInitial)

    SyncExternalTextFieldState(
        state = state,
        externalValue = phone,
        onValueChange = onPhoneChange,
        normalizeExternal = ::sanitizeNanpDigits,
    )

    OutlinedTextField(
        state = state,
        label = label,
        placeholder = placeholder,
        enabled = enabled,
        isError = isError,
        supportingText = supportingText,
        inputTransformation = NanpInputTransformation,
        outputTransformation = NanpOutputTransformation,
        lineLimits = TextFieldLineLimits.SingleLine,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Number,
            imeAction = imeAction,
        ),
        onKeyboardAction = onKeyboardAction,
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
    onKeyboardAction: KeyboardActionHandler? = null,
    interactionSource: MutableInteractionSource? = null,
    colors: TextFieldColors = OutlinedTextFieldDefaults.colors(),
) {
    val state = rememberTextFieldState(initialText = value)
    SyncExternalTextFieldState(
        state = state,
        externalValue = value,
        onValueChange = onValueChange,
    )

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
        onKeyboardAction = onKeyboardAction,
        interactionSource = interactionSource,
        colors = colors,
    )
}
