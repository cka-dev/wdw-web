package net.winedownwednesday.web.composables

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.CancellationException
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import net.winedownwednesday.web.data.cache.DraftStorage
import net.winedownwednesday.web.vibrate

import net.winedownwednesday.web.data.network.CloudFunctionUrls

private val AccentOrange = Color(0xFFFF7F33)
private val ErrorRed     = Color(0xFFFF5252)

// ── JS interop ────────────────────────────────────────────────────────────────
// In Kotlin/WASM 2.1, Promise<T> cannot be a @JsFun return type.
// We use a callback-based external function instead and bridge it to
// coroutines via suspendCancellableCoroutine.
@JsFun("""
function doContactPost(url, body, onSuccess, onError) {
    const id = (window.__wdwContactReqId = (window.__wdwContactReqId || 0) + 1);
    window.__wdwContactControllers = window.__wdwContactControllers || {};
    const controller = typeof AbortController !== 'undefined' ? new AbortController() : null;
    if (controller) window.__wdwContactControllers[id] = controller;
    try {
        fetch(url, {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: body,
            signal: controller ? controller.signal : undefined
        }).then(function(r) {
            delete window.__wdwContactControllers[id];
            if (!r.ok) { onError('HTTP ' + r.status); return; }
            onSuccess();
        }).catch(function(e) {
            delete window.__wdwContactControllers[id];
            if (e && e.name === 'AbortError') return;
            onError((e && e.message) ? String(e.message) : 'Network error');
        });
    } catch (e) {
        delete window.__wdwContactControllers[id];
        onError((e && e.message) ? String(e.message) : 'Network error');
    }
    return id;
}
""")
external fun doContactPost(
    url: String,
    body: String,
    onSuccess: () -> Unit,
    onError: (JsString) -> Unit,
): Int

@JsFun("""
function abortContactPost(id) {
    const map = window.__wdwContactControllers;
    if (map && map[id]) {
        try { map[id].abort(); } catch (_) {}
        delete map[id];
    }
}
""")
private external fun abortContactPost(id: Int)

private suspend fun postContactForm(url: String, body: String) =
    suspendCancellableCoroutine<Unit> { cont ->
        val reqId = doContactPost(
            url, body,
            onSuccess = { if (cont.isActive) cont.resume(Unit) },
            onError   = { err ->
                if (cont.isActive) cont.resumeWithException(Exception(err.toString()))
            }
        )
        cont.invokeOnCancellation {
            abortContactPost(reqId)
        }
    }

private val CONTACT_EMAIL_REGEX = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")
private const val CONTACT_FORM_DRAFT_KEY = "public:contact_form"
private val contactDraftJson = Json { ignoreUnknownKeys = true }

@Serializable
private data class ContactFormDraft(
    val name: String = "",
    val email: String = "",
    val message: String = "",
)

private fun loadContactFormDraft(): ContactFormDraft? {
    val raw = DraftStorage.loadString(CONTACT_FORM_DRAFT_KEY) ?: return null
    return try {
        contactDraftJson.decodeFromString(ContactFormDraft.serializer(), raw)
    } catch (_: Throwable) {
        DraftStorage.remove(CONTACT_FORM_DRAFT_KEY)
        null
    }
}

private fun saveContactFormDraft(name: String, email: String, message: String) {
    if (name.isEmpty() && email.isEmpty() && message.isEmpty()) {
        DraftStorage.remove(CONTACT_FORM_DRAFT_KEY)
        return
    }
    try {
        val encoded = contactDraftJson.encodeToString(
            ContactFormDraft.serializer(),
            ContactFormDraft(name = name, email = email, message = message),
        )
        DraftStorage.saveString(CONTACT_FORM_DRAFT_KEY, encoded)
    } catch (_: Throwable) {
        // Ignore storage/serialization errors so typing is never interrupted
    }
}

