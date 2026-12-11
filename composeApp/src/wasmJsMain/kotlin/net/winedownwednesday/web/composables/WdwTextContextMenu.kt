package net.winedownwednesday.web.composables

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ComposeFoundationFlags
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.MutatorMutex
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.contextmenu.builder.TextContextMenuBuilderScope
import androidx.compose.foundation.text.contextmenu.builder.item
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuComponent
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuKeys
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuSeparator
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuSession
import androidx.compose.foundation.text.contextmenu.provider.LocalTextContextMenuDropdownProvider
import androidx.compose.foundation.text.contextmenu.provider.LocalTextContextMenuToolbarProvider
import androidx.compose.foundation.text.contextmenu.provider.TextContextMenuDataProvider
import androidx.compose.foundation.text.contextmenu.provider.TextContextMenuProvider
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.channels.Channel
import net.winedownwednesday.web.ui.icons.WdwIcons
import kotlin.math.roundToInt

@JsFun(
    """() => {
    try {
        const hasCoarse = typeof window.matchMedia === 'function'
            && window.matchMedia('(pointer: coarse)').matches;
        const hasFine = typeof window.matchMedia === 'function'
            && window.matchMedia('(any-pointer: fine)').matches;
        return Boolean(hasCoarse && !hasFine);
    } catch (_) {
        return false;
    }
}"""
)
internal external fun jsIsCoarseTouchOnlyDevice(): Boolean

@JsFun(
    """() => {
    try {
        const p = (navigator.userAgentData && navigator.userAgentData.platform)
            || navigator.platform
            || navigator.userAgent
            || '';
        return /mac|iphone|ipad|ipod/i.test(p);
    } catch (_) {
        return false;
    }
}"""
)
private external fun jsIsApplePlatform(): Boolean

/**
 * Triggers a standard text editing/selection command (`cut`, `copy`, `paste`,
 * `selectAll`) on the currently focused Compose Web canvas / backing input
 * element via standard keyboard/clipboard events. Runs after the non-focusable
 * context menu popup closes so selection & focus remain completely intact.
 */
@JsFun(
    """(cmd, isMac) => {
    try {
        const getDeepActive = () => {
            let el = document.activeElement;
            while (el && el.shadowRoot && el.shadowRoot.activeElement) {
                el = el.shadowRoot.activeElement;
            }
            return el || document.querySelector('canvas') || window;
        };
        const dispatchKey = (key, code, keyCode) => {
            const target = getDeepActive();
            const ev = new KeyboardEvent('keydown', {
                key: key,
                code: code,
                keyCode: keyCode,
                which: keyCode,
                metaKey: Boolean(isMac),
                ctrlKey: !isMac,
                bubbles: true,
                cancelable: true,
                composed: true,
            });
            target.dispatchEvent(ev);
        };
        const execAfterFrame = () => {
            if (cmd === 'copy') {
                dispatchKey('c', 'KeyC', 67);
            } else if (cmd === 'cut') {
                dispatchKey('x', 'KeyX', 88);
            } else if (cmd === 'selectAll') {
                dispatchKey('a', 'KeyA', 65);
            } else if (cmd === 'paste') {
                if (navigator.clipboard && typeof navigator.clipboard.readText === 'function') {
                    navigator.clipboard.readText().then((text) => {
                        if (typeof text !== 'string' || text.length === 0) {
                            dispatchKey('v', 'KeyV', 86);
                            return;
                        }
                        const target = getDeepActive();
                        try {
                            const dt = new DataTransfer();
                            dt.setData('text/plain', text);
                            const pasteEv = new ClipboardEvent('paste', {
                                clipboardData: dt,
                                bubbles: true,
                                cancelable: true,
                                composed: true,
                            });
                            target.dispatchEvent(pasteEv);
                        } catch (_) {
                            dispatchKey('v', 'KeyV', 86);
                        }
                    }).catch(() => {
                        dispatchKey('v', 'KeyV', 86);
                    });
                } else {
                    dispatchKey('v', 'KeyV', 86);
                }
            }
        };
        // Run synchronously inside the click gesture so browser transient user
        // activation is preserved for navigator.clipboard.writeText / readText.
        // Because the context menu popup is non-focusable, the underlying text
        // field / selection retains focus and selection immediately.
        execAfterFrame();
    } catch (_) {}
}"""
)
private external fun jsTriggerStandardTextCommand(cmd: String, isMac: Boolean)

