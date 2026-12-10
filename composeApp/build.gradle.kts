import java.security.MessageDigest
import java.util.Base64
import org.gradle.language.jvm.tasks.ProcessResources
import org.jetbrains.kotlin.gradle.ExperimentalJsTestDsl
import org.jetbrains.kotlin.gradle.targets.js.webpack.KotlinWebpackConfig

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlinSerialization)
}

kotlin {
    wasmJs {
        outputModuleName.set("composeApp")
        browser {
            val rootDirPath = project.rootDir.path
            val projectDirPath = project.projectDir.path
            commonWebpackConfig {
                outputFileName = "composeApp.js"
                devServer = (devServer ?: KotlinWebpackConfig.DevServer()).apply {
                    // Append source paths for debugging — don't replace CMP's automatic paths
                    static(rootDirPath)
                    static(projectDirPath)
                }
            }
            @OptIn(ExperimentalJsTestDsl::class)
            test {
                chromium("chromium")
                webkit("webkit")
            }
        }
        binaries.executable()
        compilerOptions {
            // Entire target is WasmJs — opt-in once here rather than annotating every file
            freeCompilerArgs.add("-opt-in=kotlin.js.ExperimentalWasmJsInterop")
        }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
            implementation(libs.compose.ui)
            implementation(libs.compose.components.resources)
            implementation(libs.androidx.lifecycle.viewmodel)
            implementation(libs.androidx.lifecycle.viewmodel.compose)
            implementation(libs.androidx.lifecycle.runtime.compose)
            implementation(libs.navigation3.ui)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.ktor.client.core)
            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.serialization.kotlinx.json)
            implementation(project.dependencies.platform(libs.koin.bom))
            implementation(libs.koin.core)
            implementation(libs.koin.viewModel)
            implementation(libs.koin.compose)

            // Markdown rendering
            implementation(libs.markdown.renderer)
            implementation(libs.markdown.renderer.m3)

            // Coil
            implementation(libs.coil.compose)
            implementation(libs.coil)
            implementation(libs.coil.network.ktor)

            // File Picker (FileKit 0.17.1)
            implementation(libs.filekit.core)
            implementation(libs.filekit.dialogs)
            implementation(libs.filekit.dialogs.compose)

            // Material Icons Core (non-core icons live in ui/icons/WdwIcons.kt)
            implementation(libs.compose.material.icons.core)
        }
        wasmJsMain.dependencies {
            implementation(libs.kotlinx.browser)
        }
        wasmJsTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.compose.ui.test)
        }
    }
}

val appVersion = project.findProperty("appVersion")?.toString() ?: "0.0.0"

// ── Build-time version injection ────────────────────────────────
val generateBuildConfig = tasks.register("generateBuildConfig") {
    val version = appVersion
    val outputDir = layout.buildDirectory.dir("generated/buildconfig/kotlin")
    inputs.property("appVersion", version)
    outputs.dir(outputDir)
    doLast {
        val dir = outputDir.get().asFile.resolve("net/winedownwednesday/web")
        dir.mkdirs()
        dir.resolve("BuildConfig.kt").writeText(
            """
            |package net.winedownwednesday.web
            |
            |/** Auto-generated — do NOT edit. Sourced from gradle.properties `appVersion`. */
            |object BuildConfig {
            |    const val VERSION: String = "$version"
            |}
            """.trimMargin()
        )
    }
}

// ── Build-time version.json for update-check polling ────────────
val generateVersionJson = tasks.register("generateVersionJson") {
    val version = appVersion
    val outputDir = layout.buildDirectory.dir("generated/versionResources")
    inputs.property("appVersion", version)
    outputs.dir(outputDir)
    doLast {
        val dir = outputDir.get().asFile
        dir.mkdirs()
        dir.resolve("version.json").writeText("""{"version":"$version"}""" + "\n")
    }
}

kotlin.sourceSets.named("wasmJsMain") {
    kotlin.srcDir(generateBuildConfig.map { layout.buildDirectory.dir("generated/buildconfig/kotlin").get() })
    resources.srcDir(generateVersionJson.map { layout.buildDirectory.dir("generated/versionResources").get() })
}

tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompilationTask<*>>().configureEach {
    dependsOn(generateBuildConfig)
}

// ── Stamp __APP_VERSION__ in index.html & sw.js during resource processing ──
tasks.named<ProcessResources>("wasmJsProcessResources") {
    val stampedVersion = appVersion
    dependsOn(generateVersionJson)
    inputs.property("appVersion", stampedVersion)
    filteringCharset = "UTF-8"
    filesMatching(listOf("index.html", "sw.js")) {
        filter { line -> line.replace("__APP_VERSION__", stampedVersion) }
    }
}

