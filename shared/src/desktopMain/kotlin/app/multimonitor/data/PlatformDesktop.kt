package app.multimonitor.data

import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import java.awt.SystemTray
import java.awt.TrayIcon
import java.awt.image.BufferedImage
import java.io.File

private fun configDir(): File {
    val os = System.getProperty("os.name").lowercase()
    val home = System.getProperty("user.home")
    val dir = when {
        os.contains("win") -> File(System.getenv("APPDATA") ?: "$home/AppData/Roaming", "MultiMonitor")
        os.contains("mac") -> File(home, "Library/Application Support/MultiMonitor")
        else -> File(System.getenv("XDG_CONFIG_HOME") ?: "$home/.config", "multimonitor")
    }
    dir.mkdirs()
    return dir
}

actual class Storage {
    private val dir = configDir()
    actual fun get(key: String): String? = File(dir, "$key.json").takeIf { it.exists() }?.readText()
    actual fun put(key: String, value: String) { File(dir, "$key.json").writeText(value) }
    actual fun bootstrapServers(): String? = File(dir, "servers.json").takeIf { it.exists() }?.readText()
}

actual class Notifier {
    private val icon: TrayIcon? by lazy {
        if (!SystemTray.isSupported()) null else runCatching {
            TrayIcon(BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB), "MultiMonitor").also { SystemTray.getSystemTray().add(it) }
        }.getOrNull()
    }
    actual fun notify(title: String, message: String) { icon?.displayMessage(title, message, TrayIcon.MessageType.WARNING) }
}

actual fun createHttpClient(): HttpClient = HttpClient(CIO)
