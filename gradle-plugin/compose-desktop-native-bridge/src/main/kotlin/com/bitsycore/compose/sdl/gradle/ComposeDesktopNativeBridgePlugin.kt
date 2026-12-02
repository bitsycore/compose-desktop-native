package com.bitsycore.compose.sdl.gradle

import org.gradle.api.GradleException
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.initialization.Settings
import java.util.Properties

// ==================
// MARK: Bridge table
// ==================

/**
 * Official Compose Multiplatform coordinates → the port's com.bitsycore fork
 * coordinates. The fork mirrors upstream's per-area groups under the bitsycore
 * name (org.jetbrains.compose.ui:ui → com.bitsycore.compose.ui:ui, …), so each
 * value is the full `group:artifact`. Mirrors the repo-internal
 * FULL-COMMONIZATION BRIDGE (root build.gradle.kts): ui-graphics / ui-text /
 * ui-skiko are their own modules (upstream layout). The runtime is deliberately absent - the
 * official org.jetbrains.compose.runtime klibs serve every target, never
 * substituted. The table also covers the ECOSYSTEM libraries the port vendors
 * (Koin, Coil 3, Pulse MVI) - see the grouped entries below.
 *
 * RELATIONSHIP TO THE REPO-INTERNAL FULL-COMMONIZATION BRIDGE (root
 * build.gradle.kts): the two are NOT mirror images, and should not be made into
 * one. This table must cover every coordinate the port PUBLISHES, because a
 * consumer can declare any of them. The root build only needs a rule for the
 * coordinates an IN-REPO module actually declares as a Maven coordinate in its
 * commonMain; in-repo modules reach everything else through `project(...)`,
 * which needs no substitution. So this table is legitimately the larger of the
 * two (today: animation-graphics, material-ripple and ui-backhandler are here
 * and not there). What IS an error is a published coordinate missing HERE.
 */
private val bridgeTable = mapOf(
    "org.jetbrains.compose.ui:ui" to "com.bitsycore.compose.ui:ui",
    "org.jetbrains.compose.ui:ui-graphics" to "com.bitsycore.compose.ui:ui-graphics",
    "org.jetbrains.compose.ui:ui-text" to "com.bitsycore.compose.ui:ui-text",
    "org.jetbrains.compose.ui:ui-skiko" to "com.bitsycore.compose.ui:ui-skiko",
    "org.jetbrains.compose.ui:ui-unit" to "com.bitsycore.compose.ui:ui-unit",
    "org.jetbrains.compose.ui:ui-geometry" to "com.bitsycore.compose.ui:ui-geometry",
    "org.jetbrains.compose.ui:ui-util" to "com.bitsycore.compose.ui:ui-util",
    "org.jetbrains.compose.ui:ui-backhandler" to "com.bitsycore.compose.ui:ui-backhandler",
    "org.jetbrains.compose.ui:ui-tooling-preview" to "com.bitsycore.compose.ui:ui-tooling-preview",
    "org.jetbrains.compose.foundation:foundation" to "com.bitsycore.compose.foundation:foundation",
    "org.jetbrains.compose.foundation:foundation-layout" to "com.bitsycore.compose.foundation:foundation-layout",
    "org.jetbrains.compose.animation:animation" to "com.bitsycore.compose.animation:animation",
    "org.jetbrains.compose.animation:animation-core" to "com.bitsycore.compose.animation:animation-core",
    "org.jetbrains.compose.animation:animation-graphics" to "com.bitsycore.compose.animation:animation-graphics",
    "org.jetbrains.compose.material3:material3" to "com.bitsycore.compose.material3:material3",
    "org.jetbrains.compose.material3:material3-ripple" to "com.bitsycore.compose.material3:material3-ripple",
    "org.jetbrains.compose.material:material-ripple" to "com.bitsycore.compose.material:material-ripple",
    // material3-adaptive. Upstream publishes ios + macosArm64 only - no linux,
    // no mingw - so the four artifacts are vendored. Nothing in the sources
    // blocked those targets; upstream simply did not enable them.
    "org.jetbrains.compose.material3.adaptive:adaptive"
        to "com.bitsycore.compose.material3.adaptive:adaptive",
    "org.jetbrains.compose.material3.adaptive:adaptive-layout"
        to "com.bitsycore.compose.material3.adaptive:adaptive-layout",
    "org.jetbrains.compose.material3.adaptive:adaptive-navigation"
        to "com.bitsycore.compose.material3.adaptive:adaptive-navigation",
    "org.jetbrains.compose.material3.adaptive:adaptive-navigation3"
        to "com.bitsycore.compose.material3.adaptive:adaptive-navigation3",
    "org.jetbrains.compose.components:components-resources" to "com.bitsycore.compose.components:components-resources",
    "org.jetbrains.androidx.navigation3:navigation3-ui" to "com.bitsycore.navigation3:navigation3-ui",

    // ============
    //  Ecosystem libraries the port vendors because upstream stops short of
    //  Kotlin/Native desktop. Same deal: declare the OFFICIAL coordinate, get
    //  the port's klib on native desktop targets only.

    // Koin. koin-core itself publishes mingwX64 + linux and is NOT substituted.
    // koin-compose-viewmodel-navigation is absent on purpose: it needs nav2's
    // navigation-compose, which has no mingwX64/linux klibs under either
    // coordinate set - use koin-compose-navigation3.
    "io.insert-koin:koin-core-viewmodel" to "com.bitsycore.koin:koin-core-viewmodel",
    "io.insert-koin:koin-compose" to "com.bitsycore.koin:koin-compose",
    "io.insert-koin:koin-compose-viewmodel" to "com.bitsycore.koin:koin-compose-viewmodel",
    "io.insert-koin:koin-compose-navigation3" to "com.bitsycore.koin:koin-compose-navigation3",

    // Coil 3 - no mingwX64 upstream anywhere, no desktop native at all for the
    // compose layer.
    "io.coil-kt.coil3:coil-core" to "com.bitsycore.coil3:coil-core",
    "io.coil-kt.coil3:coil" to "com.bitsycore.coil3:coil",
    "io.coil-kt.coil3:coil-compose-core" to "com.bitsycore.coil3:coil-compose-core",
    "io.coil-kt.coil3:coil-compose" to "com.bitsycore.coil3:coil-compose",
    "io.coil-kt.coil3:coil-svg" to "com.bitsycore.coil3:coil-svg",
    "io.coil-kt.coil3:coil-network-core" to "com.bitsycore.coil3:coil-network-core",
    "io.coil-kt.coil3:coil-network-ktor3" to "com.bitsycore.coil3:coil-network-ktor3",

    // Pulse MVI. Upstream publishes com.bitsycore.lib:*. Pulse is itself a
    // com.bitsycore library, so the port's republish is namespaced under THIS
    // project - a bare com.bitsycore.pulse:* would read like an upstream
    // coordinate and could collide with one later.
    "com.bitsycore.lib:pulse" to "com.bitsycore.compose.desktop.native.pulse:pulse",
    "com.bitsycore.lib:pulse-viewmodel" to "com.bitsycore.compose.desktop.native.pulse:pulse-viewmodel",
    "com.bitsycore.lib:pulse-compose" to "com.bitsycore.compose.desktop.native.pulse:pulse-compose",
    "com.bitsycore.lib:pulse-test" to "com.bitsycore.compose.desktop.native.pulse:pulse-test",
)

