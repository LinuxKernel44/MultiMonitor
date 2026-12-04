package app.multimonitor.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.multimonitor.data.Repository
import app.multimonitor.term.*
import kotlinx.coroutines.launch

private val Ansi16 = intArrayOf(
    0x1E1E2E, 0xF38BA8, 0xA6E3A1, 0xF9E2AF, 0x89B4FA, 0xF5C2E7, 0x94E2D5, 0xBAC2DE,
    0x585B70, 0xF38BA8, 0xA6E3A1, 0xF9E2AF, 0x89B4FA, 0xF5C2E7, 0x94E2D5, 0xA6ADC8,
)
private val DefaultFg = Color(0xFFCDD6F4)
private val DefaultBg = Color(0xFF11111B)

private fun lv(v: Int) = if (v == 0) 0 else 55 + v * 40
private fun cube(i: Int) = Color(lv(i / 36), lv(i / 6 % 6), lv(i % 6))

private fun palette(c: Int, default: Color): Color = when {
    c == -1 -> default
    c < 16 -> Color(0xFF000000.toInt() or Ansi16[c])
    c < 232 -> cube(c - 16)
    c < 256 -> { val g = 8 + (c - 232) * 10; Color(g, g, g) }
    else -> Color(0xFF000000.toInt() or (c and 0xFFFFFF))
}

