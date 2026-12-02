package app.multimonitor.term

/** Attribute bits stored per cell. */
const val A_BOLD = 1
const val A_DIM = 2
const val A_ITALIC = 4
const val A_UNDERLINE = 8
const val A_INVERSE = 16

/** Colors: -1 = default; 0..255 = palette index; otherwise 0x01RRGGBB truecolor. */
private const val RGB = 0x01000000

class Grid(val cols: Int, val rows: Int) {
    val ch = Array(rows) { IntArray(cols) { ' '.code } }
    val fg = Array(rows) { IntArray(cols) { -1 } }
    val bg = Array(rows) { IntArray(cols) { -1 } }
    val at = Array(rows) { IntArray(cols) }
    fun clearRow(r: Int, from: Int = 0, to: Int = cols, bgc: Int = -1) {
        for (c in from until to.coerceAtMost(cols)) { ch[r][c] = ' '.code; fg[r][c] = -1; bg[r][c] = bgc; at[r][c] = 0 }
    }
}

class Line(val ch: IntArray, val fg: IntArray, val bg: IntArray, val at: IntArray)

/** A compact xterm-style terminal emulator: enough for shells, vim, htop, less, tmux. */
class TerminalEmulator(var cols: Int = 80, var rows: Int = 24, private val reply: (String) -> Unit = {}) {
    private var main = Grid(cols, rows)
    private var alt = Grid(cols, rows)
    var grid = main; private set
    var altScreen = false; private set
    val scrollback = ArrayList<Line>()
    var cx = 0; var cy = 0
    var cursorVisible = true; private set
    var appCursorKeys = false; private set
    private var autowrap = true
    private var wrapPending = false
    private var top = 0; private var bottom = rows - 1
    private var curFg = -1; private var curBg = -1; private var curAt = 0
    private var savedX = 0; private var savedY = 0
    private var state = 0 // 0 ground, 1 esc, 2 csi, 3 osc, 4 charset(skip 1), 5 osc-esc
    private val csi = StringBuilder()
    private val pending = ArrayList<Byte>()

    fun resize(c: Int, r: Int) {
        if (c < 2 || r < 2 || (c == cols && r == rows)) return
        fun copy(old: Grid): Grid {
            val g = Grid(c, r)
            // keep the bottom-most rows when shrinking so the prompt stays visible
            val shift = if (old === grid && !altScreen && old.rows > r) (cy - r + 1).coerceAtLeast(0) else 0
            for (y in 0 until r) {
                val oy = y + shift
                if (oy >= old.rows) break
                for (x in 0 until minOf(c, old.cols)) { g.ch[y][x] = old.ch[oy][x]; g.fg[y][x] = old.fg[oy][x]; g.bg[y][x] = old.bg[oy][x]; g.at[y][x] = old.at[oy][x] }
            }
            if (old === grid) cy = (cy - shift).coerceIn(0, r - 1)
            return g
        }
        val wasAlt = altScreen
        val m = copy(main); val a = copy(alt)
        main = m; alt = a; grid = if (wasAlt) alt else main
        cols = c; rows = r; top = 0; bottom = r - 1
        cx = cx.coerceIn(0, c - 1); cy = cy.coerceIn(0, r - 1); wrapPending = false
    }

    fun write(data: ByteArray) {
        pending.addAll(data.toList())
        // Hold back an incomplete trailing UTF-8 sequence for the next call.
        var end = pending.size
        var i = end - 1; var back = 0
        while (i >= 0 && back < 4 && (pending[i].toInt() and 0xC0) == 0x80) { i--; back++ }
        if (i >= 0) {
            val b = pending[i].toInt() and 0xFF
            val need = when { b >= 0xF0 -> 4; b >= 0xE0 -> 3; b >= 0xC0 -> 2; else -> 1 }
            if (need > back + 1) end = i
        }
        val bytes = ByteArray(end) { pending[it] }
        repeat(end) { pending.removeAt(0) }
        val s = bytes.decodeToString()
        var k = 0
        while (k < s.length) { val cp = s.codePointAtCompat(k); feed(cp); k += if (cp > 0xFFFF) 2 else 1 }
    }

    private fun String.codePointAtCompat(i: Int): Int {
        val c = this[i]
        if (c.isHighSurrogate() && i + 1 < length && this[i + 1].isLowSurrogate()) return 0x10000 + ((c.code - 0xD800) shl 10) + (this[i + 1].code - 0xDC00)
        return c.code
    }

    private fun feed(cp: Int) {
        when (state) {
            0 -> ground(cp)
            1 -> escape(cp)
            2 -> if (cp in 0x40..0x7E) { state = 0; doCsi(csi.toString(), cp.toChar()); csi.clear() } else if (cp < 0x20) ground(cp) else csi.append(cp.toChar())
            3 -> if (cp == 7) state = 0 else if (cp == 0x1B) state = 5
            5 -> state = 0
            4 -> state = 0
        }
    }

