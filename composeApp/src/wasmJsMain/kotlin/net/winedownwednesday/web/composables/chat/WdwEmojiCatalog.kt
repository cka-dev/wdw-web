package net.winedownwednesday.web.composables.chat

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import net.winedownwednesday.web.composables.wdwAccentColor
import net.winedownwednesday.web.composables.wdwHorizontalScrollRegion

@JsFun("(key) => { try { return window.localStorage.getItem(key) || ''; } catch (_) { return ''; } }")
private external fun jsLoadLocalString(key: String): String

@JsFun("(key, val) => { try { window.localStorage.setItem(key, val); } catch (_) {} }")
private external fun jsSaveLocalString(key: String, value: String)

@JsFun("(key) => { try { window.localStorage.removeItem(key); } catch (_) {} }")
private external fun jsRemoveLocalString(key: String)

data class WdwEmojiEntry(
    val emoji: String,
    val keywords: String,
)

data class WdwEmojiCategory(
    val id: String,
    val icon: String,
    val label: String,
    val entries: List<WdwEmojiEntry>,
)

/**
 * Pure-Kotlin searchable Wine & Cheers emoji catalog with persisted MRU recents
 * and grapheme-safe backspace deletion. Compact packed format keeps Wasm Brotli tiny.
 */
object WdwEmojiCatalog {

    private const val MAX_RECENTS = 24
    private val DEFAULT_RECENTS = listOf(
        "🍷", "🥂", "🍾", "🍇", "👍", "❤️", "😂", "🔥", "🎉", "👏", "✨", "🙏"
    )

    private fun unpack(packed: String): List<WdwEmojiEntry> =
        packed.split('|').mapNotNull { token ->
            val sep = token.indexOf(':')
            if (sep <= 0) null
            else WdwEmojiEntry(token.substring(0, sep), token.substring(sep + 1))
        }

