package com.clydecole.capask4ui.config

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.clydecole.capask4ui.BuildConfig

/**
 * Runtime settings stored on the device.
 *
 * Values saved here override the defaults injected from `local.properties` through
 * [BuildConfig]. When nothing has been saved yet (or a value is blank), the build-time
 * default is used, so the POC keeps working out of the box.
 *
 * The API key is never written in plain text: it is sealed by [ApiKeyCrypto] (Android
 * Keystore, AES-GCM) and only the ciphertext lives in [SharedPreferences]. Legacy plaintext
 * values are migrated on [init].
 *
 * **Managed build** (`AI_CONFIG_LOCKED=true`): the APK's endpoint / model / key are the only
 * values that can be used. The getters short-circuit to [BuildConfig] and [save] ignores the
 * AI fields, so nothing stored on the device can override them.
 */
object SettingsStore {

    private const val PREFS_NAME = "capask_settings"
    private const val KEY_API_KEY_ENCRYPTED = "ai_api_key_encrypted"

    /** Pre-encryption key. Read once during migration, then removed. */
    private const val KEY_API_KEY_LEGACY = "ai_api_key"
    private const val KEY_BASE_URL = "ai_base_url"
    private const val KEY_MODEL = "ai_model"
    private const val KEY_REFRESH_RATE = "display_refresh_rate"
    private const val KEY_UI_SCALE = "ui_scale_percent"
    private const val KEY_UI_LANGUAGE = "ui_language"
    private const val KEY_THEME_COLOR = "theme_color"
    private const val KEY_VIBRATE_ON_SEGMENT = "vibrate_on_segment"
    private const val KEY_VIBRATE_ON_BUTTON = "vibrate_on_button"
    private const val KEY_VIBRATE_ON_BACK = "vibrate_on_back"
    private const val KEY_VIBRATE_ON_TRIGGER = "vibrate_on_trigger"
    private const val KEY_TRIGGER_VIBRATION_MS = "trigger_vibration_ms"
    private const val KEY_VIBRATE_ON_NOTIFICATION = "vibrate_on_notification"
    private const val KEY_NOTIFICATION_VIBRATION_MS = "notification_vibration_ms"
    private const val KEY_UPDATE_AUTO_BACKGROUND = "update_auto_background"
    private const val KEY_UPDATE_ACCEPT_NORMAL = "update_accept_normal"
    private const val KEY_UPDATE_ACCEPT_IMPORTANT = "update_accept_important"
    private const val KEY_ONBOARDED = "onboarding_done"
    private const val KEY_BANNER_CONFIRMED = "notification_banner_confirmed"
    private const val KEY_LICENSE_ACCEPTED = "mit_license_accepted"

    // 按鍵綁定. Each gesture owns an `<prefix>_enabled` boolean and an `<prefix>_action`
    // ordinal; a missing pref means "use the build-time default" from KeyBindings().
    private const val KEY_SHORT_UP = "key_short_up"
    private const val KEY_SHORT_DOWN = "key_short_down"
    private const val KEY_LONG_UP = "key_long_up"
    private const val KEY_LONG_DOWN = "key_long_down"
    private const val KEY_DOUBLE_UP = "key_double_up"
    private const val KEY_DOUBLE_DOWN = "key_double_down"
    private const val KEY_DOUBLE_PRESS_MS = "key_double_press_ms"

    private val GESTURE_KEYS = listOf(
        KEY_SHORT_UP,
        KEY_SHORT_DOWN,
        KEY_LONG_UP,
        KEY_LONG_DOWN,
        KEY_DOUBLE_UP,
        KEY_DOUBLE_DOWN,
    )

    private var prefs: SharedPreferences? = null

    /** Must be called before the getters are used. Safe to call repeatedly. */
    fun init(context: Context) {
        AppResources.init(context)
        val loaded = prefs ?: context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .also { prefs = it }
        // A managed build ignores the stored AI values entirely, so migrating them is pointless.
        if (!BuildConfig.AI_CONFIG_LOCKED) migrateLegacyApiKey(loaded)
    }

    private fun sharedPrefs(): SharedPreferences? = prefs

