package net.winedownwednesday.web

import kotlinx.coroutines.await
import net.winedownwednesday.web.data.network.KtorClientInstance
import net.winedownwednesday.web.data.network.RemoteDataSource
import net.winedownwednesday.web.data.repositories.AppRepository
import kotlin.js.Promise

/**
 * Deterministic JS bridge + fetch test harness for WasmJs ViewModel and UI tests.
 * Intercepts `window.fetch`, `window.wdwFirebaseBridge`, `window.wdwStreamBridge`,
 * and `window.wdwAiBridge` so tests never touch live Firebase/Stream/Cloud Functions
 * and always restore globals cleanly on teardown.
 */
@JsFun(
    """() => {
    if (!window.__wdwTestOrigFetch) {
        window.__wdwTestOrigFetch = window.fetch ? window.fetch.bind(window) : null;
        window.__wdwTestOrigFirebase = window.wdwFirebaseBridge;
        window.__wdwTestOrigStream = window.wdwStreamBridge;
        window.__wdwTestOrigAi = window.wdwAiBridge;
    }

    const routes = Object.create(null);
    const state = {
        currentUser: null,
        hasPersistedSession: false,
        authObserver: null,
        fireNullOnObserve: false,
        fireUserOnObserve: false,
        signInDelayMs: 0,
        fetchCalls: [],
        streamDisconnectCount: 0,
        routes: routes,
    };
    window.__wdwTestState = state;

    window.wdwFirebaseBridge = {
        appCheckSettled: true,
        _lastAppCheckToken: 'test-appcheck-token',
        isAppCheckSettled: () => true,
        initFirebase: async () => true,
        waitUntilInitialized: async () => true,
        hasPersistedSession: async () => state.hasPersistedSession,
        getCurrentUser: () => state.currentUser,
        getIdToken: async () => state.currentUser ? 'test-id-token' : null,
        persistSession: () => {},
        clearAuthObserver: () => { state.authObserver = null; },
        observeAuthState: (cb) => {
            state.authObserver = cb;
            if (state.fireNullOnObserve) {
                Promise.resolve().then(() => {
                    if (state.authObserver) state.authObserver(null);
                });
            } else if (state.fireUserOnObserve && state.currentUser) {
                const persistedUser = state.currentUser;
                Promise.resolve().then(() => {
                    if (state.authObserver) state.authObserver(persistedUser);
                });
            }
            return () => { state.authObserver = null; };
        },
        signInWithCustomToken: async (token) => {
            if (state.signInDelayMs > 0) {
                await new Promise(r => setTimeout(r, state.signInDelayMs));
            }
            const email = state.pendingSignInEmail || 'tester@winedown.app';
            state.currentUser = { uid: 'uid_' + email.replace(/[^a-z0-9]/gi, '_'), email: email };
            return state.currentUser;
        },
        signOut: async () => {
            state.currentUser = null;
            return true;
        },
        sendEmailVerification: async () => true,
        requestNotificationPermission: async () => 'denied',
        getFcmToken: async () => null,
        setupForegroundNotifications: () => {},
        getBrowserName: () => 'TestBrowser',
        getOsName: () => 'TestOS',
    };

    window.wdwStreamBridge = {
        disconnectUser: async () => {
            state.streamDisconnectCount += 1;
            return true;
        },
        stopTyping: async () => true,
        queryChannels: async () => [],
        getMessages: async () => [],
        getChannelMembers: async () => [],
        onMessageNew: () => {},
        isAdmin: () => false,
    };

    window.wdwAiBridge = {
        destroy: () => {},
    };

    window.fetch = async (input, init) => {
        const url = typeof input === 'string' ? input : (input && input.url) || '';
        const isBackendUrl = url.includes('cloudfunctions.net')
            || url.includes('run.app')
            || url.startsWith('/api/')
            || url.includes('/api/');
        if (!isBackendUrl && window.__wdwTestOrigFetch) {
            return window.__wdwTestOrigFetch(input, init);
        }
        state.fetchCalls.push(url);
        for (const pattern of Object.keys(routes)) {
            if (url.includes(pattern)) {
                const cfg = routes[pattern];
                if (cfg.delayMs > 0) {
                    await new Promise(r => setTimeout(r, cfg.delayMs));
                }
                const status = cfg.status || 200;
                const body = cfg.body || '{}';
                return new Response(body, {
                    status: status,
                    headers: { 'Content-Type': 'application/json' },
                });
            }
        }
        return new Response('{"members":[],"events":[],"episodes":[],"wines":[],"aboutItems":[],"memberSpotlight":[]}', {
            status: 200,
            headers: { 'Content-Type': 'application/json' },
        });
    };
}"""
)
internal external fun installTestBridgeHarness()

