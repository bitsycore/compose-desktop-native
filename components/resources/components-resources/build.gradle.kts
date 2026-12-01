// :components-resources - the official Compose Multiplatform resources runtime
// (org.jetbrains.compose.components:components-resources), vendored because the
// Maven artifact ships no mingwX64/linux klibs. Public API is byte-for-byte
// upstream (painterResource / stringResource / Font / qualifiers / Res codegen
// compatibility); the platform layer is this port's (data.kres reading, SDL
// locale/theme environment), the Font / Image / SVG actuals are upstream's skiko ones. Apps' JVM
// targets keep using the official Maven artifact - this module is native-only.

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
			kotlin.srcDir("src/vendor/common/kotlin")
			dependencies {
				// foundation (isSystemInDarkTheme in ResourceEnvironment) pulls the
				// whole ui surface + loadComposeResourceBytes + the sdl3 cinterop
				// types transitively (all edges are api).
				api(project(":compose:foundation:foundation"))
				implementation(libs.kotlinx.coroutines.core)
			}
		}
		// Upstream's blockingMain declares `expect`s (runResourceBlocking) that its
		// nativeMain implements, so it needs its own level above nativeMain.
		val blockingMain = create("blockingMain") {
			dependsOn(commonMain.get())
			kotlin.srcDir("src/vendor/blocking/kotlin")
		}
		nativeMain {
			dependsOn(blockingMain)
			kotlin.srcDir("src/vendor/native/kotlin")
		}

		// Upstream's skikoMain Font / Image / SVG actuals use org.jetbrains.skia and
		// :ui-skiko's skiko-side API, so they compile on TWO PARALLEL branches over the
		// same directory - official skiko for macOS/Linux, the bitsycore fork for
		// mingwX64 - like :ui-skiko and coil (a shared nativeMain can't see either skiko).
		fun skikoBranch(inName: String, inSkiko: Any) = create(inName) {
			dependsOn(nativeMain.get())
			kotlin.srcDir("src/vendor/skiko/kotlin")
			dependencies { implementation(inSkiko) }
		}
		val vOfficial = skikoBranch("resourcesSkikoMain", libs.skiko)
		get("macosArm64Main").dependsOn(vOfficial)
		get("linuxX64Main").dependsOn(vOfficial)
		get("linuxArm64Main").dependsOn(vOfficial)
		if (vHostSupportsMingw) {
			val vFork = skikoBranch(
				"resourcesSkikoMingwMain",
				"com.bitsycore.skiko:skiko:${providers.gradleProperty("skikoMingwVersion").getOrElse(libs.versions.skikoMingw.get())}",
			)
			get("mingwX64Main").dependsOn(vFork)
		}
	}

	compilerOptions {
		freeCompilerArgs.addAll(
			"-Xexpect-actual-classes",
			// Upstream's library build opts the whole module into its own
			// annotations; the vendored files rely on that.
			"-opt-in=org.jetbrains.compose.resources.InternalResourceApi",
			"-opt-in=org.jetbrains.compose.resources.ExperimentalResourceApi",
		)
	}
}