    /**
     * Seals a plaintext key left behind by an older build, then deletes it. If encryption is
     * unavailable the legacy value is kept so the app still works; the next launch retries.
     */
    private fun migrateLegacyApiKey(prefs: SharedPreferences) {
        val legacy = prefs.getString(KEY_API_KEY_LEGACY, null)?.takeIf { it.isNotBlank() }
        val encrypted = prefs.getString(KEY_API_KEY_ENCRYPTED, null)

        if (!encrypted.isNullOrBlank()) {
            if (legacy != null) prefs.edit { remove(KEY_API_KEY_LEGACY) }
            return
        }
        if (legacy == null) return

        val sealed = ApiKeyCrypto.encrypt(legacy) ?: return
        prefs.edit {
            putString(KEY_API_KEY_ENCRYPTED, sealed)
            remove(KEY_API_KEY_LEGACY)
        }
    }

    val apiKey: String
        get() {
            // Managed build: the APK's key is the only one, whatever is stored on the device.
            if (BuildConfig.AI_CONFIG_LOCKED) return BuildSecrets.apiKey
            val prefs = sharedPrefs() ?: return BuildSecrets.apiKey
            val encrypted = prefs.getString(KEY_API_KEY_ENCRYPTED, null)
            if (!encrypted.isNullOrBlank()) {
                // A failed decrypt must not silently fall back to another key.
                return ApiKeyCrypto.decrypt(encrypted) ?: ""
            }
            return prefs.getString(KEY_API_KEY_LEGACY, null)?.takeIf { it.isNotBlank() }
                ?: BuildSecrets.apiKey
        }

    val baseUrl: String
        get() = if (BuildConfig.AI_CONFIG_LOCKED) {
            BuildConfig.AI_BASE_URL
        } else {
            sharedPrefs()
                ?.getString(KEY_BASE_URL, null)
                ?.takeIf { it.isNotBlank() }
                ?: BuildConfig.AI_BASE_URL
        }

    val model: String
        get() = if (BuildConfig.AI_CONFIG_LOCKED) {
            BuildConfig.AI_MODEL
        } else {
            sharedPrefs()
                ?.getString(KEY_MODEL, null)
                ?.takeIf { it.isNotBlank() }
                ?: BuildConfig.AI_MODEL
        }

    /** True when the user has saved an API key on the device. Always false in a managed build. */
    fun hasSavedApiKey(): Boolean {
        if (BuildConfig.AI_CONFIG_LOCKED) return false
        val prefs = sharedPrefs() ?: return false
        return !prefs.getString(KEY_API_KEY_ENCRYPTED, null).isNullOrBlank() ||
            !prefs.getString(KEY_API_KEY_LEGACY, null).isNullOrBlank()
    }

    /**
     * Preferred refresh rate in Hz, or null for "automatic" (the fastest mode available).
     * Missing pref uses [DefaultSettings.refreshRateHz]; an explicit 自動 is stored as 0 so it
     * can still override a non-null build-time default.
     */
    val refreshRate: Int?
        get() {
            val prefs = sharedPrefs() ?: return DefaultSettings.refreshRateHz
            if (!prefs.contains(KEY_REFRESH_RATE)) return DefaultSettings.refreshRateHz
            return prefs.getInt(KEY_REFRESH_RATE, 0).takeIf { it > 0 }
        }

    fun saveRefreshRate(hz: Int?) {
        sharedPrefs()?.edit { putInt(KEY_REFRESH_RATE, hz ?: 0) }
    }

    /**
     * Whole-app UI scale as a percentage, chosen on the 縮放 card.
     *
     * Only the values in [uiScaleOptions] are accepted; anything else falls back to
     * [DefaultSettings.uiScalePercent] so a corrupted pref can never shrink the UI to an
     * unusable size.
     */
    val uiScalePercent: Int
        get() = sharedPrefs()?.getInt(KEY_UI_SCALE, DefaultSettings.uiScalePercent)
            ?.takeIf { it in uiScaleOptions }
            ?: DefaultSettings.uiScalePercent

