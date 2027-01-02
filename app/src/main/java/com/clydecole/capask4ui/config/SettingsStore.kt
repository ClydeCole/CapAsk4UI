package com.clydecole.capask4ui.config

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.clydecole.capask4ui.BuildConfig

/**
 * 存在裝置上的執行期設定。
 *
 * 這裡儲存的值會覆蓋由 `local.properties` 經 [BuildConfig] 注入的預設值。尚未儲存任何值
 * （或某個值為空白）時，就使用建置時的預設值，讓 POC 開箱即可運作。
 *
 * API key 絕不以明文寫入：它由 [ApiKeyCrypto]（Android Keystore，AES-GCM）封裝，
 * [SharedPreferences] 裡只有密文。舊版明文值會在 [init] 時遷移。
 *
 * **受管版本**（`AI_CONFIG_LOCKED=true`）：只有 APK 內的端點／模型／key 可以使用。
 * getter 會直接回傳 [BuildConfig]，[save] 也會忽略 AI 欄位，
 * 因此裝置上儲存的任何值都無法覆蓋它們。
 */
object SettingsStore {

    private const val PREFS_NAME = "capask_settings"
    private const val KEY_API_KEY_ENCRYPTED = "ai_api_key_encrypted"

    /** 加密前的 key。遷移時讀取一次，之後就移除。 */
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

    // 按鍵綁定。每個手勢各有一個 `<prefix>_enabled` 布林值與一個 `<prefix>_action`
    // 存的是 ordinal；沒有偏好設定時代表「使用 KeyBindings() 的建置時預設值」。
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

    /** 必須在呼叫 getter 之前先呼叫。可安全重複呼叫。 */
    fun init(context: Context) {
        AppResources.init(context)
        val loaded = prefs ?: context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .also { prefs = it }
        // 受管版本完全忽略儲存的 AI 值，所以遷移它們沒有意義。
        if (!BuildConfig.AI_CONFIG_LOCKED) migrateLegacyApiKey(loaded)
    }

    private fun sharedPrefs(): SharedPreferences? = prefs

    /**
     * 封裝舊版遺留的明文 key，然後刪除它。若加密功能不可用，會保留舊值讓 App 仍能運作，
     * 下次啟動再重試。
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
            // 受管版本：無論裝置上存了什麼，只有 APK 內的 key 有效。
            if (BuildConfig.AI_CONFIG_LOCKED) return BuildSecrets.apiKey
            val prefs = sharedPrefs() ?: return BuildSecrets.apiKey
            val encrypted = prefs.getString(KEY_API_KEY_ENCRYPTED, null)
            if (!encrypted.isNullOrBlank()) {
                // 解密失敗時不能默默回退到另一把 key。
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

    /** 使用者在裝置上存過 API key 時為 true。受管版本一律為 false。 */
    fun hasSavedApiKey(): Boolean {
        if (BuildConfig.AI_CONFIG_LOCKED) return false
        val prefs = sharedPrefs() ?: return false
        return !prefs.getString(KEY_API_KEY_ENCRYPTED, null).isNullOrBlank() ||
            !prefs.getString(KEY_API_KEY_LEGACY, null).isNullOrBlank()
    }

    /**
     * 偏好的刷新率（Hz），null 代表「自動」（最快的可用模式）。
     * 沒有偏好設定時使用 [DefaultSettings.refreshRateHz]；明確選擇自動會存成 0，
     * 這樣仍能覆蓋非 null 的建置時預設值。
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
     * 全 App 介面縮放百分比，在縮放卡片選擇。
     *
     * 只接受 [uiScaleOptions] 中的值；其他一律回退到 [DefaultSettings.uiScalePercent]，
     * 讓損毀的偏好設定絕不會把 UI 縮到無法使用的大小。
     */
    val uiScalePercent: Int
        get() = sharedPrefs()?.getInt(KEY_UI_SCALE, DefaultSettings.uiScalePercent)
            ?.takeIf { it in uiScaleOptions }
            ?: DefaultSettings.uiScalePercent

