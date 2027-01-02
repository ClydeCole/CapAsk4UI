package com.clydecole.capask4ui.update

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.clydecole.capask4ui.BuildConfig
import com.clydecole.capask4ui.logging.Diagnostics
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

internal sealed interface UpdateCheckResult {
    data class UpdateAvailable(val manifest: UpdateManifest) : UpdateCheckResult
    data class UpToDate(val manifest: UpdateManifest) : UpdateCheckResult
    data class Failed(val reason: String) : UpdateCheckResult
    data object NotConfigured : UpdateCheckResult
}

/**
 * 抓取並驗證遠端更新 manifest。網路失敗會回報為
 * [UpdateCheckResult.Failed]，絕不擲回給呼叫端。
 */
internal object UpdateChecker {

    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 10_000
    private const val MAX_MANIFEST_BYTES = 64 * 1024

    /** release 只允許 HTTPS；debug 版本可用 HTTP 做本機測試。 */
    fun isAllowedUrl(raw: String): Boolean {
        val url = raw.trim()
        return url.startsWith("https://") || (BuildConfig.DEBUG && url.startsWith("http://"))
    }

    fun fetch(
        context: Context,
        manifestUrl: String = BuildConfig.UPDATE_MANIFEST_URL,
    ): UpdateCheckResult {
        val url = manifestUrl.trim()
        if (url.isEmpty()) return UpdateCheckResult.NotConfigured
        if (!isAllowedUrl(url)) {
            return updateCheckFailure("insecure_url")
        }
        if (!hasNetwork(context)) {
            return updateCheckFailure("no_network")
        }

        var connection: HttpURLConnection? = null
        val result = try {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Cache-Control", "no-cache")
            }
            connection = conn

            val status = conn.responseCode
            if (status !in 200..299) {
                updateCheckFailure("http_$status")
            } else {
                val body = conn.inputStream.use { input ->
                    val out = ByteArrayOutputStream()
                    val buffer = ByteArray(4096)
                    var total = 0
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        total += read
                        if (total > MAX_MANIFEST_BYTES) throw IOException("manifest_too_large")
                        out.write(buffer, 0, read)
                    }
                    String(out.toByteArray(), Charsets.UTF_8)
                }

                val manifest = UpdateManifest.parse(body)
                if (!isAllowedUrl(manifest.apkUrl)) {
                    updateCheckFailure("insecure_apk_url")
                } else {
                    // 快取每個有效且成功的 manifest，讓之後離線啟動時
                    // 仍能比較最後已知的遠端版本與已安裝版本。
                    UpdateStore.saveLastManifest(context.applicationContext, manifest)
                    if (manifest.versionCode > BuildConfig.VERSION_CODE) {
                        Diagnostics.event(
                            "update_check",
                            "result" to "available",
                            "current" to BuildConfig.VERSION_CODE,
                            "remote" to manifest.versionCode,
                            "level" to manifest.updateLevel.value,
                        )
                        UpdateCheckResult.UpdateAvailable(manifest)
                    } else {
                        if (UpdateStore.loggedLatestVersion(context) != BuildConfig.VERSION_CODE) {
                            Diagnostics.event(
                                "update_check",
                                "result" to "up_to_date",
                                "current" to BuildConfig.VERSION_CODE,
                            )
                            UpdateStore.saveLoggedLatestVersion(context, BuildConfig.VERSION_CODE)
                        }
                        UpdateCheckResult.UpToDate(manifest)
                    }
                }
            }
        } catch (e: IOException) {
            updateCheckFailure(if (e.message == "manifest_too_large") "too_large" else "io")
        } catch (_: IllegalArgumentException) {
            updateCheckFailure("invalid_manifest")
        } catch (_: Exception) {
            updateCheckFailure("unexpected")
        } finally {
            connection?.disconnect()
        }
        return result
    }

    private fun hasNetwork(context: Context): Boolean {
        val manager = context.applicationContext
            .getSystemService(ConnectivityManager::class.java) ?: return false
        val network = manager.activeNetwork ?: return false
        val capabilities = manager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun updateCheckFailure(reason: String): UpdateCheckResult.Failed {
        Diagnostics.warn("update_check_failed", "reason" to reason)
        return UpdateCheckResult.Failed(reason)
    }
}
