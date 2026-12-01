import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget

// :foundation - androidx.compose.foundation.* vendored VERBATIM from upstream.
// Sits on :animation / :foundation-layout / :animation-core / :ui, like upstream.
//
// Provenance = foundation/compose-fork.txt + scripts/compose-fork/compose.properties.
// Never hand-edit files under src/vendor/ - change the manifest and re-run
// `python scripts/compose-fork/sync.py compose/foundation/foundation`.
//
// DarkTheme: the `_isSystemInDarkTheme()` actual (src/nativeMain/.../DarkTheme.native.kt)
// asks `systemThemeIsDarkProvider` (installed by the SDL window layer), else false.
//
// Published as com.bitsycore.compose.foundation:foundation.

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
                api(project(":compose:ui:ui"))
                api(project(":compose:animation:animation-core"))
                api(project(":compose:animation:animation"))
                api(project(":compose:foundation:foundation-layout"))
                // PolygonShape / MorphPolygonShape (new in Compose Multiplatform 1.13.0).
                implementation(libs.androidx.graphics.shapes)
            }
        }
        nativeMain {
            kotlin.srcDir("src/vendor/native/kotlin")
        }
    }

    compilerOptions {
        freeCompilerArgs.addAll(
            "-Xcollection-literals",
            "-Xexpect-actual-classes",
            "-opt-in=kotlinx.cinterop.ExperimentalForeignApi",
            "-opt-in=androidx.compose.foundation.ExperimentalFoundationApi",
            "-opt-in=androidx.compose.ui.InternalComposeUiApi",
            "-opt-in=androidx.compose.ui.ExperimentalComposeUiApi",
        )
    }
}
