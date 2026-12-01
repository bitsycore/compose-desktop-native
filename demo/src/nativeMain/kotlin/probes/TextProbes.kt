import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.compose.sdl.nativeComposeWindow
import utils.encodeBmpBgra32
import utils.writeFile

// ==================
// MARK: Text probes - font resolution, paragraph layout, metrics.
// ==================
//
// Split out of MainNative.kt, which held the entry point plus 20 scenarios in
// 1240 lines. Behaviour is unchanged; each probe is `internal` so main()'s
// argument dispatch still reaches it.

/** --fonttest: same sample in FontFamily.Default (sans) and FontFamily.Monospace.
   Monospace used to collapse to the default sans; now it renders NotoSansMono
   (bundled because this source references FontFamily.Monospace). */
internal fun runFontTest() {
    nativeComposeWindow(
        title = "fonttest",
        width = 560,
        height = 220,
        onFrame = { vBridge, vFrame ->
            if (vFrame >= 10) {
                val vSnap = vBridge.snapshotBgra()
                if (vSnap != null) {
                    val (vW, vH, vBgra) = vSnap
                    writeFile("fonttest.bmp", encodeBmpBgra32(vW, vH, vBgra))
                    println("fonttest: wrote fonttest.bmp (${vW}x${vH})")
                }
                false
            } else true
        },
    ) {
        MaterialTheme(colorScheme = darkColorScheme()) {
            Column(Modifier.fillMaxSize().background(Color(0xFF202020)).padding(20.dp)) {
                val vSample = "Illegal1 lIO0 {}=>"
                Text(vSample, color = Color.White, fontSize = 30.sp)
                Text(
                    vSample, color = Color.Cyan, fontSize = 30.sp,
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                )
            }
        }
    }
}

/** Boots a real window, then builds an upstream Paragraph via the
   vendored factory (→ SkiaParagraph) for a long string constrained to a narrow width. Verifies it
   wrapped to multiple lines, has positive size, and that getHorizontalPosition/getOffsetForPosition
   round-trip - proving the paragraph-engine measurement bridge works. */
internal fun runParagraphTest() {
    nativeComposeWindow(
        title = "paragraphtest",
        width = 400,
        height = 200,
        onFrame = { _, frameIndex ->
            if (frameIndex == 10) {
                val vP = androidx.compose.ui.text.Paragraph(
                    text = "Hello world foo bar baz qux quux corge grault garply waldo",
                    style = androidx.compose.ui.text.TextStyle(fontSize = 16.sp),
                    constraints = androidx.compose.ui.unit.Constraints(maxWidth = 120),
                    density = androidx.compose.ui.unit.Density(1f),
                    fontFamilyResolver = androidx.compose.ui.text.font.createFontFamilyResolver(),
                    overflow = androidx.compose.ui.text.style.TextOverflow.Clip,
                )
                val vHpos = vP.getHorizontalPosition(3, true)
                val vOffBack = vP.getOffsetForPosition(androidx.compose.ui.geometry.Offset(vHpos, 2f))
                val vLine = vP.getLineForOffset(30)
                println("paragraphtest: lineCount=${vP.lineCount} w=${vP.width} h=${vP.height} hpos(3)=$vHpos offBack=$vOffBack lineFor(30)=$vLine")
                val vPass = vP.lineCount >= 2 && vP.height > 0f && vP.width > 0f && vOffBack in 2..4
                println(if (vPass) "paragraphtest: PASS (real width-wrapped Paragraph via SkiaParagraph)" else "paragraphtest: FAIL")
                false
            } else true
        },
    ) {
        Box(modifier = Modifier.fillMaxSize()) {}
    }
}

/** --linemetricstest: per-line geometry of a 3-line paragraph at two sizes. The line boxes
   must tile the paragraph (top(0)=0, bottom(i)=top(i+1), bottom(last)=height) and the caret
   must span its line. Guards the skiko fork's extern-C `Paragraph.lineMetrics` decode, which
   once returned constant ascent/descent and broke carets + selection on Windows. */
