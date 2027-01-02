import java.util.Base64
import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}

fun localString(key: String, fallback: String): String =
    (localProperties.getProperty(key) ?: fallback)
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")

fun localValue(key: String): String? =
    localProperties.getProperty(key)?.takeIf { it.isNotBlank() }

fun localBoolean(key: String, fallback: Boolean = false): Boolean {
    val raw = localProperties.getProperty(key)?.trim()?.lowercase()
    return when (raw) {
        null, "" -> fallback
        "true" -> true
        "false" -> false
        else -> {
            logger.warn("local.properties: $key=$raw 不是 true/false，改用預設值 $fallback")
            fallback
        }
    }
}

fun localInt(key: String, fallback: Int, validRange: IntRange? = null): Int {
    val raw = localProperties.getProperty(key)?.trim()
    if (raw.isNullOrEmpty()) return fallback
    val value = raw.toIntOrNull()
    if (value == null || (validRange != null && value !in validRange)) {
        logger.warn("local.properties: $key=$raw 無效，改用預設值 $fallback")
        return fallback
    }
    return value
}

fun localChoiceInt(key: String, fallback: Int, allowed: List<Int>): Int {
    val raw = localProperties.getProperty(key)?.trim()
    if (raw.isNullOrEmpty()) return fallback
    val value = raw.toIntOrNull()
    if (value == null || value !in allowed) {
        logger.warn(
            "local.properties: $key=$raw 不在可選值 $allowed 內，改用預設值 $fallback"
        )
        return fallback
    }
    return value
}

fun localChoice(key: String, fallback: String, allowed: Set<String>): String {
    val raw = localProperties.getProperty(key)?.trim()?.uppercase()
    if (raw.isNullOrEmpty()) return fallback
    if (raw !in allowed) {
        logger.warn(
            "local.properties: $key=$raw 不在可選值 $allowed 內，改用預設值 $fallback"
        )
        return fallback
    }
    return raw
}

/**
 * 受管 AI 版本：設定頁隱藏 AI 卡片，[SettingsStore] 忽略所有已儲存的值，
 * 所以只有 APK 內的端點／模型／key 可以使用。
 * 受管版本必須自帶 key（空的 key 的 release 版本無法使用），
 * 這也代表 key 可以從 APK 取出 — 見 AGENTS.md。
 */
val aiConfigLocked = localBoolean("AI_CONFIG_LOCKED")

if (aiConfigLocked && localValue("AI_API_KEY") == null) {
    logger.warn(
        "AI_CONFIG_LOCKED=true but AI_API_KEY is empty in local.properties — " +
            "the locked build has no key to fall back on and every request will fail."
    )
}

/**
 * API key 絕不以文字形式進入 dex：它會與 [AI_KEY_PAD] 做 XOR 再 Base64 編碼成
 * `BuildConfig.AI_KEY_ENCODED`，並由 `config/BuildSecrets.kt` 在執行期解碼。
 *
 * 這是混淆，不是保護 — 填充字串跟著 APK 出貨，任何人讀過解碼路徑都能還原 key。
 * 它只能擋下 `strings classes*.dex` 與一鍵 jadx 搜尋 "sk-"。
 */
val AI_KEY_PAD = "capask4ui-v1-obfuscation-pad"

fun encodeApiKey(raw: String): String {
    if (raw.isEmpty()) return ""
    val pad = AI_KEY_PAD.toByteArray(Charsets.UTF_8)
    val bytes = raw.toByteArray(Charsets.UTF_8)
    val xored = ByteArray(bytes.size) { i ->
        (bytes[i].toInt() xor pad[i % pad.size].toInt()).toByte()
    }
    return Base64.getEncoder().encodeToString(xored)
}

// Release 簽章。keystore 與密碼不在版本控制內
// （keystore/ 已列入 gitignore，RELEASE_* 放在 local.properties）。
// 缺少它們時 — 全新 clone、沒有 secrets 的 CI — release 版本會保持未簽章，
// 而不是讓整個設定壞掉。
val releaseStoreFile: File? = localValue("RELEASE_STORE_FILE")
    ?.let { rootProject.file(it) }
    ?.takeIf { it.isFile }

val hasReleaseSigning: Boolean =
    releaseStoreFile != null &&
        localValue("RELEASE_STORE_PASSWORD") != null &&
        localValue("RELEASE_KEY_ALIAS") != null

// 安裝後的預設設定（全部可由 local.properties 覆寫；未填時使用下列預設值）。
val defaultUiScalePercent = localChoiceInt(
    "UI_SCALE_PERCENT",
    100,
    listOf(75, 90, 100, 110, 125),
)
val defaultRefreshRateHz = localInt("REFRESH_RATE_HZ", 0, 0..1000)
val defaultUiLanguage = localChoice("UI_LANGUAGE", "ZH_TW", setOf("ZH_TW", "ZH_CN", "EN", "DE"))
val defaultVibrateOnSegment = localBoolean("VIBRATE_ON_SEGMENT", true)
val defaultVibrateOnButton = localBoolean("VIBRATE_ON_BUTTON", true)
val defaultVibrateOnBack = localBoolean("VIBRATE_ON_BACK", true)
val defaultVibrateOnTrigger = localBoolean("VIBRATE_ON_TRIGGER", true)
val defaultTriggerVibrationMs = localInt("TRIGGER_VIBRATION_MS", 150, 10..300)
val defaultVibrateOnNotification = localBoolean("VIBRATE_ON_NOTIFICATION", true)
val defaultNotificationVibrationMs = localInt("NOTIFICATION_VIBRATION_MS", 90, 10..300)

