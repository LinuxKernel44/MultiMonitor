package app.multimonitor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.multimonitor.data.*
import kotlinx.coroutines.launch

private val Green = Color(0xFF00C896)
private val Red = Color(0xFFFF5252)
private val Blue = Color(0xFF5C7CFF)
private val Amber = Color(0xFFFFB300)

@Composable
fun StatusDot(online: Boolean) {
    Box(Modifier.size(10.dp).background(if (online) Green else Red, CircleShape))
}

@Composable
fun Dashboard(
    states: List<ServerState>, alerts: List<Alert>,
    onOpen: (String) -> Unit, onSettings: () -> Unit,
) {
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("MultiMonitor", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text("${states.count { it.online }} of ${states.size} servers online", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            GlassButton("Settings", onSettings)
        }
        if (alerts.isNotEmpty()) {
            GlassCard(Modifier.fillMaxWidth().padding(vertical = 6.dp), tint = Red) {
                Column(Modifier.padding(14.dp)) {
                    Text("Alerts", fontWeight = FontWeight.Bold, color = Red)
                    alerts.take(6).forEach { Text("• ${it.message}", style = MaterialTheme.typography.bodyMedium) }
                }
            }
        }
        if (states.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No servers yet. Open Settings to add one.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
            items(states, key = { it.config.id }) { s -> ServerCard(s) { onOpen(s.config.id) } }
        }
    }
}

