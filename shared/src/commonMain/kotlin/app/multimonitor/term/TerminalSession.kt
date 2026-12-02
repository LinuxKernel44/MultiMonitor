package app.multimonitor.term

import app.multimonitor.data.ServerConfig
import io.ktor.client.HttpClient
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocketSession
import io.ktor.client.request.header
import io.ktor.http.HttpHeaders
import io.ktor.websocket.Frame
import io.ktor.websocket.WebSocketSession
import io.ktor.websocket.close
import io.ktor.websocket.readBytes

/** One interactive shell on a server, relayed through the agent's PTY WebSocket. */
class TerminalSession(private val cfg: ServerConfig, base: HttpClient) {
    private val http = base.config { install(WebSockets) }
    private var ws: WebSocketSession? = null
    val emulator = TerminalEmulator(80, 24) { send(it) }

    /** Suspends until the session ends; [onUpdate] is called after each chunk. */
    suspend fun run(onUpdate: () -> Unit) {
        val s = http.webSocketSession("ws://${cfg.host}:${cfg.port}/v1/term") { header(HttpHeaders.Authorization, "Bearer ${cfg.token}") }
        ws = s
        try {
            for (f in s.incoming) {
                if (f is Frame.Binary) { emulator.write(f.readBytes()); onUpdate() }
            }
        } finally { ws = null }
    }

    fun send(text: String) = sendBytes(text.encodeToByteArray())
    fun sendBytes(b: ByteArray) { outbox(Frame.Binary(true, b)) }
    fun resize(cols: Int, rows: Int) {
        emulator.resize(cols, rows)
        outbox(Frame.Text("""{"cols":$cols,"rows":$rows}"""))
    }

    private fun outbox(f: Frame) { ws?.outgoing?.trySend(f) }

    suspend fun close() { runCatching { ws?.close() } }
}
