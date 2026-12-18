package net.winedownwednesday.web.composables

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import kotlinx.coroutines.launch
import net.winedownwednesday.web.ui.icons.WdwIcons

@JsFun(
    """() => {
    try {
        let el = document.activeElement;
        while (el && el.shadowRoot && el.shadowRoot.activeElement) {
            el = el.shadowRoot.activeElement;
        }
        if (!el) return false;
        const tag = (el.tagName || '').toUpperCase();
        if (tag === 'INPUT' || tag === 'TEXTAREA' || tag === 'SELECT') return true;
        return Boolean(el.isContentEditable);
    } catch (_) {
        return false;
    }
}"""
)
internal external fun jsIsDomTextInputFocused(): Boolean

/**
 * Installs the single capture-phase DOM `keydown` listener for `/` (focus search)
 * and `?` (shortcuts help) on `window` BEFORE `ComposeViewport` registers its own
 * window listeners, ensuring `e.stopImmediatePropagation()` + `e.preventDefault()`
 * intercept `/` before Compose's text input pipeline ever sees the keystroke.
 */
@JsFun(
    """() => {
    if (window.__wdwGlobalShortcutsInstalled) return;
    window.__wdwGlobalShortcutsInstalled = true;
    let suppressSlashUntil = 0;
    const isEditable = () => {
        try {
            let el = document.activeElement;
            while (el && el.shadowRoot && el.shadowRoot.activeElement) {
                el = el.shadowRoot.activeElement;
            }
            if (!el) return false;
            const tag = (el.tagName || '').toUpperCase();
            if (tag === 'INPUT' || tag === 'TEXTAREA' || tag === 'SELECT') return true;
            return Boolean(el.isContentEditable);
        } catch (_) {
            return false;
        }
    };
    window.addEventListener('beforeinput', (e) => {
        if (Date.now() < suppressSlashUntil && e.data === '/') {
            e.preventDefault();
            e.stopImmediatePropagation();
        }
    }, true);
    window.addEventListener('keypress', (e) => {
        if (Date.now() < suppressSlashUntil && e.key === '/') {
            e.preventDefault();
            e.stopImmediatePropagation();
        }
    }, true);
    window.addEventListener('keydown', (e) => {
        if (e.isComposing || e.keyCode === 229 || e.repeat) return;
        const chatCb = window.__wdwChatShortcutCallbacks;
        if (chatCb && (!chatCb.isAllowed || chatCb.isAllowed())) {
            const lowerKey = typeof e.key === 'string' ? e.key.toLowerCase() : '';
            if ((e.metaKey || e.ctrlKey) && !e.shiftKey && !e.altKey) {
                if (lowerKey === 'k' && chatCb.onQuickSwitcher) {
                    e.preventDefault();
                    e.stopImmediatePropagation();
                    e.stopPropagation();
                    try { chatCb.onQuickSwitcher(); } catch (_) {}
                    return;
                }
                if (lowerKey === 'n' && chatCb.onNewDm) {
                    e.preventDefault();
                    e.stopImmediatePropagation();
                    e.stopPropagation();
                    try { chatCb.onNewDm(); } catch (_) {}
                    return;
                }
                if (lowerKey === 'f' && chatCb.onSearch) {
                    e.preventDefault();
                    e.stopImmediatePropagation();
                    e.stopPropagation();
                    try { chatCb.onSearch(); } catch (_) {}
                    return;
                }
            } else if (e.altKey && e.shiftKey && !e.ctrlKey && !e.metaKey) {
                // Alt+Shift+N avoids hijacking macOS Option+N tilde dead-key (ñ in Albariño/Viña)
                if ((e.code === 'KeyN' || lowerKey === 'n') && chatCb.onNewDm) {
                    e.preventDefault();
                    e.stopImmediatePropagation();
                    e.stopPropagation();
                    try { chatCb.onNewDm(); } catch (_) {}
                    return;
                }
            }
        }
        const cb = window.__wdwShortcutCallbacks;
        if (!cb) return;
        if (e.ctrlKey || e.metaKey || e.altKey) return;
        if (isEditable()) return;
        if (e.key === '/' && !e.shiftKey) {
            if (cb.hasSearch && cb.hasSearch()) {
                e.preventDefault();
                e.stopImmediatePropagation();
                e.stopPropagation();
                suppressSlashUntil = Date.now() + 150;
                let fired = false;
                const triggerFocus = () => {
                    if (fired) return;
                    fired = true;
                    window.removeEventListener('keyup', onKeyUp, true);
                    try { if (cb.onSlash) cb.onSlash(); } catch (_) {}
                };
                const onKeyUp = (upEvent) => {
                    if (upEvent.key === '/') {
                        setTimeout(triggerFocus, 0);
                    }
                };
                window.addEventListener('keyup', onKeyUp, true);
                setTimeout(triggerFocus, 60);
            }
        } else if (e.key === '?') {
            if (cb.onQuestion) {
                e.preventDefault();
                e.stopImmediatePropagation();
                e.stopPropagation();
                cb.onQuestion();
            }
        }
    }, true);
}"""
)
internal external fun jsInstallGlobalShortcutCaptureListener()

