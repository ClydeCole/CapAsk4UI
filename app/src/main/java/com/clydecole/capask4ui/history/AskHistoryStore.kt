package com.clydecole.capask4ui.history

import android.content.Context
import com.clydecole.capask4ui.config.KeyAction
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Disk-backed user history. Metadata goes to a JSONL file and screenshots to individual JPEGs
 * under `noBackupFilesDir/history`, so the content cannot be swept into a backup even if the
 * manifest's backup flags change later.
 *
 * Retention is deliberately split by mode:
 * - 1000 XML records keep the text that was sent to the model;
 * - 100 screenshot records keep the actual JPEG that was sent.
 *
 * Older records beyond those limits (and their images) are pruned. The diagnostic log is a
 * separate file and never contains any of this content.
 */
object AskHistoryStore {

    private const val DIR = "history"
    private const val RECORDS_FILE = "records.jsonl"
    private const val IMAGES_DIR = "images"
    private const val MAX_XML = 1000
    private const val MAX_SCREENSHOTS = 100

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    private val mutableRecords = MutableStateFlow<List<AskRecord>>(emptyList())
    val records: StateFlow<List<AskRecord>> = mutableRecords.asStateFlow()

    @Volatile
    private var appContext: Context? = null
    @Volatile
    private var loadJob: Job? = null

    /** Starts loading once; safe to call from both the activity and the service. */
    @Synchronized
    fun init(context: Context) {
        appContext = context.applicationContext
        if (loadJob == null) {
            loadJob = scope.launch { loadInternal() }
        }
    }

    suspend fun save(record: AskRecord) {
        loadJob?.join()
        withContext(Dispatchers.IO) {
            synchronized(lock) { saveInternal(record) }
        }
    }

    /** Fire-and-forget save so a stopping service cannot cancel the write. */
    fun saveAsync(record: AskRecord) {
        scope.launch {
            runCatching { save(record) }
        }
    }

    suspend fun deleteAll() {
        loadJob?.join()
        withContext(Dispatchers.IO) {
            synchronized(lock) {
                val context = appContext
                if (context != null) {
                    historyDir(context).deleteRecursively()
                    mutableRecords.value = emptyList()
                }
            }
        }
    }

    /** Bytes used by records + images. */
    suspend fun sizeBytes(): Long = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val context = appContext
            if (context == null) {
                0L
            } else {
                val dir = historyDir(context)
                if (!dir.exists()) {
                    0L
                } else {
                    dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
                }
            }
        }
    }

    private suspend fun loadInternal() {
        val context = appContext ?: return
        withContext(Dispatchers.IO) {
            synchronized(lock) {
                mutableRecords.value = readAll(context)
            }
        }
    }

    private fun saveInternal(record: AskRecord) {
        val context = appContext ?: return
        val dir = historyDir(context).apply { mkdirs() }
        val images = imagesDir(context).apply { mkdirs() }

        val imageFile = record.imageJpeg?.let { jpeg ->
            File(images, "${record.id}.jpg").apply { writeBytes(jpeg) }
        }
        val stored = record.copy(
            imageJpeg = null,
            imagePath = imageFile?.absolutePath ?: record.imagePath,
        )

        val existing = mutableRecords.value
        val replaced = existing.any { it.id == stored.id }
        val all = (existing.filterNot { it.id == stored.id } + stored)
            .sortedByDescending { it.createdAt }
        val xml = all.filter { it.mode == KeyAction.XML }.take(MAX_XML)
        val screenshots = all.filter { it.mode == KeyAction.SCREENSHOT }
            .take(MAX_SCREENSHOTS)
        val kept = (xml + screenshots).sortedByDescending { it.createdAt }
        val pruned = kept.size != all.size

        if (pruned || replaced) {
            recordsFile(context).writeText(
                buildString {
                    kept.forEach { append(encode(it)).append('\n') }
                }
            )
        } else {
            recordsFile(context).appendText(encode(stored) + "\n")
        }

        deleteOrphanImages(context, kept)
        mutableRecords.value = kept
    }

    private fun readAll(context: Context): List<AskRecord> {
        val file = recordsFile(context)
        if (!file.exists()) return emptyList()
        val images = imagesDir(context)
        return file.useLines { lines ->
            lines.mapNotNull { line -> parse(line, images) }.toList()
        }.sortedByDescending { it.createdAt }
    }

    private fun parse(line: String, images: File): AskRecord? = runCatching {
        val obj = JSONObject(line)
        val inputText = obj.textOrNull("inputText")
        val imageName = obj.textOrNull("imageFile")
        val imagePath = imageName
            ?.let { File(images, it) }
            ?.takeIf { it.exists() }
            ?.absolutePath
        AskRecord(
            id = obj.getLong("id"),
            createdAt = obj.getLong("createdAt"),
            mode = KeyAction.entries.firstOrNull { it.name == obj.optString("mode") }
                ?: KeyAction.XML,
            inputText = inputText,
            imageJpeg = null,
            imageWidth = obj.optInt("imageWidth"),
            imageHeight = obj.optInt("imageHeight"),
            imageBytes = obj.optInt("imageBytes"),
            answer = obj.textOrNull("answer"),
            error = obj.textOrNull("error"),
            model = obj.optString("model"),
            host = obj.optString("host"),
            gestureMs = obj.optLong("gestureMs"),
            captureMs = obj.optLong("captureMs"),
            aiMs = obj.optLong("aiMs"),
            totalMs = obj.optLong("totalMs"),
            inputChars = obj.optInt("inputChars", inputText?.length ?: 0),
            answerChars = obj.optInt("answerChars", obj.textOrNull("answer")?.length ?: 0),
            imagePath = imagePath,
        )
    }.getOrNull()

    private fun encode(record: AskRecord): String = JSONObject().apply {
        put("id", record.id)
        put("createdAt", record.createdAt)
        put("mode", record.mode.name)
        put("inputText", record.inputText ?: JSONObject.NULL)
        put("imageFile", record.imagePath?.let { File(it).name } ?: JSONObject.NULL)
        put("imageWidth", record.imageWidth)
        put("imageHeight", record.imageHeight)
        put("imageBytes", record.imageBytes)
        put("answer", record.answer ?: JSONObject.NULL)
        put("error", record.error ?: JSONObject.NULL)
        put("model", record.model)
        put("host", record.host)
        put("gestureMs", record.gestureMs)
        put("captureMs", record.captureMs)
        put("aiMs", record.aiMs)
        put("totalMs", record.totalMs)
        put("inputChars", record.inputChars)
        put("answerChars", record.answerChars)
    }.toString()

    private fun deleteOrphanImages(context: Context, kept: List<AskRecord>) {
        val keepNames = kept.mapNotNull { it.imagePath?.let { path -> File(path).name } }.toSet()
        imagesDir(context).listFiles()?.forEach { file ->
            if (file.name !in keepNames) file.delete()
        }
    }

    private fun historyDir(context: Context): File =
        File(context.applicationContext.noBackupFilesDir, DIR)

    private fun recordsFile(context: Context): File =
        File(historyDir(context), RECORDS_FILE)

    private fun imagesDir(context: Context): File =
        File(historyDir(context), IMAGES_DIR)

    private fun JSONObject.textOrNull(key: String): String? =
        if (isNull(key)) null else optString(key)
}