    fun saveUiScalePercent(percent: Int) {
        val safe = if (percent in uiScaleOptions) percent else DefaultSettings.uiScalePercent
        sharedPrefs()?.edit { putInt(KEY_UI_SCALE, safe) }
    }

    /** Options shown in the 縮放 popup's segmented selector. */
    val uiScaleOptions = listOf(75, 90, 100, 110, 125)

    /**
     * UI language chosen on the 語言 card. A missing or corrupted pref falls back to the
     * build-time default in [DefaultSettings].
     */
    val uiLanguage: UiLanguage
        get() = sharedPrefs()
            ?.getString(KEY_UI_LANGUAGE, null)
            ?.let(UiLanguage::fromTag)
            ?: DefaultSettings.uiLanguage

    fun saveUiLanguage(language: UiLanguage) {
        sharedPrefs()?.edit { putString(KEY_UI_LANGUAGE, language.tag) }
    }

    /**
     * Button accent color chosen on the 外觀 card. A missing or unknown pref falls back to
     * the build-time default in [DefaultSettings].
     */
    val themeColor: ThemeColor
        get() = sharedPrefs()
            ?.getString(KEY_THEME_COLOR, null)
            ?.let(ThemeColor::fromName)
            ?: DefaultSettings.themeColor

    fun saveThemeColor(color: ThemeColor) {
        sharedPrefs()?.edit { putString(KEY_THEME_COLOR, color.name) }
    }

    /**
     * Haptic feedback preferences, set on the 震動 card of the settings screen.
     *
     * Every source is independent: segment selector, buttons, back circle, volume-key trigger
     * and incoming notification. Trigger and notification each carry their own duration,
     * because a key press and an incoming answer are felt in very different situations.
     */
    data class VibrationSettings(
        val onSegment: Boolean = DefaultSettings.onSegment,
        val onButton: Boolean = DefaultSettings.onButton,
        val onBack: Boolean = DefaultSettings.onBack,
        val onTrigger: Boolean = DefaultSettings.onTrigger,
        val triggerMillis: Int = DefaultSettings.triggerMillis,
        val onNotification: Boolean = DefaultSettings.onNotification,
        val notificationMillis: Int = DefaultSettings.notificationMillis,
    )

    val vibration: VibrationSettings
        get() {
            val prefs = sharedPrefs()
            val defaults = DefaultSettings
            return VibrationSettings(
                onSegment = prefs?.getBoolean(KEY_VIBRATE_ON_SEGMENT, defaults.onSegment)
                    ?: defaults.onSegment,
                onButton = prefs?.getBoolean(KEY_VIBRATE_ON_BUTTON, defaults.onButton)
                    ?: defaults.onButton,
                onBack = prefs?.getBoolean(KEY_VIBRATE_ON_BACK, defaults.onBack)
                    ?: defaults.onBack,
                onTrigger = prefs?.getBoolean(KEY_VIBRATE_ON_TRIGGER, defaults.onTrigger)
                    ?: defaults.onTrigger,
                triggerMillis = prefs?.getInt(KEY_TRIGGER_VIBRATION_MS, defaults.triggerMillis)
                    ?: defaults.triggerMillis,
                onNotification = prefs?.getBoolean(
                    KEY_VIBRATE_ON_NOTIFICATION,
                    defaults.onNotification,
                ) ?: defaults.onNotification,
                notificationMillis = prefs?.getInt(
                    KEY_NOTIFICATION_VIBRATION_MS,
                    defaults.notificationMillis,
                ) ?: defaults.notificationMillis,
            )
        }

    fun saveVibration(settings: VibrationSettings) {
        sharedPrefs()?.edit {
            putBoolean(KEY_VIBRATE_ON_SEGMENT, settings.onSegment)
            putBoolean(KEY_VIBRATE_ON_BUTTON, settings.onButton)
            putBoolean(KEY_VIBRATE_ON_BACK, settings.onBack)
            putBoolean(KEY_VIBRATE_ON_TRIGGER, settings.onTrigger)
            putInt(KEY_TRIGGER_VIBRATION_MS, settings.triggerMillis)
            putBoolean(KEY_VIBRATE_ON_NOTIFICATION, settings.onNotification)
            putInt(KEY_NOTIFICATION_VIBRATION_MS, settings.notificationMillis)
        }
    }