@Composable
fun ServerCard(s: ServerState, onClick: () -> Unit) {
    val p = s.latest
    GlassCard(Modifier.fillMaxWidth().clickable(onClick = onClick), tint = if (s.online) Color.Unspecified else Red) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusDot(s.online)
                Text(s.config.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text(s.config.host, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (p == null || !s.online) {
                Text(s.error ?: "Connecting…", color = if (s.online) MaterialTheme.colorScheme.onSurfaceVariant else Red, style = MaterialTheme.typography.bodyMedium)
            } else {
                s.info?.let { Text("${it.os} · ${it.cores} cores · up ${uptime(p.uptime)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                MetricRow("CPU", p.cpu, "${fmt(p.cpu, 0)}%")
                MetricRow("RAM", p.memPct, "${bytes(p.memUsed)} / ${bytes(p.memTotal)}")
                MetricRow("Disk", p.diskPct, "${bytes(p.diskUsed)} / ${bytes(p.diskTotal)}")
                LineChart(listOf(s.history.takeLast(120).map { it.cpu }), listOf(Blue), height = 40.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text("↓ ${rate(p.rxBps)}", style = MaterialTheme.typography.labelMedium)
                    Text("↑ ${rate(p.txBps)}", style = MaterialTheme.typography.labelMedium)
                    Text("load ${fmt(p.load1, 2)}", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun MetricRow(label: String, pct: Double, text: String) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.labelLarge)
            Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(3.dp))
        UsageBar(pct)
    }
}

@Composable
fun GlassButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = Color.Unspecified, enabled: Boolean = true, compact: Boolean = false) {
    GlassCard(modifier.clickable(enabled = enabled, onClick = onClick), corner = 24.dp, tint = tint) {
        Text(text, Modifier.padding(horizontal = if (compact) 4.dp else 16.dp, vertical = if (compact) 8.dp else 10.dp).then(if (compact) Modifier.fillMaxWidth() else Modifier), textAlign = if (compact) androidx.compose.ui.text.style.TextAlign.Center else null, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false, fontSize = if (compact) 12.sp else androidx.compose.ui.unit.TextUnit.Unspecified,
            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f))
    }
}

// ───────────────────────── Server detail ─────────────────────────

private val tabs = listOf("Overview", "Services", "Docker", "Terminal")

@Composable
fun ServerDetail(state: ServerState, repo: Repository, onBack: () -> Unit) {
    var tab by remember { mutableStateOf(0) }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            GlassButton("‹ Back", onBack)
            StatusDot(state.online)
            Column(Modifier.weight(1f)) {
                Text(state.config.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(state.info?.hostname ?: state.config.host, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            tabs.forEachIndexed { i, t ->
                GlassButton(t, { tab = i }, Modifier.weight(1f), tint = if (i == tab) Blue else Color.Unspecified, compact = true)
            }
        }
        if (!state.online) Text(state.error ?: "Offline", color = Red, modifier = Modifier.padding(bottom = 8.dp))
        when (tab) {
            0 -> Overview(state, repo)
            1 -> ServicesTab(state, repo)
            2 -> DockerTab(state, repo)
            3 -> TerminalTab(state.config.id, state.config.name, repo)
        }
    }
}

@Composable
private fun Overview(s: ServerState, repo: Repository) {
    val p = s.latest ?: return
    val h = s.history
    var procs by remember { mutableStateOf<List<Proc>>(emptyList()) }
    LaunchedEffect(s.config.id) {
        while (true) {
            runCatching { repo.client(s.config.id)?.processes() }.getOrNull()?.let { procs = it }
            kotlinx.coroutines.delay(5000)
        }
    }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        s.info?.let { i ->
            GlassCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(i.os, fontWeight = FontWeight.SemiBold)
                    Text("Kernel ${i.kernel} · ${i.arch} · agent ${i.version}", style = MaterialTheme.typography.bodySmall)
                    Text(i.cpuModel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Uptime ${uptime(p.uptime)}" + if (p.tempC > 0) " · ${fmt(p.tempC, 0)}°C" else "", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        ChartCard("CPU ${fmt(p.cpu, 0)}%", listOf(h.map { it.cpu }), listOf(Blue))
        ChartCard("Memory ${bytes(p.memUsed)} / ${bytes(p.memTotal)}", listOf(h.map { it.memPct }), listOf(Green))
        ChartCard("Network  ↓ ${rate(p.rxBps)}  ↑ ${rate(p.txBps)}", listOf(h.map { it.rxBps }, h.map { it.txBps }), listOf(Green, Amber), max = null)
        ChartCard("Load ${fmt(p.load1, 2)} · ${fmt(p.load5, 2)} · ${fmt(p.load15, 2)}", listOf(h.map { it.load1 }), listOf(Amber), max = null)
        GlassCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                MetricRow("Disk /", p.diskPct, "${bytes(p.diskUsed)} / ${bytes(p.diskTotal)}")
                if (p.swapTotal > 0) MetricRow("Swap", p.swapUsed * 100.0 / p.swapTotal, "${bytes(p.swapUsed)} / ${bytes(p.swapTotal)}")
            }
        }
        PowerCard(s, repo)
        GlassCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("Top processes", fontWeight = FontWeight.SemiBold)
                procs.forEach {
                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                        Text(it.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                        Text("${fmt(it.cpu, 1)}%", Modifier.width(54.dp), style = MaterialTheme.typography.bodySmall)
                        Text("${fmt(it.mem, 1)}% mem", Modifier.width(72.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun ChartCard(title: String, series: List<List<Double>>, colors: List<Color>, max: Double? = 100.0) {
    GlassCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            LineChart(series.map { it.takeLast(360) }, colors, maxValue = max)
        }
    }
}

@Composable
private fun ServicesTab(s: ServerState, repo: Repository) {
    val scope = rememberCoroutineScope()
    var list by remember { mutableStateOf<List<Service>>(emptyList()) }
    var query by remember { mutableStateOf("") }
    var logs by remember { mutableStateOf<Pair<String, String>?>(null) }
    var msg by remember { mutableStateOf<String?>(null) }
    suspend fun load() { runCatching { repo.client(s.config.id)?.services() }.onSuccess { list = it ?: emptyList() }.onFailure { msg = it.message } }
    LaunchedEffect(s.config.id) { load() }
    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text("Filter services") }, singleLine = true)
        msg?.let { Text(it, color = Red, style = MaterialTheme.typography.bodySmall) }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
            items(list.filter { query.isBlank() || it.name.contains(query, true) }, key = { it.name }) { sv ->
                GlassCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatusDot(sv.active == "active")
                            Text(sv.name, Modifier.weight(1f), fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(sv.sub, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            GlassButton("Logs", { scope.launch { logs = sv.name to (runCatching { repo.client(s.config.id)!!.serviceLogs(sv.name) }.getOrElse { it.message ?: "error" }) } })
                            GlassButton("Restart", { scope.launch { runCatching { repo.client(s.config.id)!!.serviceAction(sv.name, "restart") }.onFailure { msg = it.message }; load() } })
                            if (sv.active == "active") GlassButton("Stop", { scope.launch { runCatching { repo.client(s.config.id)!!.serviceAction(sv.name, "stop") }.onFailure { msg = it.message }; load() } }, tint = Red)
                            else GlassButton("Start", { scope.launch { runCatching { repo.client(s.config.id)!!.serviceAction(sv.name, "start") }.onFailure { msg = it.message }; load() } }, tint = Green)
                        }
                    }
                }
            }
        }
    }
    logs?.let { LogDialog(it.first, it.second) { logs = null } }
}

@Composable
private fun DockerTab(s: ServerState, repo: Repository) {
    val scope = rememberCoroutineScope()
    var list by remember { mutableStateOf<List<Container>?>(null) }
    var logs by remember { mutableStateOf<Pair<String, String>?>(null) }
    var msg by remember { mutableStateOf<String?>(null) }
    suspend fun load() { runCatching { repo.client(s.config.id)?.containers() }.onSuccess { list = it ?: emptyList() }.onFailure { msg = it.message } }
    LaunchedEffect(s.config.id) { load() }
    Column(Modifier.fillMaxSize()) {
        msg?.let { Text(it, color = Red, style = MaterialTheme.typography.bodySmall) }
        if (list?.isEmpty() == true) Text("No containers on this server.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 12.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
            items(list ?: emptyList(), key = { it.id }) { c ->
                GlassCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatusDot(c.state == "running")
                            Text(c.name, Modifier.weight(1f), fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text("${c.image} · ${c.status}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            GlassButton("Logs", { scope.launch { logs = c.name to (runCatching { repo.client(s.config.id)!!.containerLogs(c.id) }.getOrElse { it.message ?: "error" }) } })
                            GlassButton("Restart", { scope.launch { runCatching { repo.client(s.config.id)!!.containerAction(c.id, "restart") }.onFailure { msg = it.message }; load() } })
                            if (c.state == "running") GlassButton("Stop", { scope.launch { runCatching { repo.client(s.config.id)!!.containerAction(c.id, "stop") }.onFailure { msg = it.message }; load() } }, tint = Red)
                            else GlassButton("Start", { scope.launch { runCatching { repo.client(s.config.id)!!.containerAction(c.id, "start") }.onFailure { msg = it.message }; load() } }, tint = Green)
                        }
                    }
                }
            }
        }
    }
    logs?.let { LogDialog(it.first, it.second) { logs = null } }
}

