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
 * Reads the model list from an OpenAI-compatible `GET {baseUrl}/models` endpoint so the user
 * can pick a model instead of typing one from memory. Typing still works — this is a helper,
 * not a hard whitelist.
 */
object ModelCatalog {

    /** Model ids on offer, alphabetically. Throws with a user-readable message on failure. */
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
     * The standard shape is `{"data":[{"id":"deepseek-chat"}, …]}`, but some gateways answer
     * with a bare array or with `models` instead of `data`, so accept all three.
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
