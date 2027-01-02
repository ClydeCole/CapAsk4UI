package com.clydecole.capask4ui.config

/**
 * 在「設定 → 外觀 → 主題色」卡片選擇的按鈕強調色。
 *
 * 新顏色可以加在這裡；[com.clydecole.capask4ui.ui.CapAskTheme] 只把每個項目對應到
 * `primary` / `onPrimary`，淺色／深色其餘配色維持不變。
 */
enum class ThemeColor {
    Default,
    Blue;

    companion object {
        fun fromName(raw: String?): ThemeColor? {
            val value = raw?.trim() ?: return null
            return entries.firstOrNull { it.name.equals(value, ignoreCase = true) }
        }
    }
}