@Composable
private fun LogDialog(title: String, text: String, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = { TextButton(onClose) { Text("Close") } },
        title = { Text(title) },
        text = {
            SelectionContainer {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    Text(text.ifBlank { "(empty)" }, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                }
            }
        },
    )
}

@Composable
private fun PowerCard(s: ServerState, repo: Repository) {
    val scope = rememberCoroutineScope()
    var confirming by remember { mutableStateOf(false) }
    GlassCard(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Power", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
            GlassButton("Reboot", { confirming = true }, tint = Amber)
        }
    }
    if (confirming) {
        val code = remember { (10..99).random().toString() }
        var typed by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text("Reboot ${s.config.name}?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("This reboots the server immediately. Type the code $code to confirm.")
                    OutlinedTextField(
                        typed, { typed = it.filter(Char::isDigit).take(2) },
                        singleLine = true, label = { Text("Code: $code") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { confirming = false; scope.launch { runCatching { repo.client(s.config.id)?.power("reboot") } } },
                    enabled = typed == code,
                ) { Text("Reboot") }
            },
            dismissButton = { TextButton({ confirming = false }) { Text("Cancel") } },
        )
    }
}

// ───────────────────────── Settings ─────────────────────────

@Composable
fun SettingsScreen(repo: Repository, onBack: () -> Unit) {
    val settings by repo.settings.collectAsState()
    var editing by remember { mutableStateOf<ServerConfig?>(null) }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp).verticalScroll(rememberScrollState()).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            GlassButton("‹ Back", onBack)
            Text("Settings", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
        SectionTitle("Servers")
        settings.servers.forEach { sv ->
            GlassCard(Modifier.fillMaxWidth().clickable { editing = sv }) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(sv.name, fontWeight = FontWeight.SemiBold)
                        Text("${sv.host}:${sv.port}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text("Edit", color = Blue)
                }
            }
        }
        GlassButton("+ Add server", { editing = ServerConfig(id = "srv" + settings.servers.size + "-" + (settings.servers.maxOfOrNull { it.id.length } ?: 0) + kotlin.random.Random.nextInt(1000), name = "", host = "10.0.0.") })

        SectionTitle("Appearance")
        SwitchRow("Liquid Glass", if (com.kyant.backdrop.isRuntimeShaderSupported()) "Refractive glass cards. Turn off for the classic look." else "Not supported on this Android version; classic look is used.",
            settings.liquidGlass && com.kyant.backdrop.isRuntimeShaderSupported(), com.kyant.backdrop.isRuntimeShaderSupported()) { v -> repo.updateSettings { it.copy(liquidGlass = v) } }

        Text("Background", fontWeight = FontWeight.SemiBold)
        val darkTheme = MaterialTheme.colorScheme.background.red < 0.5f
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Scene.entries.forEach { sc ->
                val selected = Scene.of(settings.background) == sc
                Column(Modifier.clickable { repo.updateSettings { it.copy(background = sc.id) } }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.size(width = 108.dp, height = 140.dp).clip(RoundedCornerShape(16.dp))
                            .drawBehind { drawScene(sc, darkTheme) }
                            .border(if (selected) 3.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(16.dp)),
                    )
                    Text(sc.title, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelMedium, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
                }
            }
        }

        SectionTitle("Refresh & alerts")
        StepperRow("Refresh every", "${settings.refreshSeconds} s", { repo.updateSettings { it.copy(refreshSeconds = (it.refreshSeconds - 1).coerceAtLeast(2)) } }, { repo.updateSettings { it.copy(refreshSeconds = (it.refreshSeconds + 1).coerceAtMost(60)) } })
        SwitchRow("Notifications", "Notify while the app is running when a server goes down or crosses a threshold.", settings.notifications, true) { v -> repo.updateSettings { it.copy(notifications = v) } }
        StepperRow("CPU alert", "${settings.thresholds.cpu}%", { repo.updateSettings { it.copy(thresholds = it.thresholds.copy(cpu = (it.thresholds.cpu - 5).coerceAtLeast(10))) } }, { repo.updateSettings { it.copy(thresholds = it.thresholds.copy(cpu = (it.thresholds.cpu + 5).coerceAtMost(100))) } })
        StepperRow("RAM alert", "${settings.thresholds.mem}%", { repo.updateSettings { it.copy(thresholds = it.thresholds.copy(mem = (it.thresholds.mem - 5).coerceAtLeast(10))) } }, { repo.updateSettings { it.copy(thresholds = it.thresholds.copy(mem = (it.thresholds.mem + 5).coerceAtMost(100))) } })
        StepperRow("Disk alert", "${settings.thresholds.disk}%", { repo.updateSettings { it.copy(thresholds = it.thresholds.copy(disk = (it.thresholds.disk - 5).coerceAtLeast(10))) } }, { repo.updateSettings { it.copy(thresholds = it.thresholds.copy(disk = (it.thresholds.disk + 5).coerceAtMost(100))) } })
        Text("MultiMonitor 0.2.1 · MIT", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    editing?.let { cfg ->
        ServerEditDialog(cfg, exists = settings.servers.any { it.id == cfg.id }, onDismiss = { editing = null },
            onSave = { n -> repo.updateSettings { st -> st.copy(servers = if (st.servers.any { it.id == n.id }) st.servers.map { if (it.id == n.id) n else it } else st.servers + n) }; editing = null },
            onDelete = { repo.updateSettings { st -> st.copy(servers = st.servers.filterNot { it.id == cfg.id }) }; editing = null })
    }
}

