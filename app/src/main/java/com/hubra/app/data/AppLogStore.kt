package com.hubra.app.data

import android.content.Context
import com.hubra.core.HubraJson
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import java.time.Instant
import java.util.UUID

@Serializable
data class AppLogEntry(
    val id: String,
    val at: String,
    val level: String,
    val category: String,
    val message: String
)

/** Small, bounded diagnostic log for user-visible troubleshooting. It never stores request bodies or API keys. */
class AppLogStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences("hubra-logs", Context.MODE_PRIVATE)

    @Synchronized
    fun record(level: String, category: String, message: String) {
        val entry = AppLogEntry(
            id = UUID.randomUUID().toString(),
            at = Instant.now().toString(),
            level = level,
            category = category,
            message = sanitize(message)
        )
        val next = (entries() + entry).takeLast(MAX_ENTRIES)
        preferences.edit().putString(KEY, HubraJson.json.encodeToString(next)).apply()
    }

    @Synchronized
    fun entries(): List<AppLogEntry> = runCatching {
        preferences.getString(KEY, null)?.let { HubraJson.json.decodeFromString<List<AppLogEntry>>(it) } ?: emptyList()
    }.getOrDefault(emptyList())

    @Synchronized
    fun clear() {
        preferences.edit().remove(KEY).apply()
    }

    companion object {
        private const val KEY = "entries"
        private const val MAX_ENTRIES = 200

        fun formatForCopy(entries: List<AppLogEntry>): String = entries.joinToString("\n") {
            "${it.at} [${it.level}] ${it.category}: ${it.message}"
        }

        private fun sanitize(value: String): String = value
            .replace(Regex("(?i)(authorization|api[-_ ]?key|bearer)\\s*[:=]\\s*\\S+"), "$1=<已隐藏>")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(1000)
    }
}
