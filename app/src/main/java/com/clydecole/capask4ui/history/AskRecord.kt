package com.clydecole.capask4ui.history

import com.clydecole.capask4ui.config.KeyAction

/**
 * One completed AI round, kept in memory for the user-facing 日誌記錄 section.
 *
 * This is deliberately **not** the diagnostic log: it may hold the screen text and the exact
 * JPEG that was sent to the model, because the user asked to review what the AI saw. The
 * diagnostic log stays metadata-only.
 *
 * Version 1 keeps only the latest record in memory. Persistence (and therefore history) comes
 * later, at which point the JPEG goes to `noBackupFilesDir` and this object gains an id that
 * points at it.
 */
data class AskRecord(
    val id: Long,
    /** Wall-clock time for display, e.g. `18:20:35`. */
    val createdAt: Long,
    val mode: KeyAction,
    /** XML path: the exact text that was put in the user message. */
    val inputText: String?,
    /** Screenshot path: the exact JPEG that was base64-encoded for `image_url`. */
    val imageJpeg: ByteArray?,
    val imageWidth: Int,
    val imageHeight: Int,
    val imageBytes: Int,
    val answer: String?,
    val error: String?,
    val model: String,
    val host: String,
    /** Key-down → action accepted. Includes the 500ms hold / double-press window. */
    val gestureMs: Long,
    /** Read screen text or take + encode the screenshot. */
    val captureMs: Long,
    /** HTTP request to the AI endpoint. */
    val aiMs: Long,
    /** Key-down → answer/error received. */
    val totalMs: Long,
    val inputChars: Int,
    val answerChars: Int,
    /** Persisted JPEG path. Null for the in-memory latest record or a failed capture. */
    val imagePath: String? = null,
) {
    val isSuccess: Boolean get() = error == null && answer != null
}
