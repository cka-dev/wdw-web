#!/usr/bin/env node
/**
 * CI & local syntax + runtime contract verifier for wdw-web JS bridges & sw.js.
 *
 * Zero external dependencies — uses only Node.js built-ins so CI can run it
 * without npm install.
 */
import assert from 'node:assert/strict';
import crypto from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import vm from 'node:vm';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const repoRoot = path.resolve(__dirname, '..');
const resourcesDir = path.join(repoRoot, 'composeApp', 'src', 'wasmJsMain', 'resources');

function plain(value) {
    return JSON.parse(JSON.stringify(value));
}

function flushMicrotasks(turns = 8) {
    let p = Promise.resolve();
    for (let i = 0; i < turns; i++) {
        p = p.then(() => {});
    }
    return p;
}

function makeDeferred() {
    let resolve;
    let reject;
    const promise = new Promise((res, rej) => {
        resolve = res;
        reject = rej;
    });
    return { promise, resolve, reject };
}

// ── 1. Syntax check sw.js, tracked bridges, and all *.js.example templates ──
const resourceEntries = fs.readdirSync(resourcesDir).sort();
const filesToParse = [
    'sw.js',
    'ai-bridge.js',
    'cache-bridge.js',
    ...resourceEntries.filter((name) => name.endsWith('.js.example')),
];

assert.ok(filesToParse.includes('webauthn-bridge.js.example'), 'webauthn-bridge.js.example missing');

for (const filename of filesToParse) {
    const fullPath = path.join(resourcesDir, filename);
    const source = fs.readFileSync(fullPath, 'utf8');
    new vm.Script(source, { filename });
}
console.log(`[OK] Parsed ${filesToParse.length} JS resource/template files cleanly.`);

// Verify local gitignored webauthn-bridge.js parity if present on developer machine
const exampleBridgePath = path.join(resourcesDir, 'webauthn-bridge.js.example');
const localBridgePath = path.join(resourcesDir, 'webauthn-bridge.js');
const webAuthnBridgeSource = fs.readFileSync(exampleBridgePath, 'utf8');
if (fs.existsSync(localBridgePath)) {
    const localSource = fs.readFileSync(localBridgePath, 'utf8');
    assert.equal(
        localSource,
        webAuthnBridgeSource,
        'Local webauthn-bridge.js drifted from webauthn-bridge.js.example',
    );
    console.log('[OK] Local webauthn-bridge.js matches webauthn-bridge.js.example byte-for-byte.');
}

const exampleStreamBridgePath = path.join(resourcesDir, 'stream-bridge.js.example');
const localStreamBridgePath = path.join(resourcesDir, 'stream-bridge.js');
const streamBridgeSource = fs.readFileSync(exampleStreamBridgePath, 'utf8');
if (fs.existsSync(localStreamBridgePath)) {
    const localStreamSource = fs.readFileSync(localStreamBridgePath, 'utf8');
    assert.equal(
        localStreamSource,
        streamBridgeSource,
        'Local stream-bridge.js drifted from stream-bridge.js.example',
    );
    console.log('[OK] Local stream-bridge.js matches stream-bridge.js.example byte-for-byte.');
}

