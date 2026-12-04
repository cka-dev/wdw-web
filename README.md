# Wine Down Wednesday — Web Client (`wdw-web`)

The web client for **Wine Down Wednesday**, built with **Kotlin 2.5.0** and **Compose Multiplatform 1.13.0** targeting WebAssembly (`wasmJs`), deployed to Firebase Hosting at [winedown.app](https://winedown.app).

For full architectural, feature, and backend-integration details, see [ARCHITECTURE.md](./ARCHITECTURE.md).

## Tech Stack

- **Kotlin**: `2.5.0` (WasmJs)
- **Compose Multiplatform**: `1.13.0` (`HtmlElementView`, `enableBrowserWindowInsets`, `preloadFont`)
- **Navigation**: Jetpack Navigation 3 (`1.2.0` Stable)
- **Lifecycle**: `androidx.lifecycle` `2.11.1`
- **Networking & Serialization**: Ktor Client `3.6.2`, `kotlinx-serialization` `1.13.0`
- **Image Loading**: Coil `3.6.3`
- **DI**: Koin `4.2.2`
- **Build Tool**: Gradle `8.14.2`

## Prerequisites

- **JDK 17** (Temurin / JetBrains Runtime 17)
- **Memory**: Production Wasm compilation requires at least 6 GB heap (preconfigured in `gradle.properties`: `org.gradle.jvmargs=-Xmx6G`, `kotlin.daemon.jvmargs=-Xmx6G`)
- **Google Chrome / Chromium** (used by Karma headless runner for `:composeApp:wasmJsTest`)
- **Firebase CLI** (only required when deploying to Firebase Hosting from the sibling `wdw-firebase` repo)

## Local Setup (JS Bridge Templates)

Four runtime JS bridge files contain project-specific credentials/config and are **gitignored**. Copy each `.example` template in `composeApp/src/wasmJsMain/resources/` and populate the Firebase / Stream / WebAuthn values:

```bash
cd composeApp/src/wasmJsMain/resources

cp firebase-bridge.js.example firebase-bridge.js
cp firebase-messaging-sw.js.example firebase-messaging-sw.js
cp stream-bridge.js.example stream-bridge.js
cp webauthn-bridge.js.example webauthn-bridge.js
```

> **Note**: `ai-bridge.js` and `youtube-bridge.js` contain no secrets and are **tracked in git** — do not overwrite them with templates.

## Development & Build Commands

### Run Local Dev Server

```bash
./gradlew :composeApp:wasmJsBrowserDevelopmentRun
```

### Compile & Run Unit Tests (`wasmJsTest`)

```bash
# Compile main and test WasmJs sources
./gradlew :composeApp:compileKotlinWasmJs :composeApp:compileTestKotlinWasmJs

# Run unit tests in ChromeHeadless (ContractSerializationTest, UtilsAndMathTest)
./gradlew :composeApp:wasmJsTest
```

### Production Webpack / Distribution Build

```bash
# Webpack production bundle check (used by CI)
./gradlew :composeApp:wasmJsBrowserProductionWebpack

# Full clean production distribution (for Firebase Hosting deploy)
./gradlew clean :composeApp:wasmJsBrowserDistribution
```

Build output is written to:
`composeApp/build/dist/wasmJs/productionExecutable/`

## Deploy to Firebase Hosting

Production builds are copied into the sibling `wdw-firebase` repository's `public/` directory and deployed via Firebase Hosting:

```bash
# 1. Build clean production bundle
./gradlew clean :composeApp:wasmJsBrowserDistribution

# 2. Copy artifacts into wdw-firebase/public/
rm -rf ../wdw-firebase/public/*
cp -r composeApp/build/dist/wasmJs/productionExecutable/* ../wdw-firebase/public/

# 3. Deploy from wdw-firebase
cd ../wdw-firebase
firebase deploy --only hosting:default
```

## CI & Code Hygiene

GitHub Actions ([.github/workflows/ci.yml](.github/workflows/ci.yml)) runs on every push and pull request:

1. Verifies **0** `!!` non-null assertions in Kotlin sources
2. Verifies **0** `GlobalScope` usages in Kotlin sources
3. Scans tracked files for hardcoded Google API keys
4. Runs `./gradlew :composeApp:compileKotlinWasmJs :composeApp:compileTestKotlinWasmJs :composeApp:wasmJsTest :composeApp:wasmJsBrowserProductionWebpack`
