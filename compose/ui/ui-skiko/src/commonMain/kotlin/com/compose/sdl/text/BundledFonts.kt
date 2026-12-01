package com.compose.sdl.text

import androidx.compose.ui.text.font.GenericFontFamily

// ==================
// MARK: BundledFonts - app-bundled faces for the generic families
// ==================

/**
 * Fonts the app bundles for the generic families - by default the bridge plugin's
 * data.kres `font/NotoSans.ttf` / `NotoSans-Italic.ttf` (SansSerif, hence
 * `FontFamily.Default`) and `font/NotoSansMono.ttf` (Monospace).
 *
 * Upstream's FontCache (PlatformFont.nonAndroid.kt, PORT edits) puts [aliasesFor] ahead of
 * its system aliases and registers the faces (BundledFonts.skia.kt), so a bundled family
 * wins and anything unbundled resolves to the system font exactly as upstream.
 *
 * Skia-free on purpose: this byte store is reachable from every native source set, the
 * typefaces are built on the skiko side.
 */
object BundledFonts {
	private const val kAliasPrefix = "compose-native-bundled:"

	private val mFaces = mutableMapOf<String, MutableList<ByteArray>>()

	/** Bumped on every registration; FontCache re-installs when it changes. */
	var version: Int = 0
		private set

	/**
	 * Registers [bytes] as a face of the generic family [genericFamily]
	 * (`FontFamily.SansSerif.name`, `FontFamily.Monospace.name`, ...). Upright and italic
	 * faces of one family register separately under the same name.
	 */
	fun register(genericFamily: String, bytes: ByteArray) {
		mFaces.getOrPut(genericFamily) { mutableListOf() } += bytes
		version++
	}

	/** Convenience for `FontFamily.SansSerif` / `FontFamily.Monospace` / ... */
	fun register(family: GenericFontFamily, bytes: ByteArray) = register(family.name, bytes)

	/** True when [genericFamily] has a bundled face. */
	fun isBundled(genericFamily: String): Boolean = genericFamily in mFaces

	internal fun aliasesFor(genericFamily: String): List<String> =
		if (genericFamily in mFaces) listOf(aliasOf(genericFamily)) else emptyList()

	internal fun aliasOf(genericFamily: String): String = kAliasPrefix + genericFamily

	internal val faces: Map<String, List<ByteArray>> get() = mFaces
}
