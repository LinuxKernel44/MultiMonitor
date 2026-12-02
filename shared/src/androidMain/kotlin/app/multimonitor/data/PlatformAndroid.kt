package app.multimonitor.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import java.io.File

actual class Storage(private val context: Context) {
    private val prefs = context.getSharedPreferences("multimonitor", Context.MODE_PRIVATE)
    actual fun get(key: String): String? = prefs.getString(key, null)
    actual fun put(key: String, value: String) { prefs.edit().putString(key, value).apply() }
    /** Optional first-run file: /sdcard/Android/data/<package>/files/servers.json */
    actual fun bootstrapServers(): String? = context.getExternalFilesDir(null)?.let { File(it, "servers.json") }?.takeIf { it.exists() }?.readText()
}

actual class Notifier(private val context: Context) {
    private var counter = 1000
    actual fun notify(title: String, message: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel("alerts", "Server alerts", NotificationManager.IMPORTANCE_HIGH))
        val n = NotificationCompat.Builder(context, "alerts")
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle(title).setContentText(message).setAutoCancel(true).build()
        nm.notify(counter++, n)
    }
}

actual fun createHttpClient(): HttpClient = HttpClient(OkHttp)
