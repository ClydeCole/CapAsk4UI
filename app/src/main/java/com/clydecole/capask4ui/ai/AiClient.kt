package com.clydecole.capask4ui.ai

import android.util.Base64
import com.clydecole.capask4ui.R
import com.clydecole.capask4ui.config.AppConfig
import com.clydecole.capask4ui.config.AppResources
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class AiClient {

    /** XML 文字路徑：輸入擷取到的螢幕文字，輸出一行答案。 */
    suspend fun ask(screenText: String): String = post { messages ->
        messages.put(JSONObject().put("role", "system").put("content", AppConfig.systemPrompt))
        messages.put(JSONObject().put("role", "user").put("content", screenText))
    }

    /**
     * 截圖路徑：JPEG 以 base64 data URI 內嵌，做法與 Termux 版 CapAsk 的 `ai.py` 相同。
     * 端點／模型必須支援 `image_url` 內容，否則伺服器會回 400
     * （[describeHttpFailure] 會把它回報成請求格式問題）。
     *
     * 呼叫端會保留原始 JPEG 給 UI／歷史紀錄；base64 只在建構這個請求時存在。
     */
    suspend fun askImage(jpeg: ByteArray): String = post { messages ->
        val base64 = Base64.encodeToString(jpeg, Base64.NO_WRAP)
        messages.put(
            JSONObject().put("role", "system").put("content", AppConfig.imageSystemPrompt)
        )
        messages.put(
            JSONObject().put("role", "user").put(
                "content",
                JSONArray().put(
                    JSONObject()
                        .put("type", "image_url")
                        .put(
                            "image_url",
                            JSONObject().put("url", "data:image/jpeg;base64,$base64")
                        )
                )
            )
        )
    }

    /**
     * 兩條路徑共用同一個 POST。差別只在 messages，因此文字與圖片請求的 HTTP、驗證、逾時與
     * 錯誤處理不會各自走樣。
     */
    private suspend fun post(buildMessages: (JSONArray) -> Unit): String =
        withContext(Dispatchers.IO) {
            val apiKey = AppConfig.apiKey
            require(apiKey.isNotBlank()) {
                if (AppConfig.aiLocked) {
                    // 受管版本沒有欄位可以修正這件事，只能由 APK 建置者處理。
                    AppResources.string(R.string.ai_error_locked)
                } else {
                    AppResources.string(R.string.ai_error_no_key)
                }
            }

            val endpoint = URL("${AppConfig.baseUrl}/chat/completions")
            val connection = (endpoint.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15_000
                readTimeout = 60_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("Authorization", "Bearer $apiKey")
            }

            val payload = JSONObject().apply {
                put("model", AppConfig.model)
                put("max_tokens", 6000)
                put("messages", JSONArray().also(buildMessages))
            }.toString()

            try {
                connection.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }

                val status = connection.responseCode
                val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()

                if (status !in 200..299) {
                    error(describeHttpFailure(status, body))
                }

                JSONObject(body)
                    .getJSONArray("choices")
                    .getJSONObject(0)
                    .getJSONObject("message")
                    .getString("content")
                    .trim()
            } finally {
                connection.disconnect()
            }
        }
}
