package com.compose.sdl.text

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit

// ==================
// MARK: IconText - icon-font text on the standard text path
// ==================

/**
 * A single-line, non-wrapping [BasicText] in an icon font - the glyph primitive
 * [com.compose.sdl.icons.IconFontIcon] builds on.
 *
 * [fontFamily] is an ordinary Compose family; an icon font with variable axes
 * (Material Symbols FILL / wght / GRAD / opsz) carries them on its upstream
 * `Font(identity, data, variationSettings = ...)`.
 */
@Composable
fun IconText(
	text: String,
	fontFamily: FontFamily,
	modifier: Modifier = Modifier,
	color: Color = Color.Unspecified,
	fontSize: TextUnit,
	textAlign: TextAlign = TextAlign.Start,
) {
	BasicText(
		text = text,
		modifier = modifier,
		style = TextStyle(
			color = if (color == Color.Unspecified) Color.Black else color,
			fontSize = fontSize,
			fontFamily = fontFamily,
			textAlign = textAlign,
		),
		softWrap = false,
		maxLines = 1,
	)
}
