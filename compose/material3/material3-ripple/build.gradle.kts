// :material3-ripple - androidx.compose.material3.ripple, vendored VERBATIM from
// upstream into src/vendor/. New upstream module in Compose Multiplatform 1.13.0:
// material3's ripple moved here (RippleNodeConfiguration / createRippleModifierNode).
//
// Provenance = material3-ripple/compose-fork.txt + scripts/compose-fork/compose.properties.
// Never hand-edit files under src/vendor/ - change the manifest and re-run sync.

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
				api(project(":compose:foundation:foundation"))
				implementation(project(":compose:animation:animation"))
				implementation(libs.androidx.collection)
			}
			kotlin.srcDir("src/vendor/common/kotlin")
		}
		nativeMain {
			kotlin.srcDir("src/vendor/native/kotlin")
		}
	}

	compilerOptions {
		freeCompilerArgs.addAll(
			"-Xexpect-actual-classes",
			"-opt-in=androidx.compose.foundation.ExperimentalFoundationApi",
			"-opt-in=androidx.compose.ui.ExperimentalComposeUiApi",
			"-opt-in=androidx.compose.ui.InternalComposeUiApi",
		)
	}
}