@JsFun(
    """(hasSearch, onSlash, onQuestion) => {
    const token = { hasSearch, onSlash, onQuestion };
    window.__wdwShortcutCallbacks = token;
    return {
        dispose: () => {
            if (window.__wdwShortcutCallbacks === token) {
                window.__wdwShortcutCallbacks = null;
            }
        }
    };
}"""
)
internal external fun jsAttachGlobalSlashAndHelpKeys(
    hasSearch: () -> Boolean,
    onSlash: () -> Unit,
    onQuestion: () -> Unit,
): JsAny?

@JsFun("(h) => { try { if (h && h.dispose) h.dispose(); } catch (_) {} }")
internal external fun jsDisposeGlobalShortcutHandle(handle: JsAny?)

@JsFun(
    """(isAllowed, onQuickSwitcher, onNewDm, onSearch) => {
    const token = { isAllowed, onQuickSwitcher, onNewDm, onSearch };
    window.__wdwChatShortcutCallbacks = token;
    return {
        dispose: () => {
            if (window.__wdwChatShortcutCallbacks === token) {
                window.__wdwChatShortcutCallbacks = null;
            }
        }
    };
}"""
)
internal external fun jsAttachChatShortcuts(
    isAllowed: () -> Boolean,
    onQuickSwitcher: () -> Unit,
    onNewDm: () -> Unit,
    onSearch: () -> Unit,
): JsAny?

@Composable
fun RegisterChatKeyboardShortcuts(
    enabled: Boolean,
    onQuickSwitcher: () -> Unit,
    onNewDm: () -> Unit,
    onSearch: () -> Unit,
) {
    val latestSwitcher by rememberUpdatedState(onQuickSwitcher)
    val latestNewDm by rememberUpdatedState(onNewDm)
    val latestSearch by rememberUpdatedState(onSearch)
    val tabScrollBlocker = LocalTabScrollBlocker.current
    val latestIsAllowed by rememberUpdatedState({
        enabled && tabScrollBlocker?.isModalBlocked != true
    })

    DisposableEffect(enabled) {
        if (!enabled) {
            onDispose {}
        } else {
            val handle = jsAttachChatShortcuts(
                isAllowed = { latestIsAllowed() },
                onQuickSwitcher = { latestSwitcher() },
                onNewDm = { latestNewDm() },
                onSearch = { latestSearch() },
            )
            onDispose { jsDisposeGlobalShortcutHandle(handle) }
        }
    }
}

/**
 * Coordinates app-wide keyboard ergonomics:
 * - LIFO Escape dismissal for open overlays (drawers, detail panes, lightboxes)
 *   so `Escape` closes the topmost overlay instead of triggering browser Back.
 * - `/` shortcut to focus the active page's SearchBar when not typing.
 * - `?` shortcut to open the Keyboard Shortcuts cheat sheet.
 */
class KeyboardShortcutController {
    private data class EscapeEntry(
        val id: Int,
        val priority: Int,
        val onDismiss: () -> Unit,
    )

    private var nextId = 1
    private val escapeStack = mutableListOf<EscapeEntry>()
    private val searchFocusStack = mutableListOf<Pair<Int, () -> Unit>>()
    var onToggleShortcutsDialog: (() -> Unit)? = null