val keyBindingChoices = setOf("OFF", "XML", "SCREENSHOT", "NONE")
val defaultKeyShortUp = localChoice("KEY_SHORT_UP", "XML", keyBindingChoices)
val defaultKeyShortDown = localChoice("KEY_SHORT_DOWN", "OFF", keyBindingChoices)
val defaultKeyLongUp = localChoice("KEY_LONG_UP", "SCREENSHOT", keyBindingChoices)
val defaultKeyLongDown = localChoice("KEY_LONG_DOWN", "OFF", keyBindingChoices)
val defaultKeyDoubleUp = localChoice("KEY_DOUBLE_UP", "OFF", keyBindingChoices)
val defaultKeyDoubleDown = localChoice("KEY_DOUBLE_DOWN", "OFF", keyBindingChoices)
val defaultKeyDoublePressMs = localChoiceInt(
    "KEY_DOUBLE_PRESS_MS",
    300,
    listOf(200, 250, 300, 400),
)

// 更新 manifest 的 URL（JSON）。空字串代表停用 App 內更新檢查。
val updateManifestUrl = localString("UPDATE_MANIFEST_URL", "")

android {
    namespace = "com.clydecole.capask4ui"
    compileSdk = 37
    compileSdkMinor = 1

    defaultConfig {
        applicationId = "com.clydecole.capask4ui"
        minSdk = 26
        targetSdk = 37
        // 版本策略：每次 release 把 versionCode 加 1；更新 manifest 必須帶有更高的
        // versionCode，用戶端才會提供更新。versionName 採 semver。
        versionCode = 2
        versionName = "0.1.2"

        buildConfigField("String", "AI_BASE_URL", "\"${localString("AI_BASE_URL", "https://api.deepseek.com")}\"")
        buildConfigField("String", "AI_MODEL", "\"${localString("AI_MODEL", "deepseek-flash")}\"")
        buildConfigField("boolean", "AI_CONFIG_LOCKED", aiConfigLocked.toString())

        buildConfigField("int", "DEFAULT_UI_SCALE_PERCENT", defaultUiScalePercent.toString())
        buildConfigField("int", "DEFAULT_REFRESH_RATE_HZ", defaultRefreshRateHz.toString())
        buildConfigField("String", "DEFAULT_UI_LANGUAGE", "\"$defaultUiLanguage\"")
        buildConfigField("boolean", "DEFAULT_VIBRATE_ON_SEGMENT", defaultVibrateOnSegment.toString())
        buildConfigField("boolean", "DEFAULT_VIBRATE_ON_BUTTON", defaultVibrateOnButton.toString())
        buildConfigField("boolean", "DEFAULT_VIBRATE_ON_BACK", defaultVibrateOnBack.toString())
        buildConfigField("boolean", "DEFAULT_VIBRATE_ON_TRIGGER", defaultVibrateOnTrigger.toString())
        buildConfigField("int", "DEFAULT_TRIGGER_VIBRATION_MS", defaultTriggerVibrationMs.toString())
        buildConfigField(
            "boolean",
            "DEFAULT_VIBRATE_ON_NOTIFICATION",
            defaultVibrateOnNotification.toString(),
        )
        buildConfigField(
            "int",
            "DEFAULT_NOTIFICATION_VIBRATION_MS",
            defaultNotificationVibrationMs.toString(),
        )
        buildConfigField("String", "DEFAULT_KEY_SHORT_UP", "\"$defaultKeyShortUp\"")
        buildConfigField("String", "DEFAULT_KEY_SHORT_DOWN", "\"$defaultKeyShortDown\"")
        buildConfigField("String", "DEFAULT_KEY_LONG_UP", "\"$defaultKeyLongUp\"")
        buildConfigField("String", "DEFAULT_KEY_LONG_DOWN", "\"$defaultKeyLongDown\"")
        buildConfigField("String", "DEFAULT_KEY_DOUBLE_UP", "\"$defaultKeyDoubleUp\"")
        buildConfigField("String", "DEFAULT_KEY_DOUBLE_DOWN", "\"$defaultKeyDoubleDown\"")
        buildConfigField("int", "DEFAULT_KEY_DOUBLE_PRESS_MS", defaultKeyDoublePressMs.toString())

        buildConfigField("String", "UPDATE_MANIFEST_URL", "\"$updateManifestUrl\"")
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = releaseStoreFile
                storePassword = localValue("RELEASE_STORE_PASSWORD")
                keyAlias = localValue("RELEASE_KEY_ALIAS")
                keyPassword = localValue("RELEASE_KEY_PASSWORD")
                    ?: localValue("RELEASE_STORE_PASSWORD")
            }
        }
    }

    buildTypes {
        // local.properties 的 key 只是 debug 的方便措施。Release 版本絕不能內嵌真正的 key：
        // 使用者在設定輸入，並由 Android Keystore 封裝。唯一的例外是受管版本
        // （AI_CONFIG_LOCKED=true）：設定欄位不存在，所以 key 必須隨 APK 出貨 —
        // 用 Base64(XOR)，絕不用明文。
        debug {
            buildConfigField("String", "AI_KEY_ENCODED", "\"${encodeApiKey(localValue("AI_API_KEY").orEmpty())}\"")
        }
        release {
            val rawKey = if (aiConfigLocked) localValue("AI_API_KEY").orEmpty() else ""
            buildConfigField("String", "AI_KEY_ENCODED", "\"${encodeApiKey(rawKey)}\"")
            // R8：縮減 + 重新命名類別／成員。它不會加密字串常數，所以
            // 下方的 Base64 blob 仍會留在 dex 裡 — 但它不含 "sk-"，這正是
            // encodeApiKey() 的重點。見 AGENTS.md。
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.19.1")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.11.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")

    implementation(platform("androidx.compose:compose-bom:2026.11.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")

    debugImplementation("androidx.compose.ui:ui-tooling")
}
