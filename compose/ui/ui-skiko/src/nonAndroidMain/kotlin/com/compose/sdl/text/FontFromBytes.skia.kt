package com.compose.sdl.text

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight

actual fun fontFromBytes(
	identity: String,
	data: ByteArray,
	weight: FontWeight,
	style: FontStyle,
	variationSettings: FontVariation.Settings,
): Font = androidx.compose.ui.text.platform.Font(identity, data, weight, style, variationSettings)