// ── 2. Helper to execute webauthn-bridge.js.example in an isolated vm sandbox ──
function createBridgeSandbox(overrides = {}) {
    const logs = { warn: [], debug: [], error: [] };
    const createCalls = [];
    const getCalls = [];
    const signalCalls = [];

    let signalImpl = overrides.signalImpl || (async (opts) => {
        signalCalls.push(opts);
    });
    let createImpl = overrides.createImpl || (async (opts) => {
        createCalls.push(opts);
        return { id: 'mock-cred-id' };
    });
    let getImpl = overrides.getImpl || (async (opts) => {
        getCalls.push(opts);
        return { id: 'mock-assertion-id' };
    });

    const windowObj = {
        isSecureContext: true,
        PublicKeyCredential: {
            signalAllAcceptedCredentials: (opts) => signalImpl(opts),
        },
    };

    const sandbox = {
        window: windowObj,
        navigator: {
            credentials: {
                create: (opts) => createImpl(opts),
                get: (opts) => getImpl(opts),
            },
        },
        btoa: (str) => Buffer.from(str, 'binary').toString('base64'),
        atob: (b64) => Buffer.from(b64, 'base64').toString('binary'),
        Uint8Array,
        Set,
        Promise,
        TypeError,
        Object,
        Array,
        Number,
        JSON,
        Math,
        String,
        setTimeout: overrides.setTimeout || setTimeout,
        clearTimeout: overrides.clearTimeout || clearTimeout,
        console: {
            warn: (...args) => logs.warn.push(args),
            debug: (...args) => logs.debug.push(args),
            error: (...args) => logs.error.push(args),
            log: () => {},
        },
    };

    const context = vm.createContext(sandbox);
    new vm.Script(webAuthnBridgeSource, { filename: 'webauthn-bridge.js.example' }).runInContext(context);

    return {
        context,
        bridge: windowObj.myWebAuthnBridge,
        logs,
        createCalls,
        getCalls,
        signalCalls,
        setSignalImpl: (fn) => { signalImpl = fn; },
        setCreateImpl: (fn) => { createImpl = fn; },
        setGetImpl: (fn) => { getImpl = fn; },
    };
}

// ── 3. resolvePubKeyCredParams contract checks ──
{
    const { context } = createBridgeSandbox();
    const resolveParams = context.resolvePubKeyCredParams;

    // Dedup + type filter + 32-bit signed non-zero clamp
    const input = JSON.stringify([
        { type: 'public-key', alg: -48 },
        { type: 'public-key', alg: -7 },
        { type: 'public-key', alg: -7 }, // duplicate
        { type: 'other', alg: -8 }, // wrong type
        { type: 'public-key', alg: 0 }, // zero rejected
        { type: 'public-key', alg: 2147483648 }, // int32 overflow rejected
        { type: 'public-key', alg: -2147483649 }, // int32 underflow rejected
        { type: 'public-key', alg: 1.5 }, // non-integer rejected
        { type: 'public-key', alg: '-257' }, // string rejected
        { type: 'public-key', alg: -2147483648 }, // INT32_MIN accepted
        { type: 'public-key', alg: 2147483647 }, // INT32_MAX accepted
        { type: 'public-key', alg: -257 },
    ]);
    assert.deepEqual(plain(resolveParams(input)), [
        { type: 'public-key', alg: -48 },
        { type: 'public-key', alg: -7 },
        { type: 'public-key', alg: -2147483648 },
        { type: 'public-key', alg: 2147483647 },
        { type: 'public-key', alg: -257 },
    ]);

    // Fallback & default copy immutability
    const fallback1 = resolveParams('not-valid-json');
    assert.deepEqual(plain(fallback1), [
        { type: 'public-key', alg: -7 },
        { type: 'public-key', alg: -257 },
    ]);
    fallback1[0].alg = 999;
    fallback1.push({ type: 'public-key', alg: -999 });

    const fallback2 = resolveParams(JSON.stringify([{ type: 'public-key', alg: 0 }]));
    assert.deepEqual(plain(fallback2), [
        { type: 'public-key', alg: -7 },
        { type: 'public-key', alg: -257 },
    ]);
    console.log('[OK] resolvePubKeyCredParams dedup, type filter, int32 non-zero clamp, and immutable default copy verified.');
}

// ── 4. >8,192B PQC Base64URL encoding & round-trip ──
{
    const { bridge } = createBridgeSandbox();
    const pqcBytes = new Uint8Array(20480); // 2.5x CHUNK_SIZE (8192)
    for (let i = 0; i < pqcBytes.length; i++) {
        pqcBytes[i] = (i * 37 + 13) & 0xff;
    }

    const b64Url = bridge.arrayBufferToBase64Url(pqcBytes.buffer);
    assert.match(b64Url, /^[A-Za-z0-9_-]+$/, 'arrayBufferToBase64Url must emit strict base64url');
    assert.ok(!b64Url.includes('=') && !b64Url.includes('+') && !b64Url.includes('/'));

    const stdB64 = bridge.encodeBase64(pqcBytes);
    const decoded = bridge.decodeBase64(stdB64);
    assert.equal(decoded.length, pqcBytes.length);
    for (let i = 0; i < pqcBytes.length; i++) {
        assert.equal(decoded[i], pqcBytes[i], `Byte mismatch at index ${i}`);
    }
    const expectedB64Url = Buffer.from(pqcBytes).toString('base64url');
    assert.equal(b64Url, expectedB64Url, 'Large PQC base64url output must match Node Buffer base64url');
    console.log('[OK] >8,192B PQC Base64URL chunked encoding verified (20,480 bytes).');
}

