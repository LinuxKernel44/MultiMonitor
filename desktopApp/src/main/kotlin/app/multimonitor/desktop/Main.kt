package app.multimonitor.desktop

import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import app.multimonitor.MultiMonitorApp
import app.multimonitor.data.Notifier
import app.multimonitor.data.Repository
import app.multimonitor.data.Storage

fun main() = application {
    val repo = Repository(Storage(), Notifier())
    Window(onCloseRequest = ::exitApplication, title = "MultiMonitor", state = rememberWindowState(width = 480.dp, height = 860.dp)) {
        MultiMonitorApp(repo)
    }
}
