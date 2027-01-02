package com.clydecole.capask4ui.config

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import androidx.annotation.StringRes

/**
 * 依設定頁選定的語言解析字串資源，與系統語系無關。Compose 畫面透過 `ProvideAppLocale`
 * 取得相同的資源；非 UI 程式碼（通知、AI 錯誤、截圖）呼叫 [string] 以遵循同一設定。
 */
object AppResources {

    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun resources(context: Context, language: UiLanguage): Resources {
        val configuration = Configuration(context.resources.configuration)
        configuration.setLocale(language.locale)
        return context.createConfigurationContext(configuration).resources
    }

    fun localizedResources(
        context: Context,
        language: UiLanguage = SettingsStore.uiLanguage,
    ): Resources = resources(context, language)

    fun string(@StringRes id: Int, vararg args: Any): String {
        val context = checkNotNull(appContext) {
            "AppResources.init must be called before AppResources.string"
        }
        return localizedResources(context).getString(id, *args)
    }

    fun string(context: Context, @StringRes id: Int, vararg args: Any): String =
        localizedResources(context).getString(id, *args)
}