// ── 5. startRegistration & startAuthentication reject cleanly as Promises on malformed input ──
{
    const { bridge } = createBridgeSandbox();

    // Must return a Promise (not throw synchronously) even on invalid challenge / invalid JSON
    const badRegPromise = bridge.startRegistration(
        null, 'winedownwednesday.net', 'WDW', 'dXNlci0x', 'a@b.com', 'A', 60000,
        null, null, null, null, null, null,
    );
    assert.ok(badRegPromise && typeof badRegPromise.then === 'function', 'startRegistration must return a Promise');
    await assert.rejects(badRegPromise);

    const badAuthPromise = bridge.startAuthentication(
        'dGVzdC1jaGFsbGVuZ2U', 'winedownwednesday.net', 60000, 'preferred', '{bad-json',
    );
    assert.ok(badAuthPromise && typeof badAuthPromise.then === 'function', 'startAuthentication must return a Promise');
    await assert.rejects(badAuthPromise);
    console.log('[OK] startRegistration & startAuthentication async Promise rejection verified.');
}

// ── 6. signalAllAcceptedCredentials validation (corrupt arrays abort; empty [] passes) ──
{
    const { bridge, signalCalls } = createBridgeSandbox();

    // Invalid rpId / userId MUST return false
    assert.equal(await bridge.signalAllAcceptedCredentials('', 'dXNlci0x', '[]'), false);
    assert.equal(await bridge.signalAllAcceptedCredentials('   ', 'dXNlci0x', '[]'), false);
    assert.equal(await bridge.signalAllAcceptedCredentials(null, 'dXNlci0x', '[]'), false);
    assert.equal(await bridge.signalAllAcceptedCredentials('winedownwednesday.net', '', '[]'), false);
    assert.equal(await bridge.signalAllAcceptedCredentials('winedownwednesday.net', 'a', '[]'), false); // len % 4 === 1
    assert.equal(await bridge.signalAllAcceptedCredentials('winedownwednesday.net', 'bad+char', '[]'), false);

    // Corrupt credential ID arrays MUST abort and return false (never strip falsy values into [])
    const corruptPayloads = [
        '[""]',
        '[null]',
        '[false]',
        '[0]',
        '["validCred12", ""]',
        '["validCred12", null]',
        '["validCred12", "bad/slash"]',
        '["cred_1234"]', // length 9 (9 % 4 === 1) is invalid base64url
        '{"not":"array"}',
        'not-json',
    ];
    for (const bad of corruptPayloads) {
        assert.equal(
            await bridge.signalAllAcceptedCredentials('winedownwednesday.net', 'dXNlci0x', bad),
            false,
            `Corrupt payload ${bad} must return false`,
        );
    }
    assert.equal(signalCalls.length, 0, `Corrupt payloads must produce 0 native calls, got ${signalCalls.length}`);

    // Legitimate empty array [] MUST pass and return true (e.g. last passkey deleted with password fallback)
    assert.equal(
        await bridge.signalAllAcceptedCredentials(' winedownwednesday.net ', 'dXNlci0x', '[]'),
        true,
    );
    assert.equal(signalCalls.length, 1);
    assert.deepEqual(plain(signalCalls[0]), {
        rpId: 'winedownwednesday.net',
        userId: 'dXNlci0x',
        allAcceptedCredentialIds: [],
    });

    // Valid non-empty array passes and returns true
    assert.equal(
        await bridge.signalAllAcceptedCredentials('winedownwednesday.net', 'dXNlci0x', '["cred_12345","cred-56789"]'),
        true,
    );
    assert.equal(signalCalls.length, 2);
    assert.deepEqual(plain(signalCalls[1].allAcceptedCredentialIds), ['cred_12345', 'cred-56789']);
    console.log('[OK] signalAllAcceptedCredentials strict Base64URL validation, boolean status & empty [] pass verified.');
}

