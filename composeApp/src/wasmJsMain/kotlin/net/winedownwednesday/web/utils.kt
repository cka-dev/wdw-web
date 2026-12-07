package net.winedownwednesday.web

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation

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

class NanpVisualTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val original = text.text
        val formatted = formatPhoneNumber(original)
        val originalLen = original.length
        val formattedLen = formatted.length

        // Precompute digit count before each original cursor position (capped at 10)
        // and the original string index of each kept digit.
        val digitsBefore = IntArray(originalLen + 1)
        val digitOrigIndices = mutableListOf<Int>()
        var count = 0
        for (i in 0 until originalLen) {
            digitsBefore[i] = count
            if (original[i].isDigit() && count < 10) {
                digitOrigIndices.add(i)
                count++
            }
        }
        digitsBefore[originalLen] = count

        val offsetTranslator = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                val safeOffset = offset.coerceIn(0, originalLen)
                val d = digitsBefore[safeOffset]
                val transformed = when {
                    d <= 0 -> 0
                    d <= 3 -> d + 1
                    d <= 6 -> d + 3
                    d <= 10 -> d + 4
                    else -> formattedLen
                }
                return transformed.coerceIn(0, formattedLen)
            }

            override fun transformedToOriginal(offset: Int): Int {
                val safeOffset = offset.coerceIn(0, formattedLen)
                val digitIndex = when {
                    safeOffset <= 1 -> 0
                    safeOffset <= 4 -> safeOffset - 1
                    safeOffset == 5 -> 3
                    safeOffset <= 9 -> safeOffset - 3
                    safeOffset == 10 -> 6
                    else -> safeOffset - 4
                }.coerceIn(0, digitOrigIndices.size)

                return when {
                    digitIndex <= 0 -> 0
                    digitIndex < digitOrigIndices.size -> digitOrigIndices[digitIndex]
                    else -> originalLen
                }.coerceIn(0, originalLen)
            }
        }

        return TransformedText(AnnotatedString(formatted), offsetTranslator)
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
