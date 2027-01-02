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
 * 無障礙流程的結構化診斷日誌。
 *
 * 兩個輸出、一種行格式：
 * - logcat，讓 `adb logcat -s CapAskService` 看到同樣的事件流；
 * - `filesDir/logs/capask.log`，讓使用者事後分享發生了什麼。
 *
 * **絕不要把內容傳進來。** 欄位只放按鍵名稱、動作名稱、耗時、長度與錯誤碼。螢幕文字、
 * 答案與 API key 都必須排除：這個檔案是要匯出給別人看的。[redact] 是最後一道防線，
 * 不是可以記錄機密的許可。
 *
 * 檔案達到 [MAX_BYTES] 時會輪替成 `capask.previous.log`，裝置上的佔用維持在約 1 MB。
 * 寫入由同一個背景執行緒序列化；記錄失敗絕不能讓無障礙請求失敗。
 */
object Diagnostics {

    /** 沿用服務原本使用的 tag，讓既有的 logcat 篩選條件繼續有效。 */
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

    /** 可安全重複呼叫；畫面與無障礙服務都會呼叫。 */
    fun init(context: Context) {
        appContext = context.applicationContext
    }

    /** 每次按鍵一個 id，讓 key_down → capture → AI → notify 能串成同一個故事。 */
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

    /** 目前的檔案。可能還不存在；呼叫端會檢查 [File.exists]。 */
    fun logFile(context: Context): File = File(logDir(context), LOG_NAME)

    /** 同時刪除目前與前一個檔案。同步執行，讓 UI 可以立刻重新整理。 */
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
     * 讓每行保持可解析，並移除兩件絕不能進入分享日誌的東西。
     * 這是縱深防禦；呼叫端仍然不得傳入內容。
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
