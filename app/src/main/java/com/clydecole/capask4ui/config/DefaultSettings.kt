package com.clydecole.capask4ui.config

import com.clydecole.capask4ui.BuildConfig

/**
 * 安裝後、尚未在 App 內改過設定時採用的預設值。
 *
 * 全部由 `local.properties` 在建置時寫入 BuildConfig；無效的設定值已在
 * `app/build.gradle.kts` 警告並回退到安全預設。使用者在 App 內修改後會存在
 * SharedPreferences；按「恢復預設值」會清除那些值並回到這裡的預設。
 */
object DefaultSettings {

    /** 介面縮放百分比（可選 75 / 90 / 100 / 110 / 125）。 */
    val uiScalePercent: Int = BuildConfig.DEFAULT_UI_SCALE_PERCENT

    /** 介面語言（BuildConfig 的 `ZH_TW` / `ZH_CN` / `EN` / `DE`）。 */
    val uiLanguage: UiLanguage =
        UiLanguage.fromTag(BuildConfig.DEFAULT_UI_LANGUAGE) ?: UiLanguage.TraditionalChinese

    /** 按鈕主題色；預設沿用既有深色按鈕。 */
    val themeColor: ThemeColor = ThemeColor.Default

    /** 螢幕刷新率（Hz）；0 代表自動（最高刷新率），大於 0 代表指定 Hz。 */
    val refreshRateHz: Int? = BuildConfig.DEFAULT_REFRESH_RATE_HZ.takeIf { it > 0 }

    /** 選擇條震動：分段選擇器點選、拖曳跨選項與長按模式提示是否震動。 */
    val onSegment: Boolean = BuildConfig.DEFAULT_VIBRATE_ON_SEGMENT

    /** 按鈕震動：Pill 按鈕與開關切換時是否震動。 */
    val onButton: Boolean = BuildConfig.DEFAULT_VIBRATE_ON_BUTTON

    /** 返回震動：浮動返回圓鈕點擊時是否震動。 */
    val onBack: Boolean = BuildConfig.DEFAULT_VIBRATE_ON_BACK

    /** 點擊音量鍵震動：音量鍵觸發成功時是否震動。 */
    val onTrigger: Boolean = BuildConfig.DEFAULT_VIBRATE_ON_TRIGGER

    /** 點擊音量鍵震動時長（毫秒，10–300）。 */
    val triggerMillis: Int = BuildConfig.DEFAULT_TRIGGER_VIBRATION_MS

    /** 收到通知震動：AI 回答通知送達時是否震動。 */
    val onNotification: Boolean = BuildConfig.DEFAULT_VIBRATE_ON_NOTIFICATION

    /** 收到通知震動時長（毫秒，10–300）。 */
    val notificationMillis: Int = BuildConfig.DEFAULT_NOTIFICATION_VIBRATION_MS

    /** 自動背景更新：抓到新版本時在背景下載。 */
    val updateAutoBackground: Boolean = true

    /** 接受一般更新（updateLevel = 0）。 */
    val updateAcceptNormal: Boolean = true

    /** 接受重要更新（updateLevel = 1）。 */
    val updateAcceptImportant: Boolean = true

    /** 短按音量+：預設綁定（可選 OFF / XML / SCREENSHOT / NONE）。 */
    val shortUp: KeyBinding = parseKeyBinding(
        BuildConfig.DEFAULT_KEY_SHORT_UP,
        KeyBinding(enabled = true, action = KeyAction.XML),
    )

    /** 短按音量−：預設綁定（可選 OFF / XML / SCREENSHOT / NONE）。 */
    val shortDown: KeyBinding = parseKeyBinding(
        BuildConfig.DEFAULT_KEY_SHORT_DOWN,
        KeyBinding(enabled = false, action = KeyAction.XML),
    )

    /** 長按音量+：預設綁定（可選 OFF / XML / SCREENSHOT / NONE）。 */
    val longUp: KeyBinding = parseKeyBinding(
        BuildConfig.DEFAULT_KEY_LONG_UP,
        KeyBinding(enabled = true, action = KeyAction.SCREENSHOT),
    )

    /** 長按音量−：預設綁定（可選 OFF / XML / SCREENSHOT / NONE）。 */
    val longDown: KeyBinding = parseKeyBinding(
        BuildConfig.DEFAULT_KEY_LONG_DOWN,
        KeyBinding(enabled = false, action = KeyAction.SCREENSHOT),
    )

    /** 雙擊音量+：預設綁定（可選 OFF / XML / SCREENSHOT / NONE）。 */
    val doubleUp: KeyBinding = parseKeyBinding(
        BuildConfig.DEFAULT_KEY_DOUBLE_UP,
        KeyBinding(enabled = false, action = KeyAction.XML),
    )

    /** 雙擊音量−：預設綁定（可選 OFF / XML / SCREENSHOT / NONE）。 */
    val doubleDown: KeyBinding = parseKeyBinding(
        BuildConfig.DEFAULT_KEY_DOUBLE_DOWN,
        KeyBinding(enabled = false, action = KeyAction.XML),
    )

    /** 雙擊間隔（毫秒，可選 200 / 250 / 300 / 400）。 */
    val doublePressMillis: Int =
        KeyBindings.sanitizeDoublePressMillis(BuildConfig.DEFAULT_KEY_DOUBLE_PRESS_MS)

    /**
     * 把 local.properties 的手勢設定轉成 [KeyBinding]：
     * OFF = 關閉該手勢（沿用 fallback 的動作）、XML = 讀螢幕文字、SCREENSHOT = 截圖、
     * NONE = 攔截按鍵但不做事。
     */
    private fun parseKeyBinding(raw: String, fallback: KeyBinding): KeyBinding =
        when (raw.trim().uppercase()) {
            "OFF" -> KeyBinding(enabled = false, action = fallback.action)
            "XML" -> KeyBinding(enabled = true, action = KeyAction.XML)
            "SCREENSHOT" -> KeyBinding(enabled = true, action = KeyAction.SCREENSHOT)
            "NONE" -> KeyBinding(enabled = true, action = KeyAction.NONE)
            else -> fallback
        }
}