// ── Dialog ────────────────────────────────────────────────────────────────────
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactFormDialog(onDismiss: () -> Unit) {
    val initialDraft = remember { loadContactFormDraft() }
    var name      by rememberSaveable { mutableStateOf(initialDraft?.name.orEmpty()) }
    var email     by rememberSaveable { mutableStateOf(initialDraft?.email.orEmpty()) }
    var message   by rememberSaveable { mutableStateOf(initialDraft?.message.orEmpty()) }
    var nameErr   by rememberSaveable { mutableStateOf("") }
    var emailErr  by rememberSaveable { mutableStateOf("") }
    var msgErr    by rememberSaveable { mutableStateOf("") }
    var loading   by remember { mutableStateOf(false) }
    var success   by rememberSaveable { mutableStateOf(false) }
    var submitErr by rememberSaveable { mutableStateOf("") }
    val scope     = rememberCoroutineScope()

    fun validate(): Boolean {
        var ok = true
        nameErr  = if (name.isBlank())  { ok = false; "Name is required"    } else ""
        emailErr = if (email.isBlank()) { ok = false; "Email is required"   }
                   else if (!CONTACT_EMAIL_REGEX.matches(email))
                             { ok = false; "Invalid email" }
                   else ""
        msgErr   = if (message.isBlank()) { ok = false; "Message is required" } else ""
        return ok
    }

    fun submit() {
        if (loading) return
        if (!validate()) {
            hapticVibrate(HapticDuration.HEAVY, HapticCategory.ALERTS)
            return
        }
        loading   = true
        submitErr = ""
        scope.launch {
            try {
                val json = buildJsonObject {
                    put("name", name)
                    put("email", email)
                    put("message", message)
                }.toString()
                postContactForm(CloudFunctionUrls.SEND_CONTACT_EMAIL, json)
                DraftStorage.remove(CONTACT_FORM_DRAFT_KEY)
                success = true
                hapticVibrate(HapticDuration.MEDIUM, HapticCategory.ALERTS)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                hapticVibrate(HapticDuration.HEAVY, HapticCategory.ALERTS)
                submitErr = "Failed to send. Please try again."
            } finally {
                loading = false
            }
        }
    }

    WdwModalDialog(
        onDismissRequest = { if (!loading) onDismiss() },
        maxWidth = 480.dp,
        showCrest = true,
        dismissOnBackPress = !loading,
        dismissOnClickOutside = !loading,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp)
        ) {
            if (success) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "Success",
                        tint = wdwAccentColor(),
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "Message sent!",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Thank you for reaching out. We'll get back to you soon.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(20.dp))
                    Button(
                        onClick = onDismiss,
                        colors = wdwPrimaryButtonColors(),
                        shape = RoundedCornerShape(10.dp),
                    ) { Text("Close") }
                }
            } else {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                            Text(
                                text = "Get in Touch",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "We'd love to hear from you.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        WdwModalCloseButton(
                            onClick = { if (!loading) onDismiss() },
                        )
                    }
                    Spacer(Modifier.height(18.dp))
                    ContactField(
                        label = "Name",
                        value = name,
                        error = nameErr,
                        enabled = !loading,
                        onValueChange = {
                            name = it
                            nameErr = ""
                            saveContactFormDraft(it, email, message)
                        }
                    )
                    Spacer(Modifier.height(12.dp))
                    ContactField(
                        label = "Your email",
                        value = email,
                        error = emailErr,
                        enabled = !loading,
                        onValueChange = {
                            email = it
                            emailErr = ""
                            saveContactFormDraft(name, it, message)
                        }
                    )
                    Spacer(Modifier.height(12.dp))
                    ContactField(
                        label = "Message",
                        value = message,
                        error = msgErr,
                        enabled = !loading,
                        onValueChange = {
                            message = it
                            msgErr = ""
                            saveContactFormDraft(name, email, it)
                        },
                        minLines = 4
                    )
                    AnimatedVisibility(submitErr.isNotEmpty()) {
                        Text(
                            text = submitErr,
                            fontSize = 12.sp,
                            color = ErrorRed,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                    Spacer(Modifier.height(20.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = {
                                DraftStorage.remove(CONTACT_FORM_DRAFT_KEY)
                                onDismiss()
                            },
                            enabled = !loading
                        ) { Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = {
                                hapticVibrate(HapticDuration.MEDIUM, HapticCategory.INTERACTIONS)
                                submit()
                            },
                            enabled = !loading,
                            colors = wdwPrimaryButtonColors(),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            if (loading) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Text("Send Message", color = Color.White)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ContactField(
    label: String,
    value: String,
    error: String,
    onValueChange: (String) -> Unit,
    enabled: Boolean = true,
    minLines: Int = 1,
) {
    val state = rememberTextFieldState(initialText = value)
    SyncExternalTextFieldState(
        state = state,
        externalValue = value,
        onValueChange = onValueChange,
    )

    Column {
        OutlinedTextField(
            state = state,
            enabled = enabled,
            label = { Text(label, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f), fontSize = 12.sp) },
            isError = error.isNotEmpty(),
            lineLimits = if (minLines > 1) {
                TextFieldLineLimits.MultiLine(minHeightInLines = minLines, maxHeightInLines = 8)
            } else {
                TextFieldLineLimits.SingleLine
            },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(8.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor   = AccentOrange,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                errorBorderColor     = ErrorRed,
                focusedTextColor     = MaterialTheme.colorScheme.onSurface,
                unfocusedTextColor   = MaterialTheme.colorScheme.onSurface,
                cursorColor          = AccentOrange,
            )
        )
        if (error.isNotEmpty()) {
            Text(
                text = error,
                fontSize = 11.sp,
                color = ErrorRed,
                modifier = Modifier.padding(start = 4.dp, top = 2.dp)
            )
        }
    }
}
