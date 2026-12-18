#!/usr/bin/env node
/**
 * Reproducible, lockfile-pinned vendor bundle builder for wdw-web.
 *
 * Eliminates runtime third-party CDN script loading (cdn.jsdelivr.net) by
 * installing exact lockfile-pinned packages via `npm ci --ignore-scripts`
 * inside an isolated temp directory, bundling `stream-chat` as a single
 * self-contained browser ESM module with esbuild (0 external imports),
 * and copying `qr-code-styling`'s official UMD build with dangling
 * `sourceMappingURL` stripped.
 *
 * Outputs:
 *   composeApp/src/wasmJsMain/resources/vendor/stream-chat-9.56.1.mjs
 *   composeApp/src/wasmJsMain/resources/vendor/qr-code-styling-1.9.2.min.js
 *   scripts/vendor-manifest.json (SHA-256 + lockfile digest; never deployed publicly)
 */
import { execFileSync } from 'node:child_process';
import crypto from 'node:crypto';
import fs from 'node:fs';
import { createRequire } from 'node:module';
import os from 'node:os';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const repoRoot = path.resolve(__dirname, '..');
const vendorBuildDir = path.join(__dirname, 'vendor-build');
const vendorDir = path.join(repoRoot, 'composeApp', 'src', 'wasmJsMain', 'resources', 'vendor');
const manifestPath = path.join(__dirname, 'vendor-manifest.json');

const STREAM_CHAT_VERSION = '9.56.1';
const QR_CODE_STYLING_VERSION = '1.9.2';
const ESBUILD_VERSION = '0.25.5';

const pkgJsonSrc = path.join(vendorBuildDir, 'package.json');
const pkgLockSrc = path.join(vendorBuildDir, 'package-lock.json');
if (!fs.existsSync(pkgJsonSrc) || !fs.existsSync(pkgLockSrc)) {
    throw new Error('Missing scripts/vendor-build/package.json or package-lock.json');
}

const sha256 = (filePath) =>
    crypto.createHash('sha256').update(fs.readFileSync(filePath)).digest('hex');

const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'wdw-vendor-build-'));
const cleanup = () => {
    try {
        fs.rmSync(tmpDir, { recursive: true, force: true });
    } catch (_) {
        // Ignore cleanup errors on signal exit
    }
};
const handleSignal = (sig) => {
    cleanup();
    process.exit(sig === 'SIGINT' ? 130 : 143);
};
process.once('SIGINT', handleSignal);
process.once('SIGTERM', handleSignal);

try {
    fs.copyFileSync(pkgJsonSrc, path.join(tmpDir, 'package.json'));
    fs.copyFileSync(pkgLockSrc, path.join(tmpDir, 'package-lock.json'));

    console.log(
        `Installing locked stream-chat@${STREAM_CHAT_VERSION}, ` +
            `qr-code-styling@${QR_CODE_STYLING_VERSION}, esbuild@${ESBUILD_VERSION} (--ignore-scripts)...`,
    );
    execFileSync(
        'npm',
        ['ci', '--no-audit', '--no-fund', '--ignore-scripts'],
        { cwd: tmpDir, stdio: 'inherit' },
    );

    fs.mkdirSync(vendorDir, { recursive: true });

    // Prune stale vendor versions & any old in-dir vendor-manifest.json
    for (const existing of fs.readdirSync(vendorDir)) {
        if (
            /^stream-chat-.*\.mjs$/i.test(existing) ||
            /^qr-code-styling-.*\.min\.js$/i.test(existing) ||
            existing === 'vendor-manifest.json'
        ) {
            fs.rmSync(path.join(vendorDir, existing), { force: true });
        }
    }

    const streamOut = path.join(vendorDir, `stream-chat-${STREAM_CHAT_VERSION}.mjs`);
    const entryFile = path.join(tmpDir, 'stream-entry.mjs');
    fs.writeFileSync(entryFile, "export { StreamChat } from 'stream-chat';\n");

    const localRequire = createRequire(path.join(tmpDir, 'package.json'));
    const esbuild = localRequire('esbuild');
    await esbuild.build({
        entryPoints: [entryFile],
        bundle: true,
        format: 'esm',
        platform: 'browser',
        target: 'es2022',
        minify: true,
        mainFields: ['browser', 'module', 'main'],
        define: {
            'process.env.NODE_ENV': '"production"',
            'process.env.STREAM_LOCAL_TEST_RUN': 'undefined',
            'process.env.STREAM_LOCAL_TEST_HOST': 'undefined',
            global: 'globalThis',
        },
        outfile: streamOut,
    });

    const qrSrc = path.join(
        tmpDir,
        'node_modules',
        'qr-code-styling',
        'lib',
        'qr-code-styling.js',
    );
    const qrOut = path.join(vendorDir, `qr-code-styling-${QR_CODE_STYLING_VERSION}.min.js`);
    const qrClean = fs
        .readFileSync(qrSrc, 'utf8')
        .replace(/\r?\n?\/\/[#@]\s*sourceMappingURL=[^\r\n]*\s*$/, '\n');
    fs.writeFileSync(qrOut, qrClean, 'utf8');

    const manifest = {
        generatedWith: 'scripts/build-vendor-bundles.mjs',
        esbuildVersion: ESBUILD_VERSION,
        lockfileSha256: sha256(pkgLockSrc),
        files: {
            [`stream-chat-${STREAM_CHAT_VERSION}.mjs`]: {
                package: 'stream-chat',
                version: STREAM_CHAT_VERSION,
                bytes: fs.statSync(streamOut).size,
                sha256: sha256(streamOut),
            },
            [`qr-code-styling-${QR_CODE_STYLING_VERSION}.min.js`]: {
                package: 'qr-code-styling',
                version: QR_CODE_STYLING_VERSION,
                bytes: fs.statSync(qrOut).size,
                sha256: sha256(qrOut),
            },
        },
    };
    fs.writeFileSync(manifestPath, JSON.stringify(manifest, null, 2) + '\n');
    console.log('Built self-hosted vendor bundles:', JSON.stringify(manifest, null, 2));
} finally {
    process.removeListener('SIGINT', handleSignal);
    process.removeListener('SIGTERM', handleSignal);
    cleanup();
}
