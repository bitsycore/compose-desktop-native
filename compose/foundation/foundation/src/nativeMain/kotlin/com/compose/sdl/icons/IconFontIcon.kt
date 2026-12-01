package com.compose.sdl.icons

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// ==================
// MARK: IconFontIcon - codepoint-based Icon rendered via a text glyph
// ==================

/** Renders a single Unicode codepoint from an icon [fontFamily] (Material Symbols or
   any glyph font, loaded through upstream's `Font(identity, data, variationSettings)`)
   at the given size.

   A project-only extension: upstream Compose Icon takes only Painter / ImageVector,
   never a codepoint. Variable-font axes (Material Symbols fill / weight / grade /
   opticalSize) are part of the family's Font variationSettings. */
@Composable
fun IconFontIcon(
	codepoint: Int,
	fontFamily: FontFamily,
	contentDescription: String?,
	modifier: Modifier = Modifier,
	tint: Color = IconDefaults.LocalContentColor,
	size: Dp = IconDefaults.DefaultIconSize,
) {
	// CENTER the glyph in the icon box. The glyph's natural text box is TALLER than
	// `size` - its height is the font's ascent+descent, and Material Symbols' em box
	// overshoots the nominal icon size - so the glyph used to render ~13% of the icon
	// size too LOW. This mirrors the JVM actual's explicit baseline math
	// (`y = height/2 - (ascent+descent)/2` in MaterialSymbolsIcon.jvm.kt): IconText
	// sets no lineHeight, so its box height IS ascent+descent and centering that box
	// centers the same span the JVM centers.
	//
	// `wrapContentSize(unbounded = true)` is load-bearing: Modifier.size() hands the
	// child FIXED constraints, so without it the text is measured at exactly `size`,
	// nothing overflows, and contentAlignment has nothing to align.
	Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
		com.compose.sdl.text.IconText(
			text = codepointToString(codepoint),
			modifier = Modifier.wrapContentSize(Alignment.Center, unbounded = true),
			fontFamily = fontFamily,
			color = tint,
			// Dp → sp through the density, so the glyph keeps matching the dp box when
			// LocalDensity carries a fontScale.
			fontSize = with(LocalDensity.current) { size.toSp() },
		)
	}
}

internal object IconDefaults {
	val DefaultIconSize: Dp = 24.dp
	/** STATIC fallback tint for direct IconFontIcon use - :foundation cannot
	   read material3's LocalContentColor (module layering, same as upstream).
	   The themed default lives one layer up: MaterialSymbols<Style> defaults
	   its tint to material3's LocalContentColor.current, mirroring upstream
	   material3 Icon. Prefer passing an explicit tint when calling
	   IconFontIcon directly. */
	val LocalContentColor: Color = Color.White
}

/** Converts a Unicode codepoint to a String, handling supplementary-plane
   codepoints (≥0x10000) via UTF-16 surrogate pairs. */
internal fun codepointToString(inCodepoint: Int): String {
	if (inCodepoint < 0x10000) return Char(inCodepoint).toString()
	val vAdj = inCodepoint - 0x10000
	val vHigh = (0xD800 or (vAdj shr 10)).toChar()
	val vLow = (0xDC00 or (vAdj and 0x3FF)).toChar()
	return charArrayOf(vHigh, vLow).concatToString()
}
