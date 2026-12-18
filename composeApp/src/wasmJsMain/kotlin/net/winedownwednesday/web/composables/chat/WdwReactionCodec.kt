package net.winedownwednesday.web.composables.chat

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import net.winedownwednesday.web.data.network.JsonInstanceProvider

data class ReactionDef(
    val type: String,
    val emoji: String,
    val isQuickBar: Boolean = false,
)

data class ReactionSummary(
    val type: String,
    val count: Int,
    val own: Boolean,
)

/**
 * Cross-platform canonical reaction codec matching Android (`afdc372`) & iOS (`f048f49`).
 *
 * - 17 locked canonical send keys (6 quick bar + 11 extended, zero duplicate glyphs).
 * - 28 WDW/Web/legacy decode-only aliases + 158+ Stream Android standard shortcodes packed
 *   compactly to minimize Kotlin/Wasm Brotli footprint.
 * - True Unicode scalar `emoji_<hex>` encoding (`<= 30` chars) with `\uFE0F` strip fallback
 *   and case-insensitive `_`/`-` decoding (rejecting invalid / surrogate codepoints).
 * - Alias-aware own-reaction toggle so toggling `🍷` removes legacy `"wine_glass"`.
 */
object WdwReactionCodec {

    const val MAX_REACTION_KEY_LENGTH: Int = 30
    const val CHEERS_KEY: String = "cheers"
    const val CHEERS_EMOJI: String = "\uD83E\uDD42" // 🥂

    /** 17 locked canonical send keys (order preserved for quick bar + extended bar). */
    val canonicalReactions: List<ReactionDef> = listOf(
        ReactionDef("like", "\uD83D\uDC4D", isQuickBar = true),          // 👍
        ReactionDef("love", "\u2764\uFE0F", isQuickBar = true),          // ❤️
        ReactionDef("haha", "\uD83D\uDE02", isQuickBar = true),          // 😂
        ReactionDef("fire", "\uD83D\uDD25", isQuickBar = true),          // 🔥
        ReactionDef("tada", "\uD83C\uDF89", isQuickBar = true),          // 🎉
        ReactionDef("cheers", "\uD83E\uDD42", isQuickBar = true),        // 🥂
        ReactionDef("wine", "\uD83C\uDF77"),                             // 🍷
        ReactionDef("wow", "\uD83D\uDE2E"),                              // 😮
        ReactionDef("sad", "\uD83D\uDE22"),                              // 😢
        ReactionDef("thumbs_down", "\uD83D\uDC4E"),                      // 👎
        ReactionDef("clap", "\uD83D\uDC4F"),                             // 👏
        ReactionDef("hundred", "\uD83D\uDCAF"),                          // 💯
        ReactionDef("eyes", "\uD83D\uDC40"),                             // 👀
        ReactionDef("mindblown", "\uD83E\uDD2F"),                        // 🤯
        ReactionDef("champagne", "\uD83C\uDF7E"),                        // 🍾
        ReactionDef("sparkles", "\u2728"),                               // ✨
        ReactionDef("pray", "\uD83D\uDE4F"),                             // 🙏
    )

    val quickBarReactions: List<ReactionDef> = canonicalReactions.filter { it.isQuickBar }

