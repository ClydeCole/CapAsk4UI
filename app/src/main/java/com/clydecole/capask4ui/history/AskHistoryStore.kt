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
 * 存在磁碟上的使用者歷史。中繼資料寫入 JSONL 檔，截圖則存成個別 JPEG，
 * 放在 `noBackupFilesDir/history` 下，因此即使日後 manifest 的備份旗標改變，
 * 這些內容也不會被納入備份。
 *
 * 保留上限刻意依模式區分：
 * - 1000 筆 XML 紀錄，保留實際送給模型的文字；
 * - 100 筆截圖紀錄，保留實際送出的 JPEG。
 *
 * 超出上限的較舊紀錄（及其圖片）會被清除。診斷日誌是另一個檔案，絕不包含這些內容。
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

    /** 只會開始載入一次；從 Activity 與 Service 呼叫都安全。 */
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

    /** 射後不理的儲存，避免 Service 停止時取消寫入。 */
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

    /** 紀錄與圖片佔用的位元組數。 */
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
