package com.cinemahub.tv.data

import android.os.Build
import java.io.File
import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale

data class CrashReport(
    val code: String,
    val summary: String,
    val timestamp: String,
    val deviceInfo: String,
    val lastAction: String,
    val exceptionLine: String,
    val appFrame: String,
    val fullTrace: String
)

object CrashDiagnostics {
    private const val CRASH_FILE_NAME = "last_crash.txt"
    private const val MAX_BREADCRUMBS = 10

    private val lock = Any()
    private val breadcrumbs = ArrayDeque<String>(MAX_BREADCRUMBS)
    @Volatile
    private var appFilesDir: File? = null

    fun init(filesDir: File) {
        appFilesDir = filesDir
        recordAction("App start (Android ${Build.VERSION.RELEASE} / SDK ${Build.VERSION.SDK_INT}, ${Build.MODEL})")
    }

    fun recordAction(action: String) {
        val stamp = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        synchronized(lock) {
            if (breadcrumbs.size >= MAX_BREADCRUMBS) {
                breadcrumbs.removeFirst()
            }
            breadcrumbs.addLast("[$stamp] $action")
        }
    }

    fun getLastAction(): String {
        synchronized(lock) {
            return breadcrumbs.lastOrNull() ?: "None recorded"
        }
    }

    fun getBreadcrumbTrail(): String {
        synchronized(lock) {
            return if (breadcrumbs.isEmpty()) "None" else breadcrumbs.joinToString(" -> ")
        }
    }

    fun classifyThrowable(t: Throwable): Pair<String, String> {
        val trace = runCatching { t.stackTraceToString() }.getOrDefault(t.toString())
        return classifyTraceText(t.javaClass.simpleName, trace)
    }

    private fun classifyTraceText(exceptionName: String, trace: String): Pair<String, String> {
        val lower = "$exceptionName\n$trace".lowercase(Locale.US)
        return when {
            "outofmemory" in lower ->
                "ERR-MEM-401" to "The TV box ran low on free memory while loading channels or video."
            "focus" in lower || "focusrequester" in lower || "focustarget" in lower || "focusnode" in lower ->
                "ERR-FOCUS-101" to "Remote control focus shifted to a menu button while the screen was updating."
            "keyevent" in lower || "onpreviewkeyevent" in lower || "dispatchkeyevent" in lower ->
                "ERR-KEY-501" to "A remote button press conflicted with the active player overlay."
            "exoplayer" in lower || "mediacodec" in lower || "audiotrack" in lower || "surface" in lower || "playerview" in lower || "media3" in lower ->
                "ERR-PLAYER-201" to "The TV video or audio hardware decoder hit an unexpected stream error."
            "androidx.compose" in lower || "recomposer" in lower || "snapshot" in lower || "layoutnode" in lower ->
                "ERR-UI-301" to "The on-screen menu layout hit an unexpected redraw error."
            "json" in lower || "datastore" in lower || "ioexception" in lower || "socket" in lower ->
                "ERR-DATA-601" to "Saved playlist or network data could not be read cleanly."
            else ->
                "ERR-APP-999" to "An unexpected app error occurred ($exceptionName)."
        }
    }

    private fun buildFormattedReport(
        threadName: String,
        throwable: Throwable,
        tag: String? = null
    ): String {
        val trace = runCatching { throwable.stackTraceToString() }.getOrDefault(throwable.toString()).take(7500)
        val (code, summary) = classifyThrowable(throwable)
        val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        val device = "${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE} / API ${Build.VERSION.SDK_INT})"
        val lastAction = tag?.let { "$it · ${getLastAction()}" } ?: getLastAction()
        val trail = getBreadcrumbTrail()
        val exceptionLine = "${throwable.javaClass.name}: ${throwable.message ?: "(no message)"}"
            .replace('\n', ' ')
            .take(300)
        val appFrame = trace.lineSequence()
            .firstOrNull { it.contains("com.cinemahub.tv") }
            ?.trim()
            ?.take(220)
            ?: trace.lineSequence().drop(1).firstOrNull()?.trim()?.take(220).orEmpty()

        return buildString {
            appendLine("CODE=$code")
            appendLine("SUMMARY=$summary")
            appendLine("TIME=$timestamp")
            appendLine("DEVICE=$device")
            appendLine("THREAD=$threadName")
            appendLine("LAST_ACTION=$lastAction")
            appendLine("BREADCRUMBS=$trail")
            appendLine("EXCEPTION=$exceptionLine")
            appendLine("APP_FRAME=$appFrame")
            appendLine("---STACKTRACE---")
            appendLine(trace)
        }
    }

