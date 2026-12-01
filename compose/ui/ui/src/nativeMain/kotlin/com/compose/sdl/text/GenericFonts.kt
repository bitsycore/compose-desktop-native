package com.compose.sdl.text

import androidx.compose.ui.text.font.FontFamily
import com.compose.sdl.loadComposeResourceBytes

// ==================
// MARK: Bundled default fonts (FontFamily.Default / SansSerif / Monospace)
// ==================

private var mRegistered = false

/**
 * Registers the default fonts the bridge plugin bundles into data.kres with [BundledFonts]:
 * `font/NotoSans.ttf` + `font/NotoSans-Italic.ttf` back SansSerif (so `FontFamily.Default`),
 * `font/NotoSansMono.ttf` backs Monospace. A missing file leaves that family on the
 * system font, as upstream.
 *
 * Idempotent; called from WindowInstance before the first composition (data.kres is
 * loadable by then).
 */
fun registerGenericFonts() {
	if (mRegistered) return
	mRegistered = true
	for ((vPath, vFamily) in listOf(
		"font/NotoSans.ttf" to FontFamily.SansSerif,
		"font/NotoSans-Italic.ttf" to FontFamily.SansSerif,
		"font/NotoSansMono.ttf" to FontFamily.Monospace,
	)) {
		loadComposeResourceBytes(vPath)?.let { BundledFonts.register(vFamily, it) }
	}
}