    /**
     * Update preferences, set on the 更新 panel: whether new versions download in the
     * background automatically, and which prompt levels the user is willing to receive.
     */
    data class UpdatePreferences(
        val autoBackground: Boolean = DefaultSettings.updateAutoBackground,
        val acceptNormal: Boolean = DefaultSettings.updateAcceptNormal,
        val acceptImportant: Boolean = DefaultSettings.updateAcceptImportant,
    )

    val updatePreferences: UpdatePreferences
        get() {
            val prefs = sharedPrefs()
            val defaults = DefaultSettings
            return UpdatePreferences(
                autoBackground = prefs?.getBoolean(
                    KEY_UPDATE_AUTO_BACKGROUND,
                    defaults.updateAutoBackground,
                ) ?: defaults.updateAutoBackground,
                acceptNormal = prefs?.getBoolean(
                    KEY_UPDATE_ACCEPT_NORMAL,
                    defaults.updateAcceptNormal,
                ) ?: defaults.updateAcceptNormal,
                acceptImportant = prefs?.getBoolean(
                    KEY_UPDATE_ACCEPT_IMPORTANT,
                    defaults.updateAcceptImportant,
                ) ?: defaults.updateAcceptImportant,
            )
        }

    fun saveUpdatePreferences(preferences: UpdatePreferences) {
        sharedPrefs()?.edit {
            putBoolean(KEY_UPDATE_AUTO_BACKGROUND, preferences.autoBackground)
            putBoolean(KEY_UPDATE_ACCEPT_NORMAL, preferences.acceptNormal)
            putBoolean(KEY_UPDATE_ACCEPT_IMPORTANT, preferences.acceptImportant)
        }
    }

    /**
     * Volume-key bindings, set on the 按鍵綁定 card.
     *
     * Read on every key event by [com.clydecole.capask4ui.service.CapAskAccessibilityService],
     * so a change applies on the very next press. Missing prefs fall back to [KeyBindings]'s
     * defaults: 短按音量+ = XML, 長按音量+ = 截圖, everything else passes through.
     */
    val keyBindings: KeyBindings
        get() {
            val prefs = sharedPrefs() ?: return KeyBindings()
            val defaults = KeyBindings()

            fun read(prefix: String, fallback: KeyBinding): KeyBinding = KeyBinding(
                enabled = prefs.getBoolean("${prefix}_enabled", fallback.enabled),
                action = KeyAction.fromOrdinal(
                    prefs.getInt("${prefix}_action", fallback.action.ordinal),
                    fallback.action,
                ),
            )

            return KeyBindings(
                shortUp = read(KEY_SHORT_UP, defaults.shortUp),
                shortDown = read(KEY_SHORT_DOWN, defaults.shortDown),
                longUp = read(KEY_LONG_UP, defaults.longUp),
                longDown = read(KEY_LONG_DOWN, defaults.longDown),
                doubleUp = read(KEY_DOUBLE_UP, defaults.doubleUp),
                doubleDown = read(KEY_DOUBLE_DOWN, defaults.doubleDown),
                doublePressMillis = KeyBindings.sanitizeDoublePressMillis(
                    prefs.getInt(KEY_DOUBLE_PRESS_MS, defaults.doublePressMillis)
                ),
            )
        }

    fun saveKeyBindings(bindings: KeyBindings) {
        sharedPrefs()?.edit {
            fun write(prefix: String, binding: KeyBinding) {
                putBoolean("${prefix}_enabled", binding.enabled)
                putInt("${prefix}_action", binding.action.ordinal)
            }

            write(KEY_SHORT_UP, bindings.shortUp)
            write(KEY_SHORT_DOWN, bindings.shortDown)
            write(KEY_LONG_UP, bindings.longUp)
            write(KEY_LONG_DOWN, bindings.longDown)
            write(KEY_DOUBLE_UP, bindings.doubleUp)
            write(KEY_DOUBLE_DOWN, bindings.doubleDown)
            putInt(KEY_DOUBLE_PRESS_MS, bindings.doublePressMillis)
        }
    }

