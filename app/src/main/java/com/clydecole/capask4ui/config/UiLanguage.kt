package com.clydecole.capask4ui.config

import java.util.Locale

/** Languages the app UI can be switched between from the settings page. */
enum class UiLanguage(val tag: String, val label: String) {
    TraditionalChinese("zh-TW", "繁體中文"),
    SimplifiedChinese("zh-CN", "简体中文"),
    English("en-US", "English"),
    German("de-DE", "Deutsch");

    val locale: Locale get() = Locale.forLanguageTag(tag)

    companion object {
        /** Accepts stored tags and BuildConfig values (e.g. `zh-TW`, `ZH_TW`, `en`). */
        fun fromTag(raw: String?): UiLanguage? =
            when (raw?.trim()?.lowercase()?.replace('_', '-')) {
                "zh-tw", "zh-hant", "zh-hant-tw" -> TraditionalChinese
                "zh-cn", "zh-hans", "zh-hans-cn" -> SimplifiedChinese
                "en", "en-us", "en-gb" -> English
                "de", "de-de", "de-at", "de-ch" -> German
                else -> null
            }
    }
}
