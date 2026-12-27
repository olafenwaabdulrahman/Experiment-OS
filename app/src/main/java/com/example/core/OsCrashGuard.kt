package com.example.core

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class RedactedCrashRecord(
    val timestampMs: Long,
    val exceptionClass: String,
    val summary: String
)

/**
 * Production crash guard that captures unexpected uncaught exceptions locally (zero telemetry
 * or network upload) using a redacted summary so users can recover safely or review issues.
 */
object OsCrashGuard {
    private const val CRASH_FILE = "last_crash_summary.txt"
    @Volatile
    private var installed = false

    fun install(context: Context) {
        if (installed) return
        installed = true
        val appContext = context.applicationContext
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                saveRedactedRecord(appContext, throwable)
            } catch (_: Exception) {
            }
            previousHandler?.uncaughtException(thread, throwable)
        }
    }

    private fun saveRedactedRecord(context: Context, throwable: Throwable) {
        val now = System.currentTimeMillis()
        val timeText = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(now))
        val cls = throwable.javaClass.simpleName.ifBlank { "RuntimeError" }
        val topFrame = throwable.stackTrace.firstOrNull { it.className.startsWith("com.example") }
        val location = if (topFrame != null) {
            "${topFrame.className.substringAfterLast('.')}.${topFrame.methodName}:${topFrame.lineNumber}"
        } else {
            "system"
        }
        val text = "$now|$cls|[$timeText] $cls at $location"
        File(context.filesDir, CRASH_FILE).writeText(text, Charsets.UTF_8)
    }

    fun readLastRecord(context: Context): RedactedCrashRecord? {
        return try {
            val file = File(context.filesDir, CRASH_FILE)
            if (!file.exists()) return null
            val parts = file.readText(Charsets.UTF_8).split("|", limit = 3)
            if (parts.size < 3) return null
            RedactedCrashRecord(
                timestampMs = parts[0].toLongOrNull() ?: 0L,
                exceptionClass = parts[1],
                summary = parts[2]
            )
        } catch (_: Exception) {
            null
        }
    }

    fun clearRecord(context: Context) {
        try {
            File(context.filesDir, CRASH_FILE).delete()
        } catch (_: Exception) {
        }
    }
}
