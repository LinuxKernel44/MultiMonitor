package app.multimonitor

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import app.multimonitor.data.Repository
import app.multimonitor.ui.*

private val Dark = darkColorScheme(primary = Color(0xFF8AA4FF), background = Color(0xFF0B1020), surface = Color(0xFF141B34), surfaceVariant = Color(0xFF1E2747), onSurface = Color(0xFFE8ECFF), onSurfaceVariant = Color(0xFFAAB4D8), outline = Color(0xFF5B6692))
private val Light = lightColorScheme(primary = Color(0xFF3D5AFE), background = Color(0xFFF3F5FF), surface = Color.White, surfaceVariant = Color(0xFFE6EAFB), onSurface = Color(0xFF151A33), onSurfaceVariant = Color(0xFF56608A), outline = Color(0xFF8A93B8))

private sealed interface Screen {
    data object Home : Screen
    data class Detail(val id: String) : Screen
    data object Settings : Screen
}

@Composable
fun MultiMonitorApp(repo: Repository, onBackHandler: (@Composable (enabled: Boolean, onBack: () -> Unit) -> Unit)? = null) {
    val settings by repo.settings.collectAsState()
    val states by repo.states.collectAsState()
    val alerts by repo.alerts.collectAsState()
    var screen by remember { mutableStateOf<Screen>(Screen.Home) }
    val dark = isSystemInDarkTheme()
    val liquid = settings.liquidGlass && com.kyant.backdrop.isRuntimeShaderSupported()

    LaunchedEffect(Unit) { repo.start() }
    onBackHandler?.invoke(screen != Screen.Home) { screen = Screen.Home }

    MaterialTheme(colorScheme = if (dark) Dark else Light) {
        GlassScaffold(liquid, dark, Scene.of(settings.background)) {
            val order = settings.servers.map { it.id }
            val list = order.mapNotNull { states[it] }
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            Box0(Modifier.fillMaxSize().safeDrawingPadding()) {
                when (val s = screen) {
                    Screen.Home -> Dashboard(list, alerts, { screen = Screen.Detail(it) }, { screen = Screen.Settings })
                    is Screen.Detail -> states[s.id]?.let { ServerDetail(it, repo) { screen = Screen.Home } } ?: run { screen = Screen.Home }
                    Screen.Settings -> SettingsScreen(repo) { screen = Screen.Home }
                }
            }
            }
        }
    }
}

@Composable
private fun Box0(modifier: Modifier, content: @Composable () -> Unit) = androidx.compose.foundation.layout.Box(modifier) { content() }
