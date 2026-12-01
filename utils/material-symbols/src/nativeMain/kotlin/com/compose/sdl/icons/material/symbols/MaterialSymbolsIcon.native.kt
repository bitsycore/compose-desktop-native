package com.compose.sdl.icons.material.symbols

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import com.compose.sdl.text.fontFromBytes
import androidx.compose.ui.unit.Dp
import com.compose.sdl.icons.IconFontIcon
import com.compose.sdl.loadComposeResourceBytes

// ==================
// MARK: renderMaterialSymbol - native actual (upstream Font + IconFontIcon)
// ==================

private val mFontBytes = mutableMapOf<String, ByteArray?>()

/** The style's font bytes from data.kres, loaded once; null (warned once) when the app
   doesn't bundle the font - the icon then renders blank. */
private fun fontBytes(style: MaterialSymbolsIcon): ByteArray? = mFontBytes.getOrPut(style.Family) {
	loadComposeResourceBytes(style.DefaultResourcePath).also {
		if (it == null) {
			println(
				"${style.Family}: font missing at \"${style.DefaultResourcePath}\" in data.kres. " +
					"Add the font to your app's resources."
			)
		}
	}
}

/**
 * The style's variable font as a Compose [FontFamily] instanced at the given axes, through
 * upstream's `Font(identity, data, variationSettings)` (via fontFromBytes) - upstream keys its typeface cache
 * on the variation settings, so every axes combination gets its own instance. Null when
 * the font isn't bundled.
 *
 * Fill is quantised to 1/100 so an animated fill hits a bounded set of instances.
 */
fun MaterialSymbolsIcon.fontFamily(
	fill: Float = MaterialIconAxisDefaults.Fill,
	weight: Int = MaterialIconAxisDefaults.Weight,
	grade: Int = MaterialIconAxisDefaults.Grade,
	opticalSize: Int = MaterialIconAxisDefaults.OpticalSize,
): FontFamily? {
	val vBytes = fontBytes(this) ?: return null
	val vFill = kotlin.math.round(fill * 100f) / 100f
	return FontFamily(
		fontFromBytes(
			identity = Family,
			data = vBytes,
			variationSettings = FontVariation.Settings(
				FontVariation.Setting("FILL", vFill),
				FontVariation.Setting("wght", weight.toFloat()),
				FontVariation.Setting("GRAD", grade.toFloat()),
				FontVariation.Setting("opsz", opticalSize.toFloat()),
			),
		)
	)
}

@Composable
internal actual fun renderMaterialSymbol(
	style: MaterialSymbolsIcon,
	codepoint: Int,
	contentDescription: String?,
	modifier: Modifier,
	tint: Color,
	size: Dp,
	fill: Float,
	weight: Int,
	grade: Int,
	opticalSize: Int,
) {
	val vFamily = remember(style, fill, weight, grade, opticalSize) {
		style.fontFamily(fill, weight, grade, opticalSize)
	}
	if (vFamily == null) {
		// Keep the icon's footprint so layouts don't shift when the font is missing.
		Box(modifier.size(size))
		return
	}
	IconFontIcon(
		codepoint = codepoint,
		fontFamily = vFamily,
		contentDescription = contentDescription,
		modifier = modifier,
		tint = tint,
		size = size,
	)
}
