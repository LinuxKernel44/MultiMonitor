package app.multimonitor

import app.multimonitor.term.A_BOLD
import app.multimonitor.term.TerminalEmulator
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class EmulatorTest {
    private fun text(e: TerminalEmulator) = (0 until e.rows).joinToString("\n") { y -> e.rowAt(y, 0).ch.joinToString("") { it.toChar().toString() }.trimEnd() }

    @Test fun realPtyCapture() {
        val data = javaClass.getResourceAsStream("/pty.bin")!!.readBytes()
        val e = TerminalEmulator(100, 30)
        // feed in odd-sized chunks to exercise split UTF-8 / escape sequences
        data.toList().chunked(7).forEach { e.write(it.toByteArray()) }
        val t = text(e)
        println(t)
        assertTrue(t.contains("REDTEXT HELLO_42"), "colored printf output")
        val y = (0 until e.rows).first { text(e).lines()[it].contains("REDTEXT") }
        assertEquals(1, e.rowAt(y, 0).fg[0], "red foreground on REDTEXT")
    }

    @Test fun cursorAndErase() {
        val e = TerminalEmulator(20, 5)
        e.write("hello\u001B[2;3Hxy\u001B[1;1H\u001B[2K\u001B[3;1Hbold\u001B[1m!".encodeToByteArray())
        val t = text(e).lines()
        assertEquals("", t[0]); assertEquals("  xy", t[1]); assertEquals("bold!", t[2])
        assertEquals(A_BOLD, e.rowAt(2, 0).at[4])
    }

    @Test fun altScreenRestores() {
        val e = TerminalEmulator(20, 5)
        e.write("main\u001B[?1049hALT\u001B[?1049l".encodeToByteArray())
        assertEquals("main", text(e).lines()[0])
    }

    @Test fun scrollbackAndUtf8() {
        val e = TerminalEmulator(10, 3)
        e.write("é€\r\n1\r\n2\r\n3\r\n4".encodeToByteArray())
        assertTrue(e.scrollback.isNotEmpty())
        assertEquals('é'.code, e.scrollback[0].ch[0])
        // split multibyte char across writes
        val b = "€".encodeToByteArray(); e.write(byteArrayOf(b[0])); e.write(b.copyOfRange(1, 3))
        assertTrue(text(e).contains("€"))
    }

    @Test fun osc3008WithStTerminator() {
        val e = TerminalEmulator(40, 5)
        e.write("\u001B]3008;start=abc;type=shell;user=root;cwd=/root\u001B\\root@lea:~# ".encodeToByteArray())
        assertEquals("root@lea:~#", text(e).lines()[0])
        assertEquals(12, e.cx)
    }
}
