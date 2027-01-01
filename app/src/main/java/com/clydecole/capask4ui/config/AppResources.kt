package com.clydecole.capask4ui.config

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import androidx.annotation.StringRes

/**
 * Resolves string resources in the language chosen in settings, independent of the system
 * locale. Compose screens get the same resources through `ProvideAppLocale`; non-UI code
 * (notifications, AI errors, screenshots) calls [string] so it follows the same setting.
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
