package app.multimonitor.data

/** Tiny platform key/value store (SharedPreferences on Android, a file on desktop). */
expect class Storage {
    fun get(key: String): String?
    fun put(key: String, value: String)
    /** Optional bootstrap JSON (a servers list) dropped next to the app data by the user/installer. */
    fun bootstrapServers(): String?
}

/** Shows a system notification; no-op where unsupported. */
expect class Notifier {
    fun notify(title: String, message: String)
}

expect fun createHttpClient(): io.ktor.client.HttpClient
