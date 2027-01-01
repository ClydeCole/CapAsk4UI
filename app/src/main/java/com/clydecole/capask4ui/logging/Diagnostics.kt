package com.clydecole.capask4ui.logging

import android.content.Context
import android.os.Build
import android.util.Log
import com.clydecole.capask4ui.BuildConfig
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

/**
 * Structured diagnostic log for the accessibility flow.
 *
 * Two sinks, one line format:
 * - logcat, so `adb logcat -s CapAskService` shows the same event stream;
 * - `filesDir/logs/capask.log`, so a user can share what happened after the fact.
 *
 * **Never pass content here.** The fields are meant for key names, action names, durations,
 * lengths and error codes. Screen text, answers and API keys must stay out: this file is meant
 * to be exported and read by someone else. [redact] is a last line of defence, not permission
 * to log secrets.
 *
 * The file rotates at [MAX_BYTES] into `capask.previous.log`, so the on-device footprint stays
 * around 1 MB. Writes are serialised on one background thread; a logging failure must never
 * break the accessibility request.
 */
object Diagnostics {

    /** Same tag the service already used, so existing logcat filters keep working. */
    const val TAG = "CapAskService"

    private const val LOG_DIR = "logs"
    private const val LOG_NAME = "capask.log"
    private const val PREVIOUS_NAME = "capask.previous.log"
    private const val MAX_BYTES = 512L * 1024L
    private const val MAX_FIELD_CHARS = 300