internal fun runLineMetricsTest() {
    nativeComposeWindow(
        title = "linemetricstest",
        width = 400,
        height = 200,
        onFrame = { _, frameIndex ->
            if (frameIndex == 10) {
                var vPass = true
                for (vSize in listOf(14, 48)) {
                    val vP = androidx.compose.ui.text.Paragraph(
                        text = "First line\nSecond line\nThird line",
                        style = androidx.compose.ui.text.TextStyle(fontSize = vSize.sp),
                        constraints = androidx.compose.ui.unit.Constraints(maxWidth = 2000),
                        density = androidx.compose.ui.unit.Density(1f),
                        fontFamilyResolver = androidx.compose.ui.text.font.createFontFamilyResolver(),
                    )
                    val vTops = (0 until vP.lineCount).map { vP.getLineTop(it) }
                    val vBottoms = (0 until vP.lineCount).map { vP.getLineBottom(it) }
                    val vCaret = vP.getCursorRect(vP.getLineStart(1) + 2)
                    println("linemetricstest: size=$vSize lines=${vP.lineCount} h=${vP.height} tops=$vTops bottoms=$vBottoms caret=${vCaret.top}..${vCaret.bottom}")
                    fun near(inA: Float, inB: Float) = kotlin.math.abs(inA - inB) <= 1.5f
                    val vOk = vP.lineCount == 3 &&
                        near(vTops[0], 0f) &&
                        near(vBottoms[0], vTops[1]) && near(vBottoms[1], vTops[2]) &&
                        near(vBottoms[2], vP.height) &&
                        near(vCaret.top, vTops[1]) && near(vCaret.bottom, vBottoms[1])
                    if (!vOk) vPass = false
                }
                println(if (vPass) "linemetricstest: PASS (line boxes tile, caret spans its line)" else "linemetricstest: FAIL")
                false
            } else true
        },
    ) {
        Box(modifier = Modifier.fillMaxSize()) {}
    }
}

/** Prints paragraph metrics (single-line cell, lineHeight-styled single + triple line,
   first baseline) for a font-size sweep at density 1 - the native half of the
   metrics-alignment probe. Mirror of MainJvm's `--metrics`; both must print the same
   numbers for the parity text drift to vanish. */
internal fun runMetricsProbe() {
    fun paragraph(inText: String, inSize: Int, inLineHeight: Int?, inM3Style: Boolean): androidx.compose.ui.text.Paragraph =
        androidx.compose.ui.text.Paragraph(
            text = inText,
            style = androidx.compose.ui.text.TextStyle(
                fontSize = inSize.sp,
                lineHeight = inLineHeight?.sp ?: androidx.compose.ui.unit.TextUnit.Unspecified,
                lineHeightStyle = if (inM3Style) {
                    androidx.compose.ui.text.style.LineHeightStyle(
                        alignment = androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center,
                        trim = androidx.compose.ui.text.style.LineHeightStyle.Trim.None,
                    )
                } else null,
            ),
            constraints = androidx.compose.ui.unit.Constraints(maxWidth = 10_000),
            density = androidx.compose.ui.unit.Density(1f),
            fontFamilyResolver = androidx.compose.ui.text.font.createFontFamilyResolver(),
            overflow = androidx.compose.ui.text.style.TextOverflow.Clip,
        )
    nativeComposeWindow(
        title = "metricsprobe",
        width = 300,
        height = 200,
        onFrame = { _, frameIndex ->
            if (frameIndex == 10) {
                for (vSize in listOf(11, 12, 14, 16, 22, 24)) {
                    val vLh = vSize + 6
                    val vCell = paragraph("Hg", vSize, null, false)
                    val vOne = paragraph("Hg", vSize, vLh, false)
                    val vThree = paragraph("Hg\nHg\nHg", vSize, vLh, false)
                    val vOneM3 = paragraph("Hg", vSize, vLh, true)
                    val vThreeM3 = paragraph("Hg\nHg\nHg", vSize, vLh, true)
                    println(
                        "metrics: size=$vSize lh=$vLh cell=${vCell.height} " +
                            "one=${vOne.height} three=${vThree.height} " +
                            "base1=${vOne.firstBaseline} base3=${vThree.lastBaseline} " +
                            "oneM3=${vOneM3.height} threeM3=${vThreeM3.height} base1M3=${vOneM3.firstBaseline}"
                    )
                }
                for ((vS, vL) in listOf(24 to 24, 24 to 25, 32 to 24, 16 to 16)) {
                    val vB = paragraph("Hg", vS, vL, true)
                    println("metrics: boundary $vS/$vL m3=${vB.height} base=${vB.firstBaseline}")
                }
                val vBig = paragraph("42", 48, 24, false)
                val vBigM3 = paragraph("42", 48, 24, true)
                println("metrics: big48/lh24 raw=${vBig.height} base=${vBig.firstBaseline} m3=${vBigM3.height} baseM3=${vBigM3.firstBaseline}")
                println("metricsprobe: DONE")
                false
            } else true
        },
    ) {
        Box(modifier = Modifier.fillMaxSize()) {}
    }
}

