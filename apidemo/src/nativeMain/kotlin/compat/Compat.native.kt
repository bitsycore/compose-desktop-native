package apidemo.compat

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.platform.ClipEntry
import com.compose.sdl.LocalComposeNativeWindow
import com.compose.sdl.appDataDir
import com.compose.sdl.fileManagerName
import com.compose.sdl.registerMemoryResource
import com.compose.sdl.removeMemoryResource
import com.compose.sdl.res.ResourceKind
import com.compose.sdl.res.painterResource
import com.compose.sdl.revealInFileManager
import com.compose.sdl.showOpenFileDialog
import com.compose.sdl.showSaveFileDialog
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import io.ktor.client.*
import io.ktor.client.engine.curl.*
import okio.FileSystem

// ==================
// MARK: Native actuals - pure delegation to the port's SDL-backed APIs
// ==================

actual fun appDataDir(inOrg: String, inApp: String): String? =
    appDataDir(inOrg, inApp)

actual fun revealInFileManager(inPath: String, inOnResult: ((Boolean) -> Unit)?) =
    revealInFileManager(inPath, inOnResult)

actual fun fileManagerName(): String = fileManagerName()

actual fun showSaveFileDialog(inDefaultName: String?, inOnResult: (String?) -> Unit) =
    showSaveFileDialog(inDefaultName, inOnResult)

actual fun showOpenFileDialog(inOnResult: (String?) -> Unit) =
    showOpenFileDialog(inOnResult)

actual fun clipEntryOfText(inText: String): ClipEntry = ClipEntry.withPlainText(inText)

actual fun registerMemoryImage(inKey: String, inBytes: ByteArray) = registerMemoryResource(inKey, inBytes)

actual fun removeMemoryImage(inKey: String) = removeMemoryResource(inKey)

@Composable
actual fun memoryImagePainter(inKey: String, inSvg: Boolean): Painter =
    painterResource(inKey, if (inSvg) ResourceKind.Svg else ResourceKind.Raster)

/** Upstream TextMeasurer at density 1 so the px-valued font size maps 1:1
(the caller passes an already density-scaled size). Same as the jvm actual. */
private val kRowMeasurer: TextMeasurer by lazy {
    TextMeasurer(createFontFamilyResolver(), Density(1f), LayoutDirection.Ltr)
}

actual fun wrappedRowCount(inText: String, inFontPx: Int, inMaxWidthPx: Int, inFamilyName: String?): Int =
    runCatching {
        kRowMeasurer.measure(
            AnnotatedString(inText),
            TextStyle(fontSize = inFontPx.sp, fontFamily = apidemo.monoFontFamily ?: FontFamily.Monospace),
            constraints = Constraints(maxWidth = inMaxWidthPx.coerceAtLeast(0)),
        ).lineCount
    }.getOrDefault(1)

/** Upstream's text pipeline has no global tab-width knob, so - like the jvm actual -
this only stores the preference. Backed by state so menu checkmarks recompose. */
private var mTabWidth by mutableStateOf(4)
actual var editorTabWidth: Int
    get() = mTabWidth
    set(value) {
        mTabWidth = value
    }

internal actual val systemFileSystem: FileSystem = FileSystem.SYSTEM

actual fun createApiHttpClient(): HttpClient =
    HttpClient(Curl)

@Composable
actual fun InstallWindowHooks(inOnCloseRequest: () -> Boolean, inOnKeyShortcut: (KeyEvent) -> Boolean) {
    val vWindow = LocalComposeNativeWindow.current
    DisposableEffect(inOnCloseRequest, inOnKeyShortcut) {
        vWindow.setOnCloseRequest(inOnCloseRequest)
        vWindow.setOnKeyShortcut(inOnKeyShortcut)
        onDispose { vWindow.setOnCloseRequest(null); vWindow.setOnKeyShortcut(null) }
    }
}
