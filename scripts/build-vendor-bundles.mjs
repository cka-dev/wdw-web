#!/usr/bin/env node
/**
 * Reproducible vendor bundle builder for wdw-web self-hosted browser libraries.
 *
 * Eliminates runtime third-party CDN script loading (cdn.jsdelivr.net) by
 * installing exact pinned npm versions in an isolated temp directory, bundling
 * `stream-chat` as a single self-contained browser ESM module with esbuild
 * (0 external imports), and extracting `qr-code-styling`'s official UMD build.
 *
 * Outputs:
 *   composeApp/src/wasmJsMain/resources/vendor/stream-chat-9.56.1.mjs
 *   composeApp/src/wasmJsMain/resources/vendor/qr-code-styling-1.9.2.min.js
 *   composeApp/src/wasmJsMain/resources/vendor/vendor-manifest.json (SHA-256)
 */
import { execFileSync } from 'node:child_process';
import crypto from 'node:crypto';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const repoRoot = path.resolve(__dirname, '..');
const vendorDir = path.join(repoRoot, 'composeApp', 'src', 'wasmJsMain', 'resources', 'vendor');

const STREAM_CHAT_VERSION = '9.56.1';
const QR_CODE_STYLING_VERSION = '1.9.2';

const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'wdw-vendor-build-'));
try {
    fs.writeFileSync(
        path.join(tmpDir, 'package.json'),
        JSON.stringify({ name: 'wdw-vendor-build', private: true }, null, 2),
    );
    console.log(
        `Installing stream-chat@${STREAM_CHAT_VERSION}, qr-code-styling@${QR_CODE_STYLING_VERSION}, esbuild...`,
    );
    execFileSync(
        'npm',
        [
            'install',
            '--no-audit',
            '--no-fund',
            '--save-exact',
            `stream-chat@${STREAM_CHAT_VERSION}`,
            `qr-code-styling@${QR_CODE_STYLING_VERSION}`,
            'esbuild@0.25.5',
        ],
        { cwd: tmpDir, stdio: 'inherit' },
    );

    fs.mkdirSync(vendorDir, { recursive: true });

    const streamOut = path.join(vendorDir, `stream-chat-${STREAM_CHAT_VERSION}.mjs`);
    const entryFile = path.join(tmpDir, 'stream-entry.mjs');
    fs.writeFileSync(entryFile, "export { StreamChat } from 'stream-chat';\n");

    const esbuildBin = path.join(tmpDir, 'node_modules', '.bin', 'esbuild');
    execFileSync(
        esbuildBin,
        [
            entryFile,
            '--bundle',
            '--format=esm',
            '--platform=browser',
            '--target=es2022',
            '--minify',
            '--main-fields=browser,module,main',
            '--define:process.env.NODE_ENV="production"',
            '--define:global=globalThis',
            `--outfile=${streamOut}`,
        ],
        { cwd: tmpDir, stdio: 'inherit' },
    );

    const qrSrc = path.join(
        tmpDir,
        'node_modules',
        'qr-code-styling',
        'lib',
        'qr-code-styling.js',
    );
    const qrOut = path.join(vendorDir, `qr-code-styling-${QR_CODE_STYLING_VERSION}.min.js`);
    fs.copyFileSync(qrSrc, qrOut);

    const sha256 = (filePath) =>
        crypto.createHash('sha256').update(fs.readFileSync(filePath)).digest('hex');

    const manifest = {
        generatedWith: 'scripts/build-vendor-bundles.mjs',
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
    fs.writeFileSync(
        path.join(vendorDir, 'vendor-manifest.json'),
        JSON.stringify(manifest, null, 2) + '\n',
    );
    console.log('Built self-hosted vendor bundles:', JSON.stringify(manifest, null, 2));
} finally {
    fs.rmSync(tmpDir, { recursive: true, force: true });
}