// ==================
// MARK: clicktest
// ==================

/** --lineheighttest: issue #5 - every LineHeightStyle.Alignment with lineHeight == fontSize
   (Trim.Both, Mode.Fixed), plus a superscript run, through the real Text measure path
   (foundation's resolveDefaults turns an unset baselineShift into BaselineShift.None).
   Proportional used to crash in skiko's setBaselineShift with a NaN shift. */
internal fun runLineHeightTest() {
    val vAlignments = listOf(
        "Proportional" to androidx.compose.ui.text.style.LineHeightStyle.Alignment.Proportional,
        "Top" to androidx.compose.ui.text.style.LineHeightStyle.Alignment.Top,
        "Center" to androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center,
        "Bottom" to androidx.compose.ui.text.style.LineHeightStyle.Alignment.Bottom,
    )
    nativeComposeWindow(
        title = "lineheighttest",
        width = 400,
        height = 300,
        onFrame = { _, frameIndex ->
            if (frameIndex == 10) {
                println("lineheighttest: PASS (all alignments measured + drawn)")
                false
            } else true
        },
    ) {
        Column(Modifier.fillMaxSize().background(Color.White)) {
            vAlignments.forEach { (vName, vAlignment) ->
                val vStyle = androidx.compose.material3.LocalTextStyle.current.copy(
                    fontSize = 20.sp,
                    lineHeight = 20.sp,
                    lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(
                        alignment = vAlignment,
                        trim = androidx.compose.ui.text.style.LineHeightStyle.Trim.Both,
                        mode = androidx.compose.ui.text.style.LineHeightStyle.Mode.Fixed,
                    ),
                )
                Text("Hello $vName", style = vStyle)
                Text(
                    androidx.compose.ui.text.buildAnnotatedString {
                        append("x")
                        pushStyle(androidx.compose.ui.text.SpanStyle(baselineShift = androidx.compose.ui.text.style.BaselineShift.Superscript))
                        append("2")
                        pop()
                    },
                    style = vStyle.copy(lineHeight = 30.sp),
                )
            }
        }
    }
}

/** --italictest: upright vs FontStyle.Italic for FontFamily.Default (bundled NotoSans +
   NotoSans-Italic: a REAL italic), Default bold, Monospace (NotoSansMono - no italic file
   exists, so a synthetic slant) and a system Serif (the OS italic face). */
internal fun runItalicTest() {
    nativeComposeWindow(
        title = "italictest",
        width = 640,
        height = 360,
        onFrame = { vBridge, vFrame ->
            if (vFrame >= 10) {
                val vSnap = vBridge.snapshotBgra()
                if (vSnap != null) {
                    val (vW, vH, vBgra) = vSnap
                    writeFile("italictest.bmp", encodeBmpBgra32(vW, vH, vBgra))
                    println("italictest: wrote italictest.bmp (${vW}x${vH})")
                }
                false
            } else true
        },
    ) {
        val vItalic = androidx.compose.ui.text.font.FontStyle.Italic
        val vBold = androidx.compose.ui.text.font.FontWeight.Bold
        val vMono = androidx.compose.ui.text.font.FontFamily.Monospace
        val vSerif = androidx.compose.ui.text.font.FontFamily.Serif
        Column(Modifier.fillMaxSize().background(Color.White).padding(12.dp)) {
            Row { Text("Default Hamburgefonts ", fontSize = 26.sp); Text("Hamburgefonts", fontSize = 26.sp, fontStyle = vItalic) }
            Row { Text("Bold Hamburgefonts ", fontSize = 26.sp, fontWeight = vBold); Text("Hamburgefonts", fontSize = 26.sp, fontWeight = vBold, fontStyle = vItalic) }
            Row { Text("Mono Hamburgefonts ", fontSize = 26.sp, fontFamily = vMono); Text("Hamburgefonts", fontSize = 26.sp, fontFamily = vMono, fontStyle = vItalic) }
            Row { Text("Serif Hamburgefonts ", fontSize = 26.sp, fontFamily = vSerif); Text("Hamburgefonts", fontSize = 26.sp, fontFamily = vSerif, fontStyle = vItalic) }
        }
    }
}