    private val traceIds = AtomicLong(1)
    private val fileLock = Any()
    private val writer = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "CapAskDiagnostics").apply { isDaemon = true }
    }

    @Volatile
    private var appContext: Context? = null

    private val timeFormat = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat =
            SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
    }

    /** Safe to call more than once; screens and the accessibility service both do it. */
    fun init(context: Context) {
        appContext = context.applicationContext
    }

    /** One id per press, so key_down → capture → AI → notify can be read as one story. */
    fun newTrace(): Long = traceIds.getAndIncrement()

    fun debug(name: String, vararg fields: Pair<String, Any?>) =
        write(Log.DEBUG, 'D', null, name, null, fields)

    fun debug(trace: Long, name: String, vararg fields: Pair<String, Any?>) =
        write(Log.DEBUG, 'D', trace, name, null, fields)

    fun event(name: String, vararg fields: Pair<String, Any?>) =
        write(Log.INFO, 'I', null, name, null, fields)

    fun event(trace: Long, name: String, vararg fields: Pair<String, Any?>) =
        write(Log.INFO, 'I', trace, name, null, fields)

    fun warn(name: String, vararg fields: Pair<String, Any?>) =
        write(Log.WARN, 'W', null, name, null, fields)

    fun warn(trace: Long, name: String, vararg fields: Pair<String, Any?>) =
        write(Log.WARN, 'W', trace, name, null, fields)

    fun error(name: String, vararg fields: Pair<String, Any?>) =
        write(Log.ERROR, 'E', null, name, null, fields)

    fun error(trace: Long, name: String, vararg fields: Pair<String, Any?>) =
        write(Log.ERROR, 'E', trace, name, null, fields)

    fun error(name: String, throwable: Throwable, vararg fields: Pair<String, Any?>) =
        write(Log.ERROR, 'E', null, name, throwable, fields)

    fun error(trace: Long, name: String, throwable: Throwable, vararg fields: Pair<String, Any?>) =
        write(Log.ERROR, 'E', trace, name, throwable, fields)

    /** The current file. It may not exist yet; callers check [File.exists]. */
    fun logFile(context: Context): File = File(logDir(context), LOG_NAME)

    /** Deletes both the current and previous file. Synchronous so the UI can refresh at once. */
    fun clear(context: Context) {
        synchronized(fileLock) {
            logDir(context).listFiles()?.forEach { it.delete() }
        }
    }

    private fun logDir(context: Context): File =
        File(context.applicationContext.filesDir, LOG_DIR)

    private fun write(
        level: Int,
        levelChar: Char,
        trace: Long?,
        name: String,
        throwable: Throwable?,
        fields: Array<out Pair<String, Any?>>,
    ) {
        val line = buildLine(levelChar, trace, name, throwable, fields)
        when (level) {
            Log.DEBUG -> if (throwable != null) Log.d(TAG, line, throwable) else Log.d(TAG, line)
            Log.WARN -> if (throwable != null) Log.w(TAG, line, throwable) else Log.w(TAG, line)
            Log.ERROR -> if (throwable != null) Log.e(TAG, line, throwable) else Log.e(TAG, line)
            else -> Log.i(TAG, line)
        }
        val context = appContext ?: return
        writer.execute {
            runCatching { append(context, line) }
        }
    }

    private fun buildLine(
        levelChar: Char,
        trace: Long?,
        name: String,
        throwable: Throwable?,
        fields: Array<out Pair<String, Any?>>,
    ): String = buildString {
        append(timeFormat.get()!!.format(Date()))
        append(' ')
        append(levelChar)
        append('/')
        append(TAG)
        append(' ')
        if (trace != null && trace > 0L) {
            append("trace=")
            append(trace)
            append(' ')
        }
        append("event=")
        append(name)
        fields.forEach { (key, value) ->
            append(' ')
            append(key)
            append('=')
            append(formatValue(value))
        }
        if (throwable != null) {
            append(" exception=")
            append(throwable.javaClass.simpleName)
            val message = throwable.message
            if (!message.isNullOrBlank()) {
                append(" message=")
                append(formatValue(message))
            }
        }
    }

    private fun append(context: Context, line: String) {
        synchronized(fileLock) {
            val dir = logDir(context).apply { mkdirs() }
            val current = File(dir, LOG_NAME)
            if (current.length() > MAX_BYTES) {
                val previous = File(dir, PREVIOUS_NAME)
                previous.delete()
                current.renameTo(previous)
            }
            val freshFile = !current.exists() || current.length() == 0L
            current.appendText(
                buildString {
                    if (freshFile) {
                        append(header())
                        append('\n')
                    }
                    append(line)
                    append('\n')
                }
            )
        }
    }

    private fun header(): String = buildString {
        append("# CapAsk4UI diagnostic log\n")
        append("# started=")
        append(timeFormat.get()!!.format(Date()))
        append('\n')
        append("# app=")
        append(BuildConfig.VERSION_NAME)
        append('(')
        append(BuildConfig.VERSION_CODE)
        append(") build=")
        append(if (BuildConfig.DEBUG) "debug" else "release")
        append('\n')
        append("# android=")
        append(Build.VERSION.RELEASE)
        append(" sdk=")
        append(Build.VERSION.SDK_INT)
        append(" device=")
        append(Build.MANUFACTURER)
        append('/')
        append(Build.MODEL)
    }

    /**
     * Keeps a line parseable and strips the two things that must never reach a shared log.
     * This is defence in depth; callers still must not pass content.
     */
    private fun formatValue(value: Any?): String {
        val text = redact(value?.toString() ?: "null")
        return if (text.any { it.isWhitespace() || it == '=' || it == '"' }) {
            buildString {
                append('"')
                text.forEach { ch ->
                    when (ch) {
                        '\\' -> append("\\\\")
                        '"' -> append("\\\"")
                        '\n' -> append("\\n")
                        '\r' -> append("\\r")
                        else -> append(ch)
                    }
                }
                append('"')
            }
        } else {
            text
        }
    }

    private fun redact(value: String): String = value
        .replace(BearerPattern, "Bearer ***")
        .replace(ApiKeyPattern, "sk-***")
        .take(MAX_FIELD_CHARS)

    private val BearerPattern = Regex("(?i)Bearer\\s+\\S+")
    private val ApiKeyPattern = Regex("sk-[A-Za-z0-9_-]{8,}")
}
