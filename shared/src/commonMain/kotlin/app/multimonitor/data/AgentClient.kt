package app.multimonitor.data

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.request.parameter
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

val AppJson = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = false }

class AgentException(message: String) : Exception(message)

/** Talks to one MultiMonitor agent over the WireGuard tunnel. */
class AgentClient(private val cfg: ServerConfig, base: HttpClient) {
    private val http = base.config {
        install(ContentNegotiation) { json(AppJson) }
        install(HttpTimeout) { requestTimeoutMillis = 130_000; connectTimeoutMillis = 6_000 }
    }
    private val root get() = "http://${cfg.host}:${cfg.port}/v1"

    private suspend inline fun <reified T> get(path: String, q: Map<String, String> = emptyMap()): T {
        val r = http.get("$root$path") {
            header(HttpHeaders.Authorization, "Bearer ${cfg.token}")
            q.forEach { (k, v) -> parameter(k, v) }
        }
        if (!r.status.isSuccess()) throw AgentException(if (r.status.value == 401) "Unauthorized (check token)" else "HTTP ${r.status.value}")
        return r.body()
    }

    private suspend fun postRaw(path: String, body: Any? = null): String {
        val r = http.post("$root$path") {
            header(HttpHeaders.Authorization, "Bearer ${cfg.token}")
            if (body != null) { contentType(ContentType.Application.Json); setBody(body) }
        }
        val text = r.body<String>()
        if (!r.status.isSuccess()) throw AgentException(text.take(200))
        return text
    }

    suspend fun info(): Info = get("/info")
    suspend fun metrics(): Point = get("/metrics")
    suspend fun history(since: Long = 0): List<Point> = get("/history", mapOf("since" to since.toString()))
    suspend fun processes(): List<Proc> = get("/processes")
    suspend fun services(): List<Service> = get("/services")
    suspend fun containers(): List<Container> = get("/docker")
    suspend fun serviceLogs(name: String): String = get<LogsResponse>("/services/$name/logs", mapOf("lines" to "300")).logs
    suspend fun containerLogs(id: String): String = get<LogsResponse>("/docker/$id/logs", mapOf("lines" to "300")).logs
    suspend fun serviceAction(name: String, action: String) { postRaw("/services/$name/$action") }
    suspend fun containerAction(id: String, action: String) { postRaw("/docker/$id/$action") }
    suspend fun power(action: String) { postRaw("/power/$action") }
    suspend fun exec(cmd: String, timeout: Int = 30): ExecResult =
        AppJson.decodeFromString(postRaw("/exec", ExecRequest(cmd, timeout)))

    @kotlinx.serialization.Serializable
    private data class ExecRequest(val cmd: String, val timeout: Int)
}