    /**
     * Compact `key=emoji` table: 28 WDW/legacy aliases + 158+ Stream Android standard
     * shortcodes. Stored as one packed string literal so Wasm bytecode stays minimal (~1 KB Br).
     */
    private const val PACKED_SHORTCODES: String =
        // 28 WDW / Web / Legacy decode-only aliases
        "wine_glass=🍷|cry=😢|exploding_head=🤯|dislike=👎|thumbsdown=👎|-1=👎|" +
        "thumbs_up=👍|thumbsup=👍|+1=👍|heart=❤️|red_heart=❤️|laugh=😂|lol=😂|joy=😂|" +
        "party=🎉|wut=😮|open_mouth=😮|clinking_glasses=🥂|bottle_with_popping_cork=🍾|" +
        "angry=😡|rage=😡|rocket=🚀|star=⭐|check=✅|white_check_mark=✅|thinking=🤔|" +
        "100=💯|skull=💀|raised_hands=🙌|ok_hand=👌|sob=😭|heart_eyes=😍|sunglasses=😎|wave=👋|" +
        // 158+ Stream Android standard emoji shortcodes
        "grinning=😀|smiley=😃|smile=😄|grin=😁|laughing=😆|satisfied=😆|sweat_smile=😅|" +
        "rofl=🤣|slightly_smiling_face=🙂|upside_down_face=🙃|melting_face=🫠|wink=😉|" +
        "blush=😊|innocent=😇|smiling_face_with_three_hearts=🥰|star_struck=🤩|" +
        "kissing_heart=😘|kissing=😗|kissing_closed_eyes=😚|kissing_smiling_eyes=😙|" +
        "smiling_face_with_tear=🥲|yum=😋|stuck_out_tongue=😛|stuck_out_tongue_winking_eye=😜|" +
        "zany_face=🤪|stuck_out_tongue_closed_eyes=😝|money_mouth_face=🤑|hugs=🤗|" +
        "hugging_face=🤗|hand_over_mouth=🤭|shushing_face=🤫|thinking_face=🤔|saluting_face=🫡|" +
        "zipper_mouth_face=🤐|raised_eyebrow=🤨|neutral_face=😐|expressionless=😑|" +
        "no_mouth=😶|smirk=😏|unamused=😒|roll_eyes=🙄|rolling_eyes=🙄|grimacing=😬|" +
        "lying_face=🤥|relieved=😌|pensive=😔|sleepy=😪|drooling_face=🤤|sleeping=😴|" +
        "mask=😷|face_with_thermometer=🤒|face_with_head_bandage=🤕|nauseated_face=🤢|" +
        "vomiting_face=🤮|sneezing_face=🤧|hot_face=🥵|cold_face=🥶|woozy_face=🥴|" +
        "dizzy_face=😵|cowboy_hat_face=🤠|partying_face=🥳|disguised_face=🥸|nerd_face=🤓|" +
        "monocle_face=🧐|confused=😕|worried=😟|slightly_frowning_face=🙁|frowning_face=☹️|" +
        "hushed=😯|astonished=😲|flushed=😳|pleading_face=🥺|holding_back_tears=🥹|" +
        "frowning=😦|anguished=😧|fearful=😨|cold_sweat=😰|disappointed_relieved=😥|" +
        "scream=😱|confounded=😖|persevere=😣|disappointed=😞|sweat=😓|weary=😩|" +
        "tired_face=😫|yawning_face=🥱|triumph=😤|cursing_face=🤬|smiling_imp=😈|imp=👿|" +
        "poop=💩|hankey=💩|clown_face=🤡|ghost=👻|alien=👽|robot=🤖|kiss=💋|" +
        "raised_back_of_hand=🤚|hand=✋|raised_hand=✋|vulcan_salute=🖖|pinched_fingers=🤌|" +
        "pinching_hand=🤏|v=✌️|victory=✌️|crossed_fingers=🤞|love_you_gesture=🤟|metal=🤘|" +
        "call_me_hand=🤙|point_left=👈|point_right=👉|point_up_2=👆|point_down=👇|point_up=☝️|" +
        "fist_raised=✊|fist=✊|fist_oncoming=👊|facepunch=👊|punch=👊|fist_left=🤛|" +
        "fist_right=🤜|open_hands=👐|palms_up_together=🤲|handshake=🤝|writing_hand=✍️|" +
        "nail_care=💅|muscle=💪|brain=🧠|orange_heart=🧡|yellow_heart=💛|green_heart=💚|" +
        "blue_heart=💙|purple_heart=💜|black_heart=🖤|white_heart=🤍|brown_heart=🤎|" +
        "broken_heart=💔|two_hearts=💕|revolving_hearts=💞|heartbeat=💓|heartpulse=💗|" +
        "sparkling_heart=💖|cupid=💘|gift_heart=💝|heart_on_fire=❤️‍🔥|pink_heart=🩷|" +
        "star2=🌟|dizzy=💫|boom=💥|collision=💥|confetti_ball=🎊|balloon=🎈|gift=🎁|" +
        "trophy=🏆|1st_place_medal=🥇|medal_sports=🏅|crown=👑|gem=💎|ring=💍|" +
        "cocktail=🍸|tropical_drink=🍹|beer=🍺|beers=🍻|tumbler_glass=🥃|grapes=🍇|" +
        "cheese=🧀|pizza=🍕|hamburger=🍔|cake=🎂|birthday=🎂|coffee=☕|tea=🍵|" +
        "airplane=✈️|sun=☀️|sunny=☀️|rainbow=🌈|zap=⚡|snowflake=❄️|rose=🌹|bouquet=💐|" +
        "cherry_blossom=🌸|four_leaf_clover=🍀|musical_note=🎵|notes=🎶|headphones=🎧|" +
        "microphone=🎤|camera=📷|heavy_check_mark=✔️|x=❌|cross_mark=❌|warning=⚠️|" +
        "question=❓|exclamation=❗|bulb=💡|pushpin=📌|calendar=📅|clock=🕐|hourglass=⌛|" +
        "bell=🔔|mega=📣|loudspeaker=📢|speech_balloon=💬|thought_balloon=💭|" +
        "woman_dancing=💃|dancer=💃|man_dancing=🕺|shrug=🤷|facepalm=🤦"