@Composable
fun TerminalTab(serverId: String, serverName: String, repo: Repository) {
    val scope = rememberCoroutineScope()
    var epoch by remember(serverId) { mutableIntStateOf(0) }          // bump to reconnect
    val session = remember(serverId, epoch) { repo.terminalSession(serverId) } ?: return
    var tick by remember(session) { mutableIntStateOf(0) }
    var status by remember(session) { mutableStateOf("Connecting…") }
    var ctrl by remember { mutableStateOf(false) }
    var offset by remember(session) { mutableIntStateOf(0) }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(session) {
        status = "Connecting…"
        try {
            status = "Connected"
            session.run { tick++ ; if (offset != 0 && !session.emulator.altScreen) { /* keep viewing history */ } }
            status = "Session ended"
        } catch (e: Exception) { status = "Disconnected: ${e.message ?: e::class.simpleName}" }
    }
    DisposableEffect(session) { onDispose { scope.launch { session.close() } } }

    fun send(s: String) { offset = 0; session.send(s) }
    fun typed(text: String) {
        if (ctrl && text.length == 1 && text[0].lowercaseChar() in 'a'..'z') { send((text[0].lowercaseChar().code - 96).toChar().toString()); ctrl = false }
        else send(text)
    }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current
        val style = remember { TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, color = DefaultFg) }
        // Cell size from a long run, so it matches the real glyph advance used when drawing text runs
        // (a single "W" can measure wider on some devices/fonts and then the cursor drifts away from the text).
        val cell = remember(style) {
            val m = measurer.measure("0123456789".repeat(8), style)
            androidx.compose.ui.geometry.Size(m.size.width / 80f, m.size.height.toFloat())
        }
        var field by remember { mutableStateOf(TextFieldValue(" ", TextRange(1))) }
        val lastText = remember { arrayOf(" ") }

        GlassCard(Modifier.fillMaxWidth().weight(1f).clickable { focus.requestFocus(); keyboard?.show() }, corner = 16.dp) {
            BoxWithConstraints(Modifier.fillMaxSize().background(DefaultBg.copy(alpha = 0.92f)).padding(horizontal = 8.dp, vertical = 6.dp)) {
                val cols = (constraints.maxWidth / cell.width).toInt().coerceAtLeast(20)
                val rows = (constraints.maxHeight / cell.height).toInt().coerceAtLeast(5)
                LaunchedEffect(session, cols, rows) { session.resize(cols, rows); tick++ }
                val em = session.emulator
                val scrollState = rememberScrollableState { d ->
                    if (!em.altScreen) { offset = (offset + (d / cell.height).toInt()).coerceIn(0, em.scrollback.size); tick++ }
                    d
                }
                Canvas(Modifier.fillMaxSize().scrollable(scrollState, Orientation.Vertical)) {
                    @Suppress("UNUSED_EXPRESSION") tick
                    val off = if (em.altScreen) 0 else offset
                    for (y in 0 until minOf(em.rows, rows)) {
                        val line = em.rowAt(y, off)
                        var x = 0
                        while (x < minOf(em.cols, cols)) {
                            val inv = line.at[x] and A_INVERSE != 0
                            var fg = line.fg[x]; var bg = line.bg[x]; val at = line.at[x]
                            var x2 = x + 1
                            while (x2 < minOf(em.cols, cols) && line.fg[x2] == fg && line.bg[x2] == bg && line.at[x2] == at) x2++
                            val fgC = palette(if (inv) bg else fg, if (inv) DefaultBg else DefaultFg).let { if (at and A_DIM != 0) it.copy(alpha = 0.6f) else it }
                            val bgC = if (inv) palette(fg, DefaultFg) else if (bg == -1) null else palette(bg, DefaultBg)
                            val px = x * cell.width; val py = y * cell.height
                            bgC?.let { drawRect(it, Offset(px, py), Size((x2 - x) * cell.width, cell.height)) }
                            val sb = StringBuilder(); for (i in x until x2) sb.appendCodePointCompat(line.ch[i])
                            val txt = sb.toString()
                            if (txt.isNotBlank() || at and A_UNDERLINE != 0) {
                                val st = style.copy(color = fgC, fontWeight = if (at and A_BOLD != 0) androidx.compose.ui.text.font.FontWeight.Bold else null,
                                    fontStyle = if (at and A_ITALIC != 0) androidx.compose.ui.text.font.FontStyle.Italic else null,
                                    textDecoration = if (at and A_UNDERLINE != 0) androidx.compose.ui.text.style.TextDecoration.Underline else null)
                                drawText(measurer, txt, Offset(px, py), st)
                            }
                            x = x2
                        }
                    }
                    if (off == 0 && em.cursorVisible) drawRect(DefaultFg.copy(alpha = 0.55f), Offset(em.cx * cell.width, em.cy * cell.height), Size(cell.width, cell.height))
                }
                // Hidden text field that receives the soft/hard keyboard.
                BasicTextField(
                    value = field,
                    onValueChange = { v ->
                        // Diff against what we already forwarded: fast input can arrive before recomposition.
                        val t = v.text; val prev = lastText[0]
                        var p = 0
                        while (p < prev.length && p < t.length && prev[p] == t[p]) p++
                        repeat(prev.length - p) { send("\u007f") }
                        if (t.length > p) typed(t.substring(p))
                        if (t.isEmpty() || t.length > 32) { lastText[0] = " "; field = TextFieldValue(" ", TextRange(1)) }
                        else { lastText[0] = t; field = TextFieldValue(t, TextRange(t.length)) }
                    },
                    modifier = Modifier.size(1.dp).alpha(0f).focusRequester(focus).onPreviewKeyEvent { e ->
                        if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        val app = session.emulator.appCursorKeys
                        fun arrow(c: Char) = if (app) "\u001BO$c" else "\u001B[$c"
                        val seq: String? = when (e.key) {
                            Key.Enter, Key.NumPadEnter -> "\r"
                            Key.Backspace -> "\u007f"
                            Key.Tab -> "\t"
                            Key.Escape -> "\u001B"
                            Key.DirectionUp -> arrow('A'); Key.DirectionDown -> arrow('B')
                            Key.DirectionRight -> arrow('C'); Key.DirectionLeft -> arrow('D')
                            Key.MoveHome -> "\u001B[H"; Key.MoveEnd -> "\u001B[F"
                            Key.PageUp -> "\u001B[5~"; Key.PageDown -> "\u001B[6~"
                            Key.Delete -> "\u001B[3~"; Key.Insert -> "\u001B[2~"
                            else -> if (e.isCtrlPressed && e.key.keyCode in Key.A.keyCode..Key.Z.keyCode) {
                                val letter = ('a'.code + (e.key.keyCode - Key.A.keyCode).toInt()); (letter - 96).toChar().toString()
                            } else null
                        }
                        if (seq != null) { send(seq); true } else false
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                )
                LaunchedEffect(session) { focus.requestFocus() }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(status, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            if (status != "Connected" && status != "Connecting…") GlassButton("Reconnect", { epoch++ })
        }
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            @Composable fun key(label: String, tint: Color = Color.Unspecified, action: () -> Unit) =
                GlassButton(label, action, Modifier.weight(1f), tint = tint, compact = true)
            key("Esc") { send("\u001B") }
            key("Tab") { send("\t") }
            key("Ctrl", if (ctrl) Color(0xFF5C7CFF) else Color.Unspecified) { ctrl = !ctrl }
            key("↑") { send(if (session.emulator.appCursorKeys) "\u001BOA" else "\u001B[A") }
            key("↓") { send(if (session.emulator.appCursorKeys) "\u001BOB" else "\u001B[B") }
            key("←") { send(if (session.emulator.appCursorKeys) "\u001BOD" else "\u001B[D") }
            key("→") { send(if (session.emulator.appCursorKeys) "\u001BOC" else "\u001B[C") }
            key("|") { send("|") }
            key("/") { send("/") }
            key("-") { send("-") }
        }
    }
}

private fun StringBuilder.appendCodePointCompat(cp: Int) {
    if (cp > 0xFFFF) { val c = cp - 0x10000; append((0xD800 + (c shr 10)).toChar()); append((0xDC00 + (c and 0x3FF)).toChar()) } else append(cp.toChar())
}
