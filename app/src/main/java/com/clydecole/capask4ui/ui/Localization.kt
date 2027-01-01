package com.clydecole.capask4ui.ui

import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import com.clydecole.capask4ui.R
import com.clydecole.capask4ui.config.AppResources
import com.clydecole.capask4ui.config.DefaultSettings
import com.clydecole.capask4ui.config.KeyAction
import com.clydecole.capask4ui.config.UiLanguage

/** The language selected in settings; non-Compose code reads the same value from the store. */
val LocalAppLanguage = staticCompositionLocalOf { DefaultSettings.uiLanguage }

/**
 * Localized [Resources] carried into `Dialog` / `Popup` compositions, whose built-in
 * [LocalResources] is shadowed by their own window context.
 */
val LocalAppResources = staticCompositionLocalOf<Resources?> { null }

/**
 * Applies the chosen UI language to everything below, independent of the system locale.
 * Compose's `stringResource` reads [LocalResources], so the localized resources are provided
 * there as well as through [LocalAppResources].
 */
@Composable
fun ProvideAppLocale(language: UiLanguage, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val resources = remember(context, language) { AppResources.resources(context, language) }
    val configuration = remember(resources) { resources.configuration }
    CompositionLocalProvider(
        LocalAppLanguage provides language,
        LocalAppResources provides resources,
        LocalResources provides resources,
        LocalConfiguration provides configuration,
        content = content,
    )
}

/** Compact label for a key action inside the three-segment selector. */
@StringRes
internal fun KeyAction.labelRes(): Int = when (this) {
    KeyAction.XML -> R.string.action_xml
    KeyAction.SCREENSHOT -> R.string.action_screenshot
    KeyAction.NONE -> R.string.action_none
}