    private val canonicalByType: Map<String, String> by lazy {
        canonicalReactions.associate { it.type to it.emoji }
    }

    private val canonicalTypeByStrippedEmoji: Map<String, String> by lazy {
        canonicalReactions.associate { stripVariationSelector(it.emoji) to it.type }
    }

    private val decodeAliasMap: Map<String, String> by lazy {
        val map = HashMap<String, String>(220)
        PACKED_SHORTCODES.split('|').forEach { entry ->
            val eq = entry.indexOf('=')
            if (eq > 0 && eq < entry.lastIndex) {
                val key = entry.substring(0, eq)
                val value = entry.substring(eq + 1)
                map[key] = value
            }
        }
        map
    }

    /** Strips `\uFE0F` variation selectors so `❤` and `❤️` normalize identically. */
    fun stripVariationSelector(input: String): String = input.replace("\uFE0F", "")

    /**
     * Extracts true Unicode scalar codepoints from a UTF-16 Kotlin string,
     * properly combining high/low surrogate pairs.
     */
    fun toCodePoints(text: String): List<Int> {
        val out = ArrayList<Int>(text.length)
        var i = 0
        while (i < text.length) {
            val hi = text[i]
            if (hi.isHighSurrogate() && i + 1 < text.length && text[i + 1].isLowSurrogate()) {
                val lo = text[i + 1]
                val cp = 0x10000 + ((hi.code - 0xD800) shl 10) + (lo.code - 0xDC00)
                out.add(cp)
                i += 2
            } else {
                out.add(hi.code)
                i += 1
            }
        }
        return out
    }

    private fun isDisallowedCodePoint(cp: Int): Boolean =
        cp < 0x20 ||
            cp in 0x7F..0x9F ||
            cp in 0xD800..0xDFFF ||
            cp in 0x202A..0x202E ||
            cp in 0x2066..0x2069 ||
            cp > 0x10FFFF

    /** Appends a validated Unicode scalar codepoint to a StringBuilder (surrogate & BiDi safe). */
    private fun appendCodePoint(sb: StringBuilder, cp: Int): Boolean {
        if (isDisallowedCodePoint(cp)) return false
        if (cp <= 0xFFFF) {
            sb.append(cp.toChar())
        } else {
            val offset = cp - 0x10000
            sb.append((0xD800 + (offset ushr 10)).toChar())
            sb.append((0xDC00 + (offset and 0x3FF)).toChar())
        }
        return true
    }