/**
 * Registers a temporary keyboard listener while the non-focusable context menu
 * popup is open so `ArrowUp` / `ArrowDown` / `Enter` / `Escape` work smoothly
 * without ever stealing focus from the user's text selection or input field.
 */
@JsFun(
    """(onUp, onDown, onActivate, onEscape) => {
    const handler = (e) => {
        if (e.key === 'Escape') {
            e.preventDefault();
            e.stopImmediatePropagation();
            onEscape();
        } else if (e.key === 'ArrowDown') {
            e.preventDefault();
            e.stopImmediatePropagation();
            onDown();
        } else if (e.key === 'ArrowUp') {
            e.preventDefault();
            e.stopImmediatePropagation();
            onUp();
        } else if (e.key === 'Enter') {
            if (onActivate()) {
                e.preventDefault();
                e.stopImmediatePropagation();
            }
        }
    };
    window.addEventListener('keydown', handler, true);
    return { dispose: () => window.removeEventListener('keydown', handler, true) };
}"""
)
private external fun jsAttachContextMenuKeys(
    onUp: () -> Unit,
    onDown: () -> Unit,
    onActivate: () -> Boolean,
    onEscape: () -> Unit,
): JsAny?

@JsFun("(h) => { try { if (h && h.dispose) h.dispose(); } catch (_) {} }")
private external fun jsDisposeContextMenuKeys(handle: JsAny?)

internal const val VINO_IMPROVE_KEY = "wdw_vino_improve"
internal const val VINO_WINE_FLAIR_KEY = "wdw_vino_wine_flair"

/**
 * Rich metadata key attached via public `TextContextMenuBuilderScope.item(key = ...)`
 * for bespoke WDW right-click actions (such as Vino AI rewrite tools in chat).
 * Using a public key object avoids internal CMP `TextContextMenuComponent` APIs
 * while giving [WdwContextMenuCard] typed access to icons, badges, and callbacks.
 */
class WdwContextMenuActionKey(
    val id: String,
    val label: String,
    val icon: ImageVector? = null,
    val badge: String? = null,
    val isAccent: Boolean = false,
    val enabled: Boolean = true,
    val onClick: TextContextMenuSession.() -> Unit,
) {
    override fun equals(other: Any?): Boolean =
        this === other || (other is WdwContextMenuActionKey && id == other.id)

    override fun hashCode(): Int = id.hashCode()
}

/**
 * Convenience builder extension for appending a branded WDW action inside
 * `Modifier.appendTextContextMenuComponents { ... }`.
 */
@OptIn(ExperimentalFoundationApi::class)
fun TextContextMenuBuilderScope.wdwAction(
    key: String,
    label: String,
    icon: ImageVector? = null,
    badge: String? = null,
    isAccent: Boolean = false,
    enabled: Boolean = true,
    onClick: TextContextMenuSession.() -> Unit,
) {
    val actionKey = WdwContextMenuActionKey(
        id = key,
        label = label,
        icon = icon,
        badge = badge,
        isAccent = isAccent,
        enabled = enabled,
        onClick = onClick,
    )
    item(
        key = actionKey,
        label = label,
        enabled = enabled,
        onClick = onClick,
    )
}

private class WdwSessionHost : TextContextMenuProvider {
    private val mutatorMutex = MutatorMutex()
    var activeSession: ActiveMenuSession? by mutableStateOf(null)
        private set

    override suspend fun showTextContextMenu(dataProvider: TextContextMenuDataProvider) {
        val session = ActiveMenuSession(dataProvider)
        mutatorMutex.mutate {
            try {
                activeSession = session
                session.awaitClose()
            } finally {
                if (activeSession === session) {
                    activeSession = null
                }
            }
        }
    }

    class ActiveMenuSession(
        val dataProvider: TextContextMenuDataProvider,
    ) : TextContextMenuSession {
        private val channel = Channel<Unit>(capacity = Channel.CONFLATED)

        override fun close() {
            channel.trySend(Unit)
        }

        suspend fun awaitClose() {
            channel.receive()
        }
    }
}

private class AnchorCoordinatesRef(var value: LayoutCoordinates? = null)