    fun registerEscapeHandler(priority: Int = 0, onDismiss: () -> Unit): () -> Unit {
        val id = nextId++
        escapeStack.add(EscapeEntry(id = id, priority = priority, onDismiss = onDismiss))
        return {
            escapeStack.removeAll { it.id == id }
        }
    }

    fun dispatchEscape(): Boolean {
        val top = escapeStack.maxWithOrNull(
            compareBy<EscapeEntry> { it.priority }.thenBy { it.id }
        ) ?: return false
        top.onDismiss()
        return true
    }

    fun registerSearchFocus(onFocus: () -> Unit): () -> Unit {
        val id = nextId++
        searchFocusStack.add(id to onFocus)
        return {
            searchFocusStack.removeAll { it.first == id }
        }
    }

    fun hasSearchFocusHandler(): Boolean = searchFocusStack.isNotEmpty()

    fun dispatchFocusSearch(): Boolean {
        val action = searchFocusStack.lastOrNull()?.second ?: return false
        action()
        return true
    }
}

val LocalKeyboardShortcuts = staticCompositionLocalOf<KeyboardShortcutController?> { null }

/**
 * Registers an overlay dismissal handler for both Compose Web's
 * [NavigationBackHandler] (platform Escape / Back dispatch) and the LIFO
 * [LocalKeyboardShortcuts] Escape registry. Ensures pressing `Escape` closes
 * only the active overlay instead of triggering `window.history.back()`.
 */
@Composable
fun WdwOverlayEscapeHandler(
    enabled: Boolean,
    priority: Int = 0,
    onDismiss: () -> Unit,
) {
    val latestOnDismiss by rememberUpdatedState(onDismiss)
    val controller = LocalKeyboardShortcuts.current

    NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = enabled,
        onBackCompleted = { latestOnDismiss() },
    )

    DisposableEffect(controller, enabled, priority) {
        if (!enabled || controller == null) {
            onDispose {}
        } else {
            val unregister = controller.registerEscapeHandler(priority = priority) {
                latestOnDismiss()
            }
            onDispose { unregister() }
        }
    }
}

/**
 * Registers the current screen's SearchBar focus callback so pressing `/`
 * (when no text input is active) moves keyboard focus directly into search.
 */
@Composable
fun RegisterSearchShortcut(
    enabled: Boolean = true,
    onFocusSearch: () -> Unit,
) {
    val latestFocus by rememberUpdatedState(onFocusSearch)
    val controller = LocalKeyboardShortcuts.current

    DisposableEffect(controller, enabled) {
        if (!enabled || controller == null) {
            onDispose {}
        } else {
            val unregister = controller.registerSearchFocus { latestFocus() }
            onDispose { unregister() }
        }
    }
}

/**
 * Custom [IndicationNodeFactory] combining standard Material 3 pointer ripple
 * with a crisp branded 2 dp keyboard-only focus ring (`WdwOrange` in Dark Mode,
 * `WdwBurgundyLight` in Light Mode).
 *
 * - Draws **only** when `LocalInputModeManager.current.inputMode == InputMode.Keyboard`,
 *   so mouse clicks never show sticky focus boxes.
 * - Zero cold-boot Skia shader overhead (draws nothing when unfocused).
 */
@Composable
fun rememberWdwFocusRingIndication(isDark: Boolean): IndicationNodeFactory {
    val ringColor = if (isDark) WdwOrange else WdwBurgundyLight
    val baseRipple = ripple()
    return remember(ringColor, baseRipple) {
        WdwFocusRingIndication(
            ringColor = ringColor,
            delegateFactory = baseRipple,
        )
    }
}

private data class WdwFocusRingIndication(
    val ringColor: Color,
    val delegateFactory: IndicationNodeFactory,
) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode =
        WdwFocusRingNode(
            interactionSource = interactionSource,
            ringColor = ringColor,
            delegateFactory = delegateFactory,
        )
}

