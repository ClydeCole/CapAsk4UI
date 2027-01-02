package com.clydecole.capask4ui.config

import com.clydecole.capask4ui.BuildConfig

object AppConfig {
    /** 使用者在設定頁修改後會存在裝置上。 */
    val apiKey: String get() = SettingsStore.apiKey
    val baseUrl: String get() = SettingsStore.baseUrl.trimEnd('/')
    val model: String get() = SettingsStore.model

    /**
     * 受管版本（`AI_CONFIG_LOCKED=true`）為 true：AI 端點、模型與 key 由 APK 固定，
     * 設定頁會隱藏這些欄位，使用者無法修改。
     */
    val aiLocked: Boolean get() = BuildConfig.AI_CONFIG_LOCKED

    /** XML 文字路徑（短按）的 system prompt。 */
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
     * 截圖路徑（長按）的 system prompt。
     *
     * 逐字複製自 Termux 版 CapAsk 的 `config.yaml` → `ai.image_system_prompt`，
     * 讓兩個前端要求相同的答案格式。要改就改這裡，不要改在服務裡。
     */
    val imageSystemPrompt: String = """
        你是一名答題助手, 請分析其中出現的問題並直接給出正確的答案.
        請先仔細的分析圖片出現的問題, 給出的答案要精簡, 答案大致在一行/20字以內.
        你需要根據題目類型給出相對應的答案.
        回復方式為: [答案]: 選擇這個答案的簡要原因.
        示例: [A]: 因為xxxx, 所以選擇A. [ACD]: 因為xxxx, xxxx. [對]xxxx
    """.trimIndent()
}