/**
 * Provides WDW-branded right-click and text-selection context menus across the
 * entire application using Compose Multiplatform 1.13's public
 * [LocalTextContextMenuDropdownProvider] and [LocalTextContextMenuToolbarProvider].
 * Zero cold-boot cost — uses a non-invalidating ref for layout coordinates and
 * only composes popup nodes when the user opens a context menu on fine-pointer
 * (desktop/laptop) devices.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WdwTextContextMenuProvider(
    content: @Composable () -> Unit,
) {
    remember {
        ComposeFoundationFlags.isNewContextMenuEnabled = !jsIsCoarseTouchOnlyDevice()
        true
    }
    val dropdownHost = remember { WdwSessionHost() }
    val toolbarHost = remember { WdwSessionHost() }
    val anchorCoordinatesRef = remember { AnchorCoordinatesRef() }

    Box(
        modifier = Modifier.onGloballyPositioned { anchorCoordinatesRef.value = it },
        propagateMinConstraints = true,
    ) {
        CompositionLocalProvider(
            LocalTextContextMenuDropdownProvider provides dropdownHost,
            LocalTextContextMenuToolbarProvider provides toolbarHost,
        ) {
            content()
        }

        val activeDropdown = dropdownHost.activeSession
        val activeToolbar = toolbarHost.activeSession
        if (activeDropdown != null) {
            val coords = anchorCoordinatesRef.value
            if (coords != null && coords.isAttached) {
                WdwContextMenuPopup(
                    session = activeDropdown,
                    dataProvider = activeDropdown.dataProvider,
                    anchorLayoutCoordinates = { anchorCoordinatesRef.value ?: coords },
                    isToolbar = false,
                )
            }
        } else if (activeToolbar != null) {
            val coords = anchorCoordinatesRef.value
            if (coords != null && coords.isAttached) {
                WdwContextMenuPopup(
                    session = activeToolbar,
                    dataProvider = activeToolbar.dataProvider,
                    anchorLayoutCoordinates = { anchorCoordinatesRef.value ?: coords },
                    isToolbar = true,
                )
            }
        }
    }
}

@Composable
private fun WdwContextMenuPopup(
    session: TextContextMenuSession,
    dataProvider: TextContextMenuDataProvider,
    anchorLayoutCoordinates: () -> LayoutCoordinates,
    isToolbar: Boolean,
) {
    val components = dataProvider.data().components
    val entries = remember(components) { resolveMenuEntries(components) }
    if (entries.none { it is MenuEntry.Action }) return

    val positionProvider = remember(dataProvider, anchorLayoutCoordinates, isToolbar) {
        WdwContextMenuPositionProvider(
            dataProvider = dataProvider,
            anchorLayoutCoordinates = anchorLayoutCoordinates,
            preferAboveSelection = isToolbar,
        )
    }

    Popup(
        popupPositionProvider = positionProvider,
        onDismissRequest = { session.close() },
        // Keep focusable = false so the underlying TextField / SelectionContainer
        // retains its exact text selection and focus when standard Copy/Cut/Paste
        // or Select All commands fire.
        properties = PopupProperties(
            focusable = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
        ),
    ) {
        WdwContextMenuCard(
            entries = entries,
            session = session,
        )
    }
}

internal sealed interface MenuEntry {
    data object Separator : MenuEntry
    data class Action(
        val key: Any,
        val label: String,
        val icon: ImageVector?,
        val shortcutMac: String? = null,
        val shortcutOther: String? = null,
        val badge: String? = null,
        val isAccent: Boolean = false,
        val enabled: Boolean = true,
        val onInvoke: (TextContextMenuSession, Boolean) -> Unit,
    ) : MenuEntry
}

internal fun resolveMenuEntries(components: List<TextContextMenuComponent>): List<MenuEntry> {
    val result = mutableListOf<MenuEntry>()
    for (component in components) {
        when (component) {
            is TextContextMenuSeparator -> {
                if (result.isNotEmpty() && result.last() !is MenuEntry.Separator) {
                    result.add(MenuEntry.Separator)
                }
            }
            else -> {
                val actionKey = component.key as? WdwContextMenuActionKey
                if (actionKey != null) {
                    result.add(
                        MenuEntry.Action(
                            key = actionKey,
                            label = actionKey.label,
                            icon = actionKey.icon,
                            badge = actionKey.badge,
                            isAccent = actionKey.isAccent,
                            enabled = actionKey.enabled,
                            onInvoke = { session, _ -> with(actionKey) { session.onClick() } },
                        )
                    )
                } else {
                    val standard = standardEntryForKey(component.key)
                    if (standard != null) {
                        result.add(standard)
                    }
                }
            }
        }
    }
    while (result.lastOrNull() is MenuEntry.Separator) {
        result.removeAt(result.lastIndex)
    }
    return result
}

private fun standardEntryForKey(key: Any): MenuEntry.Action? = when (key) {
    TextContextMenuKeys.CutKey -> MenuEntry.Action(
        key = key,
        label = "Cut",
        icon = WdwIcons.ContentCut,
        shortcutMac = "⌘X",
        shortcutOther = "Ctrl+X",
        onInvoke = { session, isMac ->
            session.close()
            jsTriggerStandardTextCommand("cut", isMac)
        },
    )
    TextContextMenuKeys.CopyKey -> MenuEntry.Action(
        key = key,
        label = "Copy",
        icon = WdwIcons.ContentCopy,
        shortcutMac = "⌘C",
        shortcutOther = "Ctrl+C",
        onInvoke = { session, isMac ->
            session.close()
            jsTriggerStandardTextCommand("copy", isMac)
        },
    )
    TextContextMenuKeys.PasteKey -> MenuEntry.Action(
        key = key,
        label = "Paste",
        icon = WdwIcons.ContentPaste,
        shortcutMac = "⌘V",
        shortcutOther = "Ctrl+V",
        onInvoke = { session, isMac ->
            session.close()
            jsTriggerStandardTextCommand("paste", isMac)
        },
    )
    TextContextMenuKeys.SelectAllKey -> MenuEntry.Action(
        key = key,
        label = "Select all",
        icon = WdwIcons.SelectAll,
        shortcutMac = "⌘A",
        shortcutOther = "Ctrl+A",
        onInvoke = { session, isMac ->
            session.close()
            jsTriggerStandardTextCommand("selectAll", isMac)
        },
    )
    else -> null
}

/**
 * Branded WDW context menu surface with icons, OS-aware shortcut hints, Vino AI
 * accent badges, hover highlights, and full keyboard traversal (`↑`/`↓`/`Enter`/`Esc`).
 */