    /**
     * False on a fresh install, true once the user has finished the two setup pages.
     */
    var onboardingDone: Boolean
        get() = sharedPrefs()?.getBoolean(KEY_ONBOARDED, false) == true
        set(value) {
            sharedPrefs()?.edit { putBoolean(KEY_ONBOARDED, value) }
        }

    /**
     * The user confirmed, after checking the system page, that heads-up banners are on.
     * Android offers no way to read that checkbox, so this flag is the only reliable signal.
     */
    var bannerConfirmed: Boolean
        get() = sharedPrefs()?.getBoolean(KEY_BANNER_CONFIRMED, false) == true
        set(value) {
            sharedPrefs()?.edit { putBoolean(KEY_BANNER_CONFIRMED, value) }
        }

    /**
     * The user ticked 「我已閱讀並了解 Apache 2.0 授權條款」 on the first onboarding page.
     *
     * Kept on purpose by [reset]: resetting settings must not replay the licence page, and the
     * flag is the only record that the licence notice was shown with this install.
     */
    var licenseAccepted: Boolean
        get() = sharedPrefs()?.getBoolean(KEY_LICENSE_ACCEPTED, false) == true
        set(value) {
            sharedPrefs()?.edit { putBoolean(KEY_LICENSE_ACCEPTED, value) }
        }

    fun save(apiKey: String, baseUrl: String, model: String) {
        // Managed build: AI values come from the APK only, so there is nothing to store.
        if (BuildConfig.AI_CONFIG_LOCKED) return
        val prefs = sharedPrefs() ?: return
        val trimmedKey = apiKey.trim()
        // Encrypt before touching the prefs so a failure cannot leave a half-written edit.
        // If the Keystore cannot encrypt, clear the stored key rather than ever writing
        // plaintext; the settings screen will show it as missing.
        val sealed = trimmedKey.takeIf { it.isNotEmpty() }?.let { ApiKeyCrypto.encrypt(it) }
        prefs.edit {
            if (sealed != null) {
                putString(KEY_API_KEY_ENCRYPTED, sealed)
            } else {
                remove(KEY_API_KEY_ENCRYPTED)
            }
            remove(KEY_API_KEY_LEGACY)
            putString(KEY_BASE_URL, baseUrl.trim())
            putString(KEY_MODEL, model.trim())
        }
    }

    /**
     * Drops every saved value so the build-time defaults from [DefaultSettings] apply again:
     * AI values, haptics, the refresh rate, the UI scale, the UI language, update preferences
     * and the key bindings.
     * The onboarding flag is kept on purpose — resetting settings must not replay the first-run
     * tutorial.
     */
    fun reset() {
        sharedPrefs()?.edit {
            remove(KEY_API_KEY_ENCRYPTED)
            remove(KEY_API_KEY_LEGACY)
            remove(KEY_BASE_URL)
            remove(KEY_MODEL)
            remove(KEY_VIBRATE_ON_SEGMENT)
            remove(KEY_VIBRATE_ON_BUTTON)
            remove(KEY_VIBRATE_ON_BACK)
            remove(KEY_VIBRATE_ON_TRIGGER)
            remove(KEY_TRIGGER_VIBRATION_MS)
            remove(KEY_VIBRATE_ON_NOTIFICATION)
            remove(KEY_NOTIFICATION_VIBRATION_MS)
            remove(KEY_REFRESH_RATE)
            remove(KEY_UI_SCALE)
            remove(KEY_UI_LANGUAGE)
            remove(KEY_THEME_COLOR)
            remove(KEY_UPDATE_AUTO_BACKGROUND)
            remove(KEY_UPDATE_ACCEPT_NORMAL)
            remove(KEY_UPDATE_ACCEPT_IMPORTANT)
            GESTURE_KEYS.forEach { prefix ->
                remove("${prefix}_enabled")
                remove("${prefix}_action")
            }
            remove(KEY_DOUBLE_PRESS_MS)
        }
    }

}
