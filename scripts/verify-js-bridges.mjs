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
    'legal/legal.js',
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

// ── 11. Self-hosted vendor bundle integrity, exports, lockfile, zero external imports & zero CDN refs ──
{
    const vendorDir = path.join(resourcesDir, 'vendor');
    const manifestPath = path.join(__dirname, 'vendor-manifest.json');
    const lockfilePath = path.join(__dirname, 'vendor-build', 'package-lock.json');
    assert.ok(fs.existsSync(manifestPath), 'scripts/vendor-manifest.json missing');
    assert.equal(
        fs.existsSync(path.join(vendorDir, 'vendor-manifest.json')),
        false,
        'vendor-manifest.json must live under scripts/ (never inside public resources/vendor/)',
    );
    assert.ok(fs.existsSync(lockfilePath), 'scripts/vendor-build/package-lock.json missing');

    const manifest = JSON.parse(fs.readFileSync(manifestPath, 'utf8'));
    const actualLockSha = crypto.createHash('sha256').update(fs.readFileSync(lockfilePath)).digest('hex');
    assert.equal(
        manifest.lockfileSha256,
        actualLockSha,
        'vendor-manifest.json lockfileSha256 mismatch with scripts/vendor-build/package-lock.json',
    );

    const manifestEntries = Object.entries(manifest.files || {});
    assert.equal(manifestEntries.length, 2, 'Expected exactly 2 self-hosted vendor bundles in manifest');
    const diskFiles = fs.readdirSync(vendorDir).sort();
    assert.deepEqual(
        diskFiles,
        manifestEntries.map(([name]) => name).sort(),
        'resources/vendor/ directory must match scripts/vendor-manifest.json exactly (no orphaned files)',
    );

    let streamVendorFile = null;
    let qrVendorFile = null;

    for (const [filename, meta] of manifestEntries) {
        if (meta.package === 'stream-chat') streamVendorFile = filename;
        if (meta.package === 'qr-code-styling') qrVendorFile = filename;

        const fullPath = path.join(vendorDir, filename);
        assert.ok(fs.existsSync(fullPath), `Vendor bundle missing: ${filename}`);
        const buf = fs.readFileSync(fullPath);
        assert.equal(buf.length, meta.bytes, `Byte size mismatch for ${filename}`);
        const actualSha = crypto.createHash('sha256').update(buf).digest('hex');
        assert.equal(actualSha, meta.sha256, `SHA-256 mismatch for ${filename}`);

        const text = buf.toString('utf8');
        assert.equal(
            /\/\/[#@]\s*sourceMappingURL=/.test(text),
            false,
            `${filename} must not contain dangling sourceMappingURL directives`,
        );
        assert.equal(
            /\beval\s*\(|\bnew\s+Function\b/.test(text),
            false,
            `${filename} must not invoke eval() or new Function() under enforcing CSP`,
        );

        if (filename.endsWith('.mjs')) {
            assert.equal(
                /(?:^|[;}\n])\s*(?:import|export)\s+[^;\n]*\bfrom\s*["']/.test(text),
                false,
                `${filename} must be self-contained with 0 static external/relative imports`,
            );
            assert.equal(
                /(?:^|[;}\n])\s*import\s*["']/.test(text),
                false,
                `${filename} must have 0 side-effect imports`,
            );
            assert.equal(
                /\bimport\s*\(/.test(text),
                false,
                `${filename} must not perform dynamic import() calls`,
            );
            const prevWindow = globalThis.window;
            const prevSelf = globalThis.self;
            globalThis.window = globalThis;
            globalThis.self = globalThis;
            let mod;
            try {
                mod = await import(new URL(`file://${fullPath}`).href);
            } finally {
                if (prevWindow === undefined) delete globalThis.window;
                else globalThis.window = prevWindow;
                if (prevSelf === undefined) delete globalThis.self;
                else globalThis.self = prevSelf;
            }
            assert.equal(typeof mod.StreamChat, 'function', `${filename} must export StreamChat constructor`);
            assert.equal(typeof mod.StreamChat.getInstance, 'function', `${filename} must expose StreamChat.getInstance`);
            const probeClient = new mod.StreamChat('verify-key', { browser: true });
            assert.equal(probeClient.browser, true);
            assert.equal(probeClient.baseURL, 'https://chat.stream-io-api.com');
        } else {
            const qrWin = { document: { createElement: () => ({}) }, navigator: { userAgent: '' } };
            qrWin.window = qrWin;
            qrWin.self = qrWin;
            vm.runInNewContext(text, qrWin, { filename });
            assert.equal(
                typeof qrWin.QRCodeStyling,
                'function',
                `${filename} must register window.QRCodeStyling constructor`,
            );
        }
    }

    assert.ok(streamVendorFile && qrVendorFile, 'Both stream-chat and qr-code-styling must be in manifest');

    // Scan resources + Kotlin sources for banned third-party CDN hosts & exact manifest filenames
    const bannedCdns = ['cdn.jsdelivr.net', 'unpkg.com', 'cdnjs.cloudflare.com', 'esm.sh'];
    const walkFiles = (dir, exts) => {
        const out = [];
        for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
            const full = path.join(dir, entry.name);
            if (entry.isDirectory()) {
                if (entry.name === 'vendor') continue;
                out.push(...walkFiles(full, exts));
            } else if (exts.some((ext) => entry.name.endsWith(ext))) {
                out.push(full);
            }
        }
        return out;
    };
    const scanTargets = [
        ...walkFiles(resourcesDir, ['.html', '.js', '.example', '.css']),
        ...walkFiles(path.join(repoRoot, 'composeApp', 'src', 'wasmJsMain', 'kotlin'), ['.kt']),
    ];
    for (const file of scanTargets) {
        const txt = fs.readFileSync(file, 'utf8');
        for (const cdn of bannedCdns) {
            assert.equal(
                txt.includes(cdn),
                false,
                `Banned third-party CDN "${cdn}" found in ${path.relative(repoRoot, file)}`,
            );
        }
    }

    const qrDialogSource = fs.readFileSync(
        path.join(
            repoRoot,
            'composeApp',
            'src',
            'wasmJsMain',
            'kotlin',
            'net',
            'winedownwednesday',
            'web',
            'composables',
            'QrCodeDialog.kt',
        ),
        'utf8',
    );
    assert.ok(
        streamBridgeSource.includes(`/vendor/${streamVendorFile}`),
        `stream-bridge.js.example must load /vendor/${streamVendorFile}`,
    );
    assert.ok(
        qrDialogSource.includes(`/vendor/${qrVendorFile}`),
        `QrCodeDialog.kt must load /vendor/${qrVendorFile}`,
    );
    console.log('[OK] Self-hosted vendor bundles, lockfile, exports & zero-CDN scans verified.');
}

// ── 12. StreamBridge tokenProvider, fresh-instance isolation, burst reuse & disconnect-abort contract ──
{
    let capturedTokenOrProvider = null;
    let constructedClients = [];
    let connectClientCalls = 0;
    let disconnectClientCalls = 0;
    let forceInitialRefresh = false;
    let nextConnectReject = null;
    let pendingConnectDeferred = null;

    class FakeStreamChat {
        static getInstance() {
            throw new Error('StreamBridge must construct new StreamChat(apiKey), not singleton getInstance()');
        }
        constructor(apiKey) {
            this.apiKey = apiKey;
            this.userID = null;
            this.wsConnection = { isHealthy: true };
            this.activeChannels = {};
            this.disconnected = false;
            constructedClients.push(this);
        }
        async connectUser(user, tokenOrProvider) {
            connectClientCalls += 1;
            this.userID = user.id;
            capturedTokenOrProvider = tokenOrProvider;
            if (pendingConnectDeferred) {
                const d = pendingConnectDeferred;
                pendingConnectDeferred = null;
                await d.promise;
            }
            if (nextConnectReject) {
                const err = nextConnectReject;
                nextConnectReject = null;
                throw err;
            }
            if (typeof tokenOrProvider === 'function') {
                const tok = await tokenOrProvider();
                assert.ok(tok, 'Initial tokenProvider invocation must yield a token');
                if (forceInitialRefresh) {
                    const refreshed = await tokenOrProvider();
                    assert.ok(refreshed, 'Immediate refresh invocation must yield a token');
                }
            }
        }
        async disconnectUser() {
            this.disconnected = true;
            disconnectClientCalls += 1;
            this.userID = null;
        }
        on() {
            return { unsubscribe: () => {} };
        }
    }

    const windowObj = { StreamChat: FakeStreamChat };
    let nowMs = 1_700_000_000_000;
    const sandbox = {
        window: windowObj,
        Set,
        Promise,
        Error,
        Object,
        Array,
        String,
        Boolean,
        Date: { now: () => nowMs },
        setTimeout,
        clearTimeout,
        console: { log: () => {}, warn: () => {}, error: () => {}, debug: () => {} },
    };
    vm.runInNewContext(streamBridgeSource, sandbox, { filename: 'stream-bridge.js.example' });
    const sBridge = windowObj.wdwStreamBridge;

    // 12a. Fresh client per connect, initial token reuse, coalescing & 10s burst reuse
    let providerCalls = 0;
    const refreshDeferred = makeDeferred();
    await sBridge.connectUser('api-key', 'tok-initial', 'user-1', () => {
        providerCalls += 1;
        return refreshDeferred.promise;
    });
    assert.equal(constructedClients.length, 1, 'Expected fresh new StreamChat(apiKey) instance');
    assert.equal(connectClientCalls, 1);
    assert.equal(providerCalls, 0, 'Initial connect must reuse initial userToken without extra HTTP refresh');
    assert.equal(sBridge._connectedToken, 'tok-initial');

    const pRefresh1 = capturedTokenOrProvider();
    const pRefresh2 = capturedTokenOrProvider();
    await flushMicrotasks();
    assert.equal(providerCalls, 1, 'Concurrent Stream token refreshes must coalesce to 1 call');
    refreshDeferred.resolve('tok-refreshed-2');
    const [t1, t2] = await Promise.all([pRefresh1, pRefresh2]);
    assert.equal(t1, 'tok-refreshed-2');
    assert.equal(t2, 'tok-refreshed-2');
    assert.equal(sBridge._connectedToken, 'tok-refreshed-2');

    // Staggered retry 3s later must reuse just-refreshed token without hammering backend
    nowMs += 3_000;
    const burstReused = await capturedTokenOrProvider();
    assert.equal(burstReused, 'tok-refreshed-2');
    assert.equal(providerCalls, 1, 'Staggered retry within 10s must reuse fresh token');

    // Repeat connectUser on healthy provider-managed socket is a no-op
    await sBridge.connectUser('api-key', 'tok-stale-replay', 'user-1', async () => 'unused');
    assert.equal(connectClientCalls, 1, 'Healthy tokenProvider socket must not be torn down on replay');
    assert.equal(sBridge._connectedToken, 'tok-refreshed-2');

    // 12b. Stale refresh after disconnectUser MUST reject cleanly
    const staleProvider = capturedTokenOrProvider;
    await sBridge.disconnectUser();
    assert.equal(disconnectClientCalls, 1);
    await assert.rejects(() => staleProvider(), /Session closed/);

    // 12c. Failed connectUser MUST bump _connectGeneration & reject orphaned tokenProvider
    nextConnectReject = new Error('WS handshake failed');
    await assert.rejects(
        () => sBridge.connectUser('api-key', 'tok-fail', 'user-fail', async () => 'tok-orphan'),
        /WS handshake failed/,
    );
    assert.equal(sBridge.initialized, false);
    assert.equal(sBridge.client, null);
    await assert.rejects(() => capturedTokenOrProvider(), /Session closed/);

    // 12d. disconnectUser immediately aborts in-flight connectUser before _opQueue finishes
    const hangDeferred = makeDeferred();
    pendingConnectDeferred = hangDeferred;
    const hangingConnect = sBridge.connectUser('api-key', 'tok-hang', 'user-hang', async () => 'tok-2');
    await flushMicrotasks();
    const connectingInstance = constructedClients[constructedClients.length - 1];
    const disconnectPromise = sBridge.disconnectUser();
    assert.equal(
        connectingInstance.disconnected,
        true,
        'disconnectUser() must immediately abort in-flight _connectingClient before waiting on _opQueue',
    );
    hangDeferred.resolve();
    const [hangRes] = await Promise.allSettled([hangingConnect, disconnectPromise]);
    assert.equal(hangRes.status, 'rejected', 'Aborted in-flight connectUser must reject cleanly');
    assert.equal(sBridge.client, null);
    assert.equal(sBridge.initialized, false);

    // 12e. Refresh occurring mid-initial-connect must NOT be overwritten back to userToken
    forceInitialRefresh = true;
    await sBridge.connectUser('api-key', 'tok-old', 'user-2', async () => 'tok-fresh-during-init');
    assert.equal(sBridge._connectedToken, 'tok-fresh-during-init');
    assert.ok(constructedClients.length >= 4, 'Each connect must allocate an isolated StreamChat instance');
    console.log('[OK] StreamBridge lifecycle contract verified (fresh instance, coalescing, 10s burst reuse, abort, fail guard).');
}

// ── 13. Service Worker (sw.js) /vendor/ & .mjs MIME validation contract ──
{
    const swSource = fs.readFileSync(path.join(resourcesDir, 'sw.js'), 'utf8');
    const swSelf = {
        location: { origin: 'https://winedown.app' },
        addEventListener: () => {},
        importScripts: () => {},
    };
    const swSandbox = {
        self: swSelf,
        URL,
        Set,
        Promise,
        Response: class {},
        console: { log: () => {}, warn: () => {}, error: () => {} },
    };
    vm.runInNewContext(
        swSource + '\n;self.__testExports = { isStaticAppAsset, isValidStaticResponse, isBypassedNavPath };',
        swSandbox,
        { filename: 'sw.js' },
    );
    const { isStaticAppAsset, isValidStaticResponse, isBypassedNavPath } = swSelf.__testExports;
    const mkResp = (status, ct, redirected = false) => ({
        status,
        redirected,
        type: 'basic',
        headers: { get: (k) => (k.toLowerCase() === 'content-type' ? ct : null) },
    });

    assert.equal(isStaticAppAsset(new URL('https://winedown.app/vendor/stream-chat-9.56.1.mjs')), true);
    assert.equal(isStaticAppAsset(new URL('https://winedown.app/vendor/qr-code-styling-1.9.2.min.js')), true);
    assert.equal(
        isStaticAppAsset(new URL('https://winedown.app/vendor/vendor-manifest.json')),
        false,
        'sw.js must not cache non-JS/MJS files under /vendor/',
    );
    assert.equal(isStaticAppAsset(new URL('https://winedown.app/chunk.mjs?v=1.21.1')), true);

    const mjsUrl = new URL('https://winedown.app/vendor/stream-chat-9.56.1.mjs');
    assert.equal(isValidStaticResponse(mjsUrl, mkResp(200, 'text/javascript; charset=utf-8')), true);
    assert.equal(isValidStaticResponse(mjsUrl, mkResp(200, 'application/javascript')), true);
    assert.equal(isValidStaticResponse(mjsUrl, mkResp(200, 'text/html; charset=utf-8')), false);
    assert.equal(isValidStaticResponse(mjsUrl, mkResp(200, 'application/octet-stream')), false);
    assert.equal(isValidStaticResponse(mjsUrl, mkResp(200, 'text/javascript', true)), false);

    assert.equal(isBypassedNavPath('/privacy'), true, 'sw.js must bypass /privacy navigations');
    assert.equal(isBypassedNavPath('/privacy/'), true, 'sw.js must bypass /privacy/ navigations');
    assert.equal(isBypassedNavPath('/delete-account'), true, 'sw.js must bypass /delete-account navigations');
    assert.equal(isBypassedNavPath('/delete-account/'), true, 'sw.js must bypass /delete-account/ navigations');
    assert.equal(isBypassedNavPath('/terms'), true, 'sw.js must bypass /terms navigations');
    assert.equal(isBypassedNavPath('/terms/'), true, 'sw.js must bypass /terms/ navigations');
    assert.equal(isBypassedNavPath('/legal/privacy.html'), true, 'sw.js must bypass /legal/* navigations');
    assert.equal(isBypassedNavPath('/share/event/1'), true, 'sw.js must bypass /share/* navigations');
    assert.equal(isBypassedNavPath('/'), false, 'sw.js must still handle root SPA navigations');
    assert.equal(isStaticAppAsset(new URL('https://winedown.app/legal/legal.css?v=1.24.0')), true);
    assert.equal(isStaticAppAsset(new URL('https://winedown.app/legal/legal.js?v=1.24.0')), true);
    console.log('[OK] Service Worker /vendor/ routing, .mjs MIME validation, and legal navigation bypass verified.');
}

// ── 14. StreamBridge Bubbly Chat Parity contract (HTTPS, previews, polls, voice, mute, search, jump) ──
{
    const pollCalls = [];
    const sentPayloads = [];
    const queryCalls = [];
    const deletedImages = [];
    let lastSearchChannelFilter = null;
    let channelLookupIds = [];
    let clearMessagesCalls = 0;
    let muteCalls = 0;
    let unmuteCalls = 0;
    let stopTrackCalls = 0;
    let audioPausedCount = 0;
    let uploadFailOnCall = 0;
    let uploadCallCount = 0;
    let sendMessageFailNext = null;

    const fakePoll = {
        id: 'poll-1',
        name: 'Next pour?',
        voting_visibility: 'public',
        enforce_unique_vote: true,
        allow_user_suggested_options: true,
        allow_answers: true,
        is_closed: false,
        vote_count: 1,
        created_by_id: 'user-1',
        options: [{ id: 'opt-1', text: 'Pinot' }, { id: 'opt-2', text: 'Syrah' }],
        vote_counts_by_option: { 'opt-1': 1 },
        own_votes: [{ id: 'vote-1', option_id: 'opt-1', user_id: 'user-1' }],
        latest_answers: [],
    };
    const updatedPoll = {
        ...fakePoll,
        vote_count: 2,
        vote_counts_by_option: { 'opt-1': 2 },
    };

    const baseMessages = [
        {
            id: 'm-1',
            text: 'Old msg',
            created_at: '2026-12-10T11:00:00.000Z',
            user: { id: 'u-a', name: 'Alice', image: 'https://winedown.app/a.jpg' },
            attachments: [
                { type: 'wdw_wine', name: 'Merlot', image_url: 'https://winedown.app/m.jpg' },
                { type: 'image', image_url: 'https://winedown.app/p1.jpg' },
            ],
        },
        {
            id: 'm-2',
            text: 'Latest msg',
            created_at: '2026-12-10T12:10:00.000Z',
            user: { id: 'u-b', name: 'Bob', image: 'http://insecure.example/b.jpg' },
            poll_id: 'poll-1',
            poll: fakePoll,
            attachments: [
                { type: 'image', image_url: 'https://winedown.app/p2.jpg' },
                { type: 'voiceRecording', asset_url: 'https://cdn.stream-io-cdn.com/v.m4a', duration: 12 },
            ],
        },
    ];

    const fakeChannel = {
        id: 'wdw-community',
        cid: 'messaging:wdw-community',
        initialized: true,
        data: {
            id: 'wdw-community',
            name: 'Community Lounge',
            member_count: 3,
            last_message_at: '2026-12-10T12:10:00.000Z',
            own_capabilities: ['pin-message', 'send-message'],
        },
        state: {
            messages: [...baseMessages],
            latestMessages: [{ id: 'm-2' }],
            clearMessages: () => {
                clearMessagesCalls += 1;
                fakeChannel.state.messages = [];
            },
            members: {
                'user-1': { user: { id: 'user-1', name: 'Chris', online: true } },
                'u-a': { user: { id: 'u-a', name: 'Alice', online: false } },
            },
            read: {
                'user-1': { last_read: '2026-12-10T11:00:00.000Z', last_read_message_id: 'm-1', unread_messages: 1 },
                'u-a': { last_read: '2026-12-10T12:10:00.000Z', last_read_message_id: 'm-2', user: { id: 'u-a', name: 'Alice', image: 'https://winedown.app/a.jpg' } },
            },
            unreadCount: 1,
        },
        muteStatus: () => ({ muted: muteCalls > unmuteCalls }),
        mute: async () => { muteCalls += 1; },
        unmute: async () => { unmuteCalls += 1; },
        watch: async () => {
            fakeChannel.state.messages = [...baseMessages];
            return { messages: fakeChannel.state.messages };
        },
        sendImage: async (file) => {
            uploadCallCount += 1;
            if (uploadFailOnCall > 0 && uploadCallCount === uploadFailOnCall) {
                throw new Error('Simulated upload failure');
            }
            return { file: `https://cdn.stream-io-cdn.com/up-${uploadCallCount}-${file.name}` };
        },
        deleteImage: async (url) => {
            deletedImages.push(url);
        },
        sendMessage: async (payload) => {
            if (sendMessageFailNext) {
                const err = sendMessageFailNext;
                sendMessageFailNext = null;
                throw err;
            }
            sentPayloads.push(payload);
            return {
                message: {
                    id: 'sent-' + sentPayloads.length,
                    text: payload.text || '',
                    attachments: payload.attachments || [],
                    poll_id: payload.poll_id || '',
                    poll: payload.poll_id ? fakePoll : null,
                    created_at: '2026-12-10T12:15:00.000Z',
                    user: { id: 'user-1', name: 'Chris' },
                },
            };
        },
        query: async (opts, messageSetToAddToIfDoesNotExist) => {
            queryCalls.push([opts, messageSetToAddToIfDoesNotExist]);
            if (opts?.messages?.id_around === 'm-1') {
                return { messages: [baseMessages[0]] };
            }
            fakeChannel.state.messages = [...baseMessages];
            return { messages: fakeChannel.state.messages };
        },
    };

    class ParityStreamChat {
        constructor(apiKey) {
            this.apiKey = apiKey;
            this.userID = null;
            this.user = { id: 'user-1', isTestUser: false };
            this.wsConnection = { isHealthy: true };
            this.activeChannels = { 'messaging:wdw-community': fakeChannel };
            this.mutedChannels = [];
        }
        async connectUser(user) { this.userID = user.id; this.user.id = user.id; }
        async disconnectUser() { this.userID = null; }
        on() { return { unsubscribe: () => {} }; }
        channel(type, id) {
            channelLookupIds.push(id);
            return id === 'wdw-community' ? fakeChannel : null;
        }
        async createPoll(cfg) { pollCalls.push(['createPoll', cfg]); return { poll: fakePoll }; }
        async castPollVote(msgId, pollId, vote) { pollCalls.push(['castPollVote', msgId, pollId, vote]); return { poll: updatedPoll }; }
        async removePollVote(msgId, pollId, voteId) { pollCalls.push(['removePollVote', msgId, pollId, voteId]); return { poll: fakePoll }; }
        async createPollOption(pollId, opt) { pollCalls.push(['createPollOption', pollId, opt]); return { poll: fakePoll }; }
        async addPollAnswer(msgId, pollId, txt) { pollCalls.push(['addPollAnswer', msgId, pollId, txt]); return { poll: fakePoll }; }
        async closePoll(pollId) { pollCalls.push(['closePoll', pollId]); return { poll: { ...fakePoll, is_closed: true } }; }
        async deletePoll(pollId) { pollCalls.push(['deletePoll', pollId]); return {}; }
        async getPoll(pollId) {
            const last = pollCalls[pollCalls.length - 1];
            return { poll: last && last[0] === 'castPollVote' ? updatedPoll : fakePoll };
        }
        async search(channelFilter) {
            lastSearchChannelFilter = channelFilter;
            return {
                results: [
                    { message: { id: 'hit-ok', text: 'Great Merlot', cid: 'messaging:wdw-community', user: { id: 'u-a', name: 'Alice', isTestUser: false }, created_at: '2026-12-10T12:00:00.000Z' } },
                    { message: { id: 'hit-unwatched', text: 'Unwatched hit', cid: 'messaging:dm-unwatched', user: { id: 'u-c', name: 'Cara', isTestUser: false }, created_at: '2026-12-10T12:01:00.000Z' } },
                    { message: { id: 'hit-test-user', text: 'Leak from test user', cid: 'messaging:wdw-community', user: { id: 'u-t2', name: 'QA', isTestUser: true }, created_at: '2026-12-10T12:02:00.000Z' } },
                    { message: { id: 'hit-test', text: 'Leak from test', cid: 'messaging:wdw-community-test', user: { id: 'u-t', name: 'Tester' }, created_at: '2026-12-10T12:00:00.000Z' } },
                    { message: { id: 'hit-del', text: 'Deleted user', cid: 'messaging:wdw-community', user: { id: 'deleted-user-99', name: 'Ghost' }, created_at: '2026-12-10T12:00:00.000Z' } },
                ],
            };
        }
    }

    let pendingGumDeferred = null;
    const fakeMediaRecorder = class {
        static isTypeSupported(t) { return t === 'audio/mp4'; }
        constructor() { this.state = 'inactive'; }
        start() { this.state = 'recording'; }
        stop() { this.state = 'inactive'; }
    };
    const pWin = { StreamChat: ParityStreamChat, MediaRecorder: fakeMediaRecorder };
    const pSandbox = {
        window: pWin,
        navigator: {
            mediaDevices: {
                getUserMedia: () => {
                    if (pendingGumDeferred) return pendingGumDeferred.promise;
                    return Promise.reject(new Error('No mic configured'));
                },
            },
        },
        MediaRecorder: fakeMediaRecorder,
        URL,
        Set,
        Map,
        Promise,
        Error,
        Object,
        Array,
        String,
        Number,
        Boolean,
        Math,
        JSON,
        Date,
        setTimeout,
        clearTimeout,
        clearInterval,
        console: { log: () => {}, warn: () => {}, error: () => {}, debug: () => {} },
    };
    vm.runInNewContext(streamBridgeSource, pSandbox, { filename: 'stream-bridge.js.example' });
    const pb = pWin.wdwStreamBridge;
    await pb.connectUser('k', 'tok', 'user-1');

    // 14a. Strict HTTPS validation (rejects userinfo, backslash, loopback, control/BiDi)
    assert.equal(pb._isSafeHttpsUrl('https://winedown.app/x.png'), true);
    assert.equal(pb._isSafeHttpsUrl('http://winedown.app/x.png'), false);
    assert.equal(pb._isSafeHttpsUrl('javascript:alert(1)'), false);
    assert.equal(pb._isSafeHttpsUrl('https://winedown.app@evil.com/x.png'), false);
    assert.equal(pb._isSafeHttpsUrl('https://evil.com\\@winedown.app/x.png'), false);
    assert.equal(pb._isSafeHttpsUrl('https://127.0.0.1/x.png'), false);
    assert.equal(pb._isSafeHttpsUrl('https://0.0.0.0/x.png'), false);
    assert.equal(pb._isSafeHttpsUrl('https://foo.localhost/x.png'), false);
    assert.equal(pb._isSafeHttpsUrl('https://example..com/x.png'), false);
    assert.equal(pb._isSafeHttpsUrl('https://winedown.app/\u202Ex.png'), false);
    assert.equal(pb._sanitizeImageUrl('http://insecure.example/x.png'), '');

    // 14b. Cross-platform channel last-message previews + non-string & bad-Date hardening
    assert.equal(pb._formatLastMessagePreview({ poll: { name: 'Next wine?' } }), '📊 Poll: Next wine?');
    assert.equal(pb._formatLastMessagePreview({ attachments: [{ type: 'voiceRecording', duration: 65 }] }), '🎤 Voice note (1:05)');
    assert.equal(pb._formatLastMessagePreview({ attachments: [{ type: 'wdw_wine', name: 'Merlot' }] }), '🍷 Merlot');
    assert.equal(pb._formatLastMessagePreview({ attachments: [{ type: 'wdw_event', name: 'Tasting' }] }), '📅 Tasting');
    assert.equal(pb._formatLastMessagePreview({ attachments: [{ type: 'image' }, { type: 'image' }] }), '📷 2 photos');
    assert.equal(pb._asString(12345), '12345');
    assert.equal(pb._asString({ bad: 1 }), '');
    assert.equal(pb._asString(null), '');
    assert.equal(pb._safeIso(new Date('not-a-date')), '');

    // 14c. Channel snapshot maps capabilities, readStates, muted, ownLastReadMessageId
    const snap = pb.getChannelSnapshot('wdw-community');
    assert.ok(snap, 'getChannelSnapshot must return mapped channel');
    assert.equal(snap.ownLastReadMessageId, 'm-1');
    assert.deepEqual(plain(JSON.parse(snap.ownCapabilities)), ['pin-message', 'send-message']);
    assert.equal(JSON.parse(snap.readStates).length, 1);

    // 14d. sendCustomAttachmentMessage allowlist + sendImageMessages SVG block, parentId/quotedMessageId & orphan cleanup
    assert.equal(
        await pb.sendCustomAttachmentMessage('wdw-community', JSON.stringify({ type: 'evil_card', name: 'X' })),
        null,
        'Unsupported custom attachment type must be rejected',
    );
    assert.equal(
        await pb.sendCustomAttachmentMessage('wdw-community', '[1,2,3]'),
        null,
        'JSON array attachment must be rejected',
    );
    await pb.sendCustomAttachmentMessage(
        'wdw-community',
        JSON.stringify({ type: 'wdw_wine', name: 'Cab', image_url: 'http://bad', title_link: 'https://bad', og_scrape_url: 'https://bad' }),
        'p-1',
        'q-1',
    );
    const customPayload = sentPayloads[sentPayloads.length - 1];
    assert.equal(customPayload.attachments[0].title_link, undefined, 'title_link must be stripped');
    assert.equal(customPayload.attachments[0].og_scrape_url, undefined, 'og_scrape_url must be stripped');
    assert.equal(customPayload.attachments[0].image_url, '', 'non-HTTPS image_url must be sanitized to empty');
    assert.equal(customPayload.parent_id, 'p-1');
    assert.equal(customPayload.quoted_message_id, 'q-1');

    // Reject image/svg+xml in sendImageMessages
    assert.equal(
        await pb.sendImageMessages('wdw-community', '', [{ name: 'xss.svg', type: 'image/svg+xml', size: 100 }], null, null),
        null,
        'image/svg+xml must be rejected by sendImageMessages',
    );
    // Cleanly separate parentId vs quotedMessageId
    await pb.sendImageMessages(
        'wdw-community',
        'Caption',
        [{ name: 'a.jpg', type: 'image/jpeg', size: 100 }],
        null,
        'quote-9',
    );
    const imgPayload = sentPayloads[sentPayloads.length - 1];
    assert.equal(imgPayload.parent_id, undefined, 'quotedMessageId must not leak into parent_id');
    assert.equal(imgPayload.quoted_message_id, 'quote-9');
    // Orphan image cleanup on mid-batch upload failure
    uploadCallCount = 0;
    uploadFailOnCall = 2;
    assert.equal(
        await pb.sendImageMessages(
            'wdw-community',
            '',
            [
                { name: 'ok.jpg', type: 'image/jpeg', size: 100 },
                { name: 'boom.jpg', type: 'image/jpeg', size: 100 },
            ],
            null,
            null,
        ),
        null,
        'Batch failure must return null after cleaning up orphans',
    );
    assert.equal(deletedImages.length, 1, 'Previously uploaded orphan images must be deleted on batch failure');
    uploadFailOnCall = 0;

    // 14e. Poll API methods use exact Stream v9 client arg order & _pollSnapshots survive stale fast-path getMessages()
    await pb.createPollMessage('wdw-community', JSON.stringify({ name: 'Next pour?', options: [{ text: 'A' }, { text: 'B' }] }));
    await pb.castPollVote('m-2', 'poll-1', 'opt-1');
    const cachedMsgsAfterVote = await pb.getMessages('wdw-community', 30);
    const pollMsgAfterVote = cachedMsgsAfterVote.find((m) => m.id === 'm-2');
    assert.equal(
        JSON.parse(pollMsgAfterVote.poll).vote_count,
        2,
        '_pollSnapshots must override stale channel.state.messages poll cache on fast-path getMessages()',
    );
    await pb.removePollVote('msg-1', 'poll-1', 'vote-1');
    await pb.createPollOption('poll-1', 'Malbec');
    await pb.addPollAnswer('msg-1', 'poll-1', 'Sounds great');
    await pb.closePoll('poll-1');
    assert.deepEqual(plain(pollCalls.map((c) => c[0])), [
        'createPoll', 'castPollVote', 'removePollVote', 'createPollOption', 'addPollAnswer', 'closePoll',
    ]);
    assert.equal(pollCalls[1][1], 'm-2');
    assert.equal(pollCalls[1][2], 'poll-1');
    assert.deepEqual(plain(pollCalls[1][3]), { option_id: 'opt-1' });
    assert.equal(pollCalls[3][1], 'poll-1');

    // Orphan-poll cleanup when channel.sendMessage rejects (e.g. polls disabled on channel type)
    sendMessageFailNext = new Error('polls not enabled for this channel');
    await assert.rejects(
        () => pb.createPollMessage('wdw-community', JSON.stringify({ name: 'Orphan?', options: [{ text: 'X' }, { text: 'Y' }] })),
        /polls not enabled for this channel/,
    );
    assert.equal(
        pollCalls.some((c) => c[0] === 'deletePoll' && c[1] === 'poll-1'),
        true,
        'createPollMessage must call client.deletePoll(pollId) to clean up orphaned polls when sendMessage fails',
    );
    assert.equal(pb._pollSnapshots.has('poll-1'), false, 'Orphaned poll snapshot must be evicted on sendMessage failure');

    // 14f. Mute/unmute, getChannelMedia (with userId), searchMessages isolation + read-only _findActiveChannel
    assert.equal(await pb.muteChannel('wdw-community'), true);
    assert.equal(pb.getChannelSnapshot('wdw-community').muted, true);
    assert.equal(await pb.unmuteChannel('wdw-community'), true);
    assert.equal(pb.getChannelSnapshot('wdw-community').muted, false);

    const media = pb.getChannelMedia('wdw-community');
    assert.equal(media.length, 2, 'getChannelMedia must include only photo/GIF attachments');
    assert.equal(media[0].url, 'https://winedown.app/p2.jpg', 'getChannelMedia must be newest-first');
    assert.equal(media[0].userId, 'u-b', 'getChannelMedia must expose userId for blocked-user filtering');
    assert.equal(media[1].url, 'https://winedown.app/p1.jpg');
    assert.equal(media[1].userId, 'u-a');

    channelLookupIds = [];
    const hits = await pb.searchMessages('Merlot');
    assert.equal(
        lastSearchChannelFilter.id,
        undefined,
        'searchMessages must NOT send restricted $ne id operator to Stream /search (HTTP 400)',
    );
    assert.deepEqual(
        plain(lastSearchChannelFilter.members),
        { $in: ['user-1'] },
        'searchMessages must scope channelFilter by members.$in',
    );
    assert.equal(
        channelLookupIds.includes('dm-unwatched'),
        false,
        'searchMessages must use read-only _findActiveChannel and never mutate activeChannels',
    );
    assert.equal(hits.length, 2, 'searchMessages must filter wdw-community-test, isTestUser mismatch & deleted-user-*');
    assert.equal(hits[0].messageId, 'hit-ok');
    assert.equal(hits[1].messageId, 'hit-unwatched');

    // 14g. getMessagesAround passes "new" set & marks _jumpedChannels; getMessages/loadLatestMessages clear & restore latest
    queryCalls.length = 0;
    clearMessagesCalls = 0;
    const around = await pb.getMessagesAround('wdw-community', 'm-1', 25);
    assert.equal(around.hasMoreNewer, true, 'Jumping to older message must set hasMoreNewer = true');
    assert.equal(around.messages.length, 1);
    assert.equal(queryCalls[0][1], 'new', 'getMessagesAround must pass "new" 2nd arg to channel.query()');
    // Calling getMessages while jumped must force clearMessages + latest query
    const restoredViaGet = await pb.getMessages('wdw-community', 25);
    assert.equal(clearMessagesCalls, 1, 'getMessages on a jumped channel must call state.clearMessages()');
    assert.equal(restoredViaGet.length, 2);
    const latest = await pb.loadLatestMessages('wdw-community');
    assert.equal(latest.length, 2);
    assert.equal(clearMessagesCalls, 2, 'loadLatestMessages must call state.clearMessages()');

    // 14h. Waveform resampler, late getUserMedia cancel track-leak guard & disconnectUser cleanup
    assert.equal(pb._resampleWaveform20([]).length, 20);
    assert.equal(pb._resampleWaveform20([0.2, 0.8]).length, 20);
    assert.equal(pb._resampleWaveform20(Array.from({ length: 60 }, (_, i) => i / 60)).length, 20);

    let leakedTrackStops = 0;
    pendingGumDeferred = makeDeferred();
    const startRecPromise = pb.startVoiceRecording(() => {});
    pb.cancelVoiceRecording();
    pendingGumDeferred.resolve({ getTracks: () => [{ stop: () => { leakedTrackStops += 1; } }] });
    await assert.rejects(() => startRecPromise, /Voice recording cancelled/, 'Cancelled getUserMedia must reject cleanly');
    assert.equal(leakedTrackStops, 1, 'Cancelled getUserMedia must immediately stop resolved MediaStreamTracks');
    pendingGumDeferred = null;

    pb._audioEl = { pause: () => { audioPausedCount += 1; }, src: 'https://cdn.stream-io-cdn.com/v.m4a' };
    pb._activeAudioKey = 'k1';
    pb._recorderStream = { getTracks: () => [{ stop: () => { stopTrackCalls += 1; } }] };
    await pb.disconnectUser();
    assert.equal(audioPausedCount, 1, 'disconnectUser must stop active voice playback');
    assert.equal(stopTrackCalls, 1, 'disconnectUser must release active mic MediaStreamTrack');
    console.log('[OK] StreamBridge Bubbly Chat parity contract verified (HTTPS, previews, polls, voice, mute, search, jump, cleanup).');
}

console.log('All wdw-web JS bridge syntax and contract checks passed.');
