package com.clydecole.capask4ui.ai

import com.clydecole.capask4ui.R
import com.clydecole.capask4ui.config.AppResources
import org.json.JSONObject

/**
 * 把 HTTP 失敗轉成使用者能據以行動的訊息。
 *
 * 單看原始狀態碼（"AI API 402"）在通知裡毫無意義，尤其 402 是帳戶問題（餘額不足），
 * **不是**程式碼或 API key 的問題 — 要直接說清楚，別讓使用者猜是不是剛輸入的 key 錯了。
 *
 * 由 [AiClient]（對話）與 [ModelCatalog]（模型清單）共用，讓兩邊說法一致。
 */
internal fun describeHttpFailure(status: Int, body: String): String {
    val detail = runCatching {
        JSONObject(body).getJSONObject("error").optString("message")
    }.getOrNull()?.take(200)?.takeIf { it.isNotBlank() }

    val hintRes = when (status) {
        400 -> R.string.http_error_400
        401 -> R.string.http_error_401
        402 -> R.string.http_error_402
        403 -> R.string.http_error_403
        404 -> R.string.http_error_404
        408 -> R.string.http_error_408
        429 -> R.string.http_error_429
        in 500..599 -> R.string.http_error_5xx
        else -> R.string.http_error_unknown
    }
    val hint = AppResources.string(hintRes)

    return buildString {
        append(AppResources.string(R.string.http_error_with_status, hint, status))
        if (detail != null) {
            append('\n')
            append(detail)
        }
    }
}
