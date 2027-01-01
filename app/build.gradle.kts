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
 * Managed-AI build: the settings screen hides the AI cards and [SettingsStore] ignores every
 * saved value, so the APK's endpoint / model / key are the only ones that can be used.
 * A managed build has to carry the key itself (a release build with an empty key would be
 * unusable), which also means the key is extractable from the APK — see AGENTS.md.
 */
val aiConfigLocked = localBoolean("AI_CONFIG_LOCKED")

if (aiConfigLocked && localValue("AI_API_KEY") == null) {
    logger.warn(
        "AI_CONFIG_LOCKED=true but AI_API_KEY is empty in local.properties — " +
            "the locked build has no key to fall back on and every request will fail."
    )
}

/**
 * The API key never reaches the dex as text: it is XOR-ed with [AI_KEY_PAD] and Base64-encoded
 * into `BuildConfig.AI_KEY_ENCODED`, and `config/BuildSecrets.kt` decodes it at runtime.
 *
 * This is obfuscation, not protection — the padding ships inside the APK and the key can be
 * recovered by anyone who reads the decode path. It only defeats `strings classes*.dex` and a
 * one-click jadx search for "sk-".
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

// Release signing. The keystore and its password live outside version control
// (keystore/ is gitignored and the RELEASE_* entries sit in local.properties).
// When they are missing — a fresh clone, CI without secrets — the release build
// is left unsigned instead of breaking the whole configuration.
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

// Update manifest URL (JSON). Empty means the in-app update check is disabled.
val updateManifestUrl = localString("UPDATE_MANIFEST_URL", "")

android {
    namespace = "com.clydecole.capask4ui"
    compileSdk = 37
    compileSdkMinor = 1

    defaultConfig {
        applicationId = "com.clydecole.capask4ui"
        minSdk = 26
        targetSdk = 37
        // Version strategy: bump versionCode by 1 for every release; the update manifest must
        // carry a higher versionCode for clients to offer the update. versionName is semver.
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
        // The key from local.properties is a debug convenience only. Release builds must never
        // embed a real key: the user enters it in 設定 and it is sealed by Android Keystore.
        // The one exception is a managed build (AI_CONFIG_LOCKED=true): the settings fields are
        // gone, so the key has to travel inside the APK — Base64(XOR), never plain text.
        debug {
            buildConfigField("String", "AI_KEY_ENCODED", "\"${encodeApiKey(localValue("AI_API_KEY").orEmpty())}\"")
        }
        release {
            val rawKey = if (aiConfigLocked) localValue("AI_API_KEY").orEmpty() else ""
            buildConfigField("String", "AI_KEY_ENCODED", "\"${encodeApiKey(rawKey)}\"")
            // R8: shrink + rename classes/members. It does not encrypt string constants, so the
            // Base64 blob below stays in the dex — but it contains no "sk-", which is the point
            // of encodeApiKey(). See AGENTS.md.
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
