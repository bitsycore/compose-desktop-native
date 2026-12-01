// :ui-skiko - the Skia implementation of ui-graphics / ui-text (upstream layout since
// Compose Multiplatform 1.13.0, which split it out of those two modules: #3126).
// ui-graphics / ui-text declare the PlatformGraphics / PlatformText seams; this module
// implements them over skiko (SkikoGraphics / SkikoText - canvas, paint, paths, shaders,
// the graphics layer, the paragraph engine and the font cache) and is registered at
// app start (registerSkikoComposeImplementation()).
//
// Upstream's source sets are mirrored, so every file vendors verbatim:
//   nonAndroidMain  (all of ui-skiko's `expect`s)          -> src/vendor/nonAndroid
//   nonJvmMain + nonAndroidExcludingWebMain + nativeMain    -> src/vendor/native
//      (actuals only - safe to merge into one level)
// Each level exists TWICE, once per skiko flavour, over the same directories: the
// official org.jetbrains.skiko for macOS / Linux, the bitsycore fork for mingwX64
// (no official mingw klib) - the same two-branch layout as :ui-graphics.

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.plugin.compose)
}

val vHostSupportsMingw = rootProject.extra["vHostSupportsMingw"] as Boolean

kotlin {
    linuxArm64()
    linuxX64()
    macosArm64()
    if (vHostSupportsMingw) mingwX64()

    applyDefaultHierarchyTemplate()

    sourceSets {
        commonMain {
            dependencies {
                api(project(":compose:ui:ui-graphics"))
                api(project(":compose:ui:ui-text"))
                implementation(project(":compose:ui:ui-util"))
                implementation("org.jetbrains.compose.runtime:runtime:${libs.versions.composeRuntime.get()}")
            }
        }

        // ============
        //  Official skiko (macOS / Linux)
        val skikoNonAndroidMain = create("skikoNonAndroidMain") {
            dependsOn(nativeMain.get())
            kotlin.srcDir("src/vendor/nonAndroid/kotlin")
            kotlin.srcDir("src/nonAndroidMain/kotlin")
            dependencies {
                api(libs.skiko)
            }
        }
        val skikoNativeMain = create("skikoNativeMain") {
            dependsOn(skikoNonAndroidMain)
            kotlin.srcDir("src/vendor/native/kotlin")
            kotlin.srcDir("src/skikoNativeMain/kotlin")
        }
        get("macosArm64Main").dependsOn(skikoNativeMain)
        get("linuxX64Main").dependsOn(skikoNativeMain)
        get("linuxArm64Main").dependsOn(skikoNativeMain)

        // ============
        //  bitsycore skiko fork (mingwX64) - same directories, fork dependency
        if (vHostSupportsMingw) {
            val skikoMingwNonAndroidMain = create("skikoMingwNonAndroidMain") {
                dependsOn(nativeMain.get())
                kotlin.srcDir("src/vendor/nonAndroid/kotlin")
                kotlin.srcDir("src/nonAndroidMain/kotlin")
                dependencies {
                    api("com.bitsycore.skiko:skiko:${providers.gradleProperty("skikoMingwVersion").getOrElse(libs.versions.skikoMingw.get())}")
                }
            }
            val skikoMingwNativeMain = create("skikoMingwNativeMain") {
                dependsOn(skikoMingwNonAndroidMain)
                kotlin.srcDir("src/vendor/native/kotlin")
                kotlin.srcDir("src/skikoNativeMain/kotlin")
            }
            get("mingwX64Main").dependsOn(skikoMingwNativeMain)
        }
    }

    compilerOptions {
        freeCompilerArgs.addAll(
            "-Xexpect-actual-classes",
            "-opt-in=kotlinx.cinterop.ExperimentalForeignApi",
            "-opt-in=androidx.compose.ui.InternalComposeUiApi",
            "-opt-in=androidx.compose.ui.ExperimentalComposeUiApi"
        )
    }
}