// ── 7. Signal API serialization & coalescing (latest wins, max concurrency = 1) ──
{
    const { bridge, setSignalImpl } = createBridgeSandbox();
    const observed = [];
    const deferreds = [];
    let active = 0;
    let maxConcurrent = 0;

    setSignalImpl((opts) => {
        active += 1;
        maxConcurrent = Math.max(maxConcurrent, active);
        observed.push(opts.allAcceptedCredentialIds);
        const d = makeDeferred();
        deferreds.push(d);
        return d.promise.finally(() => {
            active -= 1;
        });
    });

    const p1 = bridge.signalAllAcceptedCredentials('winedownwednesday.net', 'dXNlci0x', '["credA1"]');
    const p2 = bridge.signalAllAcceptedCredentials('winedownwednesday.net', 'dXNlci0x', '["credB2"]');
    const p3 = bridge.signalAllAcceptedCredentials('winedownwednesday.net', 'dXNlci0x', '["credC3"]');

    await flushMicrotasks();
    assert.equal(observed.length, 1, 'Only first signal should be in flight');
    assert.deepEqual(plain(observed[0]), ['credA1']);
    assert.equal(maxConcurrent, 1);

    // Finish first signal -> latest queued (credC3) wins; credB2 is coalesced away
    deferreds[0].resolve();
    await flushMicrotasks();
    assert.equal(observed.length, 2, 'Queued latest signal should drain after first settles');
    assert.deepEqual(plain(observed[1]), ['credC3']);
    assert.equal(maxConcurrent, 1);

    deferreds[1].resolve();
    const [r1, r2, r3] = await Promise.all([p1, p2, p3]);
    assert.equal(r1, true, 'First delivered signal must resolve true');
    assert.equal(r2, false, 'Coalesced-out intermediate signal must resolve false');
    assert.equal(r3, true, 'Latest delivered signal must resolve true');
    assert.equal(observed.length, 2);
    assert.equal(maxConcurrent, 1);
    console.log('[OK] signalAllAcceptedCredentials serialization & latest-wins coalescing verified.');
}