    val staticCategories: List<WdwEmojiCategory> by lazy {
        listOf(
            WdwEmojiCategory(
                id = "wine",
                icon = "🍷",
                label = "Wine & Cheers",
                entries = unpack(
                    "🍷:wine red merlot cabernet pinot glass sip tasting|" +
                    "🥂:cheers toast clinking glasses champagne celebrate|" +
                    "🍾:champagne bottle bubbly cork pop celebration|" +
                    "🍇:grapes vineyard harvest cellar|" +
                    "🍸:cocktail martini drink bar|" +
                    "🍹:tropical drink cocktail summer|" +
                    "🥃:whiskey bourbon tumbler glass spirits|" +
                    "🍺:beer pint brew|" +
                    "🍻:beers cheers mugs|" +
                    "🧃:juice box sip|" +
                    "🫖:teapot tea pour|" +
                    "☕:coffee espresso cafe|" +
                    "🧊:ice cube chill|" +
                    "🌹:rose wine flower romance|" +
                    "✨:sparkles magic bubbly fizz|" +
                    "🎉:party tada confetti celebrate|" +
                    "🎊:confetti ball celebrate|" +
                    "🕯️:candle ambiance dinner|" +
                    "🎶:music jazz vibes|" +
                    "🎷:saxophone jazz lounge|" +
                    "👑:crown royal reserve|" +
                    "💎:gem luxury reserve|" +
                    "🏆:trophy winner award|" +
                    "🔥:fire hot lit great"
                ),
            ),
            WdwEmojiCategory(
                id = "smileys",
                icon = "😊",
                label = "Smileys",
                entries = unpack(
                    "😀:grinning smile happy|" +
                    "😃:smiley happy joy|" +
                    "😄:smile happy laugh|" +
                    "😁:grin beam|" +
                    "😆:laughing haha|" +
                    "😅:sweat smile nervous laugh|" +
                    "🤣:rofl laughing floor|" +
                    "😂:joy haha tears laugh|" +
                    "🙂:slightly smiling|" +
                    "😉:wink flirt|" +
                    "😊:blush warm smile|" +
                    "😇:innocent angel halo|" +
                    "🥰:love hearts smiling|" +
                    "😍:heart eyes love adore|" +
                    "🤩:star struck amazed wow|" +
                    "😘:kiss blow love|" +
                    "😋:yum delicious tasty|" +
                    "😜:wink tongue playful|" +
                    "🤪:zany silly goofy|" +
                    "🤗:hug warm welcome|" +
                    "🤭:giggle oops|" +
                    "🤫:shush secret quiet|" +
                    "🤔:thinking hmm wonder|" +
                    "🫡:salute respect|" +
                    "😏:smirk sly|" +
                    "🙄:eye roll whatever|" +
                    "😌:relieved calm peaceful|" +
                    "😴:sleepy tired zzz|" +
                    "🥳:party birthday celebrate|" +
                    "😎:cool sunglasses vibe|" +
                    "🤓:nerd geek smart|" +
                    "🧐:monocle inspect tasting|" +
                    "😮:wow surprised open mouth|" +
                    "😲:astonished shocked|" +
                    "😳:flushed blush|" +
                    "🥺:pleading puppy eyes|" +
                    "🥹:tears happy touched|" +
                    "😢:sad cry tear|" +
                    "😭:sob crying|" +
                    "🤯:mindblown exploding head|" +
                    "😤:triumph huff|" +
                    "😡:angry rage mad|" +
                    "💀:skull dead funny|" +
                    "🤖:robot bot vino ai"
                ),
            ),
            WdwEmojiCategory(
                id = "gestures",
                icon = "👍",
                label = "Gestures",
                entries = unpack(
                    "👍:thumbs up like yes good approve|" +
                    "👎:thumbs down dislike no|" +
                    "👏:clap applause bravo|" +
                    "🙌:raised hands praise yay|" +
                    "🤝:handshake deal welcome|" +
                    "🙏:pray please thank you|" +
                    "👋:wave hello hi bye|" +
                    "👌:ok perfect chef|" +
                    "🤌:pinched fingers chef kiss italian|" +
                    "✌️:peace victory|" +
                    "🤞:crossed fingers luck hope|" +
                    "🤟:love you hand|" +
                    "🤘:rock on metal|" +
                    "🤙:call me shaka|" +
                    "💪:muscle strong flex|" +
                    "👀:eyes look see watching|" +
                    "🧠:brain smart idea|" +
                    "💃:dance woman party|" +
                    "🕺:dance man party|" +
                    "🤷:shrug dunno|" +
                    "🤦:facepalm oops|" +
                    "🫶:heart hands love|" +
                    "🫵:pointing you|" +
                    "💯:hundred 100 perfect"
                ),
            ),
            WdwEmojiCategory(
                id = "hearts",
                icon = "❤️",
                label = "Hearts & Symbols",
                entries = unpack(
                    "❤️:red heart love|" +
                    "🧡:orange heart wdw|" +
                    "💛:yellow heart gold|" +
                    "💚:green heart|" +
                    "💙:blue heart|" +
                    "💜:purple heart vino|" +
                    "🖤:black heart|" +
                    "🤍:white heart|" +
                    "🤎:brown heart|" +
                    "🩷:pink heart rose|" +
                    "❤️‍🔥:heart on fire passion|" +
                    "💕:two hearts love|" +
                    "💖:sparkling heart|" +
                    "💘:cupid heart|" +
                    "💔:broken heart|" +
                    "⭐:star favorite|" +
                    "🌟:glowing star|" +
                    "💫:dizzy star|" +
                    "💥:boom bang|" +
                    "⚡:zap lightning fast|" +
                    "✅:check done yes|" +
                    "❌:cross no cancel|" +
                    "⚠️:warning alert|" +
                    "💡:idea bulb tip|" +
                    "📌:pin pinned|" +
                    "🔔:bell notify|" +
                    "📣:megaphone announce|" +
                    "💬:chat speech bubble"
                ),
            ),
            WdwEmojiCategory(
                id = "food",
                icon = "🍽️",
                label = "Food & Dining",
                entries = unpack(
                    "🧀:cheese charcuterie pairing|" +
                    "🥖:baguette bread french|" +
                    "🫒:olive charcuterie|" +
                    "🍓:strawberry berry fruit|" +
                    "🍒:cherry fruit notes|" +
                    "🍑:peach stone fruit|" +
                    "🍐:pear fruit white wine|" +
                    "🍏:green apple crisp|" +
                    "🍋:lemon citrus|" +
                    "🍫:chocolate dessert pairing|" +
                    "🍰:cake shortcake dessert|" +
                    "🎂:birthday cake celebrate|" +
                    "🥩:steak ribeye pairing|" +
                    "🍗:poultry chicken dinner|" +
                    "🍤:shrimp seafood|" +
                    "🦪:oyster raw bar champagne|" +
                    "🍣:sushi dining|" +
                    "🍝:pasta italian|" +
                    "🍕:pizza slice|" +
                    "🍔:burger|" +
                    "🥗:salad fresh|" +
                    "🍽️:dining plate dinner|" +
                    "🧁:cupcake sweet|" +
                    "🍯:honey sweet"
                ),
            ),
            WdwEmojiCategory(
                id = "events",
                icon = "✈️",
                label = "Events & Travel",
                entries = unpack(
                    "📅:calendar date event gathering|" +
                    "🎟️:ticket rsvp admission|" +
                    "📍:location pin venue atlanta|" +
                    "🕒:clock time schedule|" +
                    "🌆:cityscape atlanta sunset evening|" +
                    "🌃:night city stars|" +
                    "🌇:sunset dusk|" +
                    "☀️:sun sunny outdoor|" +
                    "🌈:rainbow|" +
                    "❄️:snowflake winter|" +
                    "🌸:cherry blossom spring|" +
                    "🍂:autumn fall leaf|" +
                    "✈️:airplane travel trip|" +
                    "🚗:car ride drive|" +
                    "🏨:hotel stay|" +
                    "🏖️:beach vacation|" +
                    "🏔️:mountain vineyard napa|" +
                    "🎤:microphone podcast voice|" +
                    "🎧:headphones podcast listen|" +
                    "📷:camera photo memories|" +
                    "🎁:gift present|" +
                    "🎈:balloon party|" +
                    "🚀:rocket launch|" +
                    "🌍:world global travel"
                ),
            ),
        )
    }