// ── Serialize heavy Wasm executable linking tasks ───────────────────────────────
// Gradle 9 Configuration Cache executes independent tasks in parallel by default;
// running test + production Wasm links concurrently inside the same Kotlin daemon
// can spike heap past -Xmx limits (especially on CI's -Xmx3g).
tasks.matching { it.name == "compileProductionExecutableKotlinWasmJs" }.configureEach {
    mustRunAfter(
        tasks.matching {
            it.name == "compileTestDevelopmentExecutableKotlinWasmJs" ||
                it.name == "compileDevelopmentExecutableKotlinWasmJs"
        }
    )
}

// ── Guard Binaryen optimize task against stale @JsFun .mjs wrappers ──
// When only a Kotlin @JsFun body changes, composeApp.wasm bytes can stay identical
// while composeApp.import-object.mjs updates. Declaring the generated .mjs files as
// task inputs guarantees compileProductionExecutableKotlinWasmJsOptimize always syncs
// fresh JS glue into productionExecutable/optimized/.
tasks.matching { it.name == "compileProductionExecutableKotlinWasmJsOptimize" }.configureEach {
    val unoptimizedKotlinDir = layout.buildDirectory.dir(
        "compileSync/wasmJs/main/productionExecutable/kotlin"
    )
    inputs.files(
        unoptimizedKotlinDir.map { dir ->
            dir.asFileTree.matching { include("*.mjs") }
        }
    ).withPropertyName("unoptimizedWasmMjsGlue").optional()
}

// ── Guard webpack alias '@js-joda/core': false against accidental runtime usage ──
tasks.matching { it.name == "wasmJsBrowserProductionWebpack" }.configureEach {
    val optimizedMjsFile = layout.buildDirectory.file(
        "compileSync/wasmJs/main/productionExecutable/optimized/composeApp.import-object.mjs"
    )
    doFirst {
        val mjs = optimizedMjsFile.get().asFile
        if (mjs.exists()) {
            val content = mjs.readText(Charsets.UTF_8)
            val hasRuntimeJoda = Regex("""kotlinx\.datetime\.internal\.JSJoda""").containsMatchIn(content)
            check(!hasRuntimeJoda) {
                "Runtime kotlinx-datetime JSJoda imports detected in composeApp.import-object.mjs! " +
                    "Remove the kotlinx-datetime / Material3 DatePicker usage or remove " +
                    "composeApp/webpack.config.d/01-drop-unused-joda.js."
            }
        }
    }
}