    private fun ground(cp: Int) {
        when (cp) {
            0x1B -> state = 1
            0x0A, 0x0B, 0x0C -> lineFeed()
            0x0D -> { cx = 0; wrapPending = false }
            0x08 -> { if (cx > 0) cx--; wrapPending = false }
            0x09 -> { cx = ((cx / 8) + 1) * 8; if (cx >= cols) cx = cols - 1; wrapPending = false }
            in 0..0x1F, 0x7F -> {}
            else -> put(cp)
        }
    }

    private fun escape(cp: Int) {
        state = 0
        when (cp.toChar()) {
            '[' -> { state = 2; csi.clear() }
            ']' -> state = 3
            '(', ')', '*', '+', '#' -> state = 4
            '7' -> { savedX = cx; savedY = cy }
            '8' -> { cx = savedX; cy = savedY; wrapPending = false }
            'D' -> lineFeed()
            'E' -> { cx = 0; lineFeed() }
            'M' -> reverseIndex()
            'c' -> reset()
            else -> {}
        }
    }

    private fun reset() {
        main = Grid(cols, rows); alt = Grid(cols, rows); grid = main; altScreen = false
        cx = 0; cy = 0; top = 0; bottom = rows - 1; curFg = -1; curBg = -1; curAt = 0; cursorVisible = true; appCursorKeys = false
    }

    private fun put(cp: Int) {
        if (wrapPending) { if (autowrap) { cx = 0; lineFeed() }; wrapPending = false }
        val g = grid
        g.ch[cy][cx] = cp; g.fg[cy][cx] = curFg; g.bg[cy][cx] = curBg; g.at[cy][cx] = curAt
        if (cx == cols - 1) wrapPending = true else cx++
    }

    private fun lineFeed() { if (cy == bottom) scrollUp(1) else if (cy < rows - 1) cy++ }
    private fun reverseIndex() { if (cy == top) scrollDown(1) else if (cy > 0) cy-- }

    private fun scrollUp(n: Int) {
        val g = grid
        repeat(n) {
            if (!altScreen && top == 0) {
                scrollback.add(Line(g.ch[0].copyOf(), g.fg[0].copyOf(), g.bg[0].copyOf(), g.at[0].copyOf()))
                if (scrollback.size > 3000) scrollback.removeAt(0)
            }
            for (y in top until bottom) {
                g.ch[y + 1].copyInto(g.ch[y]); g.fg[y + 1].copyInto(g.fg[y]); g.bg[y + 1].copyInto(g.bg[y]); g.at[y + 1].copyInto(g.at[y])
            }
            g.clearRow(bottom)
        }
    }

    private fun scrollDown(n: Int) {
        val g = grid
        repeat(n) {
            for (y in bottom downTo top + 1) {
                g.ch[y - 1].copyInto(g.ch[y]); g.fg[y - 1].copyInto(g.fg[y]); g.bg[y - 1].copyInto(g.bg[y]); g.at[y - 1].copyInto(g.at[y])
            }
            g.clearRow(top)
        }
    }

    private fun doCsi(raw: String, f: Char) {
        val priv = raw.startsWith("?")
        val p = raw.trimStart('?', '>', '=', '!').split(';').map { it.toIntOrNull() }
        fun n(i: Int, d: Int) = p.getOrNull(i)?.takeIf { it > 0 } ?: d
        wrapPending = false
        val g = grid
        when (f) {
            'A' -> cy = (cy - n(0, 1)).coerceAtLeast(top)
            'B', 'e' -> cy = (cy + n(0, 1)).coerceAtMost(bottom)
            'C', 'a' -> cx = (cx + n(0, 1)).coerceAtMost(cols - 1)
            'D' -> cx = (cx - n(0, 1)).coerceAtLeast(0)
            'E' -> { cy = (cy + n(0, 1)).coerceAtMost(bottom); cx = 0 }
            'F' -> { cy = (cy - n(0, 1)).coerceAtLeast(top); cx = 0 }
            'G', '`' -> cx = (n(0, 1) - 1).coerceIn(0, cols - 1)
            'H', 'f' -> { cy = (n(0, 1) - 1).coerceIn(0, rows - 1); cx = (n(1, 1) - 1).coerceIn(0, cols - 1) }
            'd' -> cy = (n(0, 1) - 1).coerceIn(0, rows - 1)
            'J' -> when (p.getOrNull(0) ?: 0) {
                0 -> { g.clearRow(cy, cx, cols, curBg); for (y in cy + 1 until rows) g.clearRow(y, bgc = curBg) }
                1 -> { for (y in 0 until cy) g.clearRow(y, bgc = curBg); g.clearRow(cy, 0, cx + 1, curBg) }
                2, 3 -> for (y in 0 until rows) g.clearRow(y, bgc = curBg)
            }
            'K' -> when (p.getOrNull(0) ?: 0) {
                0 -> g.clearRow(cy, cx, cols, curBg)
                1 -> g.clearRow(cy, 0, cx + 1, curBg)
                2 -> g.clearRow(cy, bgc = curBg)
            }
            'L' -> if (cy in top..bottom) { val s = top; top = cy; scrollDown(n(0, 1)); top = s }
            'M' -> if (cy in top..bottom) { val s = top; top = cy; scrollUp(n(0, 1)); top = s }
            'P' -> { val k = n(0, 1).coerceAtMost(cols - cx); for (x in cx until cols - k) shiftCell(g, cy, x + k, x); g.clearRow(cy, cols - k, cols, curBg) }
            '@' -> { val k = n(0, 1).coerceAtMost(cols - cx); for (x in cols - 1 downTo cx + k) shiftCell(g, cy, x - k, x); g.clearRow(cy, cx, cx + k, curBg) }
            'X' -> g.clearRow(cy, cx, cx + n(0, 1), curBg)
            'S' -> scrollUp(n(0, 1))
            'T' -> scrollDown(n(0, 1))
            'r' -> { top = (n(0, 1) - 1).coerceIn(0, rows - 1); bottom = (p.getOrNull(1)?.takeIf { it > 0 } ?: rows).minus(1).coerceIn(top, rows - 1); cx = 0; cy = 0 }
            's' -> { savedX = cx; savedY = cy }
            'u' -> { cx = savedX; cy = savedY }
            'm' -> sgr(p)
            'n' -> if ((p.getOrNull(0) ?: 0) == 6) reply("\u001B[${cy + 1};${cx + 1}R") else if (p.getOrNull(0) == 5) reply("\u001B[0n")
            'c' -> if (!raw.startsWith(">")) reply("\u001B[?1;2c")
            'h', 'l' -> if (priv) for (v in p) setMode(v ?: continue, f == 'h')
        }
    }