    val allEntries: List<WdwEmojiEntry> by lazy {
        staticCategories.flatMap { it.entries }.distinctBy { it.emoji }
    }

    private fun storageKey(userKey: String?): String =
        "wdw_chat_recent_emojis_${userKey?.trim().orEmpty().ifEmpty { "default" }}"

    fun loadRecents(userKey: String?): List<String> {
        val raw = jsLoadLocalString(storageKey(userKey))
        if (raw.isBlank()) return DEFAULT_RECENTS
        val parsed = raw.split('|')
            .map { it.trim() }
            .filter { it.isNotEmpty() && it.length <= 24 }
            .distinct()
        return if (parsed.isEmpty()) DEFAULT_RECENTS else parsed.take(MAX_RECENTS)
    }

    fun recordRecent(userKey: String?, emoji: String): List<String> {
        val clean = emoji.trim()
        if (clean.isEmpty() || clean.length > 24) return loadRecents(userKey)
        val next = (listOf(clean) + loadRecents(userKey).filterNot { it == clean }).take(MAX_RECENTS)
        jsSaveLocalString(storageKey(userKey), next.joinToString("|"))
        return next
    }

    fun clearRecents(userKey: String?) {
        jsRemoveLocalString(storageKey(userKey))
        if (!userKey.isNullOrBlank()) {
            jsRemoveLocalString(storageKey(null))
        }
    }