    /**
     * Idempotently resolves either a raw Unicode emoji OR an existing reaction type key
     * (canonical key, legacy alias, or `emoji_<hex>`) to its wire-safe Stream `reaction.type`:
     * 1. Already a canonical key (case-insensitive) -> canonical lowercase key.
     * 2. Legacy/Stream shortcode alias -> resolves its glyph to canonical key or `emoji_<hex>`.
     * 3. Existing `emoji_<hex>` -> decodes & re-canonicalizes (e.g. `emoji_1f377` -> `"wine"`).
     * 4. Raw Unicode emoji -> matches 17 canonical keys (ignoring `\uFE0F`) or encodes as
     *    lowercase `emoji_<hex1>_<hex2>...` (`<= 30` chars, rejecting pure-ASCII text).
     */
    fun resolveCanonicalSendKey(emojiOrType: String): String? {
        val trimmed = emojiOrType.trim()
        if (trimmed.isEmpty()) return null
        val lower = trimmed.lowercase()

        // 1. Already a canonical send key (e.g. "cheers", "like", "wine")
        if (canonicalByType.containsKey(lower)) return lower

        // 2. Known legacy/Stream alias (e.g. "wine_glass" -> "wine", "rocket" -> "emoji_1f680")
        decodeAliasMap[lower]?.let { aliasGlyph ->
            val strippedAlias = stripVariationSelector(aliasGlyph)
            canonicalTypeByStrippedEmoji[strippedAlias]?.let { return it }
            return encodeCustomEmoji(aliasGlyph)
        }

        // 3. Existing emoji_<hex> key -> decode and re-canonicalize (prevents double-encoding!)
        decodeCustomEmoji(trimmed)?.let { decodedGlyph ->
            val strippedDecoded = stripVariationSelector(decodedGlyph)
            canonicalTypeByStrippedEmoji[strippedDecoded]?.let { return it }
            return encodeCustomEmoji(decodedGlyph)
        }

        // 4. Raw Unicode emoji glyph
        val stripped = stripVariationSelector(trimmed)
        canonicalTypeByStrippedEmoji[stripped]?.let { return it }
        return encodeCustomEmoji(trimmed)
    }

    /**
     * Encodes an arbitrary Unicode emoji into `emoji_<hex1>_<hex2>...` (`<= 30` chars).
     * Rejects pure-ASCII strings (which are non-emoji identifiers) and control/BiDi chars.
     */
    fun encodeCustomEmoji(emoji: String): String? {
        val cps = toCodePoints(emoji.trim()).filterNot(::isDisallowedCodePoint)
        if (cps.isEmpty() || cps.all { it < 0x80 }) return null

        fun buildKey(points: List<Int>): String =
            "emoji_" + points.joinToString("_") { it.toString(16).lowercase() }

        val full = buildKey(cps)
        if (full.length <= MAX_REACTION_KEY_LENGTH) return full

        val noFe0f = cps.filter { it != 0xFE0F }
        if (noFe0f.isNotEmpty() && noFe0f.any { it >= 0x80 }) {
            val strippedKey = buildKey(noFe0f)
            if (strippedKey.length <= MAX_REACTION_KEY_LENGTH) return strippedKey
        }

        // Longest valid scalar prefix <= 30 chars, stripping any trailing 200d ZWJ
        val source = if (noFe0f.isNotEmpty()) noFe0f else cps
        val acc = ArrayList<Int>(source.size)
        for (cp in source) {
            acc.add(cp)
            if (buildKey(acc).length > MAX_REACTION_KEY_LENGTH) {
                acc.removeAt(acc.lastIndex)
                break
            }
        }
        while (acc.isNotEmpty() && acc.last() == 0x200D) {
            acc.removeAt(acc.lastIndex)
        }
        if (acc.isEmpty() || acc.all { it < 0x80 }) return null
        val candidate = buildKey(acc)
        return candidate.takeIf { it.length <= MAX_REACTION_KEY_LENGTH }
    }

    /**
     * Decodes `emoji_<hex>` (case-insensitive prefix, accepts `_` or `-` separators).
     * Strictly validates unsigned hex tokens (1..6 hex digits), rejects control/BiDi/surrogate
     * codepoints, and rejects pure-ASCII strings.
     */
    fun decodeCustomEmoji(type: String): String? {
        val lower = type.trim().lowercase()
        val separator = when {
            lower.startsWith("emoji_") -> '_'
            lower.startsWith("emoji-") -> '-'
            else -> return null
        }
        val body = lower.substring(6)
        if (body.isEmpty()) return null
        val parts = body.split(separator)
        if (parts.isEmpty() || parts.any { it.isEmpty() }) return null

        val sb = StringBuilder()
        var hasNonAscii = false
        for (hex in parts) {
            if (hex.length !in 1..6 || !hex.all { it in '0'..'9' || it in 'a'..'f' }) {
                return null
            }
            val cp = hex.toIntOrNull(16) ?: return null
            if (!appendCodePoint(sb, cp)) return null
            if (cp >= 0x80) hasNonAscii = true
        }
        return if (hasNonAscii) sb.toString().takeIf { it.isNotEmpty() } else null
    }

