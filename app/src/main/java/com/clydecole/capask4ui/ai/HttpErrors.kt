package com.clydecole.capask4ui.ai

import com.clydecole.capask4ui.R
import com.clydecole.capask4ui.config.AppResources
import org.json.JSONObject

/**
 * Turns an HTTP failure into something the user can act on.
 *
 * The raw status alone ("AI API 402") means nothing in a notification, and 402 in particular
 * is an account problem (no balance), **not** a code or key problem — say so instead of
 * leaving the user guessing whether the API key they just typed is wrong.
 *
 * Shared by [AiClient] (chat) and [ModelCatalog] (model list) so both speak the same language.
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
