import java.security.MessageDigest
import org.gradle.language.jvm.tasks.ProcessResources
import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.targets.js.webpack.KotlinWebpackConfig

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlinSerialization)
}

kotlin {
    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        outputModuleName.set("composeApp")
        browser {
            val rootDirPath = project.rootDir.path
            val projectDirPath = project.projectDir.path
            commonWebpackConfig {
                outputFileName = "composeApp.js"
                devServer = (devServer ?: KotlinWebpackConfig.DevServer()).apply {
                    // Append source paths for debugging — don't replace CMP's automatic paths
                    static = (static ?: mutableListOf()).also {
                        it.addAll(listOf(rootDirPath, projectDirPath))
                    }
                }
            }
            testTask {
                useKarma {
                    useChromeHeadlessNoSandbox()
                }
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

            // Kotlinx DateTime
            implementation(libs.kotlinx.datetime)

            // File Picker
            implementation(libs.filekit.core)
            implementation(libs.filekit.compose)

            // Emoji support (Noto images for Wasm)
            implementation(libs.kodein.emoji.compose.m3)

            // Material Icons Core (non-core icons live in ui/icons/WdwIcons.kt)
            implementation(libs.compose.material.icons.core)
        }
        wasmJsMain.dependencies {
            implementation(libs.kotlinx.browser)
        }
        wasmJsTest.dependencies {
            implementation(libs.kotlin.test)
        }
    }
}

val appVersion = project.findProperty("appVersion")?.toString() ?: "0.0.0"

// ── Build-time version injection ────────────────────────────────
val generateBuildConfig by tasks.registering {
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
val generateVersionJson by tasks.registering {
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
    dependsOn(generateVersionJson)
    inputs.property("appVersion", appVersion)
    filteringCharset = "UTF-8"
    filesMatching(listOf("index.html", "sw.js")) {
        filter { line -> line.replace("__APP_VERSION__", appVersion) }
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
                    f.name == "styles.css" ||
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
            ?.sorted()
            .orEmpty()

        val startMarker = "<!-- __WASM_PRELOADS_START__ -->"
        val endMarker = "<!-- __WASM_PRELOADS_END__ -->"
        val preloadBlock = if (wasmFiles.isNotEmpty()) {
            val tags = wasmFiles.joinToString("\n    ") { name ->
                """<link rel="preload" href="/$name" as="fetch" type="application/wasm" crossorigin>"""
            }
            "$startMarker\n    $tags\n    $endMarker"
        } else {
            "$startMarker$endMarker"
        }

        val markerBlockRegex = Regex(
            "${Regex.escape(startMarker)}[\\s\\S]*?${Regex.escape(endMarker)}"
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
        html = queryVersionRegex.replace(html) { "?v=$assetVersion" }
        if (html != originalHtml) {
            indexFile.writeText(html, Charsets.UTF_8)
        }

        // 3. Keep sw.js APP_VERSION in sync with stamped index.html ?v= tag
        val swFile = dir.resolve("sw.js")
        if (swFile.exists()) {
            val swOriginal = swFile.readText(Charsets.UTF_8)
            val swVersionRegex = Regex(
                """const APP_VERSION = '${Regex.escape(version)}(?:-[0-9a-f]{8})?';"""
            )
            val swUpdated = swVersionRegex.replace(swOriginal) {
                "const APP_VERSION = '$assetVersion';"
            }
            if (swUpdated != swOriginal) {
                swFile.writeText(swUpdated, Charsets.UTF_8)
            }
        }
    }
}