    fun saveUiScalePercent(percent: Int) {
        val safe = if (percent in uiScaleOptions) percent else DefaultSettings.uiScalePercent
        sharedPrefs()?.edit { putInt(KEY_UI_SCALE, safe) }
    }

    /** 縮放彈出視窗分段選擇器提供的選項。 */
    val uiScaleOptions = listOf(75, 90, 100, 110, 125)

    /**
     * 在語言卡片選擇的介面語言。偏好設定缺少或損毀時，回退到
     * [DefaultSettings] 的建置時預設值。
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
     * 在外觀卡片選擇的按鈕強調色。偏好設定缺少或未知時，
     * 回退到 [DefaultSettings] 的建置時預設值。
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
     * 觸覺回饋偏好，在設定頁的震動卡片設定。
     *
     * 每個來源各自獨立：分段選擇器、按鈕、返回圓鈕、音量鍵觸發與收到通知。
     * 觸發與通知各自有自己的時長，因為按鍵與答案送達是在很不一樣的情境下感受的。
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
     * 更新偏好，在更新面板設定：新版本是否自動在背景下載，
     * 以及使用者願意收到哪些提示等級。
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
     * 音量鍵綁定，在按鍵綁定卡片設定。
     *
     * [com.clydecole.capask4ui.service.CapAskAccessibilityService] 會在每個按鍵事件讀取，
     * 所以變更在下一次按鍵就生效。沒有偏好設定時回退到 [KeyBindings] 的預設值：
     * 短按音量+ = XML，長按音量+ = 截圖，其餘不攔截。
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
     * 全新安裝時為 false，使用者完成兩頁設定引導後為 true。
     */
    var onboardingDone: Boolean
        get() = sharedPrefs()?.getBoolean(KEY_ONBOARDED, false) == true
        set(value) {
            sharedPrefs()?.edit { putBoolean(KEY_ONBOARDED, value) }
        }

    /**
     * 使用者確認過系統頁面、表示橫幅通知已開啟。Android 沒有辦法讀取那個核取方塊，
     * 所以這個旗標是唯一可靠的依據。
     */
    var bannerConfirmed: Boolean
        get() = sharedPrefs()?.getBoolean(KEY_BANNER_CONFIRMED, false) == true
        set(value) {
            sharedPrefs()?.edit { putBoolean(KEY_BANNER_CONFIRMED, value) }
        }

    /**
     * 使用者在引導第一頁勾選了「我已閱讀並了解 Apache 2.0 授權條款」。
     *
     * [reset] 刻意保留它：恢復預設值不應重播授權頁，而這個旗標是這次安裝
     * 曾顯示授權聲明的唯一紀錄。
     */
    var licenseAccepted: Boolean
        get() = sharedPrefs()?.getBoolean(KEY_LICENSE_ACCEPTED, false) == true
        set(value) {
            sharedPrefs()?.edit { putBoolean(KEY_LICENSE_ACCEPTED, value) }
        }

    fun save(apiKey: String, baseUrl: String, model: String) {
        // 受管版本：AI 值只來自 APK，沒有東西需要儲存。
        if (BuildConfig.AI_CONFIG_LOCKED) return
        val prefs = sharedPrefs() ?: return
        val trimmedKey = apiKey.trim()
        // 先加密再動偏好設定，失敗時才不會留下寫到一半的編輯。
        // 如果 Keystore 無法加密，就清除已存的 key，絕不寫入
        // 明文；設定頁會顯示為尚未設定。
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
     * 清除所有已儲存的值，讓 [DefaultSettings] 的建置時預設值重新生效：
     * AI 值、震動、螢幕刷新率、介面縮放、介面語言、更新偏好與按鍵綁定。
     * 引導旗標會刻意保留 — 恢復預設值不應重播首次引導。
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
