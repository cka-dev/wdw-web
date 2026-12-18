package net.winedownwednesday.web.composables.chat

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import net.winedownwednesday.web.data.network.JsonInstanceProvider
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Strict `https://`-only URL validator for untrusted chat attachments, audio, images, and links.
 * Rejects `http://`, `javascript:`, `data:`, `blob:`, `file:`, `tel:`, protocol-relative URLs,
 * embedded credentials (`@`), backslash authority differentials (`\`), control/BiDi characters,
 * loopback/empty/consecutive-dot hosts, and URLs with length > 2048.
 */
fun isSafeChatHttpsUrl(url: String?): Boolean {
    val trimmed = url?.trim() ?: return false
    if (trimmed.isEmpty() || trimmed.length > 2048) return false
    if (trimmed.any {
            val c = it.code
            c < 0x20 || c in 0x7F..0x9F || c in 0x202A..0x202E || c in 0x2066..0x2069 ||
                it.isWhitespace() || it == '\\'
        }
    ) {
        return false
    }
    if (!trimmed.startsWith("https://", ignoreCase = true)) return false
    val afterScheme = trimmed.substring(8)
    val authority = afterScheme
        .substringBefore('/')
        .substringBefore('?')
        .substringBefore('#')
    if (authority.isEmpty() || '@' in authority) return false
    val host = authority.substringBefore(':').lowercase()
    if (host.isEmpty() || !host.contains('.') || host.startsWith('.') ||
        host.endsWith('.') || host.contains("..")
    ) {
        return false
    }
    if (host == "127.0.0.1" || host == "0.0.0.0" || host.endsWith(".localhost")) return false
    val portPart = authority.substringAfter(':', "")
    if (portPart.isNotEmpty()) {
        val port = portPart.toIntOrNull() ?: return false
        if (port !in 1..65535) return false
    }
    val labels = host.split('.')
    return labels.size >= 2 && labels.all { lbl ->
        lbl.isNotEmpty() && !lbl.startsWith('-') && !lbl.endsWith('-') &&
            lbl.all { ch -> ch in 'a'..'z' || ch in '0'..'9' || ch == '-' }
    }
}

/** Extracts a safe lowercased hostname from a validated HTTPS URL (empty if unsafe). */
fun extractSafeHttpsHost(url: String?): String {
    if (!isSafeChatHttpsUrl(url)) return ""
    val afterScheme = url?.trim()?.substring(8).orEmpty()
    return afterScheme
        .substringBefore('/')
        .substringBefore('?')
        .substringBefore('#')
        .substringBefore(':')
        .removePrefix("www.")
        .lowercase()
}

/** Returns trimmed, length-clamped string safe for rendering untrusted card text. */
fun clampChatText(raw: String?, maxLen: Int): String =
    raw?.trim()?.take(maxLen).orEmpty()

fun sanitizeChatHttpsUrl(raw: String?): String =
    raw?.trim()?.takeIf { isSafeChatHttpsUrl(it) }.orEmpty()

/**
 * Canonical 20-bar waveform resampling matching Android (`WaveformSlider` visibleBarLimit=20)
 * and iOS (`VoiceNoteRecorder`).
 * - Empty input returns 20 subtle flat bars (`0.15f`).
 * - Short clips (`< 20` samples) are linearly interpolated up to 20 bars.
 * - Longer clips (`> 20` samples) are bucket-averaged down to 20 bars.
 * - Output is always exactly 20 finite floats clamped to `[0.08f, 1.0f]`.
 */
fun resampleWaveformTo20Bars(samples: List<Float>): List<Float> {
    val clean = samples.mapNotNull { v ->
        if (v.isFinite()) v.coerceIn(0f, 1f) else null
    }
    if (clean.isEmpty()) return List(20) { 0.15f }
    if (clean.size == 1) {
        val single = clean[0].coerceIn(0.08f, 1.0f)
        return List(20) { single }
    }
    if (clean.size == 20) {
        return clean.map { it.coerceIn(0.08f, 1.0f) }
    }
    return if (clean.size < 20) {
        // Linear interpolation upsampling
        val lastIdx = clean.lastIndex.toFloat()
        List(20) { i ->
            val pos = (i.toFloat() / 19f) * lastIdx
            val lo = floor(pos).toInt().coerceIn(0, clean.lastIndex)
            val hi = (lo + 1).coerceIn(0, clean.lastIndex)
            val frac = pos - lo
            val v = clean[lo] * (1f - frac) + clean[hi] * frac
            v.coerceIn(0.08f, 1.0f)
        }
    } else {
        // Bucket averaging downsampling
        val bucketSize = clean.size.toDouble() / 20.0
        List(20) { i ->
            val start = floor(i * bucketSize).toInt().coerceIn(0, clean.lastIndex)
            val end = floor((i + 1) * bucketSize).toInt().coerceIn(start + 1, clean.size)
            var sum = 0f
            for (j in start until end) sum += clean[j]
            (sum / (end - start).toFloat()).coerceIn(0.08f, 1.0f)
        }
    }
}

fun formatDurationSeconds(seconds: Double): String {
    val safeSec = if (seconds.isFinite() && seconds > 0.0) seconds.roundToInt() else 0
    val mins = safeSec / 60
    val secs = safeSec % 60
    val secStr = if (secs < 10) "0$secs" else "$secs"
    return "$mins:$secStr"
}

// ─── Structured Cross-Platform Attachment Models ─────────────────────────────

data class SharedWineCardData(
    val wineId: Long,
    val name: String,
    val year: String,
    val wineType: String,
    val region: String,
    val imageUrl: String,
    val rating: Double?,
)

data class SharedEventCardData(
    val eventId: Long,
    val name: String,
    val date: String,
    val time: String,
    val location: String,
    val imageUrl: String,
)

data class VoiceNoteData(
    val assetUrl: String,
    val mimeType: String,
    val title: String,
    val durationSeconds: Double,
    val waveformData: List<Float>,
)

data class ChatAttachment(
    val type: String,
    val title: String = "",
    val text: String = "",
    val titleLink: String = "",
    val thumbUrl: String = "",
    val imageUrl: String = "",
    val fileUrl: String = "",
    val fileSize: Long = 0L,
    val mimeType: String = "",
    val sharedWine: SharedWineCardData? = null,
    val sharedEvent: SharedEventCardData? = null,
    val voiceNote: VoiceNoteData? = null,
) {
    val isPhotoOrGif: Boolean
        get() = sharedWine == null &&
            sharedEvent == null &&
            voiceNote == null &&
            (type == "image" || type == "giphy" || (imageUrl.isNotEmpty() && title.isEmpty() && type != "file"))

    val isGif: Boolean
        get() {
            val src = imageUrl.ifEmpty { thumbUrl }
            return type == "giphy" ||
                src.contains("tenor", ignoreCase = true) ||
                src.endsWith(".gif", ignoreCase = true)
        }
}

// ─── Native Stream Poll Models ───────────────────────────────────────────────

data class ChatPollOption(
    val id: String,
    val text: String,
)

data class ChatPollVote(
    val id: String,
    val optionId: String,
    val answerText: String,
    val userId: String,
    val userName: String = "",
    val createdAt: String = "",
)

data class ChatPollData(
    val id: String,
    val name: String,
    val description: String = "",
    val options: List<ChatPollOption> = emptyList(),
    val voteCountsByOption: Map<String, Int> = emptyMap(),
    val voteCount: Int = 0,
    val ownVotes: List<ChatPollVote> = emptyList(),
    val latestAnswers: List<ChatPollVote> = emptyList(),
    val answersCount: Int = 0,
    val enforceUniqueVote: Boolean = false,
    val maxVotesAllowed: Int? = null,
    val votingVisibility: String = "public",
    val allowAnswers: Boolean = false,
    val allowUserSuggestedOptions: Boolean = false,
    val isClosed: Boolean = false,
    val createdById: String = "",
) {
    /** Authoritative own option votes (excluding comment answers). */
    val ownOptionVotes: List<ChatPollVote>
        get() = ownVotes.filter { it.optionId.isNotEmpty() }

    val isAnonymous: Boolean
        get() = votingVisibility.equals("anonymous", ignoreCase = true)

    fun ownVoteForOption(optionId: String): ChatPollVote? =
        ownOptionVotes.firstOrNull { it.optionId == optionId }

    fun hasReachedMaxVotes(): Boolean {
        if (enforceUniqueVote) return false // unique vote swaps smoothly
        val max = maxVotesAllowed ?: return false
        return max > 0 && ownOptionVotes.size >= max
    }
}

// ─── Channel Metadata, Media, Search & Audio State Models ────────────────────

data class ChannelReadState(
    val userId: String,
    val userName: String,
    val userImage: String,
    val lastReadIso: String,
)

data class LightboxPhotoItem(
    val url: String,
    val thumbUrl: String = "",
    val senderName: String = "",
    val createdAt: String = "",
    val isGif: Boolean = false,
    val userId: String = "",
)

data class MessageSearchResult(
    val messageId: String,
    val channelId: String,
    val channelName: String,
    val parentId: String,
    val text: String,
    val userId: String,
    val userName: String,
    val userImage: String,
    val createdAt: String,
)

data class VoiceAudioPlaybackState(
    val activeKey: String? = null,
    val isPlaying: Boolean = false,
    val isLoading: Boolean = false,
    val currentTimeSeconds: Double = 0.0,
    val durationSeconds: Double = 0.0,
    val playbackRate: Float = 1.0f,
    val error: String? = null,
)

data class VoiceRecordingCapability(
    val supported: Boolean = false,
    val mimeType: String = "",
    val extension: String = "m4a",
    val isIosCompatible: Boolean = true,
)

// ─── Resilient Cross-Platform Parsers ────────────────────────────────────────

private fun JsonObject.tolerantString(key: String): String =
    (this[key] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()

private fun JsonObject.tolerantLong(key: String): Long {
    val prim = this[key] as? JsonPrimitive ?: return 0L
    val parsed = prim.longOrNull
        ?: prim.doubleOrNull?.takeIf { it.isFinite() }?.toLong()
        ?: prim.contentOrNull?.trim()?.toLongOrNull()
        ?: 0L
    return if (parsed < 0L) 0L else parsed
}

private fun JsonObject.tolerantRating(key: String): Double? {
    val prim = this[key] as? JsonPrimitive ?: return null
    val parsed = prim.doubleOrNull
        ?: prim.contentOrNull?.trim()?.toDoubleOrNull()
        ?: return null
    return if (parsed.isFinite() && parsed in 0.0..5.0) parsed else null
}

/**
 * Parses Stream attachment JSON array with full cross-platform support for
 * `wdw_wine`, `wdw_event`, `voiceRecording`, `image`, `giphy`, `file`, and OG link previews.
 */
fun parseChatAttachments(jsonString: String): List<ChatAttachment> {
    if (jsonString.isBlank() || jsonString == "[]") return emptyList()
    val objects = runCatching {
        JsonInstanceProvider.json.decodeFromString<List<JsonObject>>(jsonString)
    }.getOrElse { return emptyList() }

    return objects.mapNotNull { obj ->
        val type = obj.tolerantString("type")
        when (type) {
            "wdw_wine" -> {
                val rawName = obj.tolerantString("name")
                    .ifEmpty { obj.tolerantString("title") }
                    .ifEmpty { obj.tolerantString("fallback").removePrefix("\uD83C\uDF77").trim() }
                val name = clampChatText(rawName, 160)
                if (name.isEmpty()) return@mapNotNull null
                ChatAttachment(
                    type = type,
                    title = name,
                    sharedWine = SharedWineCardData(
                        wineId = obj.tolerantLong("wine_id"),
                        name = name,
                        year = clampChatText(obj.tolerantString("year"), 32),
                        wineType = clampChatText(obj.tolerantString("wine_type"), 80),
                        region = clampChatText(obj.tolerantString("region"), 120),
                        imageUrl = sanitizeChatHttpsUrl(obj.tolerantString("image_url")),
                        rating = obj.tolerantRating("rating"),
                    ),
                )
            }

            "wdw_event" -> {
                val rawName = obj.tolerantString("name")
                    .ifEmpty { obj.tolerantString("title") }
                    .ifEmpty { obj.tolerantString("fallback").removePrefix("\uD83D\uDCC5").trim() }
                val name = clampChatText(rawName, 160)
                if (name.isEmpty()) return@mapNotNull null
                ChatAttachment(
                    type = type,
                    title = name,
                    sharedEvent = SharedEventCardData(
                        eventId = obj.tolerantLong("event_id"),
                        name = name,
                        date = clampChatText(obj.tolerantString("date"), 64),
                        time = clampChatText(obj.tolerantString("time"), 64),
                        location = clampChatText(obj.tolerantString("location"), 160),
                        imageUrl = sanitizeChatHttpsUrl(obj.tolerantString("image_url")),
                    ),
                )
            }

            "voiceRecording" -> {
                val assetUrl = sanitizeChatHttpsUrl(obj.tolerantString("asset_url"))
                if (assetUrl.isEmpty()) return@mapNotNull null
                val duration = (obj["duration"] as? JsonPrimitive)?.doubleOrNull
                    ?.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
                val rawWave = (obj["waveform_data"] as? JsonArray)?.mapNotNull { el ->
                    (el as? JsonPrimitive)?.doubleOrNull?.toFloat()?.takeIf { it.isFinite() }
                }.orEmpty()
                ChatAttachment(
                    type = type,
                    title = clampChatText(obj.tolerantString("title"), 120),
                    mimeType = clampChatText(obj.tolerantString("mime_type"), 80),
                    voiceNote = VoiceNoteData(
                        assetUrl = assetUrl,
                        mimeType = clampChatText(obj.tolerantString("mime_type"), 80),
                        title = clampChatText(obj.tolerantString("title"), 120),
                        durationSeconds = duration,
                        waveformData = resampleWaveformTo20Bars(rawWave),
                    ),
                )
            }

            else -> {
                val title = clampChatText(obj.tolerantString("title"), 240)
                val text = clampChatText(obj.tolerantString("text"), 400)
                val titleLink = sanitizeChatHttpsUrl(
                    obj.tolerantString("title_link").ifEmpty { obj.tolerantString("og_scrape_url") }
                )
                val thumbUrl = sanitizeChatHttpsUrl(obj.tolerantString("thumb_url"))
                val imageUrl = sanitizeChatHttpsUrl(obj.tolerantString("image_url"))
                val assetUrl = sanitizeChatHttpsUrl(obj.tolerantString("asset_url"))
                val fileSize = obj.tolerantLong("file_size")
                val mimeType = clampChatText(obj.tolerantString("mime_type"), 100)

                if (type.isNotEmpty() || title.isNotEmpty() || imageUrl.isNotEmpty() || assetUrl.isNotEmpty()) {
                    ChatAttachment(
                        type = type,
                        title = title,
                        text = text,
                        titleLink = titleLink,
                        thumbUrl = thumbUrl,
                        imageUrl = imageUrl.ifEmpty { if (type != "file") assetUrl else "" },
                        fileUrl = if (type == "file") assetUrl else "",
                        fileSize = fileSize,
                        mimeType = mimeType,
                    )
                } else {
                    null
                }
            }
        }
    }
}

fun parseChatPollJson(jsonString: String): ChatPollData? {
    if (jsonString.isBlank() || jsonString == "null" || jsonString == "{}") return null
    val obj = runCatching {
        JsonInstanceProvider.json.parseToJsonElement(jsonString).jsonObject
    }.getOrNull() ?: return null

    val id = obj.tolerantString("id")
    val name = clampChatText(obj.tolerantString("name"), 240)
    if (id.isEmpty() || name.isEmpty()) return null

    val options = (obj["options"] as? JsonArray)?.mapNotNull { el ->
        val o = el as? JsonObject ?: return@mapNotNull null
        val oid = o.tolerantString("id")
        val otext = clampChatText(o.tolerantString("text"), 160)
        if (oid.isNotEmpty() && otext.isNotEmpty()) ChatPollOption(oid, otext) else null
    }.orEmpty()

    val counts = LinkedHashMap<String, Int>()
    (obj["vote_counts_by_option"] as? JsonObject)?.forEach { (k, v) ->
        val c = (v as? JsonPrimitive)?.intOrNull ?: 0
        if (c >= 0) counts[k] = c
    }

    fun parseVoteList(key: String): List<ChatPollVote> =
        (obj[key] as? JsonArray)?.mapNotNull { el ->
            val v = el as? JsonObject ?: return@mapNotNull null
            ChatPollVote(
                id = v.tolerantString("id"),
                optionId = v.tolerantString("option_id"),
                answerText = clampChatText(v.tolerantString("answer_text"), 240),
                userId = v.tolerantString("user_id"),
                userName = clampChatText(v.tolerantString("user_name"), 80),
                createdAt = v.tolerantString("created_at"),
            )
        }.orEmpty()

    return ChatPollData(
        id = id,
        name = name,
        description = clampChatText(obj.tolerantString("description"), 240),
        options = options,
        voteCountsByOption = counts,
        voteCount = (obj["vote_count"] as? JsonPrimitive)?.intOrNull ?: counts.values.sum(),
        ownVotes = parseVoteList("own_votes"),
        latestAnswers = parseVoteList("latest_answers"),
        answersCount = (obj["answers_count"] as? JsonPrimitive)?.intOrNull ?: 0,
        enforceUniqueVote = (obj["enforce_unique_vote"] as? JsonPrimitive)?.booleanOrNull ?: false,
        maxVotesAllowed = (obj["max_votes_allowed"] as? JsonPrimitive)?.intOrNull?.takeIf { it > 0 },
        votingVisibility = obj.tolerantString("voting_visibility").ifEmpty { "public" },
        allowAnswers = (obj["allow_answers"] as? JsonPrimitive)?.booleanOrNull ?: false,
        allowUserSuggestedOptions = (obj["allow_user_suggested_options"] as? JsonPrimitive)?.booleanOrNull ?: false,
        isClosed = (obj["is_closed"] as? JsonPrimitive)?.booleanOrNull ?: false,
        createdById = obj.tolerantString("created_by_id"),
    )
}

fun parseCapabilitiesJson(jsonString: String): Set<String> {
    if (jsonString.isBlank() || jsonString == "[]") return emptySet()
    val arr = runCatching {
        JsonInstanceProvider.json.parseToJsonElement(jsonString).jsonArray
    }.getOrNull() ?: return emptySet()
    return arr.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.takeIf { s -> s.isNotBlank() } }.toSet()
}

fun parseReadStatesJson(jsonString: String): List<ChannelReadState> {
    if (jsonString.isBlank() || jsonString == "[]") return emptyList()
    val arr = runCatching {
        JsonInstanceProvider.json.parseToJsonElement(jsonString).jsonArray
    }.getOrNull() ?: return emptyList()
    return arr.mapNotNull { el ->
        val o = el as? JsonObject ?: return@mapNotNull null
        val uid = o.tolerantString("userId")
        val lastRead = o.tolerantString("lastRead")
        if (uid.isEmpty() || lastRead.isEmpty()) return@mapNotNull null
        ChannelReadState(
            userId = uid,
            userName = clampChatText(o.tolerantString("userName"), 80),
            userImage = sanitizeChatHttpsUrl(o.tolerantString("userImage")),
            lastReadIso = lastRead,
        )
    }
}

fun parseOwnReactionsJson(jsonString: String): Set<String> {
    if (jsonString.isBlank() || jsonString == "[]") return emptySet()
    val arr = runCatching {
        JsonInstanceProvider.json.parseToJsonElement(jsonString).jsonArray
    }.getOrNull() ?: return emptySet()
    return arr.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.takeIf { s -> s.isNotBlank() } }.toSet()
}
