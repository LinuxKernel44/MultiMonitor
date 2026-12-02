package app.multimonitor.android

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.multimonitor.MultiMonitorApp
import app.multimonitor.data.Notifier
import app.multimonitor.data.Repository
import app.multimonitor.data.Storage

class MainActivity : ComponentActivity() {
    private lateinit var repo: Repository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
        repo = Repository(Storage(applicationContext), Notifier(applicationContext))
        setContent { MultiMonitorApp(repo) { enabled, onBack -> BackHandler(enabled, onBack) } }
    }
}
