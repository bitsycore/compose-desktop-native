package apidemo

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import com.compose.sdl.text.fontFromBytes
import com.compose.sdl.loadComposeResourceBytes

// ==================
// MARK: Monospace body font - native actuals (data.kres)
// ==================
// Same upstream Font(identity, data) the JVM actuals use (via fontFromBytes, its
// shared-native seam), bytes from data.kres.

actual val monoFontFamily: FontFamily? by lazy {
    val vBytes = loadComposeResourceBytes("font/NotoSansMono.ttf")
    if (vBytes == null) {
        println("apidemo: NotoSansMono.ttf not bundled - body uses the default font")
        null
    } else {
        FontFamily(fontFromBytes(identity = kMonoFamily, data = vBytes))
    }
}

actual val monoFontFamilyName: String? by lazy {
    if (monoFontFamily != null) kMonoFamily else null
}

/** The italic member (font/NotoSans-Italic.ttf) keeps FontStyle.Italic a real italic. */
actual val defaultFontFamily: FontFamily? by lazy {
    val vBytes = loadComposeResourceBytes("font/NotoSans.ttf")
    if (vBytes == null) {
        println("apidemo: NotoSans.ttf not bundled - using the platform default font")
        null
    } else {
        val vItalicBytes = loadComposeResourceBytes("font/NotoSans-Italic.ttf")
        FontFamily(listOfNotNull(
            fontFromBytes(identity = kDefaultFamily, data = vBytes),
            vItalicBytes?.let { fontFromBytes(identity = "$kDefaultFamily-italic", data = it, style = FontStyle.Italic) },
        ))
    }
}
