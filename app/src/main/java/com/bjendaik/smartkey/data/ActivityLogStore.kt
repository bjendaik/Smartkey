package com.bjendaik.smartkey.data

import android.content.Context
import com.bjendaik.smartkey.security.LogRedactor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Persists redacted activity logs locally (excluded from cloud backup).
 */
class ActivityLogStore(context: Context) {

    private val file = File(context.filesDir, "activity_log.json")
    private val lock = Any()
    private val _entries = MutableStateFlow<List<ActivityLogEntry>>(emptyList())
    val entries: StateFlow<List<ActivityLogEntry>> = _entries.asStateFlow()

    init {
        _entries.value = loadFromDisk()
    }

    fun record(level: LogLevel, category: LogCategory, title: String, details: String) {
        val safeTitle = LogRedactor.sanitize(title)
        val safeDetails = LogRedactor.sanitize(details)
        val item = ActivityLogEntry(
            id = UUID.randomUUID().toString(),
            timestampMs = System.currentTimeMillis(),
            level = level,
            category = category,
            title = safeTitle,
            details = safeDetails
        )
        synchronized(lock) {
            val updated = (listOf(item) + _entries.value).take(MAX_ENTRIES)
            _entries.value = updated
            saveToDisk(updated)
        }
    }

    fun clear() {
        synchronized(lock) {
            _entries.value = emptyList()
            if (file.exists()) file.delete()
        }
    }

    fun exportAsText(items: List<ActivityLogEntry> = _entries.value): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        return buildString {
            appendLine("=== Nhật ký kỹ thuật My Smartkey (đã lọc dữ liệu nhạy cảm) ===")
            items.forEach { e ->
                appendLine("[${fmt.format(Date(e.timestampMs))}] [${e.level}] [${e.category.displayName}] ${e.title} — ${e.details}")
            }
        }
    }

    private fun loadFromDisk(): List<ActivityLogEntry> {
        if (!file.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(file.readText())
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        ActivityLogEntry(
                            id = o.optString("id", UUID.randomUUID().toString()),
                            timestampMs = o.optLong("ts", 0L),
                            level = runCatching { LogLevel.valueOf(o.getString("level")) }.getOrDefault(LogLevel.INFO),
                            category = runCatching { LogCategory.valueOf(o.getString("cat")) }.getOrDefault(LogCategory.SYSTEM),
                            title = o.optString("title"),
                            details = o.optString("details")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun saveToDisk(list: List<ActivityLogEntry>) {
        runCatching {
            val arr = JSONArray()
            list.forEach { e ->
                arr.put(
                    JSONObject()
                        .put("id", e.id)
                        .put("ts", e.timestampMs)
                        .put("level", e.level.name)
                        .put("cat", e.category.name)
                        .put("title", e.title)
                        .put("details", e.details)
                )
            }
            file.writeText(arr.toString())
        }
    }

    private companion object {
        const val MAX_ENTRIES = 500
    }
}