@Composable
internal fun WdwContextMenuCard(
    entries: List<MenuEntry>,
    session: TextContextMenuSession,
    modifier: Modifier = Modifier,
) {
    val isDark = LocalIsDarkTheme.current
    val isApple = remember { jsIsApplePlatform() }
    val accent = wdwAccentColor(isDark)
    val surfaceBg = if (isDark) Color(0xFF1A1617) else Color(0xFFFFFFFF)
    val borderColor = if (isDark) {
        WdwOrange.copy(alpha = 0.30f)
    } else {
        WdwBurgundyLight.copy(alpha = 0.22f)
    }

    val actionableItems = remember(entries) {
        entries.filterIsInstance<MenuEntry.Action>().filter { it.enabled }
    }
    var highlightedActionIndex by remember(entries) { mutableIntStateOf(-1) }

    DisposableEffect(entries, session, isApple) {
        val handle = jsAttachContextMenuKeys(
            onUp = {
                if (actionableItems.isNotEmpty()) {
                    highlightedActionIndex = if (highlightedActionIndex <= 0) {
                        actionableItems.lastIndex
                    } else {
                        highlightedActionIndex - 1
                    }
                }
            },
            onDown = {
                if (actionableItems.isNotEmpty()) {
                    highlightedActionIndex =
                        (highlightedActionIndex + 1).mod(actionableItems.size)
                }
            },
            onActivate = {
                val target = actionableItems.getOrNull(highlightedActionIndex)
                if (target != null) {
                    target.onInvoke(session, isApple)
                    true
                } else {
                    false
                }
            },
            onEscape = { session.close() },
        )
        onDispose { jsDisposeContextMenuKeys(handle) }
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = surfaceBg,
        shadowElevation = if (isDark) 14.dp else 10.dp,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .width(IntrinsicSize.Max)
            .widthIn(min = 216.dp, max = 300.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Signature burgundy-to-orange crest strip across top edge
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp)
                    .background(
                        Brush.horizontalGradient(
                            listOf(WdwBurgundy, WdwOrange)
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                entries.forEach { entry ->
                    when (entry) {
                        is MenuEntry.Separator -> {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(
                                    alpha = if (isDark) 0.7f else 0.9f
                                ),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                        is MenuEntry.Action -> {
                            val actionIdx = actionableItems.indexOf(entry)
                            val isKeyboardSelected =
                                actionIdx >= 0 && actionIdx == highlightedActionIndex
                            WdwContextMenuRow(
                                entry = entry,
                                isDark = isDark,
                                isApple = isApple,
                                accent = accent,
                                isKeyboardSelected = isKeyboardSelected,
                                onHoverActive = {
                                    if (actionIdx >= 0) {
                                        highlightedActionIndex = actionIdx
                                    }
                                },
                                onClick = { entry.onInvoke(session, isApple) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WdwContextMenuRow(
    entry: MenuEntry.Action,
    isDark: Boolean,
    isApple: Boolean,
    accent: Color,
    isKeyboardSelected: Boolean,
    onHoverActive: () -> Unit,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    LaunchedEffect(isHovered) {
        if (isHovered && entry.enabled) {
            onHoverActive()
        }
    }

    val isHighlighted = entry.enabled && (isHovered || isKeyboardSelected)

    val rowBg = when {
        isHighlighted && entry.isAccent -> WdwOrange.copy(alpha = if (isDark) 0.22f else 0.16f)
        isHighlighted -> WdwOrange.copy(alpha = if (isDark) 0.15f else 0.11f)
        entry.isAccent -> WdwOrange.copy(alpha = if (isDark) 0.08f else 0.06f)
        else -> Color.Transparent
    }

    val iconTint = when {
        !entry.enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
        entry.isAccent || isHighlighted -> accent
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val labelColor = when {
        !entry.enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
        entry.isAccent -> accent
        else -> MaterialTheme.colorScheme.onSurface
    }

    val shortcutHint = if (isApple) entry.shortcutMac else entry.shortcutOther

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(9.dp))
            .background(rowBg)
            .hoverable(interactionSource = interactionSource, enabled = entry.enabled)
            .clickable(
                enabled = entry.enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        if (entry.icon != null) {
            Icon(
                imageVector = entry.icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(17.dp),
            )
        } else {
            Spacer(modifier = Modifier.size(17.dp))
        }

        Text(
            text = entry.label,
            style = MaterialTheme.typography.bodyMedium,
            fontSize = 13.5.sp,
            fontWeight = if (entry.isAccent || isHighlighted) FontWeight.SemiBold else FontWeight.Medium,
            color = labelColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )

        if (entry.badge != null) {
            Surface(
                shape = RoundedCornerShape(50),
                color = accent.copy(alpha = if (isDark) 0.18f else 0.12f),
            ) {
                Text(
                    text = entry.badge,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = accent,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                )
            }
        } else if (shortcutHint != null) {
            Text(
                text = shortcutHint,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                    alpha = if (entry.enabled) 0.72f else 0.35f
                ),
            )
        }
    }
}

private class WdwContextMenuPositionProvider(
    private val dataProvider: TextContextMenuDataProvider,
    private val anchorLayoutCoordinates: () -> LayoutCoordinates,
    private val preferAboveSelection: Boolean,
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val margin = 8
        val coords = runCatching { anchorLayoutCoordinates() }.getOrNull()
        val rawOffset = if (coords != null && coords.isAttached) {
            runCatching {
                if (preferAboveSelection) {
                    val rect = dataProvider.contentBounds(coords)
                    IntOffset(
                        x = (anchorBounds.left + rect.left + (rect.width - popupContentSize.width) / 2f).roundToInt(),
                        y = (anchorBounds.top + rect.top - popupContentSize.height - 10).roundToInt(),
                    )
                } else {
                    val pos = dataProvider.position(coords)
                    IntOffset(
                        x = (anchorBounds.left + pos.x).roundToInt(),
                        y = (anchorBounds.top + pos.y + 4).roundToInt(),
                    )
                }
            }.getOrNull()
        } else {
            null
        }

        val desiredX = rawOffset?.x ?: anchorBounds.left
        val desiredY = rawOffset?.y ?: anchorBounds.top

        val maxX = (windowSize.width - popupContentSize.width - margin).coerceAtLeast(margin)
        val maxY = (windowSize.height - popupContentSize.height - margin).coerceAtLeast(margin)

        val x = if (desiredX + popupContentSize.width + margin > windowSize.width) {
            (desiredX - popupContentSize.width).coerceIn(margin, maxX)
        } else {
            desiredX.coerceIn(margin, maxX)
        }
        val y = if (desiredY < margin && preferAboveSelection) {
            val below = if (coords != null && coords.isAttached) {
                runCatching {
                    val rect = dataProvider.contentBounds(coords)
                    (anchorBounds.top + rect.bottom + 10).roundToInt()
                }.getOrDefault(desiredY)
            } else {
                desiredY
            }
            below.coerceIn(margin, maxY)
        } else if (desiredY + popupContentSize.height + margin > windowSize.height) {
            (desiredY - popupContentSize.height - 8).coerceIn(margin, maxY)
        } else {
            desiredY.coerceIn(margin, maxY)
        }
        return IntOffset(x, y)
    }
}