// ── Inject <link rel="preload"> for referenced .wasm bundles & stamp build hash ──
tasks.matching { it.name == "wasmJsBrowserDistribution" }.configureEach {
    val version = appVersion
    val distDirProvider = layout.buildDirectory.dir("dist/wasmJs/productionExecutable")
    doLast {
        val dir = distDirProvider.get().asFile
        val indexFile = dir.resolve("index.html")
        val composeJsFile = dir.resolve("composeApp.js")
        if (!indexFile.exists()) return@doLast

        // 1. Compute deterministic 8-char content hash across boot JS/CSS assets
        // so same-version redeploys bust CDN immutable caches and rotate SW STATIC_CACHE.
        val digest = MessageDigest.getInstance("SHA-256")
        val hashedAssetFiles = dir.listFiles { f ->
            f.isFile && (
                f.name == "composeApp.js" ||
                    f.name.endsWith("-bridge.js")
                )
        }?.sortedBy { it.name }.orEmpty()
        for (asset in hashedAssetFiles) {
            digest.update(asset.name.toByteArray(Charsets.UTF_8))
            digest.update(asset.readBytes())
        }
        val buildHash = if (hashedAssetFiles.isNotEmpty()) {
            digest.digest().take(4).joinToString("") { b ->
                val hex = (b.toInt() and 0xFF).toString(16)
                if (hex.length == 1) "0$hex" else hex
            }
        } else {
            ""
        }
        val assetVersion = if (buildHash.isNotEmpty()) "$version-$buildHash" else version

        // 2. Filter .wasm files strictly to those actually referenced in composeApp.js
        val composeJsText = if (composeJsFile.exists()) {
            composeJsFile.readText(Charsets.UTF_8)
        } else {
            ""
        }
        val wasmFiles = dir.listFiles { f -> f.isFile && f.extension == "wasm" }
            ?.map { it.name }
            ?.filter { name -> composeJsText.contains(name) }
            ?.sortedBy { name -> composeJsText.indexOf(name) }
            .orEmpty()

        val startMarker = "<!-- __WASM_PRELOADS_START__ -->"
        val endMarker = "<!-- __WASM_PRELOADS_END__ -->"
        val preloadBlock = if (wasmFiles.isNotEmpty()) {
            val tags = wasmFiles.joinToString("\n    ") { name ->
                """<link rel="preload" href="/$name" as="fetch" type="application/wasm" crossorigin fetchpriority="high">"""
            }
            "$startMarker\n    $tags\n    $endMarker"
        } else {
            "$startMarker$endMarker"
        }

        // 2b. Preload CormorantGaramond_Bold.woff2 and TopNavBar wdw_new_logo.png
        // (11 KB) if present at deterministic paths under composeResources so Compose
        // renders Frame 1 with zero font swap and zero logo pop-in shift.
        val composeResourcesDir = dir.resolve("composeResources")
        val boldFontRelPath = if (composeResourcesDir.isDirectory) {
            composeResourcesDir.walkTopDown()
                .firstOrNull {
                    it.isFile && (
                        it.name == "CormorantGaramond_Bold.woff2" ||
                            it.name == "CormorantGaramond_Bold.ttf"
                        )
                }
                ?.relativeTo(dir)
                ?.invariantSeparatorsPath
        } else {
            null
        }
        val topBarLogoRelPath = if (composeResourcesDir.isDirectory) {
            composeResourcesDir.walkTopDown()
                .firstOrNull { it.isFile && it.name == "wdw_new_logo.png" }
                ?.relativeTo(dir)
                ?.invariantSeparatorsPath
        } else {
            null
        }
        val fontStartMarker = "<!-- __FONT_PRELOADS_START__ -->"
        val fontEndMarker = "<!-- __FONT_PRELOADS_END__ -->"
        val resourcePreloadTags = listOfNotNull(boldFontRelPath, topBarLogoRelPath).map { rel ->
            // CMP Wasm fetches Compose font/drawable resources via window.fetch() (destination ""),
            // so as="fetch" crossorigin matches the preload cache key without double-fetching.
            """<link rel="preload" href="/$rel" as="fetch" crossorigin>"""
        }
        val fontPreloadBlock = if (resourcePreloadTags.isNotEmpty()) {
            "$fontStartMarker\n    ${resourcePreloadTags.joinToString("\n    ")}\n    $fontEndMarker"
        } else {
            "$fontStartMarker$fontEndMarker"
        }

        val markerBlockRegex = Regex(
            "${Regex.escape(startMarker)}[\\s\\S]*?${Regex.escape(endMarker)}"
        )
        val fontMarkerBlockRegex = Regex(
            "${Regex.escape(fontStartMarker)}[\\s\\S]*?${Regex.escape(fontEndMarker)}"
        )
        val legacyMarker = "<!-- __WASM_PRELOADS__ -->"
        val queryVersionRegex = Regex(
            """\?v=${Regex.escape(version)}(?:-[0-9a-f]{8})?"""
        )

        var html = indexFile.readText(Charsets.UTF_8)
        val originalHtml = html
        html = when {
            markerBlockRegex.containsMatchIn(html) ->
                markerBlockRegex.replace(html) { preloadBlock }
            html.contains(legacyMarker) ->
                html.replace(legacyMarker, preloadBlock)
            else -> html
        }
        if (fontMarkerBlockRegex.containsMatchIn(html)) {
            html = fontMarkerBlockRegex.replace(html) { fontPreloadBlock }
        }
        // 2c. Inline the 2.7 KB splash logo WebP into #wdw-splash so Frame 0 renders
        // the branded mark immediately (zero empty-circle pop-in, zero post-FCP image
        // decode/repaint, and 1 fewer boot HTTP request while keeping HTML < 11 KiB Br).
        val splashLogoFile = dir.resolve("wdw_splash_logo.webp")
        if (splashLogoFile.isFile) {
            val splashLogoBase64 = Base64.getEncoder()
                .encodeToString(splashLogoFile.readBytes())
            html = html.replace(
                """class="wdw-splash-logo" src="/wdw_splash_logo.webp"""",
                """class="wdw-splash-logo" src="data:image/webp;base64,$splashLogoBase64""""
            )
        }
        html = queryVersionRegex.replace(html) { "?v=$assetVersion" }
        if (html != originalHtml) {
            indexFile.writeText(html, Charsets.UTF_8)
        }

        // 3. Keep sw.js APP_VERSION and WASM_URLS in sync with stamped index.html
        val swFile = dir.resolve("sw.js")
        if (swFile.exists()) {
            val swOriginal = swFile.readText(Charsets.UTF_8)
            val swVersionRegex = Regex(
                """const APP_VERSION = '${Regex.escape(version)}(?:-[0-9a-f]{8})?';"""
            )
            var swUpdated = swVersionRegex.replace(swOriginal) {
                "const APP_VERSION = '$assetVersion';"
            }
            val wasmStartMarker = "/* __WASM_URLS_START__ */"
            val wasmEndMarker = "/* __WASM_URLS_END__ */"
            val wasmListRegex = Regex(
                "${Regex.escape(wasmStartMarker)}[\\s\\S]*?${Regex.escape(wasmEndMarker)}"
            )
            val wasmEntries = wasmFiles.joinToString(", ") { name -> "'/$name'" }
            val wasmReplacement = "$wasmStartMarker$wasmEntries$wasmEndMarker"
            if (wasmListRegex.containsMatchIn(swUpdated)) {
                swUpdated = wasmListRegex.replace(swUpdated) { wasmReplacement }
            }
            if (swUpdated != swOriginal) {
                swFile.writeText(swUpdated, Charsets.UTF_8)
            }
        }
    }
}