// ── 8. startRegistration & startAuthentication settle in-flight signal, drop queued signal & block active-ceremony signals ──
{
    let clearedTimers = 0;
    const { bridge, setSignalImpl, setCreateImpl, setGetImpl, createCalls, getCalls } = createBridgeSandbox({
        setTimeout: (fn, ms) => setTimeout(fn, ms),
        clearTimeout: (id) => {
            clearedTimers += 1;
            clearTimeout(id);
        },
    });
    const observedSignals = [];
    let currentDeferred = null;

    setSignalImpl((opts) => {
        observedSignals.push(opts.allAcceptedCredentialIds);
        currentDeferred = makeDeferred();
        return currentDeferred.promise;
    });

    // Registration waits for in-flight signal #1 and drops queued signal #2
    const sig1 = bridge.signalAllAcceptedCredentials('winedownwednesday.net', 'dXNlci0x', '["cred11"]');
    const sig2 = bridge.signalAllAcceptedCredentials('winedownwednesday.net', 'dXNlci0x', '["cred22"]');
    await flushMicrotasks();
    assert.equal(observedSignals.length, 1);

    const createDeferred = makeDeferred();
    setCreateImpl((opts) => {
        createCalls.push(opts);
        return createDeferred.promise;
    });

    const regPromise = bridge.startRegistration(
        'dGVzdC1jaGFsbGVuZ2U', 'winedownwednesday.net', 'WDW', 'dXNlci0x',
        'alice@winedown.app', 'Alice', 60000, 'none', 'platform', 'required', true, 'required',
        JSON.stringify([{ type: 'public-key', alg: -7 }]),
    );
    await flushMicrotasks();
    assert.equal(createCalls.length, 0, 'navigator.credentials.create must wait until in-flight signal settles');

    currentDeferred.resolve();
    const [sig1Delivered, sig2Delivered] = await Promise.all([sig1, sig2]);
    assert.equal(sig1Delivered, true, 'Settled in-flight signal #1 must resolve true');
    assert.equal(sig2Delivered, false, 'Queued signal #2 dropped before ceremony must resolve false');
    await flushMicrotasks();
    assert.equal(createCalls.length, 1, 'navigator.credentials.create must execute once signal settles');
    assert.equal(observedSignals.length, 1, 'Queued signal #2 must be dropped before ceremony');
    assert.ok(clearedTimers >= 1, 'Settle timer must be cleared once in-flight signal resolves');

    // While registration biometric sheet is still active, a background Signal call MUST return false without touching native API
    const midRegSignal = await bridge.signalAllAcceptedCredentials('winedownwednesday.net', 'dXNlci0x', '["credMidReg"]');
    assert.equal(midRegSignal, false, 'Signal during active startRegistration ceremony must return false');
    assert.equal(observedSignals.length, 1, 'Signal during active startRegistration must NOT invoke native Signal API');

    createDeferred.resolve({ id: 'mock-cred-id' });
    await regPromise;

    // Authentication waits for in-flight signal #3, drops queued signal #4, and blocks mid-auth signals
    const sig3 = bridge.signalAllAcceptedCredentials('winedownwednesday.net', 'dXNlci0x', '["cred33"]');
    const sig4 = bridge.signalAllAcceptedCredentials('winedownwednesday.net', 'dXNlci0x', '["cred44"]');
    await flushMicrotasks();
    assert.equal(observedSignals.length, 2);

    const getDeferred = makeDeferred();
    setGetImpl((opts) => {
        getCalls.push(opts);
        return getDeferred.promise;
    });

    const authPromise = bridge.startAuthentication(
        'dGVzdC1jaGFsbGVuZ2U', 'winedownwednesday.net', 60000, 'required', '[]',
    );
    await flushMicrotasks();
    assert.equal(getCalls.length, 0, 'navigator.credentials.get must wait until in-flight signal settles');

    currentDeferred.resolve();
    const [sig3Delivered, sig4Delivered] = await Promise.all([sig3, sig4]);
    assert.equal(sig3Delivered, true);
    assert.equal(sig4Delivered, false);
    await flushMicrotasks();
    assert.equal(getCalls.length, 1, 'navigator.credentials.get must execute once signal settles');
    assert.equal(observedSignals.length, 2, 'Queued signal #4 must be dropped before authentication');

    const midAuthSignal = await bridge.signalAllAcceptedCredentials('winedownwednesday.net', 'dXNlci0x', '["credMidAth"]');
    assert.equal(midAuthSignal, false, 'Signal during active startAuthentication ceremony must return false');
    assert.equal(observedSignals.length, 2, 'Signal during active startAuthentication must NOT invoke native Signal API');

    getDeferred.resolve({ id: 'mock-assertion-id' });
    await authPromise;

    // Once ceremonies finish (_activeCeremonyCount === 0), subsequent Signal calls succeed again
    setSignalImpl(async (opts) => {
        observedSignals.push(opts.allAcceptedCredentialIds);
    });
    const postCeremonySignal = await bridge.signalAllAcceptedCredentials('winedownwednesday.net', 'dXNlci0x', '["credPost"]');
    assert.equal(postCeremonySignal, true, 'Signal after ceremonies finish must succeed');
    assert.equal(observedSignals.length, 3);
    console.log('[OK] startRegistration & startAuthentication signal settle + active-ceremony guard verified.');
}

