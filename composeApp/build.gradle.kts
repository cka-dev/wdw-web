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

// ── Stamp __APP_VERSION__ in index.html during resource processing ──
tasks.named<ProcessResources>("wasmJsProcessResources") {
    dependsOn(generateVersionJson)
    inputs.property("appVersion", appVersion)
    filteringCharset = "UTF-8"
    filesMatching("index.html") {
        filter { line -> line.replace("__APP_VERSION__", appVersion) }
    }
}
