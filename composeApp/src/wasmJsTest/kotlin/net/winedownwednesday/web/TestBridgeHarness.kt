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
        window.__wdwTestOrigWebAuthn = window.myWebAuthnBridge;
        window.__wdwTestOrigCache = window.wdwCacheBridge;
        window.__wdwTestOrigLoadBridge = window.__wdwLoadBridge;
        window.__wdwTestOrigPkcDesc = Object.getOwnPropertyDescriptor(window, 'PublicKeyCredential') || null;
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
        fetchDetails: [],
        streamDisconnectCount: 0,
        firebaseSignOutCount: 0,
        webAuthnRejectMsg: null,
        webAuthnSignalDelayMs: 0,
        webAuthnSignalReturnValue: true,
        webAuthnBridgeLoadAttempts: 0,
        deferredWebAuthnBridge: null,
        lastRegistrationPubKeyCredParamsJson: '',
        signalAcceptedCalls: [],
        streamConnectRejectMsg: null,
        streamChannels: [],
        streamMessages: [],
        streamThreadReplies: [],
        streamMessageNewCb: null,
        streamUploadedFiles: [],
        aiCallAuthRejectMsg: null,
        aiChatBotResponseJson: null,
        aiChatBotDelayMs: 0,
        aiRewriteResult: null,
        emailVerified: false,
        reloadCalls: 0,
        reloadDelayMs: 0,
        reloadErrorCode: null,
        reloadErrorMessage: null,
        sendVerificationCalls: 0,
        sendVerificationErrorCode: null,
        sendVerificationErrorMessage: null,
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
        reloadCurrentUser: async () => {
            state.reloadCalls += 1;
            if (state.reloadDelayMs > 0) {
                await new Promise(r => setTimeout(r, state.reloadDelayMs));
            }
            if (!state.currentUser) {
                throw new Error('[auth/user-token-expired] No user signed in');
            }
            if (state.reloadErrorCode || state.reloadErrorMessage) {
                const c = state.reloadErrorCode;
                const m = state.reloadErrorMessage || 'Reload failed';
                throw new Error(c ? ('[' + c + '] ' + m) : m);
            }
            state.currentUser = {
                ...state.currentUser,
                emailVerified: Boolean(state.emailVerified),
            };
            return state.currentUser;
        },
        getIdToken: async (forceRefresh) => {
            if (forceRefresh === true) {
                state.forceRefreshIdTokenCalls = (state.forceRefreshIdTokenCalls || 0) + 1;
            }
            return state.currentUser ? 'test-id-token' : null;
        },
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
            state.currentUser = {
                uid: 'uid_' + email.replace(/[^a-z0-9]/gi, '_'),
                email: email,
                emailVerified: Boolean(state.emailVerified),
            };
            // Mirror real Firebase JS SDK UserCredential shape ({ user: ... })
            // so Kotlin/Wasm unwrapping is continuously verified under tests.
            return { user: state.currentUser, providerId: null, operationType: 'signIn' };
        },
        signOut: async () => {
            state.firebaseSignOutCount += 1;
            state.currentUser = null;
            return undefined;
        },
        sendEmailVerification: async () => {
            state.sendVerificationCalls += 1;
            if (!state.currentUser) {
                throw new Error('[auth/user-token-expired] No user signed in');
            }
            if (state.sendVerificationErrorCode || state.sendVerificationErrorMessage) {
                const c = state.sendVerificationErrorCode;
                const m = state.sendVerificationErrorMessage || 'Send failed';
                throw new Error(c ? ('[' + c + '] ' + m) : m);
            }
            return true;
        },
        requestNotificationPermission: async () => 'denied',
        getFcmToken: async () => null,
        setupForegroundNotifications: () => {},
        getBrowserName: () => 'TestBrowser',
        getOsName: () => 'TestOS',
    };

    window.myWebAuthnBridge = {
        startRegistration: async function(
            challenge,
            rpId,
            rpName,
            userId,
            userName,
            userDisplayName,
            timeout,
            attestationType,
            authenticatorAttachment,
            residentKey,
            requireResidentKey,
            userVerification,
            pubKeyCredParamsJson
        ) {
            state.lastRegistrationPubKeyCredParamsJson =
                typeof pubKeyCredParamsJson === 'string' ? pubKeyCredParamsJson : '';
            if (state.webAuthnRejectMsg) {
                throw new DOMException(state.webAuthnRejectMsg, 'NotAllowedError');
            }
            return {};
        },
        startAuthentication: async () => {
            if (state.webAuthnRejectMsg) {
                throw new DOMException(state.webAuthnRejectMsg, 'NotAllowedError');
            }
            return {};
        },
        signalAllAcceptedCredentials: async (rpId, userId, acceptedIdsJson) => {
            if (state.webAuthnSignalDelayMs > 0) {
                await new Promise(r => setTimeout(r, state.webAuthnSignalDelayMs));
            }
            state.signalAcceptedCalls.push({
                rpId: rpId,
                userId: userId,
                acceptedIdsJson: acceptedIdsJson,
            });
            return state.webAuthnSignalReturnValue;
        },
    };

    window.wdwStreamBridge = {
        initialized: false,
        client: null,
        connectUser: async (apiKey, userToken, userId, tokenProvider) => {
            state.lastStreamTokenProvider = typeof tokenProvider === 'function' ? tokenProvider : null;
            if (state.streamConnectRejectMsg) {
                window.wdwStreamBridge.initialized = false;
                window.wdwStreamBridge.client = null;
                throw new Error(state.streamConnectRejectMsg);
            }
            window.wdwStreamBridge.initialized = true;
            window.wdwStreamBridge.client = { userID: userId };
            return true;
        },
        disconnectUser: async () => {
            state.streamDisconnectCount += 1;
            window.wdwStreamBridge.initialized = false;
            window.wdwStreamBridge.client = null;
            return true;
        },
        stopTyping: async () => true,
        joinCommunityChannel: async () => null,
        queryChannels: async () => state.streamChannels,
        getMessages: async () => state.streamMessages,
        getThreadReplies: async () => state.streamThreadReplies,
        getChannelMembers: async () => [],
        getPinnedMessages: async () => [],
        getChannelMedia: async () => [],
        muteChannel: async () => true,
        unmuteChannel: async () => true,
        getChannelSnapshot: () => null,
        markRead: async () => true,
        sendMessage: async (channelId, text) => ({
            id: 'sent-' + Date.now(),
            text: text || '',
            userId: state.currentUser ? state.currentUser.uid : 'u1',
            userName: 'Tester',
            userImage: '',
            createdAt: '2026-12-10T12:00:00.000Z',
            parentId: '',
            replyCount: 0,
            quotedMessageId: '',
            quotedText: '',
            quotedUserName: '',
            reactions: '{}',
            ownReactions: '[]',
            attachments: '[]',
            isDeleted: false,
            isSystem: false,
            readStatus: 'sent',
            isMentioned: false,
            userOnline: false,
            pinned: false,
            pinnedAt: '',
            pollId: '',
            poll: '',
        }),
        sendImageMessage: async (channelId, text, file, parentId) => {
            state.streamUploadedFiles.push(file ? file.name : '');
            return {
                id: 'img-' + Date.now(),
                text: text || '',
                userId: state.currentUser ? state.currentUser.uid : 'u1',
                userName: 'Tester',
                userImage: '',
                createdAt: '2026-12-10T12:00:00.000Z',
                parentId: parentId || '',
                replyCount: 0,
                quotedMessageId: '',
                quotedText: '',
                quotedUserName: '',
                reactions: '{}',
                ownReactions: '[]',
                attachments: '[]',
                isDeleted: false,
                isSystem: false,
                readStatus: 'sent',
                isMentioned: false,
                userOnline: false,
                pinned: false,
                pinnedAt: '',
                pollId: '',
                poll: '',
            };
        },
        sendImageMessages: async (channelId, text, files, parentId, quotedMessageId) => {
            if (files && files.length) {
                for (let i = 0; i < files.length; i++) {
                    state.streamUploadedFiles.push(files[i] ? files[i].name : '');
                }
            }
            return {
                id: 'imgs-' + Date.now(),
                text: text || '',
                userId: state.currentUser ? state.currentUser.uid : 'u1',
                userName: 'Tester',
                userImage: '',
                createdAt: '2026-12-10T12:00:00.000Z',
                parentId: parentId || '',
                replyCount: 0,
                quotedMessageId: quotedMessageId || '',
                quotedText: '',
                quotedUserName: '',
                reactions: '{}',
                ownReactions: '[]',
                attachments: '[]',
                isDeleted: false,
                isSystem: false,
                readStatus: 'sent',
                isMentioned: false,
                userOnline: false,
                pinned: false,
                pinnedAt: '',
                pollId: '',
                poll: '',
            };
        },
        sendFileMessage: async (channelId, text, file, parentId) => {
            state.streamUploadedFiles.push(file ? file.name : '');
            return {
                id: 'file-' + Date.now(),
                text: text || '',
                userId: state.currentUser ? state.currentUser.uid : 'u1',
                userName: 'Tester',
                userImage: '',
                createdAt: '2026-12-10T12:00:00.000Z',
                parentId: parentId || '',
                replyCount: 0,
                quotedMessageId: '',
                quotedText: '',
                quotedUserName: '',
                reactions: '{}',
                ownReactions: '[]',
                attachments: '[]',
                isDeleted: false,
                isSystem: false,
                readStatus: 'sent',
                isMentioned: false,
                userOnline: false,
                pinned: false,
                pinnedAt: '',
                pollId: '',
                poll: '',
            };
        },
        sendCustomAttachmentMessage: async (channelId, text, attachmentJson, parentId, quotedMessageId) => ({
            id: 'custom-' + Date.now(),
            text: text || '',
            userId: state.currentUser ? state.currentUser.uid : 'u1',
            userName: 'Tester',
            userImage: '',
            createdAt: '2026-12-10T12:00:00.000Z',
            parentId: parentId || '',
            replyCount: 0,
            quotedMessageId: quotedMessageId || '',
            quotedText: '',
            quotedUserName: '',
            reactions: '{}',
            ownReactions: '[]',
            attachments: attachmentJson ? '[' + attachmentJson + ']' : '[]',
            isDeleted: false,
            isSystem: false,
            readStatus: 'sent',
            isMentioned: false,
            userOnline: false,
            pinned: false,
            pinnedAt: '',
            pollId: '',
            poll: '',
        }),
        createPollMessage: async () => null,
        castPollVote: async () => '',
        removePollVote: async () => '',
        createPollOption: async () => '',
        addPollAnswer: async () => '',
        closePoll: async () => '',
        getPoll: async () => '',
        searchMessages: async () => [],
        getMessagesAround: async () => ({ messages: [], hasMoreNewer: false }),
        loadLatestMessages: async () => state.streamMessages,
        getMessageById: async () => null,
        toggleReaction: async () => true,
        editMessage: async () => true,
        pinMessage: async () => true,
        unpinMessage: async () => true,
        flagMessage: async () => true,
        truncateChannel: async () => true,
        onAudioStateChange: () => {},
        audioTogglePlay: (_key, _url, _frac, _dur) => {},
        audioSeek: (_key, _frac, _dur) => {},
        audioSetRate: () => {},
        audioStopAll: () => {},
        getVoiceRecordingCapability: () => JSON.stringify({
            supported: false,
            mimeType: '',
            isMp4Aac: false,
            isWebmFallback: false,
        }),
        startVoiceRecording: async () => false,
        cancelVoiceRecording: () => {},
        stopVoiceRecordingAndSend: async () => null,
        onMessageNew: (cb) => {
            state.streamMessageNewCb = cb;
        },
        isAdmin: () => false,
    };

    window.wdwAiBridge = {
        destroy: () => {},
        isOnDeviceAvailable: () => false,
        callAuthenticatedApi: async (url, body, token) => {
            if (state.aiCallAuthRejectMsg) {
                throw new Error(state.aiCallAuthRejectMsg);
            }
            return '{"summary":"Mock TL;DR"}';
        },
        chatWithBot: async (channelCid, message, idToken, parentId) => {
            if (state.aiChatBotDelayMs > 0) {
                await new Promise(r => setTimeout(r, state.aiChatBotDelayMs));
            }
            if (state.aiCallAuthRejectMsg) {
                throw new Error(state.aiCallAuthRejectMsg);
            }
            return state.aiChatBotResponseJson || '{}';
        },
        rewriteMessage: async (text, instruction, idToken) => {
            if (state.aiCallAuthRejectMsg) {
                throw new Error(state.aiCallAuthRejectMsg);
            }
            return state.aiRewriteResult || ('Rewritten: ' + text);
        },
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
        let bodyStr = '';
        if (init && init.body != null) {
            if (typeof init.body === 'string') {
                bodyStr = init.body;
            } else if (init.body instanceof Uint8Array || ArrayBuffer.isView(init.body)) {
                try { bodyStr = new TextDecoder().decode(init.body); } catch (_) {}
            } else if (init.body instanceof ArrayBuffer) {
                try { bodyStr = new TextDecoder().decode(new Uint8Array(init.body)); } catch (_) {}
            }
        }
        let authHeader = '';
        if (init && init.headers) {
            if (typeof init.headers.get === 'function') {
                authHeader = init.headers.get('Authorization') || init.headers.get('authorization') || '';
            } else if (Array.isArray(init.headers)) {
                const pair = init.headers.find(p => p && String(p[0]).toLowerCase() === 'authorization');
                authHeader = pair ? String(pair[1] || '') : '';
            } else if (typeof init.headers === 'object') {
                for (const k of Object.keys(init.headers)) {
                    if (k.toLowerCase() === 'authorization') {
                        authHeader = String(init.headers[k] || '');
                        break;
                    }
                }
            }
        }
        state.fetchDetails.push({ url: url, body: bodyStr, authorization: authHeader });
        for (const pattern of Object.keys(routes)) {
            if (url.includes(pattern)) {
                const cfg = routes[pattern];
                if (cfg.delayMs > 0) {
                    await new Promise(r => setTimeout(r, cfg.delayMs));
                }
                if (cfg.rejectMsg) {
                    throw new TypeError(cfg.rejectMsg);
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
        st.firebaseSignOutCount = 0;
        st.webAuthnRejectMsg = null;
        st.webAuthnSignalDelayMs = 0;
        st.webAuthnSignalReturnValue = true;
        st.webAuthnBridgeLoadAttempts = 0;
        if (st.deferredWebAuthnBridge) {
            window.myWebAuthnBridge = st.deferredWebAuthnBridge;
            st.deferredWebAuthnBridge = null;
        }
        st.streamConnectRejectMsg = null;
        st.lastStreamTokenProvider = null;
        st.forceRefreshIdTokenCalls = 0;
        st.streamChannels = [];
        st.streamMessages = [];
        st.streamThreadReplies = [];
        st.streamMessageNewCb = null;
        st.streamUploadedFiles = [];
        st.aiCallAuthRejectMsg = null;
        st.aiChatBotResponseJson = null;
        st.aiChatBotDelayMs = 0;
        st.aiRewriteResult = null;
        st.emailVerified = false;
        st.reloadCalls = 0;
        st.reloadDelayMs = 0;
        st.reloadErrorCode = null;
        st.reloadErrorMessage = null;
        st.sendVerificationCalls = 0;
        st.sendVerificationErrorCode = null;
        st.sendVerificationErrorMessage = null;
        st.fetchCalls = [];
        st.fetchDetails = [];
        st.routes = Object.create(null);
    }
    if ('__wdwTestOrigLoadBridge' in window) {
        window.__wdwLoadBridge = window.__wdwTestOrigLoadBridge;
    }
    if ('__wdwTestOrigPkcDesc' in window) {
        try {
            if (window.__wdwTestOrigPkcDesc) {
                Object.defineProperty(window, 'PublicKeyCredential', window.__wdwTestOrigPkcDesc);
            } else {
                delete window.PublicKeyCredential;
            }
        } catch (_e) {}
    }
    if (window.__wdwTestOrigCache !== undefined) {
        window.wdwCacheBridge = window.__wdwTestOrigCache;
    }
}"""
)
internal external fun uninstallTestBridgeHarness()

@JsFun(
    """(pattern, message, delayMs) => {
    const st = window.__wdwTestState;
    if (st) {
        st.routes[pattern] = { rejectMsg: message, delayMs: delayMs };
    }
}"""
)
internal external fun jsSetMockFetchReject(
    pattern: String,
    message: String,
    delayMs: Int,
)

internal fun setMockFetchReject(
    pattern: String,
    message: String = "Failed to fetch",
    delayMs: Int = 0,
) = jsSetMockFetchReject(pattern, message, delayMs)

@JsFun(
    """(message) => {
    const st = window.__wdwTestState;
    if (st) st.webAuthnRejectMsg = message;
}"""
)
internal external fun setMockWebAuthnReject(message: String?)

@JsFun(
    """() => {
    const st = window.__wdwTestState;
    return st ? (st.firebaseSignOutCount || 0) : 0;
}"""
)
internal external fun getMockFirebaseSignOutCount(): Int

@JsFun(
    """(message) => {
    const st = window.__wdwTestState;
    if (st) st.streamConnectRejectMsg = message;
}"""
)
internal external fun setMockStreamConnectReject(message: String?)

@JsFun(
    """(channels) => {
    const st = window.__wdwTestState;
    if (st) st.streamChannels = channels;
}"""
)
internal external fun setMockStreamChannels(channels: JsArray<JsChatChannel>)

@JsFun(
    """(messages) => {
    const st = window.__wdwTestState;
    if (st) st.streamMessages = messages;
}"""
)
internal external fun setMockStreamMessages(messages: JsArray<JsChatMessage>)

@JsFun(
    """(replies) => {
    const st = window.__wdwTestState;
    if (st) st.streamThreadReplies = replies;
}"""
)
internal external fun setMockStreamThreadReplies(replies: JsArray<JsChatMessage>)

@JsFun(
    """(channelId, userId, parentId) => {
    const st = window.__wdwTestState;
    if (st && typeof st.streamMessageNewCb === 'function') {
        st.streamMessageNewCb({
            channelId: channelId,
            userId: userId,
            userName: userId === 'vino-bot' ? 'Vino' : 'User',
            parentId: parentId || null,
            type: 'message.new',
        });
    }
}"""
)
internal external fun jsEmitMockStreamMessageNew(
    channelId: String,
    userId: String,
    parentId: String?,
)

internal fun emitMockStreamMessageNew(
    channelId: String,
    userId: String,
    parentId: String? = null,
) = jsEmitMockStreamMessageNew(channelId, userId, parentId)

@JsFun(
    """() => {
    const st = window.__wdwTestState;
    return st && st.streamUploadedFiles ? st.streamUploadedFiles.length : 0;
}"""
)
internal external fun getMockStreamUploadedCount(): Int

@JsFun(
    """(name, mimeType) => new File(['test-data'], name, { type: mimeType })"""
)
internal external fun makeMockJsFile(name: String, mimeType: String): org.w3c.files.File

@JsFun(
    """(callAuthRejectMsg, chatBotResponseJson, chatBotDelayMs, rewriteResult) => {
    const st = window.__wdwTestState;
    if (st) {
        st.aiCallAuthRejectMsg = callAuthRejectMsg;
        st.aiChatBotResponseJson = chatBotResponseJson;
        st.aiChatBotDelayMs = chatBotDelayMs;
        st.aiRewriteResult = rewriteResult;
    }
}"""
)
internal external fun jsConfigureMockAiBridge(
    callAuthRejectMsg: String?,
    chatBotResponseJson: String?,
    chatBotDelayMs: Int,
    rewriteResult: String?,
)

internal fun configureMockAiBridge(
    callAuthRejectMsg: String? = null,
    chatBotResponseJson: String? = null,
    chatBotDelayMs: Int = 0,
    rewriteResult: String? = null,
) = jsConfigureMockAiBridge(callAuthRejectMsg, chatBotResponseJson, chatBotDelayMs, rewriteResult)

@JsFun(
    """(shouldReject) => {
    if (shouldReject) {
        window.wdwCacheBridge = {
            get: async () => { throw new Error('Simulated IDB SecurityError'); },
            set: async () => { throw new Error('Simulated IDB QuotaExceededError'); },
            remove: async () => { throw new Error('Simulated IDB Error'); },
            removeByPrefix: async () => { throw new Error('Simulated IDB Error'); },
        };
    } else if (window.__wdwTestOrigCache !== undefined) {
        window.wdwCacheBridge = window.__wdwTestOrigCache;
    }
}"""
)
internal external fun setMockCacheBridgeReject(shouldReject: Boolean)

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
    parentId: '',
    replyCount: 0,
    quotedMessageId: '',
    quotedText: '',
    quotedUserName: '',
    reactions: '{}',
    ownReactions: '[]',
    attachments: '[]',
    isDeleted: false,
    isSystem: false,
    readStatus: 'read',
    isMentioned: false,
    userOnline: false,
    pinned: false,
    pinnedAt: '',
    pollId: '',
    poll: '',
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
    """(id, text, userId, userName, parentId) => ({
    id: id,
    text: text,
    userId: userId,
    userName: userName,
    userImage: '',
    createdAt: '2026-12-10T12:00:00.000Z',
    parentId: parentId || '',
    replyCount: 0,
    quotedMessageId: '',
    quotedText: '',
    quotedUserName: '',
    reactions: '{}',
    ownReactions: '[]',
    attachments: '[]',
    isDeleted: false,
    isSystem: false,
    readStatus: 'read',
    isMentioned: false,
    userOnline: false,
    pinned: false,
    pinnedAt: '',
    pollId: '',
    poll: '',
})"""
)
internal external fun makeJsChatMessageWithParent(
    id: String,
    text: String,
    userId: String,
    userName: String,
    parentId: String?,
): JsChatMessage

@JsFun("() => []")
internal external fun emptyJsChannels(): JsArray<JsChatChannel>

@JsFun("(arr, item) => { arr.push(item); }")
internal external fun pushJsChannel(arr: JsArray<JsChatChannel>, item: JsChatChannel)

@JsFun("() => []")
internal external fun emptyJsMessages(): JsArray<JsChatMessage>

@JsFun("(arr, item) => { arr.push(item); }")
internal external fun pushJsMessage(arr: JsArray<JsChatMessage>, item: JsChatMessage)

internal fun jsChannelArrayOf(vararg items: JsChatChannel): JsArray<JsChatChannel> {
    val arr = emptyJsChannels()
    items.forEach { pushJsChannel(arr, it) }
    return arr
}

internal fun jsMessageArrayOf(vararg items: JsChatMessage): JsArray<JsChatMessage> {
    val arr = emptyJsMessages()
    items.forEach { pushJsMessage(arr, it) }
    return arr
}

@JsFun(
    """(id, name, unreadCount) => ({
    id: id,
    cid: 'messaging:' + id,
    name: name,
    image: '',
    memberCount: 2,
    unreadCount: unreadCount,
    lastMessage: '',
    lastMessageUserId: '',
    lastMessageAt: '',
    isDirectMessage: true,
    otherUserId: 'other-user',
    otherUserOnline: false,
    otherMemberId: 'other-user',
    otherMemberName: name,
    otherMemberImage: '',
    otherMemberOnline: false,
    otherMemberLastActive: '',
    isVinoBot: false,
    muted: false,
    ownCapabilities: '[]',
    readStates: '[]',
    ownLastReadAt: '',
    ownLastReadMessageId: '',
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

@JsFun("() => (window.__wdwTestState && window.__wdwTestState.lastRegistrationPubKeyCredParamsJson) || ''")
internal external fun getLastMockRegistrationPubKeyCredParamsJson(): String

@JsFun("() => JSON.stringify((window.__wdwTestState && window.__wdwTestState.signalAcceptedCalls) || [])")
internal external fun getMockSignalAcceptedCallsJson(): String

@JsFun("() => (window.__wdwTestState && window.__wdwTestState.signalAcceptedCalls) ? window.__wdwTestState.signalAcceptedCalls.length : 0")
internal external fun getMockSignalAcceptedCallCount(): Int

@JsFun("(delayMs) => { if (window.__wdwTestState) { window.__wdwTestState.webAuthnSignalDelayMs = delayMs; } }")
internal external fun setMockWebAuthnSignalDelayMs(delayMs: Int)

@JsFun("(value) => { if (window.__wdwTestState) { window.__wdwTestState.webAuthnSignalReturnValue = value; } }")
internal external fun setMockWebAuthnSignalReturnValue(value: Boolean)

@JsFun(
    """(delayMs, withNativeSignalSupport) => {
    const st = window.__wdwTestState;
    if (!st) return;
    if (!st.deferredWebAuthnBridge && window.myWebAuthnBridge) {
        st.deferredWebAuthnBridge = window.myWebAuthnBridge;
    }
    st.webAuthnBridgeLoadAttempts = 0;
    window.myWebAuthnBridge = undefined;
    try {
        Object.defineProperty(window, 'PublicKeyCredential', {
            value: withNativeSignalSupport
                ? { signalAllAcceptedCredentials: async () => {} }
                : {},
            configurable: true,
            writable: true,
        });
    } catch (_e) {}
    window.__wdwLoadBridge = (name) => {
        if (name !== 'webauthn') return Promise.resolve(true);
        st.webAuthnBridgeLoadAttempts += 1;
        return new Promise((resolve) => {
            setTimeout(() => {
                if (st.deferredWebAuthnBridge) {
                    window.myWebAuthnBridge = st.deferredWebAuthnBridge;
                }
                resolve(true);
            }, delayMs);
        });
    };
}"""
)
internal external fun installDelayedWebAuthnBridgeLoad(
    delayMs: Int,
    withNativeSignalSupport: Boolean,
)

@JsFun(
    """() => {
    const st = window.__wdwTestState;
    if (st && st.deferredWebAuthnBridge) {
        window.myWebAuthnBridge = st.deferredWebAuthnBridge;
        st.deferredWebAuthnBridge = null;
    }
    if ('__wdwTestOrigLoadBridge' in window) {
        window.__wdwLoadBridge = window.__wdwTestOrigLoadBridge;
    }
    if ('__wdwTestOrigPkcDesc' in window) {
        try {
            if (window.__wdwTestOrigPkcDesc) {
                Object.defineProperty(window, 'PublicKeyCredential', window.__wdwTestOrigPkcDesc);
            } else {
                delete window.PublicKeyCredential;
            }
        } catch (_e) {}
    }
}"""
)
internal external fun restoreImmediateWebAuthnBridge()

@JsFun("() => (window.__wdwTestState && window.__wdwTestState.webAuthnBridgeLoadAttempts) || 0")
internal external fun getMockWebAuthnBridgeLoadAttempts(): Int

@JsFun("() => { if (window.__wdwTestState) { window.__wdwTestState.lastRegistrationPubKeyCredParamsJson = ''; window.__wdwTestState.signalAcceptedCalls = []; } }")
internal external fun clearMockWebAuthnCaptures()

@JsFun("() => (window.__wdwTestState && window.__wdwTestState.streamDisconnectCount) || 0")
internal external fun getMockStreamDisconnectCount(): Int

@JsFun("() => (window.__wdwTestState && window.__wdwTestState.forceRefreshIdTokenCalls) || 0")
internal external fun getMockForceRefreshIdTokenCalls(): Int

@JsFun("(verified) => { const st = window.__wdwTestState; if (st) { st.emailVerified = Boolean(verified); if (st.currentUser) { st.currentUser = { ...st.currentUser, emailVerified: Boolean(verified) }; } } }")
internal external fun setMockEmailVerified(verified: Boolean)

@JsFun("(delayMs, errorCode, errorMessage) => { const st = window.__wdwTestState; if (st) { st.reloadDelayMs = delayMs; st.reloadErrorCode = errorCode || null; st.reloadErrorMessage = errorMessage || null; } }")
internal external fun jsSetMockReloadBehavior(delayMs: Int, errorCode: String?, errorMessage: String?)

internal fun setMockReloadBehavior(
    delayMs: Int = 0,
    errorCode: String? = null,
    errorMessage: String? = null,
) = jsSetMockReloadBehavior(delayMs, errorCode, errorMessage)

@JsFun("(errorCode, errorMessage) => { const st = window.__wdwTestState; if (st) { st.sendVerificationErrorCode = errorCode || null; st.sendVerificationErrorMessage = errorMessage || null; } }")
internal external fun jsSetMockSendVerificationError(errorCode: String?, errorMessage: String?)

internal fun setMockSendVerificationError(
    errorCode: String? = null,
    errorMessage: String? = null,
) = jsSetMockSendVerificationError(errorCode, errorMessage)

@JsFun("() => (window.__wdwTestState && window.__wdwTestState.reloadCalls) || 0")
internal external fun getMockReloadCalls(): Int

@JsFun("() => (window.__wdwTestState && window.__wdwTestState.sendVerificationCalls) || 0")
internal external fun getMockSendVerificationCalls(): Int

@JsFun("() => { const st = window.__wdwTestState; if (st) { st.reloadCalls = 0; st.sendVerificationCalls = 0; st.forceRefreshIdTokenCalls = 0; } }")
internal external fun resetMockVerificationCounters()

@JsFun("(pattern) => { const st = window.__wdwTestState; if (!st || !st.fetchDetails) return 0; return st.fetchDetails.filter(d => d.url.includes(pattern)).length; }")
internal external fun getMockFetchCallCountFor(pattern: String): Int

@JsFun("(pattern) => { const st = window.__wdwTestState; if (!st || !st.fetchDetails) return ''; for (let i = st.fetchDetails.length - 1; i >= 0; i--) { if (st.fetchDetails[i].url.includes(pattern)) return st.fetchDetails[i].body || ''; } return ''; }")
internal external fun getLastMockFetchBodyFor(pattern: String): String

@JsFun("(pattern) => { const st = window.__wdwTestState; if (!st || !st.fetchDetails) return ''; for (let i = st.fetchDetails.length - 1; i >= 0; i--) { if (st.fetchDetails[i].url.includes(pattern)) return st.fetchDetails[i].authorization || ''; } return ''; }")
internal external fun getLastMockFetchAuthHeaderFor(pattern: String): String

@JsFun("() => { const st = window.__wdwTestState; if (st) { st.fetchCalls = []; st.fetchDetails = []; } }")
internal external fun clearMockFetchCaptures()

@JsFun("() => Boolean(window.__wdwTestState && typeof window.__wdwTestState.lastStreamTokenProvider === 'function')")
internal external fun hasMockStreamTokenProvider(): Boolean

@JsFun(
    """() => {
    const st = window.__wdwTestState;
    if (!st || typeof st.lastStreamTokenProvider !== 'function') {
        return Promise.reject(new Error('No stream tokenProvider captured'));
    }
    return Promise.resolve().then(() => st.lastStreamTokenProvider());
}"""
)
internal external fun invokeMockStreamTokenProvider(): kotlin.js.Promise<JsString>

internal inline fun <T> withTestBridgeHarness(block: () -> T): T {
    installTestBridgeHarness()
    return try {
        block()
    } finally {
        uninstallTestBridgeHarness()
    }
}
