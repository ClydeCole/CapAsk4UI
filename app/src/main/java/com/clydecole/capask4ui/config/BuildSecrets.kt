package com.clydecole.capask4ui.config

import com.clydecole.capask4ui.BuildConfig
import java.util.Base64

/**
 * 由 `app/build.gradle.kts` 內嵌到 APK 的 API key。
 *
 * `BuildConfig.AI_KEY_ENCODED` 存的是 `Base64(key XOR AI_KEY_PAD)`，而不是 key 本身，
 * 所以 `strings classes*.dex` 或一鍵 jadx 轉換都不會再直接看到 `sk-...`。
 *
 * 這只是混淆，不是保護：填充字串就在這個檔案裡、也跟著 APK 出貨，任何人讀過這段解碼流程
 * 都能在幾分鐘內還原 key。它只是提高隨手做靜態檢查的成本。[PAD] 必須與
 * `app/build.gradle.kts` 的 `AI_KEY_PAD` 逐位元組相同；不一致會默默產生亂碼 key 與 HTTP 401。
 */
internal object BuildSecrets {

    /** 必須與 app/build.gradle.kts 的 `AI_KEY_PAD` 保持同步。 */
    private const val PAD = "capask4ui-v1-obfuscation-pad"

    /** 此版本未內嵌 key 時為空（一般 release 版本）。 */
    val apiKey: String by lazy { decode(BuildConfig.AI_KEY_ENCODED) }

    private fun decode(encoded: String): String {
        if (encoded.isEmpty()) return ""
        val bytes = Base64.getDecoder().decode(encoded)
        val pad = PAD.toByteArray(Charsets.UTF_8)
        return String(
            ByteArray(bytes.size) { i ->
                (bytes[i].toInt() xor pad[i % pad.size].toInt()).toByte()
            },
            Charsets.UTF_8,
        )
    }
}
