package com.clydecole.capask4ui.update

import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Resume-capable foreground APK download.
 *
 * The system DownloadManager has no public pause/resume API, so foreground downloads
 * (立即更新) stream over HttpURLConnection into a `.part` file and reconnect with an HTTP
 * Range header after pause. Background downloads (後臺更新) still use DownloadManager.
 */
internal class ForegroundDownloadControl(
    val manifest: UpdateManifest,
    val partialFile: File,
) {
    @Volatile
    var paused: Boolean = false
        private set

    @Volatile
    var cancelled: Boolean = false
        private set

    @Volatile
    var connection: HttpURLConnection? = null

    suspend fun awaitResume() {
        while (paused && !cancelled) wakeups.receive()
    }

    fun pause() {
        paused = true
        connection?.let { runCatching { it.disconnect() } }
        wakeups.trySend(Unit)
    }

    fun resume() {
        paused = false
        wakeups.trySend(Unit)
    }

    fun cancel() {
        cancelled = true
        connection?.let { runCatching { it.disconnect() } }
        wakeups.trySend(Unit)
    }

    private val wakeups = kotlinx.coroutines.channels.Channel<Unit>(
        kotlinx.coroutines.channels.Channel.CONFLATED
    )
}

internal sealed interface TransferResult {
    data object Complete : TransferResult
    data object Paused : TransferResult
    data object Cancelled : TransferResult
    data class Failed(val reason: String) : TransferResult
}

internal object ForegroundDownloader {

    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 15_000
    private const val BUFFER_BYTES = 64 * 1024
    private const val REPORT_INTERVAL_MS = 150L

    /**
     * Streams one HTTP attempt into [partialFile]. Returns without deleting the `.part`
     * file when paused so the next attempt can resume with `Range`. Blocking I/O; call on
     * [kotlinx.coroutines.Dispatchers.IO].
     */
    fun transferOnce(
        manifest: UpdateManifest,
        control: ForegroundDownloadControl,
        onProgress: (Long) -> Unit,
    ): TransferResult {
        if (control.cancelled) return TransferResult.Cancelled
        if (control.paused) return TransferResult.Paused

        val partial = control.partialFile
        val existing = partial.length().coerceAtLeast(0L)
        if (existing > manifest.sizeBytes) {
            partial.delete()
            return TransferResult.Failed("partial_too_large")
        }
        if (existing == manifest.sizeBytes) return TransferResult.Complete

        val conn = (URL(manifest.apkUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty("Accept", "*/*")
            setRequestProperty("Accept-Encoding", "identity")
            if (existing > 0L) setRequestProperty("Range", "bytes=$existing-")
        }
        control.connection = conn
        return try {
            if (control.cancelled) return TransferResult.Cancelled
            if (control.paused) return TransferResult.Paused

            val status = conn.responseCode
            if (control.cancelled) return TransferResult.Cancelled
            if (control.paused) return TransferResult.Paused

            val append: Boolean
            when (status) {
                HttpURLConnection.HTTP_OK -> append = false
                HttpURLConnection.HTTP_PARTIAL -> {
                    if (existing <= 0L) return TransferResult.Failed("unexpected_partial")
                    val start = parseContentRangeStart(conn.getHeaderField("Content-Range"))
                    if (start != existing) return TransferResult.Failed("range_mismatch")
                    append = true
                }
                416 -> {
                    partial.delete()
                    return TransferResult.Failed("http_416")
                }
                else -> return TransferResult.Failed("http_$status")
            }

            conn.inputStream.use { input ->
                java.io.FileOutputStream(partial, append).use { output ->
                    val buffer = ByteArray(BUFFER_BYTES)
                    var written = if (append) existing else 0L
                    var lastReportedBytes = written
                    var lastReportedAt = android.os.SystemClock.elapsedRealtime()
                    while (true) {
                        if (control.cancelled) return TransferResult.Cancelled
                        if (control.paused) return TransferResult.Paused
                        val read = input.read(buffer)
                        if (read < 0) break
                        if (control.cancelled) return TransferResult.Cancelled
                        if (control.paused) return TransferResult.Paused
                        output.write(buffer, 0, read)
                        written += read
                        if (written > manifest.sizeBytes) {
                            return TransferResult.Failed("too_large")
                        }
                        val now = android.os.SystemClock.elapsedRealtime()
                        if (now - lastReportedAt >= REPORT_INTERVAL_MS ||
                            written - lastReportedBytes >= BUFFER_BYTES * 4
                        ) {
                            output.flush()
                            onProgress(written)
                            lastReportedBytes = written
                            lastReportedAt = now
                        }
                    }
                    output.flush()
                    onProgress(written)
                }
            }

            when {
                control.cancelled -> TransferResult.Cancelled
                control.paused -> TransferResult.Paused
                partial.length() == manifest.sizeBytes -> TransferResult.Complete
                else -> TransferResult.Failed("size")
            }
        } catch (_: Exception) {
            when {
                control.cancelled -> TransferResult.Cancelled
                control.paused -> TransferResult.Paused
                else -> TransferResult.Failed("io")
            }
        } finally {
            if (control.connection === conn) control.connection = null
            runCatching { conn.disconnect() }
        }
    }

    private fun parseContentRangeStart(header: String?): Long? {
        val raw = header?.trim().orEmpty()
        if (!raw.startsWith("bytes ")) return null
        val range = raw.removePrefix("bytes ").substringBefore('/')
        val start = range.substringBefore('-').trim().toLongOrNull() ?: return null
        return start
    }
}
