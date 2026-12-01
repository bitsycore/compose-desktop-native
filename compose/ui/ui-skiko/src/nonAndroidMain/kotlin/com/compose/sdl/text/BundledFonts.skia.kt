package com.compose.sdl.text

import org.jetbrains.skia.Data
import org.jetbrains.skia.FontMgr
import org.jetbrains.skia.FontVariation
import org.jetbrains.skia.Typeface

// ==================
// MARK: BundledFonts - Skia typefaces for upstream's FontCache
// ==================

private val kWeights = (100..900 step 100)

/** Bundled bytes → typefaces, built once per face (shared by every FontCache). */
private val mTypefaces = mutableMapOf<ByteArray, List<Typeface>>()

/**
 * Typefaces for one bundled face. A variable face with a `wght` axis yields one instance
 * per CSS weight (100..900), so bold / light match a real instance instead of a synthetic
 * emboldening. Empty when Skia can't open the bytes.
 */
private fun typefacesOf(bytes: ByteArray): List<Typeface> = mTypefaces.getOrPut(bytes) {
	val vBase = FontMgr.default.makeFromData(Data.makeFromBytes(bytes)) ?: return@getOrPut emptyList()
	val vWeightAxis = vBase.variationAxes?.firstOrNull { it.tag == "wght" }
		?: return@getOrPut listOf(vBase)
	kWeights.map { vWeight ->
		val vValue = vWeight.toFloat().coerceIn(vWeightAxis.minValue, vWeightAxis.maxValue)
		vBase.makeClone(arrayOf(FontVariation("wght", vValue)))
	}
}

/** Registers every bundled face with [register] under its family alias and returns the
   [BundledFonts.version] installed. Called by upstream's FontCache (PORT edit). */
internal fun installBundledFonts(register: (Typeface, String) -> Unit): Int {
	for ((vFamily, vFaces) in BundledFonts.faces) {
		val vAlias = BundledFonts.aliasOf(vFamily)
		for (vBytes in vFaces) {
			for (vTypeface in typefacesOf(vBytes)) register(vTypeface, vAlias)
		}
	}
	return BundledFonts.version
}
