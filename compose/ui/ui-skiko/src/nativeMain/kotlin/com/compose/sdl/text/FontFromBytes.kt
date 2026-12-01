package com.compose.sdl.text

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight

/**
 * Upstream's `androidx.compose.ui.text.platform.Font(identity, data, weight, style,
 * variationSettings)`, reachable from shared native code.
 *
 * Upstream declares it next to Skia-typed API, so in this port it lives on :ui-skiko's two
 * parallel skiko branches (official / fork), which a source set shared by every native
 * target can't see. Code compiled per target can call upstream's directly; this is the same
 * function through an expect/actual.
 */
expect fun fontFromBytes(
	identity: String,
	data: ByteArray,
	weight: FontWeight = FontWeight.Normal,
	style: FontStyle = FontStyle.Normal,
	variationSettings: FontVariation.Settings = FontVariation.Settings(weight, style),
): Font
