import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.compose.sdl.injectMouseEvent
import com.compose.sdl.nativeComposeWindow
import utils.encodeBmpBgra32
import utils.writeFile

// ==================
// MARK: Menu -> Dialog handoff probe
// ==================
//
// Reproduces apidemo's "Default session" flow: a DropdownMenuItem closes its
// menu AND opens a Dialog in the same click; then the dialog's Cancel button
// must close it. Pass 2 opens the same dialog from a plain Button, so a
// failure only in pass 1 points at the menu -> dialog handoff, a failure in
// both at Dialog itself. Pass 3 repeats pass 2 with a click that moves 1pt
// while pressed (a real trackpad click); pass 4 checks a click on the scrim
// dismisses without reaching the button under it. Prints PASS / FAIL per pass.

private val kCenters = mutableMapOf<String, Offset>()   // physical-px centre of each tagged control

private fun Modifier.probeTag(inTag: String): Modifier = onGloballyPositioned { inCoords: LayoutCoordinates ->
    val vPos = inCoords.positionInRoot()
    kCenters[inTag] = Offset(vPos.x + inCoords.size.width / 2f, vPos.y + inCoords.size.height / 2f)
}

internal fun runMenuDialogTest() {
    val vDialog = mutableStateOf(false)          // the app's "dialog requested" state
    val vDialogComposed = mutableStateOf(false)  // the dialog CONTENT is still composed in the popup host
    var vDensity = 1f                            // physical px per logical point
    var vFailed = false                          // any pass failed
    var vUnderClicks = 0                         // clicks that reached the button UNDER the dialog

    // inJitter: move 1pt while the button is down, like a real trackpad click.
    fun click(inTag: String, inJitter: Boolean = false) {
        val vC = kCenters[inTag] ?: run { println("menudialogtest: no position for $inTag"); vFailed = true; return }
        val vX = vC.x / vDensity
        val vY = vC.y / vDensity
        injectMouseEvent(0, vX, vY)
        injectMouseEvent(1, vX, vY)
        if (inJitter) injectMouseEvent(0, vX + 1f, vY)
        injectMouseEvent(2, if (inJitter) vX + 1f else vX, vY)
    }

    fun check(inPass: String, inExpectOpen: Boolean) {
        val vOk = vDialog.value == inExpectOpen && vDialogComposed.value == inExpectOpen
        if (!vOk) vFailed = true
        println(
            "menudialogtest: $inPass state=${vDialog.value} composed=${vDialogComposed.value} " +
                "expected=$inExpectOpen -> ${if (vOk) "PASS" else "FAIL"}"
        )
    }

    fun snap(inBridge: com.compose.sdl.RenderBackend, inName: String) {
        val (vW, vH, vBgra) = inBridge.snapshotBgra() ?: return
        writeFile(inName, encodeBmpBgra32(vW, vH, vBgra))
    }

    nativeComposeWindow(
        title = "menudialogtest",
        width = 800,
        height = 600,
        onFrame = { vBridge, vFrame ->
            when (vFrame) {
                // Pass 1: menu -> item -> dialog -> Cancel
                20 -> { click("menuButton"); true }
                50 -> { click("menuItem"); true }
                90 -> { check("pass1 open", true); snap(vBridge, "menudialog_open.bmp"); click("cancel"); true }
                140 -> { check("pass1 cancel", false); snap(vBridge, "menudialog_cancel.bmp"); true }
                // Pass 2: plain button -> dialog -> Cancel
                150 -> { click("plainButton"); true }
                190 -> { check("pass2 open", true); click("cancel"); true }
                240 -> { check("pass2 cancel", false); click("plainButton"); true }
                // Pass 3: same as pass 2, but the Cancel click moves 1pt while down
                280 -> { check("pass3 open", true); click("cancel", inJitter = true); true }
                330 -> { check("pass3 cancel (jittered click)", false); vUnderClicks = 0; click("plainButton"); true }
                // Pass 4: modality - a jittered click on the scrim, right over the
                // plain button, must dismiss the dialog and NOT click the button.
                370 -> { check("pass4 open", true); vUnderClicks = 0; click("plainButton", inJitter = true); true }
                420 -> {
                    check("pass4 scrim dismiss", false)
                    val vOk = vUnderClicks == 0
                    if (!vOk) vFailed = true
                    println("menudialogtest: pass4 click under scrim reached button $vUnderClicks time(s) -> ${if (vOk) "PASS" else "FAIL"}")
                    println("menudialogtest: ${if (vFailed) "FAIL" else "PASS"}")
                    false
                }
                else -> true
            }
        },
    ) {
        vDensity = window.pixelDensity
        MaterialTheme(colorScheme = darkColorScheme()) {
            Surface(modifier = Modifier.fillMaxSize()) {
                Row(modifier = Modifier.padding(40.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    Box {
                        var vOpen by remember { mutableStateOf(false) }
                        Button(onClick = { vOpen = true }, modifier = Modifier.probeTag("menuButton")) { Text("Session") }
                        DropdownMenu(expanded = vOpen, onDismissRequest = { vOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("Default") },
                                onClick = { vOpen = false; vDialog.value = true },
                                modifier = Modifier.probeTag("menuItem"),
                            )
                            DropdownMenuItem(text = { Text("Other") }, onClick = { vOpen = false })
                        }
                    }
                    Button(onClick = { vUnderClicks++; vDialog.value = true }, modifier = Modifier.probeTag("plainButton")) {
                        Text("Open dialog")
                    }
                }
            }
            if (vDialog.value) {
                Dialog(onDismissRequest = { vDialog.value = false }) {
                    DisposableEffect(Unit) {
                        vDialogComposed.value = true
                        onDispose { vDialogComposed.value = false }
                    }
                    Surface(shape = RoundedCornerShape(10.dp), modifier = Modifier.width(420.dp)) {
                        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Replace current session?")
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(
                                    onClick = { vDialog.value = false },
                                    modifier = Modifier.probeTag("cancel"),
                                ) { Text("Cancel") }
                                Button(onClick = { vDialog.value = false }) { Text("Discard") }
                            }
                        }
                    }
                }
            }
        }
    }
}