// ── 9. Bounded settle timeout prevents ceremony deadlock on hung signal ──
{
    const scheduled = [];
    const { bridge, setSignalImpl, createCalls } = createBridgeSandbox({
        setTimeout: (fn, ms) => {
            const id = scheduled.length + 1;
            scheduled.push({ id, fn, ms, cleared: false });
            return id;
        },
        clearTimeout: (id) => {
            const entry = scheduled.find((t) => t.id === id);
            if (entry) entry.cleared = true;
        },
    });
    const hung = makeDeferred();
    setSignalImpl(() => hung.promise);

    // Intentionally leave signal pending forever
    bridge.signalAllAcceptedCredentials('winedownwednesday.net', 'dXNlci0x', '["credHung"]');
    await flushMicrotasks();

    const regPromise = bridge.startRegistration(
        'dGVzdC1jaGFsbGVuZ2U', 'winedownwednesday.net', 'WDW', 'dXNlci0x',
        'alice@winedown.app', 'Alice', 60000, null, null, null, null, null, null,
    );
    await flushMicrotasks();
    assert.equal(createCalls.length, 0);
    assert.equal(scheduled.length, 1);
    assert.equal(scheduled[0].ms, 1500);

    // Fire the 1500ms bounded timeout
    scheduled[0].fn();
    await regPromise;
    assert.equal(createCalls.length, 1, 'startRegistration must proceed after bounded 1500ms settle timeout');
    console.log('[OK] Bounded 1500ms signal settle timeout verified.');
}

// ── 10. Safari SecurityError silent degradation (returns true) vs transient error (returns false) ──
{
    const { bridge, setSignalImpl, logs } = createBridgeSandbox();

    setSignalImpl(async () => {
        const err = new Error('The origin of the document is not authorized for the provided RP ID.');
        err.name = 'SecurityError';
        throw err;
    });
    const safariDelivered = await bridge.signalAllAcceptedCredentials('winedownwednesday.net', 'dXNlci0x', '["credSafari"]');
    assert.equal(safariDelivered, true, 'Permanent Safari SecurityError should resolve true to avoid pointless retries');
    assert.equal(logs.warn.length, 0, 'Safari SecurityError must NOT trigger console.warn');
    assert.equal(logs.debug.length, 1, 'Safari SecurityError should log via console.debug');

    setSignalImpl(async () => {
        const err = new Error('Transient authenticator failure');
        err.name = 'UnknownError';
        throw err;
    });
    const transientDelivered = await bridge.signalAllAcceptedCredentials('winedownwednesday.net', 'dXNlci0x', '["credWarn"]');
    assert.equal(transientDelivered, false, 'Transient error must resolve false so caller can retry');
    assert.equal(logs.warn.length, 1, 'Non-SecurityError failures should still emit console.warn');
    console.log('[OK] Safari SecurityError silent degradation & transient-failure retry signal verified.');
}

