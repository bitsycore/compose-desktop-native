// :ui-graphics - androidx.compose.ui.graphics.* split out of :ui (upstream layout).
// Canvas / Paint / Path / Brush / Color / ImageBitmap / Shader / GraphicsLayer.
// Since 1.13 the Skia implementation (SkiaBackedCanvas, GraphicsContext, image
// cache, …) is in :ui-skiko, as upstream; the remaining skikoRenderer sets hold
// upstream's few Skia-typed ui-graphics helpers. SDL-free, NOT on :sdl-core.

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
                api(project(":compose:ui:ui-geometry"))
                api(project(":compose:ui:ui-unit"))
                api(project(":compose:ui:ui-util"))
                api("org.jetbrains.compose.runtime:runtime:${libs.versions.composeRuntime.get()}")
                implementation(libs.kotlinx.coroutines.core)
                // androidx.collection comes transitively via :ui-util (api).
            }
        }
        nativeMain {
            kotlin.srcDir("src/vendor/native/kotlin")
        }

        val skikoRendererMain = create("skikoRendererMain") {
            dependsOn(nativeMain.get())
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
            val skikoRendererMingwSharedMain = create("skikoRendererMingwSharedMain") {
                dependsOn(nativeMain.get())
                kotlin.srcDir("src/skikoRendererMain/kotlin")
                kotlin.srcDir("src/vendor/skikoRenderer/kotlin")
                dependencies {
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
            "-Xexpect-actual-classes",
            "-opt-in=kotlinx.cinterop.ExperimentalForeignApi",
            "-opt-in=androidx.compose.ui.InternalComposeUiApi",
            "-opt-in=androidx.compose.ui.ExperimentalComposeUiApi"
        )
    }
}