    fun search(query: String): List<WdwEmojiEntry> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        val terms = q.split(' ').filter { it.isNotEmpty() }
        return allEntries.filter { entry ->
            terms.all { t -> entry.keywords.contains(t) || entry.emoji == t }
        }
    }

    /**
     * Grapheme-safe backspace: deletes the complete emoji/grapheme cluster immediately
     * before `cursor` (handling surrogate pairs, `\uFE0F`, skin-tone modifiers, ZWJ chains,
     * and regional-indicator flag pairs).
     */
    fun deleteLastGrapheme(text: String, cursor: Int): Pair<String, Int> {
        val pos = cursor.coerceIn(0, text.length)
        if (pos == 0) return text to 0

        fun prevCodePointStart(endIdx: Int): Pair<Int, Int> {
            if (endIdx <= 0) return 0 to 0
            val lo = text[endIdx - 1]
            if (lo.isLowSurrogate() && endIdx >= 2 && text[endIdx - 2].isHighSurrogate()) {
                val hi = text[endIdx - 2]
                val cp = 0x10000 + ((hi.code - 0xD800) shl 10) + (lo.code - 0xDC00)
                return (endIdx - 2) to cp
            }
            return (endIdx - 1) to lo.code
        }

        fun isExtend(cp: Int): Boolean =
            cp == 0xFE0F || cp == 0xFE0E || cp == 0x20E3 ||
                cp in 0x1F3FB..0x1F3FF || // Fitzpatrick skin tones
                cp in 0x0300..0x036F || // combining diacritics
                cp in 0xE0020..0xE007F // tag chars

        fun isRegionalIndicator(cp: Int): Boolean = cp in 0x1F1E6..0x1F1FF

        var start = pos
        // Step back across trailing extenders (FE0F, skin tones, keycap)
        var (nextStart, cp) = prevCodePointStart(start)
        start = nextStart
        while (start > 0 && isExtend(cp)) {
            val prev = prevCodePointStart(start)
            start = prev.first
            cp = prev.second
        }
        // Handle ZWJ chains (e.g. 👨‍👩‍👧‍👦 or ❤️‍🔥)
        while (start > 0) {
            val peek = prevCodePointStart(start)
            if (peek.second == 0x200D) {
                start = peek.first
                if (start > 0) {
                    var beforeZwj = prevCodePointStart(start)
                    start = beforeZwj.first
                    while (start > 0 && isExtend(beforeZwj.second)) {
                        beforeZwj = prevCodePointStart(start)
                        start = beforeZwj.first
                    }
                }
            } else if (isRegionalIndicator(cp) && isRegionalIndicator(peek.second)) {
                // Count total consecutive regional indicators ending at `pos` to delete pairs cleanly
                var riCount = 1
                var scan = start
                while (scan > 0) {
                    val prev = prevCodePointStart(scan)
                    if (isRegionalIndicator(prev.second)) {
                        riCount += 1
                        scan = prev.first
                    } else {
                        break
                    }
                }
                if (riCount % 2 == 0) {
                    start = peek.first
                }
                break
            } else {
                break
            }
        }
        val nextText = text.substring(0, start) + text.substring(pos)
        return nextText to start
    }
}

/**
 * Curated searchable Wine & Cheers emoji picker shared by BOTH the message composer
 * and the message reaction `+` popover.
 */
