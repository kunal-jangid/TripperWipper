package com.tripperwipper.app.logging

import android.content.Context
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Lightweight, thread-safe BLE & companion diagnostic logger.
 * Designed so riders (e.g., testing on a physical KTM 390 Adv Gen-3) can
 * toggle logging on at startup, reproduce a session, and export the log file.
 */
object DiagnosticLogger {

    private const val TAG = "DiagnosticLogger"
    private const val LOG_DIR = "diagnostic_logs"
    private const val LOG_FILE_NAME = "tripper_ble_log.txt"
    private const val MAX_FILE_BYTES = 2 * 1024 * 1024L // 2 MB cap
    private const val MAX_MEMORY_LINES = 120

    private val lock = Any()
    private val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)

    private var logFile: File? = null

    private val _isEnabled = MutableStateFlow(false)
    val isEnabled: StateFlow<Boolean> = _isEnabled.asStateFlow()

    private val _recentLines = MutableStateFlow<List<String>>(emptyList())
    val recentLines: StateFlow<List<String>> = _recentLines.asStateFlow()

    fun init(context: Context, enabled: Boolean) {
        synchronized(lock) {
            val dir = File(context.filesDir, LOG_DIR)
            if (!dir.exists()) dir.mkdirs()
            logFile = File(dir, LOG_FILE_NAME)
            _isEnabled.value = enabled
        }
    }

    fun setEnabled(enabled: Boolean) {
        synchronized(lock) {
            _isEnabled.value = enabled
            if (enabled) {
                appendInternal("INFO", "DiagnosticLogger", "=== Diagnostic logging enabled ===")
            }
        }
    }

    fun d(tag: String, message: String) {
        Log.d(tag, message)
        if (_isEnabled.value) appendInternal("D", tag, message)
    }

    fun i(tag: String, message: String) {
        Log.i(tag, message)
        if (_isEnabled.value) appendInternal("I", tag, message)
    }

    fun w(tag: String, message: String) {
        Log.w(tag, message)
        if (_isEnabled.value) appendInternal("W", tag, message)
    }

    fun e(tag: String, message: String, throwable: Throwable? = null) {
        Log.e(tag, message, throwable)
        if (_isEnabled.value) {
            val full = if (throwable != null) "$message | ${throwable.javaClass.simpleName}: ${throwable.message}" else message
            appendInternal("E", tag, full)
        }
    }

    fun getLogFile(): File? = synchronized(lock) { logFile }

    fun clear() {
        synchronized(lock) {
            logFile?.writeText("")
            _recentLines.value = emptyList()
        }
    }

    private fun appendInternal(level: String, tag: String, message: String) {
        synchronized(lock) {
            val timestamp = dateFormat.format(Date())
            val line = "$timestamp [$level/$tag] $message"

            val updated = (_recentLines.value + line).takeLast(MAX_MEMORY_LINES)
            _recentLines.value = updated

            val file = logFile ?: return
            runCatching {
                if (file.exists() && file.length() > MAX_FILE_BYTES) {
                    val tail = file.readLines().takeLast(2000).joinToString("\n", postfix = "\n")
                    file.writeText(tail)
                }
                file.appendText(line + "\n")
            }
        }
    }
}
