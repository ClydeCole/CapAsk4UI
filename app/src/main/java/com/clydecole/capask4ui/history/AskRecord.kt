package com.clydecole.capask4ui.history

import com.clydecole.capask4ui.config.KeyAction

/**
 * 一次完成的 AI 問答，留在記憶體中供面向使用者的日誌記錄區塊使用。
 *
 * 這刻意**不是**診斷日誌：它可能保存螢幕文字與實際送給模型的 JPEG，
 * 因為使用者要求檢視 AI 看到了什麼。診斷日誌則維持只有中繼資料。
 *
 * 第 1 版只在記憶體保留最新一筆。持久化（以及歷史）是之後的事，
 * 屆時 JPEG 會存到 `noBackupFilesDir`，這個物件也會加上指向它的 id。
 */
data class AskRecord(
    val id: Long,
    /** 顯示用的牆上時鐘時間，例如 `18:20:35`。 */
    val createdAt: Long,
    val mode: KeyAction,
    /** XML 路徑：實際放進使用者訊息的文字。 */
    val inputText: String?,
    /** 截圖路徑：實際被 base64 編碼放進 `image_url` 的 JPEG。 */
    val imageJpeg: ByteArray?,
    val imageWidth: Int,
    val imageHeight: Int,
    val imageBytes: Int,
    val answer: String?,
    val error: String?,
    val model: String,
    val host: String,
    /** 按下按鍵 → 動作被接受。包含 500ms 長按／雙擊等待視窗。 */
    val gestureMs: Long,
    /** 讀取螢幕文字，或截圖並編碼。 */
    val captureMs: Long,
    /** 向 AI 端點發出 HTTP 請求。 */
    val aiMs: Long,
    /** 按下按鍵 → 收到答案／錯誤。 */
    val totalMs: Long,
    val inputChars: Int,
    val answerChars: Int,
    /** 已持久化的 JPEG 路徑。記憶體中的最新紀錄或截圖失敗時為 null。 */
    val imagePath: String? = null,
) {
    val isSuccess: Boolean get() = error == null && answer != null
}