@Composable
fun WdwEmojiPickerPanel(
    userKey: String?,
    onEmojiSelect: (String) -> Unit,
    onBackspace: (() -> Unit)? = null,
    maxHeightDp: Int = 280,
    modifier: Modifier = Modifier,
) {
    val searchState = rememberTextFieldState()
    val searchFocusRequester = remember { FocusRequester() }
    var recents by remember(userKey) { mutableStateOf(WdwEmojiCatalog.loadRecents(userKey)) }
    var selectedTabIndex by remember { mutableIntStateOf(0) } // 0 = Recent, 1..6 = static categories

    val searchQuery = searchState.text.toString()
    val searchMatches = remember(searchQuery) {
        if (searchQuery.isBlank()) emptyList() else WdwEmojiCatalog.search(searchQuery)
    }

    val allTabs = remember {
        listOf("🕒" to "Recent") + WdwEmojiCatalog.staticCategories.map { it.icon to it.label }
    }

    val displayedRows = remember(searchQuery, searchMatches, selectedTabIndex, recents) {
        val list: List<String> = when {
            searchQuery.isNotBlank() -> searchMatches.map { it.emoji }
            selectedTabIndex == 0 -> recents
            else -> WdwEmojiCatalog.staticCategories
                .getOrNull(selectedTabIndex - 1)
                ?.entries
                ?.map { it.emoji }
                .orEmpty()
        }
        list.chunked(8)
    }

    val headerLabel = when {
        searchQuery.isNotBlank() -> "Results (${searchMatches.size})"
        selectedTabIndex == 0 -> "Recent"
        else -> WdwEmojiCatalog.staticCategories.getOrNull(selectedTabIndex - 1)?.label.orEmpty()
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = maxHeightDp.dp)
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            // Search bar + optional grapheme-safe backspace button (composer mode)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            try {
                                searchFocusRequester.requestFocus()
                            } catch (_: Throwable) {
                            }
                        }
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.size(6.dp))
                    BasicTextField(
                        state = searchState,
                        lineLimits = TextFieldLineLimits.SingleLine,
                        textStyle = TextStyle(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 12.sp,
                        ),
                        cursorBrush = SolidColor(wdwAccentColor()),
                        decorator = { innerTextField ->
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                if (searchQuery.isEmpty()) {
                                    Text(
                                        text = "Search emoji (wine, cheers, party...)",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                    )
                                }
                                innerTextField()
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(searchFocusRequester)
                            .semantics { contentDescription = "Search emojis" },
                    )
                    if (searchQuery.isNotEmpty()) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .semantics {
                                    role = Role.Button
                                    contentDescription = "Clear emoji search"
                                }
                                .clickable { searchState.clearText() },
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                }

                if (onBackspace != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .semantics {
                                role = Role.Button
                                contentDescription = "Delete last emoji or character"
                            }
                            .clickable(onClick = onBackspace),
                    ) {
                        Text(
                            text = "\u232B",
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 15.sp,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
            }

            // Category pill strip
            if (searchQuery.isBlank()) {
                Spacer(Modifier.height(6.dp))
                val accent = wdwAccentColor()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .wdwHorizontalScrollRegion()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    allTabs.forEachIndexed { idx, (icon, label) ->
                        val active = idx == selectedTabIndex
                        Surface(
                            color = if (active) accent.copy(alpha = 0.18f) else Color.Transparent,
                            shape = RoundedCornerShape(8.dp),
                            border = if (active) BorderStroke(1.dp, accent.copy(alpha = 0.55f)) else null,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .semantics {
                                    role = Role.Button
                                    contentDescription = label
                                }
                                .clickable { selectedTabIndex = idx },
                        ) {
                            Text(
                                text = icon,
                                fontSize = 16.sp,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
            Text(
                text = headerLabel,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 2.dp, vertical = 2.dp),
            )

            if (displayedRows.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(90.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "No matching emojis",
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        fontSize = 12.sp,
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(max = 175.dp),
                ) {
                    itemsIndexed(
                        items = displayedRows,
                        key = { idx, _ -> "wdw_emoji_${selectedTabIndex}_${searchQuery}_$idx" },
                    ) { _, rowEmojis ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            rowEmojis.forEach { emoji ->
                                Surface(
                                    onClick = {
                                        recents = WdwEmojiCatalog.recordRecent(userKey, emoji)
                                        onEmojiSelect(emoji)
                                    },
                                    color = Color.Transparent,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.weight(1f).height(34.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(emoji, fontSize = 20.sp)
                                    }
                                }
                            }
                            repeat(8 - rowEmojis.size) {
                                Spacer(modifier = Modifier.weight(1f).height(34.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
