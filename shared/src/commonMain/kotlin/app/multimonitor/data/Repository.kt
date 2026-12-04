package app.multimonitor.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class Alert(val server: String, val kind: String, val message: String)

/** Holds settings and live state; polls every agent in parallel. */
class Repository(private val storage: Storage, private val notifier: Notifier) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val http = createHttpClient()
    private val clients = HashMap<String, AgentClient>()

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val _states = MutableStateFlow<Map<String, ServerState>>(emptyMap())
    val states: StateFlow<Map<String, ServerState>> = _states.asStateFlow()

    private val _alerts = MutableStateFlow<List<Alert>>(emptyList())
    val alerts: StateFlow<List<Alert>> = _alerts.asStateFlow()

    private val notified = HashSet<String>()
    private var job: Job? = null
    private var started = false
    private val failures = HashMap<String, Int>()

    private fun loadSettings(): AppSettings {
        storage.get("settings")?.let { runCatching { return AppJson.decodeFromString<AppSettings>(it) } }
        val boot = storage.bootstrapServers()?.let { runCatching { AppJson.decodeFromString<List<ServerConfig>>(it) }.getOrNull() }
        return AppSettings(servers = boot ?: emptyList(), liquidGlass = com.kyant.backdrop.isRuntimeShaderSupported())
    }

    fun updateSettings(block: (AppSettings) -> AppSettings) {
        _settings.update(block)
        storage.put("settings", AppJson.encodeToString(AppSettings.serializer(), _settings.value))
        clients.clear()
        restart()
    }

    fun client(serverId: String): AgentClient? {
        val cfg = _settings.value.servers.firstOrNull { it.id == serverId } ?: return null
        return clients.getOrPut(serverId) { AgentClient(cfg, http) }
    }

    fun terminalSession(serverId: String): app.multimonitor.term.TerminalSession? =
        _settings.value.servers.firstOrNull { it.id == serverId }?.let { app.multimonitor.term.TerminalSession(it, http) }

    fun start() { started = true; restart() }

    /** Stop polling (the Android app calls this when it leaves the foreground: no background alerts). */
    fun pause() { job?.cancel(); job = null }

    /** Resume after [pause]; failure counters are reset so a stale background period never raises alerts. */
    fun resume() { if (started && job == null) { failures.clear(); notified.clear(); restart() } }

    private fun restart() {
        job?.cancel()
        job = scope.launch {
            while (isActive) {
                refreshAll()
                delay(_settings.value.refreshSeconds.coerceIn(2, 60) * 1000L)
            }
        }
    }

    private suspend fun refreshAll() = coroutineScope {
        val servers = _settings.value.servers
        _states.update { old -> servers.associate { it.id to (old[it.id]?.copy(config = it) ?: ServerState(it)) } }
        servers.map { s -> async { refresh(s) } }.awaitAll()
        evaluateAlerts()
    }

    private suspend fun refresh(s: ServerConfig) {
        val c = client(s.id) ?: return
        try {
            val cur = _states.value[s.id]
            val info = cur?.info ?: c.info()
            val hist = if (cur == null || cur.history.isEmpty()) c.history(System.currentTimeMillis() / 1000 - 3 * 3600) else cur.history
            val now = c.metrics()
            val merged = (hist + now).distinctBy { it.t }.takeLast(2000)
            failures[s.id] = 0
            put(s.id) { it.copy(info = info, latest = now, history = merged, online = true, error = null, lastUpdate = System.currentTimeMillis()) }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            failures[s.id] = (failures[s.id] ?: 0) + 1
            put(s.id) { it.copy(online = false, error = e.message ?: e::class.simpleName) }
        }
    }

    private fun put(id: String, f: (ServerState) -> ServerState) =
        _states.update { m -> m[id]?.let { m + (id to f(it)) } ?: m }

    private fun evaluateAlerts() {
        val th = _settings.value.thresholds
        val out = ArrayList<Alert>()
        for (st in _states.value.values) {
            val n = st.config.name
            // Only report "unreachable" after 3 consecutive failed polls, so a blip never notifies.
            if (!st.online) { if ((failures[st.config.id] ?: 0) >= 3) out += Alert(n, "down", "$n is unreachable"); continue }
            val p = st.latest ?: continue
            if (p.cpu >= th.cpu) out += Alert(n, "cpu", "$n CPU at ${p.cpu.toInt()}%")
            if (p.memPct >= th.mem) out += Alert(n, "mem", "$n memory at ${p.memPct.toInt()}%")
            if (p.diskPct >= th.disk) out += Alert(n, "disk", "$n disk at ${p.diskPct.toInt()}%")
        }
        _alerts.value = out
        if (_settings.value.notifications) {
            val keys = out.map { it.server + it.kind }.toSet()
            out.forEach { if (notified.add(it.server + it.kind)) notifier.notify("MultiMonitor", it.message) }
            notified.retainAll(keys)
        }
    }
}
