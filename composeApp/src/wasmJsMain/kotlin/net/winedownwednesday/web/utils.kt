package net.winedownwednesday.web

import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.foundation.text.input.insert

internal val NON_DIGIT_REGEX = Regex("[^0-9]")

fun formatPhoneNumber(phoneNumber: String): String {
    val trimmed = phoneNumber.replace(NON_DIGIT_REGEX, "").take(10)
    val builder = StringBuilder()
    if (trimmed.isNotEmpty()) {
        builder.append("(")
    }
    for (i in trimmed.indices) {
        if (i == 3) builder.append(") ")
        if (i == 6) builder.append("-")
        builder.append(trimmed[i])
    }
    return builder.toString()
}

/**
 * Strips non-digit characters and caps input at 10 NANP digits for
 * state-based [androidx.compose.foundation.text.input.TextFieldState] fields.
 */
object NanpInputTransformation : InputTransformation {
    override fun TextFieldBuffer.transformInput() {
        val raw = asCharSequence().toString()
        val digits = raw.replace(NON_DIGIT_REGEX, "").take(10)
        if (digits != raw) {
            replace(0, length, digits)
        }
    }
}

/**
 * Formats 1–10 NANP digits in-place as `(XXX) XXX-XXXX` using Compose 1.13's
 * [OutputTransformation] (automatic cursor and selection mapping, replacing
 * deprecated `VisualTransformation` / `OffsetMapping`).
 */
object NanpOutputTransformation : OutputTransformation {
    override fun TextFieldBuffer.transformOutput() {
        val raw = asCharSequence().toString()
        val digits = raw.replace(NON_DIGIT_REGEX, "").take(10)
        if (digits != raw) {
            replace(0, length, digits)
        }
        if (length == 0) return
        insert(0, "(")
        if (length > 4) insert(4, ") ")
        if (length > 9) insert(9, "-")
    }
}

/**
 * Returns true only for HTTP(S) URLs, blocking javascript:, data:, vbscript:,
 * protocol-relative, and blank URLs before passing to window.open().
 */
fun isSafeExternalUrl(url: String): Boolean {
    val lower = url.trim().lowercase()
    return lower.startsWith("https://") || lower.startsWith("http://")
}