/** The K/N desktop targets the port serves; configuration names carry the token. */
private val nativeTargetTokens = listOf("mingwX64", "linuxX64", "linuxArm64", "macosArm64")

/** Gradle property overriding the substitution version (default: the plugin's own). */
private const val versionProperty = "composeDesktopNative.version"

/**
 * Gradle property ("false") disabling the dependency substitution while keeping
 * the rest of the plugin (data.kres packaging, app icon, `compose.desktop.native`
 * DSL). For builds that already provide the port modules another way - the port
 * repo itself sets it: its root build substitutes the official coords to
 * PROJECT modules, and the published klibs don't exist for dev versions.
 */
private const val substitutionProperty = "composeDesktopNative.substitution"

// ==================
// MARK: composeDesktopNative { } - version info exposed to the consumer
// ==================

/**
 * Read-only info the bridge exposes to the consuming build as the project
 * extension `composeDesktopNative`. Use it to declare the official Compose
 * Multiplatform coordinates that match the port's vendored sources, so
 * jvm/android targets stay aligned with what the native klibs were built from
 * (no more reading compose.properties at the release tag by hand):
 *
 * ```kotlin
 * commonMain.dependencies {
 *     implementation("org.jetbrains.compose.runtime:runtime:${composeDesktopNative.composeRuntime}")
 *     implementation("org.jetbrains.compose.ui:ui:${composeDesktopNative.compose}")
 *     implementation("org.jetbrains.compose.foundation:foundation:${composeDesktopNative.compose}")
 *     implementation("org.jetbrains.compose.material3:material3:${composeDesktopNative.composeMaterial3}")
 * }
 * ```
 *
 * The same values are mirrored into `project.extra` (keys `composeDesktopNative.compose`,
 * `.composeMaterial3`, `.composeRuntime`, `.version`) for builds that apply the
 * plugin from settings, where the type-safe accessor is not generated.
 *
 * The substituted PORT klib version is overridden with the
 * `composeDesktopNative.version` Gradle property (see [version]); this extension
 * only reports the effective value.
 */
