package com.clydecole.capask4ui.config

import kotlin.math.abs

/**
 * 已綁定的音量鍵手勢要執行什麼動作。
 *
 * [NONE] 仍然會**吃掉**按鍵（系統音量不會改變）但不執行任何事，用來刻意停用某個按鍵，
 * 又不讓它落到系統處理。
 */
enum class KeyAction {
    XML,
    SCREENSHOT,
    NONE;

    companion object {
        /** 讀取儲存的 ordinal；若偏好設定是較新版本寫入的則回退預設值。 */
        fun fromOrdinal(value: Int, fallback: KeyAction): KeyAction =
            KeyAction.entries.getOrElse(value) { fallback }
    }
}

/** 一個手勢，例如長按音量−，以及它綁定的動作。 */
data class KeyBinding(
    val enabled: Boolean = false,
    val action: KeyAction = KeyAction.XML,
)

/**
 * 無障礙服務攔截的六個音量鍵手勢。
 *
 * 預設值來自 [DefaultSettings]（也就是建置時的 `local.properties`）；沒有任何覆寫時，
 * 會重現綁定功能之前的行為（短按音量+ = XML 文字識別，長按音量+ = 截圖，
 * 音量− 不攔截，雙擊關閉）。
 *
 * 雙擊是唯一會增加延遲的手勢：啟用後，單次按下必須等 [doublePressMillis]，
 * 才能確定沒有第二次點擊。這是雙擊偵測的本質，所以設定頁會說明而不是藏起來。
 */
data class KeyBindings(
    val shortUp: KeyBinding = DefaultSettings.shortUp,
    val shortDown: KeyBinding = DefaultSettings.shortDown,
    val longUp: KeyBinding = DefaultSettings.longUp,
    val longDown: KeyBinding = DefaultSettings.longDown,
    val doubleUp: KeyBinding = DefaultSettings.doubleUp,
    val doubleDown: KeyBinding = DefaultSettings.doubleDown,
    val doublePressMillis: Int = DefaultSettings.doublePressMillis,
) {
    fun short(volumeUp: Boolean): KeyBinding = if (volumeUp) shortUp else shortDown

    fun long(volumeUp: Boolean): KeyBinding = if (volumeUp) longUp else longDown

    fun double(volumeUp: Boolean): KeyBinding = if (volumeUp) doubleUp else doubleDown

    /** 這顆按鍵至少有一個手勢已綁定時為 true，也就是必須吃掉該按鍵。 */
    fun intercepts(volumeUp: Boolean): Boolean =
        short(volumeUp).enabled || long(volumeUp).enabled || double(volumeUp).enabled

    companion object {
        /** 按住這麼久就觸發長按綁定 — 手指還按著時就觸發。 */
        const val LONG_PRESS_MILLIS = 500

        const val DEFAULT_DOUBLE_PRESS_MILLIS = 300

        /** 雙擊間隔選擇器提供的值；儲存的值會吸附到最接近的一個。 */
        val DOUBLE_PRESS_OPTIONS = listOf(200, 250, 300, 400)

        fun sanitizeDoublePressMillis(value: Int): Int =
            DOUBLE_PRESS_OPTIONS.minByOrNull { abs(it - value) } ?: DEFAULT_DOUBLE_PRESS_MILLIS
    }
}
