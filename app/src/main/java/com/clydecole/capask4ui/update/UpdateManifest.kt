package com.clydecole.capask4ui.update

import com.clydecole.capask4ui.BuildConfig
import org.json.JSONObject
import java.util.Locale

/** `update.json` 以數值 `updateLevel` 帶出的更新提示等級。 */
internal enum class UpdateLevel(val value: Int) {
    OPTIONAL(0),
    IMPORTANT(1),
    FORCE(2);

    companion object {
        fun fromValue(value: Int): UpdateLevel? = entries.firstOrNull { it.value == value }
    }
}

/**
 * 伺服器端 `update.json` 的內容。
 *
 * 所有驗證都在 [fromJsonObject] 裡，讓格式錯誤的 manifest 在任何版本比較或下載
 * 開始前就被拒絕。`updateLevel` 與 `minVersionCode` 為必填；沒有舊版回退。
 */
internal data class UpdateManifest(
    val versionCode: Int,
    val minVersionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val sha256: String,
    val sizeBytes: Long,
    val releaseDate: String,
    val changelog: String,
    val declaredUpdateLevel: UpdateLevel,
    val forceUpdateMessage: String,
) {
    /**
     * 針對已安裝 App 的提示等級。已安裝版本低於 [minVersionCode] 時一律強制更新，
     * 即使 manifest 宣告的 `updateLevel` 是 optional／important。
     */
    val updateLevel: UpdateLevel
        get() = if (BuildConfig.VERSION_CODE < minVersionCode) {
            UpdateLevel.FORCE
        } else {
            declaredUpdateLevel
        }

    fun toJsonObject(): JSONObject = JSONObject().apply {
        put("versionCode", versionCode)
        put("minVersionCode", minVersionCode)
        put("versionName", versionName)
        put("updateLevel", declaredUpdateLevel.value)
        put("apkUrl", apkUrl)
        put("sha256", sha256)
        put("sizeBytes", sizeBytes)
        put("releaseDate", releaseDate)
        put("changelog", changelog)
        put("forceUpdateMessage", forceUpdateMessage)
    }

    fun toJson(): String = toJsonObject().toString()

    companion object {
        /** 單一 APK 下載的上限（512 MiB）。 */
        const val MAX_APK_BYTES = 512L * 1024L * 1024L

        fun parse(raw: String): UpdateManifest {
            val json = try {
                JSONObject(raw.trim().removePrefix("\uFEFF"))
            } catch (e: Exception) {
                throw IllegalArgumentException("invalid_json")
            }
            return fromJsonObject(json)
        }

        fun fromJsonObject(obj: JSONObject): UpdateManifest {
            val versionCode = obj.optInt("versionCode", 0)
            require(versionCode > 0) { "versionCode" }

            val minVersionCode = obj.optInt("minVersionCode", -1)
            require(minVersionCode in 1..versionCode) { "minVersionCode" }

            val versionName = obj.optString("versionName", "").trim()
            require(versionName.isNotEmpty()) { "versionName" }

            val apkUrl = obj.optString("apkUrl", "").trim()
            require(apkUrl.startsWith("http://") || apkUrl.startsWith("https://")) { "apkUrl" }

            val sha256 = obj.optString("sha256", "").trim().lowercase(Locale.US)
            require(sha256.length == 64 && sha256.all { it in '0'..'9' || it in 'a'..'f' }) {
                "sha256"
            }

            val sizeBytes = obj.optLong("sizeBytes", 0L)
            require(sizeBytes in 1L..MAX_APK_BYTES) { "sizeBytes" }

            val updateLevel = UpdateLevel.fromValue(obj.optInt("updateLevel", -1))
                ?: throw IllegalArgumentException("updateLevel")

            return UpdateManifest(
                versionCode = versionCode,
                minVersionCode = minVersionCode,
                versionName = versionName,
                apkUrl = apkUrl,
                sha256 = sha256,
                sizeBytes = sizeBytes,
                releaseDate = obj.optString("releaseDate", ""),
                changelog = obj.optString("changelog", ""),
                declaredUpdateLevel = updateLevel,
                forceUpdateMessage = obj.optString("forceUpdateMessage", ""),
            )
        }
    }
}
