import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget

// :ui - the Compose core + the Skia rendering pipeline + the SDL bridges
// (all native targets). androidx.compose.ui.graphics.* / .text.* were split out
// to :ui-graphics / :ui-text, and the sdl3 cinterop now lives in :sdl-core;
// :ui depends on both.
//
// Source-set hierarchy:
//   commonMain
//     └── nativeMain                        (vendored .native.kt + project SDL3 wrappers)
//           ├── skikoRendererMain           (Skia pipeline; OFFICIAL Skiko - macOS/Linux)
//           │     ├── skikoRendererMacosMain    (macOS Metal bridge)  → macosArm64
//           │     └── skikoRendererLinuxMain    (Linux OpenGL)        → linuxX64/Arm64
//           └── skikoRendererMingwSharedMain (Skia pipeline; the bitsycore skiko FORK -
//                 └── skikoRendererMingwMain    mingwX64 has no official Skiko klib) → mingwX64
//
// SDL3 stays as the windowing / input / platform layer (the single `sdl3`
// cinterop, now in :sdl-core). Every target renders through Skia.
// `:desktop-native-window` depends only on this module and calls createRenderBackend() /
// rendererPreferredGpuMode(), which resolve to the Skia actuals.

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.plugin.compose)
    alias(libs.plugins.compose.multiplatform)
}

// Skip mingwX64 on non-Windows hosts; see root build.gradle.kts.
val vHostSupportsMingw = rootProject.extra["vHostSupportsMingw"] as Boolean

kotlin {
    linuxArm64()
    linuxX64()
    macosArm64()
    if (vHostSupportsMingw) mingwX64()

    applyDefaultHierarchyTemplate()

    sourceSets {
        commonMain {
            // Files vendored VERBATIM from upstream Compose by
            // scripts/compose-fork/sync.sh. Never hand-edit; re-run sync.
            kotlin.srcDir("src/vendor/common/kotlin")
            dependencies {
                api(project(":compose:ui:ui-util"))
                api(project(":compose:ui:ui-geometry"))
                api(project(":compose:ui:ui-graphics"))
                api(project(":compose:ui:ui-text"))
                // The Skia implementation of ui-graphics / ui-text (upstream since CMP 1.13.0).
                api(project(":compose:ui:ui-skiko"))
                api(project(":compose:ui:ui-unit"))
                api(project(":compose:ui:ui-backhandler"))
                api("org.jetbrains.compose.runtime:runtime:${libs.versions.composeRuntime.get()}")
                api("org.jetbrains.compose.runtime:runtime-saveable:${libs.versions.composeRuntime.get()}")
                api("androidx.compose.runtime:runtime-retain:${libs.versions.composeRuntimeRetain.get()}")
                api(libs.androidx.navigationevent.compose)
                api(libs.androidx.savedstate)
                api(libs.androidx.savedstate.compose)
                api("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.0")
                api("androidx.lifecycle:lifecycle-runtime-compose:2.11.0")
                api(libs.androidx.navigation3.runtime)
                api(libs.androidx.lifecycle.viewmodel.navigation3)
                implementation(libs.kotlinx.coroutines.core)
                implementation(libs.okio)
                implementation("org.jetbrains.kotlinx:atomicfu:0.23.1")
            }
        }
        // Vendored platform `actual`s + project SDL3 wrappers / Compose native code.
        nativeMain {
            kotlin.srcDir("src/vendor/native/kotlin")
            dependencies {
                // The sdl3 cinterop now lives in :sdl-core; expose it (api) so :ui's
                // SDL platform + renderer code - and :desktop-native-window downstream - see sdl3.*
                // and inherit SDL3's static-lib + linker-opt propagation.
                api(project(":sdl:sdl-core"))
            }
        }

        // ============
        //  Skia renderer. macOS/Linux use the OFFICIAL Skiko; mingwX64 uses the
        //  bitsycore skiko FORK (no official mingw klib), in a separate tree so
        //  only mingw gets the fork coord.

        val skikoRendererMain = create("skikoRendererMain") {
            dependsOn(nativeMain.get())
            // src/vendor/skikoRenderer/kotlin - upstream `skikoMain` files
            // (Skia-tied actuals like BlendMode.skiko.kt) vendored verbatim.
            kotlin.srcDir("src/vendor/skikoRenderer/kotlin")
            dependencies {
                implementation(libs.skiko)
            }
        }
        val skikoRendererMacosMain = create("skikoRendererMacosMain") { dependsOn(skikoRendererMain) }
        val skikoRendererLinuxMain = create("skikoRendererLinuxMain") { dependsOn(skikoRendererMain) }
        get("macosArm64Main").dependsOn(skikoRendererMacosMain)
        get("linuxX64Main").dependsOn(skikoRendererLinuxMain)
        get("linuxArm64Main").dependsOn(skikoRendererLinuxMain)

        if (vHostSupportsMingw) {
            // Route 1a: mingwX64 Skia leg on the fork. Two levels so the shared
            // PlatformGpu expect (Shared) has its mingw actual (Mingw), mirroring
            // the macos/linux split. Depends on the fork ROOT coord (not the
            // platform artifact) so KMP variant-resolution exposes api-elements.
            val skikoRendererMingwSharedMain = create("skikoRendererMingwSharedMain") {
                dependsOn(nativeMain.get())
                kotlin.srcDir("src/skikoRendererMain/kotlin")
                kotlin.srcDir("src/vendor/skikoRenderer/kotlin")
                dependencies {
                    // Published by the fork's CI to GitHub Packages; version
                    // overridable via -PskikoMingwVersion=.
                    implementation("com.bitsycore.skiko:skiko:${providers.gradleProperty("skikoMingwVersion").getOrElse(libs.versions.skikoMingw.get())}")
                }
            }
            val skikoRendererMingwMain = create("skikoRendererMingwMain") { dependsOn(skikoRendererMingwSharedMain) }
            get("mingwX64Main").dependsOn(skikoRendererMingwMain)
        }
    }

    compilerOptions {
        freeCompilerArgs.addAll(
            "-Xcollection-literals",
            // Silence the expect/actual-classes Beta warning vendored files trip.
            // https://youtrack.jetbrains.com/issue/KT-61573.
            "-Xexpect-actual-classes",
            "-opt-in=kotlinx.cinterop.ExperimentalForeignApi",
            "-opt-in=androidx.compose.foundation.ExperimentalFoundationApi",
            "-opt-in=androidx.compose.ui.InternalComposeUiApi",
            "-opt-in=androidx.compose.ui.ExperimentalComposeUiApi"
        )
    }
}