    fun saveUncaughtCrash(filesDir: File, thread: Thread, throwable: Throwable) {
        runCatching {
            val file = File(filesDir, CRASH_FILE_NAME)
            file.writeText(buildFormattedReport(thread.name, throwable), Charsets.UTF_8)
        }
    }

    fun recordCaughtDiagnostic(tag: String, throwable: Throwable) {
        val dir = appFilesDir ?: return
        runCatching {
            val file = File(dir, CRASH_FILE_NAME)
            file.writeText(
                buildFormattedReport(Thread.currentThread().name, throwable, tag = "Recovered($tag)"),
                Charsets.UTF_8
            )
        }
    }

    fun loadLatestReport(filesDir: File): CrashReport? {
        return runCatching {
            val file = File(filesDir, CRASH_FILE_NAME)
            if (!file.exists() || !file.isFile || file.length() <= 0L) return null
            val raw = file.readText(Charsets.UTF_8)
            if (raw.isBlank()) return null

            val lines = raw.lines()
            if (lines.firstOrNull()?.startsWith("CODE=") == true) {
                val map = HashMap<String, String>()
                val traceLines = ArrayList<String>()
                var inTrace = false
                for (line in lines) {
                    if (inTrace) {
                        traceLines.add(line)
                    } else if (line == "---STACKTRACE---") {
                        inTrace = true
                    } else {
                        val idx = line.indexOf('=')
                        if (idx > 0) {
                            map[line.substring(0, idx)] = line.substring(idx + 1)
                        }
                    }
                }
                val fullTrace = if (traceLines.isNotEmpty()) traceLines.joinToString("\n") else raw
                CrashReport(
                    code = map["CODE"]?.ifBlank { "ERR-APP-999" } ?: "ERR-APP-999",
                    summary = map["SUMMARY"]?.ifBlank { "Unexpected app error." } ?: "Unexpected app error.",
                    timestamp = map["TIME"].orEmpty(),
                    deviceInfo = map["DEVICE"].orEmpty(),
                    lastAction = map["LAST_ACTION"].orEmpty(),
                    exceptionLine = map["EXCEPTION"].orEmpty(),
                    appFrame = map["APP_FRAME"].orEmpty(),
                    fullTrace = fullTrace
                )
            } else {
                // Backward-compatible parser for older last_crash.txt files
                val timeLine = lines.firstOrNull { it.startsWith("Time:") }?.removePrefix("Time:")?.trim().orEmpty()
                val exLine = lines.firstOrNull { !it.startsWith("Time:") && !it.startsWith("Thread:") && it.isNotBlank() }
                    ?.trim().orEmpty()
                val appFrame = lines.firstOrNull { it.contains("com.cinemahub.tv") }?.trim().orEmpty()
                val (code, summary) = classifyTraceText(exLine, raw)
                CrashReport(
                    code = code,
                    summary = summary,
                    timestamp = timeLine,
                    deviceInfo = "${Build.MODEL} (Android ${Build.VERSION.RELEASE})",
                    lastAction = "Captured from previous session",
                    exceptionLine = exLine.ifBlank { "Unknown error" },
                    appFrame = appFrame,
                    fullTrace = raw.take(6000)
                )
            }
        }.getOrNull()
    }

    fun clearReport(filesDir: File) {
        runCatching {
            val file = File(filesDir, CRASH_FILE_NAME)
            if (file.exists()) file.delete()
        }
    }
}
