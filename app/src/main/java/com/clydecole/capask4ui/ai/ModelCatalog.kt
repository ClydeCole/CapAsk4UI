package com.clydecole.capask4ui.ai

import com.clydecole.capask4ui.R
import com.clydecole.capask4ui.config.AppResources
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * 從 OpenAI 相容的 `GET {baseUrl}/models` 端點讀取模型清單，讓使用者可以直接挑選模型，
 * 不必憑記憶輸入。手動輸入仍然可用 — 這只是輔助，不是強制白名單。
 */
object ModelCatalog {

    /** 可選的模型 id，依字母排序。失敗時擲出含可讀訊息的例外。 */
    suspend fun fetch(baseUrl: String, apiKey: String): List<String> = withContext(Dispatchers.IO) {
        val base = baseUrl.trim().trimEnd('/')
        require(base.isNotEmpty()) { AppResources.string(R.string.model_error_empty_url) }
        require(base.startsWith("http")) { AppResources.string(R.string.model_error_invalid_url) }
        require(apiKey.isNotBlank()) { AppResources.string(R.string.model_error_empty_key) }

        val connection = (URL("$base/models").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("Authorization", "Bearer ${apiKey.trim()}")
            setRequestProperty("Accept", "application/json")
        }

        try {
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()

            if (status !in 200..299) error(describeHttpFailure(status, body))

            ids(body).ifEmpty { error(AppResources.string(R.string.model_error_empty_list)) }
        } finally {
            connection.disconnect()
        }
    }

    /**
     * 標準格式是 `{"data":[{"id":"deepseek-chat"}, …]}`，但有些閘道會直接回傳陣列，或以
     * `models` 取代 `data`，所以三種都接受。
     */
    private fun ids(body: String): List<String> {
        val text = body.trim().trimStart('\uFEFF').trim()
        val array = when {
            text.startsWith("[") -> JSONArray(text)
            else -> {
                val json = JSONObject(text)
                json.optJSONArray("data") ?: json.optJSONArray("models") ?: JSONArray()
            }
        }

        return buildList {
            for (index in 0 until array.length()) {
                val item = array.opt(index)
                val id = when (item) {
                    is JSONObject -> item.optString("id")
                    is String -> item
                    else -> ""
                }
                if (id.isNotBlank()) add(id)
            }
        }.distinct().sorted()
    }
}
