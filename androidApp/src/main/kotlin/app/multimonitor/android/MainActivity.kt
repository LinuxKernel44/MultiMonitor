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
        // Android 17+ gates RFC1918 destinations (our 10.0.0.x WireGuard addresses) behind this permission.
        val wanted = buildList {
            if (Build.VERSION.SDK_INT >= 33) add(android.Manifest.permission.POST_NOTIFICATIONS)
            if (Build.VERSION.SDK_INT >= 37) add("android.permission.ACCESS_LOCAL_NETWORK")
        }
        if (wanted.isNotEmpty()) requestPermissions(wanted.toTypedArray(), 1)
        repo = Repository(Storage(applicationContext), Notifier(applicationContext))
        setContent { MultiMonitorApp(repo) { enabled, onBack -> BackHandler(enabled, onBack) } }
    }

    // No background monitoring: polling (and therefore notifications) only runs while the app is visible.
    override fun onStart() { super.onStart(); if (::repo.isInitialized) repo.resume() }
    override fun onStop() { if (::repo.isInitialized) repo.pause(); super.onStop() }
}