    private fun shiftCell(g: Grid, y: Int, from: Int, to: Int) {
        g.ch[y][to] = g.ch[y][from]; g.fg[y][to] = g.fg[y][from]; g.bg[y][to] = g.bg[y][from]; g.at[y][to] = g.at[y][from]
    }

    private fun setMode(m: Int, on: Boolean) {
        when (m) {
            1 -> appCursorKeys = on
            7 -> autowrap = on
            25 -> cursorVisible = on
            47, 1047, 1049 -> {
                if (on && !altScreen) { if (m == 1049) { savedX = cx; savedY = cy }; altScreen = true; alt = Grid(cols, rows); grid = alt; top = 0; bottom = rows - 1 }
                else if (!on && altScreen) { altScreen = false; grid = main; top = 0; bottom = rows - 1; if (m == 1049) { cx = savedX; cy = savedY } }
            }
        }
    }

    private fun sgr(p: List<Int?>) {
        if (p.isEmpty()) { curFg = -1; curBg = -1; curAt = 0; return }
        var i = 0
        while (i < p.size) {
            when (val v = p[i] ?: 0) {
                0 -> { curFg = -1; curBg = -1; curAt = 0 }
                1 -> curAt = curAt or A_BOLD
                2 -> curAt = curAt or A_DIM
                3 -> curAt = curAt or A_ITALIC
                4 -> curAt = curAt or A_UNDERLINE
                7 -> curAt = curAt or A_INVERSE
                22 -> curAt = curAt and (A_BOLD or A_DIM).inv()
                23 -> curAt = curAt and A_ITALIC.inv()
                24 -> curAt = curAt and A_UNDERLINE.inv()
                27 -> curAt = curAt and A_INVERSE.inv()
                in 30..37 -> curFg = v - 30
                39 -> curFg = -1
                in 40..47 -> curBg = v - 40
                49 -> curBg = -1
                in 90..97 -> curFg = v - 90 + 8
                in 100..107 -> curBg = v - 100 + 8
                38, 48 -> {
                    val color = if (p.getOrNull(i + 1) == 5) { val c = p.getOrNull(i + 2) ?: 0; i += 2; c }
                    else if (p.getOrNull(i + 1) == 2) { val c = RGB or ((p.getOrNull(i + 2) ?: 0) shl 16) or ((p.getOrNull(i + 3) ?: 0) shl 8) or (p.getOrNull(i + 4) ?: 0); i += 4; c }
                    else -1
                    if (v == 38) curFg = color else curBg = color
                }
            }
            i++
        }
    }

    /** Visible rows given a scrollback offset (0 = live). */
    fun rowAt(y: Int, offset: Int): Line {
        val idx = scrollback.size - offset + y
        if (offset > 0 && !altScreen && idx < scrollback.size) return scrollback[idx.coerceAtLeast(0)]
        val gy = if (offset > 0 && !altScreen) idx - scrollback.size else y
        return Line(grid.ch[gy.coerceIn(0, rows - 1)], grid.fg[gy.coerceIn(0, rows - 1)], grid.bg[gy.coerceIn(0, rows - 1)], grid.at[gy.coerceIn(0, rows - 1)])
    }
}