@Composable private fun SectionTitle(t: String) = Text(t, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))

@Composable
private fun SwitchRow(title: String, sub: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    GlassCard(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text(title, fontWeight = FontWeight.Medium); Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            Switch(checked, onChange, enabled = enabled)
        }
    }
}

@Composable
private fun StepperRow(title: String, value: String, minus: () -> Unit, plus: () -> Unit) {
    GlassCard(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, Modifier.weight(1f), fontWeight = FontWeight.Medium)
            GlassButton("−", minus); Text(value, Modifier.widthIn(min = 52.dp)); GlassButton("+", plus)
        }
    }
}

@Composable
private fun ServerEditDialog(cfg: ServerConfig, exists: Boolean, onDismiss: () -> Unit, onSave: (ServerConfig) -> Unit, onDelete: () -> Unit) {
    var name by remember { mutableStateOf(cfg.name) }
    var host by remember { mutableStateOf(cfg.host) }
    var port by remember { mutableStateOf(cfg.port.toString()) }
    var token by remember { mutableStateOf(cfg.token) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (exists) "Edit server" else "Add server") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true)
                OutlinedTextField(host, { host = it }, label = { Text("WireGuard IP") }, singleLine = true)
                OutlinedTextField(port, { port = it.filter(Char::isDigit) }, label = { Text("Port") }, singleLine = true)
                OutlinedTextField(token, { token = it.trim() }, label = { Text("Agent token") }, singleLine = true)
            }
        },
        confirmButton = { TextButton({ onSave(cfg.copy(name = name.ifBlank { host }, host = host.trim(), port = port.toIntOrNull() ?: 7788, token = token)) }) { Text("Save") } },
        dismissButton = { Row { if (exists) TextButton(onDelete) { Text("Delete", color = Red) }; TextButton(onDismiss) { Text("Cancel") } } },
    )
}