@JsFun(
    """() => {
    const st = window.__wdwTestState;
    if (st) {
        st.currentUser = null;
        st.hasPersistedSession = false;
        st.authObserver = null;
        st.fireNullOnObserve = false;
        st.fireUserOnObserve = false;
        st.signInDelayMs = 0;
        st.routes = Object.create(null);
    }
}"""
)
internal external fun uninstallTestBridgeHarness()

@JsFun(
    """(pattern, body, status, delayMs) => {
    const st = window.__wdwTestState;
    if (st) {
        st.routes[pattern] = { body: body, status: status, delayMs: delayMs };
    }
}"""
)
internal external fun jsSetMockFetchRoute(
    pattern: String,
    body: String,
    status: Int,
    delayMs: Int,
)

internal fun setMockFetchRoute(
    pattern: String,
    body: String,
    status: Int = 200,
    delayMs: Int = 0,
) = jsSetMockFetchRoute(pattern, body, status, delayMs)

@JsFun(
    """(uid, email) => {
    const st = window.__wdwTestState;
    if (st) {
        st.currentUser = (uid && email) ? { uid: uid, email: email } : null;
    }
}"""
)
internal external fun setMockFirebaseUser(uid: String?, email: String?)

@JsFun(
    """(email, fireNullOnObserve, signInDelayMs) => {
    const st = window.__wdwTestState;
    if (st) {
        st.pendingSignInEmail = email;
        st.fireNullOnObserve = fireNullOnObserve;
        st.signInDelayMs = signInDelayMs;
    }
}"""
)
internal external fun configureMockSignIn(
    email: String,
    fireNullOnObserve: Boolean,
    signInDelayMs: Int,
)

@JsFun(
    """(uid, email) => {
    const st = window.__wdwTestState;
    if (st) {
        st.hasPersistedSession = true;
        st.fireNullOnObserve = false;
        st.fireUserOnObserve = true;
        st.currentUser = { uid: uid, email: email };
    }
}"""
)
internal external fun configurePersistedSessionBoot(
    uid: String,
    email: String,
)

@JsFun(
    """(id, name, text, userId, userName) => ({
    id: id,
    text: text,
    userId: userId,
    userName: userName,
    userImage: '',
    createdAt: '2026-12-09T12:00:00.000Z',
    isEdited: false,
    isDeleted: false,
    replyCount: 0,
    parentId: null,
    attachments: [],
    reactions: [],
    pinned: false,
    quotedMessageId: null,
    quotedMessageText: null,
    quotedMessageUser: null,
})"""
)
internal external fun makeJsChatMessage(
    id: String,
    name: String,
    text: String,
    userId: String,
    userName: String,
): JsChatMessage

@JsFun(
    """(id, name, unreadCount) => ({
    id: id,
    cid: 'messaging:' + id,
    name: name,
    image: '',
    memberCount: 2,
    unreadCount: unreadCount,
    lastMessage: '',
    lastMessageAt: '',
    isDirectMessage: true,
    otherMemberId: 'other-user',
    otherMemberName: name,
    otherMemberImage: '',
    otherMemberOnline: false,
    otherMemberLastActive: '',
    isVinoBot: false,
})"""
)
internal external fun jsMakeJsChatChannel(
    id: String,
    name: String,
    unreadCount: Int,
): JsChatChannel

internal fun makeJsChatChannel(
    id: String,
    name: String,
    unreadCount: Int = 0,
): JsChatChannel = jsMakeJsChatChannel(id, name, unreadCount)

@JsFun(
    """(eventName) => {
    window.dispatchEvent(new Event(eventName));
}"""
)
internal external fun dispatchWindowEvent(eventName: String)

internal fun createTestAppRepository(): AppRepository =
    AppRepository(RemoteDataSource(KtorClientInstance.httpClient))

@JsFun("(ms) => new Promise((resolve) => setTimeout(resolve, ms))")
private external fun jsRealDelay(ms: Int): Promise<JsAny?>

internal suspend fun realDelay(ms: Int) {
    jsRealDelay(ms).await<JsAny?>()
}

internal suspend fun waitUntil(
    timeoutMs: Int = 3000,
    stepMs: Int = 20,
    predicate: () -> Boolean,
): Boolean {
    var elapsed = 0
    while (elapsed < timeoutMs) {
        if (predicate()) return true
        realDelay(stepMs)
        elapsed += stepMs
    }
    return predicate()
}

internal inline fun <T> withTestBridgeHarness(block: () -> T): T {
    installTestBridgeHarness()
    return try {
        block()
    } finally {
        uninstallTestBridgeHarness()
    }
}