open class ComposeDesktopNativeBridgeExtension(
	/** The port klib version substituted on native targets (after the `composeDesktopNative.version` override). */
	val version: String,
	/** Official Compose version for ui / foundation / animation / material. */
	val compose: String,
	/** Official material3 version (versioned separately upstream). */
	val composeMaterial3: String,
	/** Official material3-adaptive version (its own release train again). */
	val composeMaterial3Adaptive: String,
	/** Official Compose runtime version (never substituted; serves every target). */
	val composeRuntime: String,
)

// ==================
// MARK: Plugin
// ==================

/**
 * Installs the Compose Desktop Native bridge in a consuming build: every NATIVE
 * target configuration substitutes the official Compose Multiplatform
 * coordinates for the port's published klibs, so shared code declares ONE set
 * of official coords and resolves on all CMP platforms + the port's desktop
 * targets.
 *
 * Apply in settings.gradle.kts (covers every project) or in a single module's
 * build.gradle.kts. The substituted version defaults to the plugin's own
 * version - override with `composeDesktopNative.version` in gradle.properties.
 * The official Compose versions the port tracks are exposed via the
 * `composeDesktopNative` extension (see [ComposeDesktopNativeBridgeExtension]).
 */
class ComposeDesktopNativeBridgePlugin : Plugin<Any> {

	override fun apply(target: Any) {
		when (target) {
			is Settings -> target.gradle.lifecycle.beforeProject { project -> installBridge(project) }
			is Project -> installBridge(target)
			else -> throw GradleException(
				"com.bitsycore.compose-desktop-native.bridge must be applied to a Settings or Project, " +
					"got ${target::class.java.name}"
			)
		}
	}
}

// ==================
// MARK: Installation
// ==================

private fun installBridge(project: Project) {
	// Applied in settings AND in the module (a common mix-up): the second install
	// would re-register the same configurations and tasks and fail the build.
	// The extension below is created exactly once, so it marks "already installed".
	if (project.extensions.findByName("composeDesktopNative") != null) return
	installResourcePackaging(project)
	installNativeApplicationDsl(project)
	installWindowsSkiaDll(project)

	// The effective port version: the override property, else the plugin's own.
	val version = project.providers.gradleProperty(versionProperty).orNull ?: bridgeProperty("version")

	// Advertise the Compose versions the port tracks so consumers align their
	// official coords without guessing. Extension for the common per-module apply
	// (type-safe accessor); extra properties for the settings apply (no accessor).
	project.extensions.create(
		"composeDesktopNative",
		ComposeDesktopNativeBridgeExtension::class.java,
		version,
		bridgeProperty("compose"),
		bridgeProperty("composeMaterial3"),
		bridgeProperty("composeMaterial3Adaptive"),
		bridgeProperty("composeRuntime"),
	)
	project.extensions.extraProperties.let { extra ->
		extra["composeDesktopNative.version"] = version
		extra["composeDesktopNative.compose"] = bridgeProperty("compose")
		extra["composeDesktopNative.composeMaterial3"] = bridgeProperty("composeMaterial3")
		extra["composeDesktopNative.composeMaterial3Adaptive"] =
			bridgeProperty("composeMaterial3Adaptive")
		extra["composeDesktopNative.composeRuntime"] = bridgeProperty("composeRuntime")
	}

	val substitutionEnabled = project.providers.gradleProperty(substitutionProperty).orNull?.toBoolean() ?: true
	if (!substitutionEnabled) return

	project.configurations.configureEach { configuration ->
		if (nativeTargetTokens.any { configuration.name.contains(it, ignoreCase = true) }) {
			configuration.resolutionStrategy.dependencySubstitution { substitutions ->
				for ((official, forkCoord) in bridgeTable) {
					substitutions.substitute(substitutions.module(official))
						.using(substitutions.module("$forkCoord:$version"))
						.because(
							"Compose Desktop Native bridge - the official artifact ships no " +
								"mingwX64/linux Kotlin/Native klibs"
						)
				}
			}
		}
	}
}

/** The plugin's own version + the Compose versions it tracks, stamped into a
   resource at build time (from the version catalog). `version` is the plugin's
   own release; the rest are the official CMP versions the port's vendored
   sources build against. */
private val bridgeProperties: Properties by lazy {
	val stream = ComposeDesktopNativeBridgePlugin::class.java
		.getResourceAsStream("bridge-version.properties")
		?: throw GradleException("com.bitsycore.compose-desktop-native.bridge: missing bridge-version.properties resource")
	Properties().apply { stream.use { load(it) } }
}

internal fun bridgeProperty(key: String): String =
	bridgeProperties.getProperty(key)
		?: throw GradleException("com.bitsycore.compose-desktop-native.bridge: bridge-version.properties has no '$key'")