    /**
     * Resolves a known reaction type to its emoji glyph, or returns `null` for completely
     * unknown keys (so unknown keys never collide with canonical `"sparkles"` / `✨`).
     */
    fun resolveKnownDisplayEmoji(reactionType: String): String? {
        val raw = reactionType.trim()
        if (raw.isEmpty()) return null
        val lower = raw.lowercase()
        canonicalByType[lower]?.let { return it }
        decodeAliasMap[lower]?.let { return it }
        decodeCustomEmoji(raw)?.let { return it }
        // If someone sent a raw emoji directly as a key, preserve it
        val cps = toCodePoints(raw)
        val firstCp = cps.firstOrNull() ?: 0
        if (firstCp >= 0x2000 && cps.none(::isDisallowedCodePoint)) return raw
        return null
    }

    /**
     * Resolves any incoming Stream `reaction.type` to its display emoji glyph.
     * Falls back to `✨` only for visual display of unknown non-emoji tokens.
     */
    fun resolveDisplayEmoji(reactionType: String): String =
        resolveKnownDisplayEmoji(reactionType) ?: "\u2728"

    /**
     * Alias-aware own-reaction matcher: when toggling `targetType` (e.g. `"wine"`),
     * checks if `ownReactionTypes` already contains `targetType` OR any alias resolving
     * to the same normalized known emoji glyph (e.g. legacy `"wine_glass"`).
     * Unknown keys match only by exact case-insensitive key (never colliding with `"sparkles"`).
     */
    fun matchingOwnReactionType(
        targetType: String,
        ownReactionTypes: Collection<String>,
    ): String? {
        if (ownReactionTypes.isEmpty()) return null
        if (targetType in ownReactionTypes) return targetType
        ownReactionTypes.firstOrNull { it.equals(targetType, ignoreCase = true) }?.let { return it }
        val targetKnown = resolveKnownDisplayEmoji(targetType) ?: return null
        val targetGlyph = stripVariationSelector(targetKnown)
        return ownReactionTypes.firstOrNull { existing ->
            val existingKnown = resolveKnownDisplayEmoji(existing) ?: return@firstOrNull false
            stripVariationSelector(existingKnown) == targetGlyph
        }
    }

    /**
     * Parses `JsChatMessage.reactions` JSON (`{ "<type>": { "count": 2, "own": true } }`)
     * safely via kotlinx.serialization (supports hyphens, `+1`, `-1`, `emoji_...`).
     */
    fun parseReactionsJson(json: String): List<ReactionSummary> {
        if (json.isBlank() || json == "{}") return emptyList()
        val obj = runCatching {
            JsonInstanceProvider.json.parseToJsonElement(json).jsonObject
        }.getOrNull() ?: return emptyList()

        val result = ArrayList<ReactionSummary>(obj.size)
        for ((type, element) in obj) {
            val entry = element as? JsonObject ?: continue
            val count = entry["count"]?.jsonPrimitive?.intOrNull ?: 0
            val own = entry["own"]?.jsonPrimitive?.booleanOrNull ?: false
            if (count > 0) {
                result.add(ReactionSummary(type = type, count = count, own = own))
            }
        }
        return result
    }

    /**
     * Groups alias reaction keys that resolve to the same known glyph for clean display
     * while keeping unknown keys distinct (never merging unknown keys into `"sparkles"`).
     */
    fun mergeDisplayReactions(summaries: List<ReactionSummary>): List<ReactionSummary> {
        if (summaries.size <= 1) return summaries
        val byGlyph = LinkedHashMap<String, ReactionSummary>(summaries.size)
        for (item in summaries) {
            val knownGlyph = resolveKnownDisplayEmoji(item.type)
            val groupKey = if (knownGlyph != null) {
                "g:${stripVariationSelector(knownGlyph)}"
            } else {
                "raw:${item.type.trim().lowercase()}"
            }
            val existing = byGlyph[groupKey]
            if (existing == null) {
                byGlyph[groupKey] = item
            } else {
                val chosenType = when {
                    existing.own -> existing.type
                    item.own -> item.type
                    canonicalByType.containsKey(existing.type.lowercase()) -> existing.type
                    canonicalByType.containsKey(item.type.lowercase()) -> item.type
                    else -> existing.type
                }
                byGlyph[groupKey] = ReactionSummary(
                    type = chosenType,
                    count = existing.count + item.count,
                    own = existing.own || item.own,
                )
            }
        }
        return byGlyph.values.toList()
    }
}
