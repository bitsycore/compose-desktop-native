// :ui-text - androidx.compose.ui.text.* split out of :ui (upstream layout).
// AnnotatedString / TextStyle / Paragraph / FontFamily and the PlatformText seam.
// Skiko-free since Compose Multiplatform 1.13.0: the paragraph engine and font
// cache live in :ui-skiko (SkikoText), registered at app start. SDL-free too.

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.plugin.compose)
    alias(libs.plugins.compose.multiplatform)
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
            kotlin.srcDir("src/vendor/common/kotlin")
            dependencies {
                api(project(":compose:ui:ui-graphics"))
                api(project(":compose:ui:ui-unit"))
                api(project(":compose:ui:ui-util"))
                api("org.jetbrains.compose.runtime:runtime:${libs.versions.composeRuntime.get()}")
                api("org.jetbrains.compose.runtime:runtime-saveable:${libs.versions.composeRuntime.get()}")
                implementation(libs.kotlinx.coroutines.core)
            }
        }
        // Upstream's nonAndroidMain declares `expect`s (PlatformFont, WeakReference, ...)
        // that its nativeMain implements, so it needs its own level above nativeMain.
        val nonAndroidMain = create("nonAndroidMain") {
            dependsOn(commonMain.get())
            kotlin.srcDir("src/vendor/nonAndroid/kotlin")
        }
        nativeMain {
            dependsOn(nonAndroidMain)
            kotlin.srcDir("src/vendor/native/kotlin")
        }
    }

    compilerOptions {
        freeCompilerArgs.addAll(
            "-Xcollection-literals",
            "-Xexpect-actual-classes",
            "-opt-in=kotlinx.cinterop.ExperimentalForeignApi",
            "-opt-in=androidx.compose.ui.InternalComposeUiApi",
            "-opt-in=androidx.compose.ui.ExperimentalComposeUiApi"
        )
    }
}