private class WdwFocusRingNode(
    private val interactionSource: InteractionSource,
    private val ringColor: Color,
    delegateFactory: IndicationNodeFactory,
) : DelegatingNode(), DrawModifierNode, CompositionLocalConsumerModifierNode {

    private var isFocused = false

    init {
        delegate(delegateFactory.create(interactionSource))
    }

    override fun onAttach() {
        coroutineScope.launch {
            var focusCount = 0
            interactionSource.interactions.collect { interaction ->
                when (interaction) {
                    is FocusInteraction.Focus -> focusCount++
                    is FocusInteraction.Unfocus -> focusCount = (focusCount - 1).coerceAtLeast(0)
                }
                val nowFocused = focusCount > 0
                if (nowFocused != isFocused) {
                    isFocused = nowFocused
                    invalidateDraw()
                }
            }
        }
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        if (!isFocused) return
        val inputMode = currentValueOf(LocalInputModeManager).inputMode
        if (inputMode != InputMode.Keyboard) return

        val strokePx = 2.dp.toPx()
        val inset = strokePx / 2f
        val cornerPx = 8.dp.toPx().coerceAtMost(minOf(size.width, size.height) / 2f)
        drawRoundRect(
            color = ringColor,
            topLeft = Offset(inset, inset),
            size = Size(
                width = (size.width - strokePx).coerceAtLeast(1f),
                height = (size.height - strokePx).coerceAtLeast(1f),
            ),
            cornerRadius = CornerRadius(cornerPx, cornerPx),
            style = Stroke(width = strokePx),
        )
    }
}

/**
 * Visually hidden "Skip to main content" pill that reveals smoothly on first
 * keyboard `Tab` focus and jumps focus straight past the top navbar.
 */
@Composable
fun SkipToMainContentButton(
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var isFocused by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .zIndex(100f)
            .then(
                if (isFocused) {
                    Modifier.padding(start = 12.dp, top = 8.dp)
                } else {
                    Modifier.size(1.dp).alpha(0f)
                }
            )
            .onFocusChanged { isFocused = it.hasFocus }
            .semantics {
                contentDescription = "Skip to main content"
            }
            .clickable(
                role = Role.Button,
                onClickLabel = "Skip to main content",
                onClick = onSkip,
            ),
    ) {
        if (isFocused) {
            Surface(
                shape = RoundedCornerShape(50),
                color = WdwOrangeButton,
                shadowElevation = 6.dp,
                border = BorderStroke(2.dp, Color.White),
            ) {
                Text(
                    text = "Skip to main content ↵",
                    color = Color.White,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                )
            }
        }
    }
}

/**
 * Compact, editorial Keyboard Shortcuts cheat-sheet dialog triggered by `?`
 * (when not typing in a text input) or via the Footer shortcut trigger.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KeyboardShortcutsDialog(
    onDismiss: () -> Unit,
) {
    val isDark = LocalIsDarkTheme.current
    val accent = wdwAccentColor(isDark)

    WdwModalDialog(
        onDismissRequest = onDismiss,
        maxWidth = 460.dp,
        showCrest = true,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = WdwIcons.Keyboard,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        text = "Keyboard Shortcuts",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.semantics { heading() },
                    )
                }
                WdwModalCloseButton(
                    onClick = onDismiss,
                    contentDescription = "Close keyboard shortcuts",
                )
            }

            Spacer(Modifier.height(14.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            Spacer(Modifier.height(16.dp))

            val shortcuts = listOf(
                "Tab / Shift+Tab" to "Move focus between links, cards & controls",
                "Enter / Space" to "Activate focused button, link, or card",
                "Esc" to "Close open modal, drawer, detail pane, or clear search",
                "/" to "Focus search bar on Members, Cellar, or Podcasts",
                "← / →" to "Step through photo galleries, lightboxes & tabs",
                "Swipe / Shift+Scroll" to "Switch main tabs (or scroll over nav bar)",
                "⌘K / Ctrl+K" to "Bubbly Chat: Quick channel switcher",
                "⌘N / Alt+Shift+N" to "Bubbly Chat: Start a new direct message",
                "⌘F / Ctrl+F" to "Bubbly Chat: Search in active conversation",
                "↑ (empty composer)" to "Bubbly Chat: Quick-edit your last message",
                "?" to "Toggle this keyboard shortcuts guide",
            )

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                shortcuts.forEach { (keys, desc) ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = desc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp),
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Text(
                                text = keys,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            Text(
                text = "Tip: Press Tab from the top of any page to reveal \"Skip to main content\".",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
            )
        }
    }
}
