package com.clydecole.capask4ui.config

import com.clydecole.capask4ui.BuildConfig

object AppConfig {
    /** Saved on the device when the user edits them in the settings screen. */
    val apiKey: String get() = SettingsStore.apiKey
    val baseUrl: String get() = SettingsStore.baseUrl.trimEnd('/')
    val model: String get() = SettingsStore.model

    /**
     * True in a managed build (`AI_CONFIG_LOCKED=true`): the AI endpoint, model and key are
     * fixed by the APK, the settings screen hides them, and the user cannot change them.
     */
    val aiLocked: Boolean get() = BuildConfig.AI_CONFIG_LOCKED

    /** System prompt for the XML text path (短按). */
    val systemPrompt: String = """
        你是一名答題助手.
        [輸入結構]
        輸入是一段螢幕元素文字, 每個元素用()包裹, 多個元素連續排列.
        例: (音量), (時間), (通知), (分享), (頂部狀態欄), (標題), (題目內容...), (新通知)

        [元素分類規則]
        1. UI控件類: 直接忽略
        2. 元資料類: 直接忽略
        3. 題目: 重點提取
        4. 選項: 重點提取

        [題目識別特徵]
        - 含問號, 疑問詞: 哪項/下列/不屬於/是/為/多少/為什麼
        - 含選項標記: A. B. C. D. E. 或 1. 2. 3. 4. 等
        - 含題型詞: 選擇題/判斷/填空/單選/多選
        - 通常是所有區塊中文字最長, 跨行的那一塊

        [輸出要求]
        答案精簡, 僅輸出一行, 約20字以內.
        單選給選項字母; 多選給全部正確字母; 填空給答案; 判斷給"對/錯".
        格式: [答案]: 簡要原因
        示例: [A]: 因為xxxx. [ACD]: 因為xxxx. [對]xxxx
    """.trimIndent()

    /**
     * System prompt for the screenshot path (長按).
     *
     * Copied verbatim from the Termux CapAsk `config.yaml` → `ai.image_system_prompt`, so both
     * front ends ask for the same answer format. Change it here, not in the service.
     */
    val imageSystemPrompt: String = """
        你是一名答題助手, 請分析其中出現的問題並直接給出正確的答案.
        請先仔細的分析圖片出現的問題, 給出的答案要精簡, 答案大致在一行/20字以內.
        你需要根據題目類型給出相對應的答案.
        回復方式為: [答案]: 選擇這個答案的簡要原因.
        示例: [A]: 因為xxxx, 所以選擇A. [ACD]: 因為xxxx, xxxx. [對]xxxx
    """.trimIndent()
}
