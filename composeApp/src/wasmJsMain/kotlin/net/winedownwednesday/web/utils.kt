package net.winedownwednesday.web

import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.foundation.text.input.delete
import androidx.compose.foundation.text.input.insert

internal val NON_DIGIT_REGEX = Regex("[^0-9]")

/**
 * Strips non-digits, removes a leading US country code `1` from 11-digit NANP
 * numbers (e.g. `+1 (404) 555-1234` or `1-404-555-1234`), and caps at 10 digits.
 */
internal fun sanitizeNanpDigits(raw: String): String {
    val digits = raw.replace(NON_DIGIT_REGEX, "")
    val normalized = if (digits.length == 11 && digits.startsWith('1')) {
        digits.drop(1)
    } else {
        digits
    }
    return normalized.take(10)
}

fun formatPhoneNumber(phoneNumber: String): String {
    val trimmed = sanitizeNanpDigits(phoneNumber)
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
 * Strips non-digit characters, normalizes US `+1`/`1` 11-digit paste/autofill,
 * and caps input at 10 NANP digits for state-based
 * [androidx.compose.foundation.text.input.TextFieldState] fields while
 * preserving mid-string cursor placement and avoiding trailing-digit clobber.
 */
object NanpInputTransformation : InputTransformation {
    override fun TextFieldBuffer.transformInput() {
        val raw = asCharSequence().toString()
        val digits = raw.replace(NON_DIGIT_REGEX, "")
        val hasChanges = changes.changeCount > 0
        val originalDigitsCount = originalText.count { it.isDigit() }
        val isFullReplacement = hasChanges &&
            changes.changeCount == 1 &&
            changes.getOriginalRange(0).length == originalText.length
        val isPureInsertion = hasChanges &&
            (0 until changes.changeCount).all { changes.getOriginalRange(it).length == 0 }

        // Reject inserting extra digits into an already-full 10-digit number so
        // mid-string keystrokes never clobber the trailing digit or jump cursor.
        if (isPureInsertion && originalDigitsCount == 10 && digits.length > 10) {
            revertAllChanges()
            return
        }

        // Normalize US +1 / 11-digit country-code paste or browser autofill.
        if (digits.length == 11 &&
            digits.startsWith('1') &&
            (raw.trimStart().startsWith("+1") ||
                originalDigitsCount == 0 ||
                isFullReplacement)
        ) {
            replace(0, length, digits.drop(1))
            return
        }

        // Strip only non-digit spans right-to-left so TextFieldBuffer preserves
        // the exact cursor/selection position on mid-string edits.
        var idx = length - 1
        while (idx >= 0) {
            if (!charAt(idx).isDigit()) {
                val end = idx + 1
                while (idx > 0 && !charAt(idx - 1).isDigit()) {
                    idx--
                }
                delete(idx, end)
            }
            idx--
        }

        // Enforce 10-digit cap without clobbering digits after the cursor on
        // mid-string pastes.
        if (length > 10) {
            val excess = length - 10
            val selEnd = selection.end
            if (hasChanges && !isFullReplacement && selEnd >= excess && selEnd < length) {
                delete(selEnd - excess, selEnd)
            } else {
                delete(10, length)
            }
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
        val digits = sanitizeNanpDigits(raw)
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
