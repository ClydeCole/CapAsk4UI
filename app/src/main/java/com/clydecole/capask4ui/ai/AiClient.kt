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

    /** XML text path: the extracted screen text in, one-line answer out. */
    suspend fun ask(screenText: String): String = post { messages ->
        messages.put(JSONObject().put("role", "system").put("content", AppConfig.systemPrompt))
        messages.put(JSONObject().put("role", "user").put("content", screenText))
    }

    /**
     * Screenshot path: the JPEG is inlined as a base64 data URI, exactly like the Termux
     * CapAsk `ai.py` does. The endpoint/model must accept `image_url` content, otherwise the
     * server answers 400 (which [describeHttpFailure] reports as a request-format problem).
     *
     * The caller keeps the raw JPEG for the UI/history; base64 exists only while this request
     * is being built.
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
     * One POST for both paths. Only the messages differ, so HTTP, auth, timeouts and error
     * handling cannot drift between the text and the image request.
     */
    private suspend fun post(buildMessages: (JSONArray) -> Unit): String =
        withContext(Dispatchers.IO) {
            val apiKey = AppConfig.apiKey
            require(apiKey.isNotBlank()) {
                if (AppConfig.aiLocked) {
                    // A managed build has no field to fix this in; only the APK builder can.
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
