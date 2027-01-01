package com.clydecole.capask4ui.config

/**
 * Button accent color picked on the 設定 → 外觀 → 主題色 card.
 *
 * New colors can be added here; [com.clydecole.capask4ui.ui.CapAskTheme] maps each entry to
 * `primary` / `onPrimary` only, leaving the rest of the light/dark palette untouched.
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
