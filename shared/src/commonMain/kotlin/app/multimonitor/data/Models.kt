package app.multimonitor.data

import kotlinx.serialization.Serializable

@Serializable
data class ServerConfig(
    val id: String,
    val name: String,
    val host: String,
    val port: Int = 7788,
    val token: String = "",
)

@Serializable
data class Thresholds(val cpu: Int = 90, val mem: Int = 90, val disk: Int = 90)

@Serializable
data class AppSettings(
    val servers: List<ServerConfig> = emptyList(),
    val liquidGlass: Boolean = true,
    val background: String = "mountains",
    val refreshSeconds: Int = 5,
    val thresholds: Thresholds = Thresholds(),
    val notifications: Boolean = true,
)

@Serializable
data class Info(
    val version: String = "",
    val hostname: String = "",
    val os: String = "",
    val kernel: String = "",
    val arch: String = "",
    val cpuModel: String = "",
    val cores: Int = 0,
)

@Serializable
data class Point(
    val t: Long = 0,
    val cpu: Double = 0.0,
    val memUsed: Long = 0,
    val memTotal: Long = 0,
    val swapUsed: Long = 0,
    val swapTotal: Long = 0,
    val load1: Double = 0.0,
    val load5: Double = 0.0,
    val load15: Double = 0.0,
    val diskUsed: Long = 0,
    val diskTotal: Long = 0,
    val rxBps: Double = 0.0,
    val txBps: Double = 0.0,
    val tempC: Double = 0.0,
    val uptime: Double = 0.0,
) {
    val memPct get() = if (memTotal > 0) memUsed * 100.0 / memTotal else 0.0
    val diskPct get() = if (diskTotal > 0) diskUsed * 100.0 / diskTotal else 0.0
}

@Serializable
data class Service(val name: String, val active: String, val sub: String, val description: String = "")

@Serializable
data class Container(
    val id: String, val name: String, val image: String = "",
    val state: String = "", val status: String = "", val ports: String = "",
)

@Serializable
data class Proc(val pid: Int, val user: String, val cpu: Double, val mem: Double, val name: String)

@Serializable
data class ExecResult(val stdout: String = "", val stderr: String = "", val exitCode: Int = 0, val timedOut: Boolean = false)

@Serializable
data class LogsResponse(val logs: String = "")

/** Live state of one server as shown in the UI. */
data class ServerState(
    val config: ServerConfig,
    val info: Info? = null,
    val latest: Point? = null,
    val history: List<Point> = emptyList(),
    val online: Boolean = false,
    val error: String? = null,
    val lastUpdate: Long = 0,
)