// ── 11. Self-hosted vendor bundle integrity, zero external imports & zero jsDelivr refs ──
{
    const vendorDir = path.join(resourcesDir, 'vendor');
    const manifestPath = path.join(vendorDir, 'vendor-manifest.json');
    assert.ok(fs.existsSync(manifestPath), 'vendor/vendor-manifest.json missing');
    const manifest = JSON.parse(fs.readFileSync(manifestPath, 'utf8'));

    for (const [filename, meta] of Object.entries(manifest.files || {})) {
        const fullPath = path.join(vendorDir, filename);
        assert.ok(fs.existsSync(fullPath), `Vendor bundle missing: ${filename}`);
        const buf = fs.readFileSync(fullPath);
        assert.equal(buf.length, meta.bytes, `Byte size mismatch for ${filename}`);
        const actualSha = crypto.createHash('sha256').update(buf).digest('hex');
        assert.equal(actualSha, meta.sha256, `SHA-256 mismatch for ${filename}`);

        const text = buf.toString('utf8');
        if (filename.endsWith('.mjs')) {
            assert.equal(
                /from\s*["'](?:https?:|\/npm\/)/.test(text),
                false,
                `${filename} must be self-contained with 0 external CDN/npm imports`,
            );
            assert.equal(
                /import\s*\(\s*["']https?:/.test(text),
                false,
                `${filename} must not perform dynamic CDN imports`,
            );
        } else {
            new vm.Script(text, { filename });
        }
    }

    const indexHtml = fs.readFileSync(path.join(resourcesDir, 'index.html'), 'utf8');
    assert.equal(indexHtml.includes('cdn.jsdelivr.net'), false, 'index.html must not reference cdn.jsdelivr.net');
    assert.equal(streamBridgeSource.includes('cdn.jsdelivr.net'), false, 'stream-bridge.js.example must not reference cdn.jsdelivr.net');
    assert.ok(streamBridgeSource.includes('/vendor/stream-chat-9.56.1.mjs'), 'stream-bridge.js.example must load /vendor/stream-chat-9.56.1.mjs');
    console.log('[OK] Self-hosted vendor bundles verified (SHA-256, 0 external imports, 0 jsDelivr refs).');
}

// ── 12. StreamBridge tokenProvider runtime contract (initial reuse, coalescing, disconnect guard) ──
{
    let capturedTokenOrProvider = null;
    let connectClientCalls = 0;
    let disconnectClientCalls = 0;
    let forceInitialRefresh = false;

    const fakeClient = {
        userID: null,
        connectUser: async (user, tokenOrProvider) => {
            connectClientCalls += 1;
            fakeClient.userID = user.id;
            capturedTokenOrProvider = tokenOrProvider;
            if (typeof tokenOrProvider === 'function') {
                const tok = await tokenOrProvider();
                assert.ok(tok, 'Initial tokenProvider invocation must yield a token');
                if (forceInitialRefresh) {
                    const refreshed = await tokenOrProvider();
                    assert.ok(refreshed, 'Immediate refresh invocation must yield a token');
                }
            }
        },
        disconnectUser: async () => {
            disconnectClientCalls += 1;
            fakeClient.userID = null;
        },
        on: () => ({ unsubscribe: () => {} }),
        activeChannels: {},
    };

    const windowObj = {
        StreamChat: {
            getInstance: () => fakeClient,
        },
    };
    const sandbox = {
        window: windowObj,
        Set,
        Promise,
        Error,
        Object,
        Array,
        String,
        Boolean,
        console: { log: () => {}, warn: () => {}, error: () => {}, debug: () => {} },
    };
    vm.runInNewContext(streamBridgeSource, sandbox, { filename: 'stream-bridge.js.example' });
    const sBridge = windowObj.wdwStreamBridge;

    // 12a. Initial connect uses userToken without calling Kotlin tokenProvider;
    //      concurrent refresh calls coalesce into a single provider call.
    let providerCalls = 0;
    const refreshDeferred = makeDeferred();
    await sBridge.connectUser('api-key', 'tok-initial', 'user-1', () => {
        providerCalls += 1;
        return refreshDeferred.promise;
    });
    assert.equal(connectClientCalls, 1);
    assert.equal(providerCalls, 0, 'Initial connect must reuse initial userToken without extra HTTP refresh');
    assert.equal(sBridge._connectedToken, 'tok-initial');
    assert.equal(typeof capturedTokenOrProvider, 'function');

    const pRefresh1 = capturedTokenOrProvider();
    const pRefresh2 = capturedTokenOrProvider();
    await flushMicrotasks();
    assert.equal(providerCalls, 1, 'Concurrent Stream token refreshes must coalesce to 1 call');
    refreshDeferred.resolve('tok-refreshed-2');
    const [t1, t2] = await Promise.all([pRefresh1, pRefresh2]);
    assert.equal(t1, 'tok-refreshed-2');
    assert.equal(t2, 'tok-refreshed-2');
    assert.equal(sBridge._connectedToken, 'tok-refreshed-2');

    // 12b. Stale refresh after disconnectUser MUST reject cleanly
    const staleProvider = capturedTokenOrProvider;
    await sBridge.disconnectUser();
    assert.equal(disconnectClientCalls, 1);
    await assert.rejects(() => staleProvider(), /Session closed/);

    // 12c. Refresh occurring mid-initial-connect must NOT be overwritten back to userToken
    forceInitialRefresh = true;
    await sBridge.connectUser('api-key', 'tok-old', 'user-2', async () => 'tok-fresh-during-init');
    assert.equal(sBridge._connectedToken, 'tok-fresh-during-init');
    console.log('[OK] StreamBridge tokenProvider contract verified (initial reuse, coalescing, disconnect guard).');
}

console.log('All wdw-web JS bridge syntax and contract checks passed.');
