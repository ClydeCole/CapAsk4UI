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

/** 設定頁選定的語言；非 Compose 程式碼從 store 讀取相同的值。 */
val LocalAppLanguage = staticCompositionLocalOf { DefaultSettings.uiLanguage }

/**
 * 帶進 `Dialog` / `Popup` composition 的在地化 [Resources]；它們內建的
 * [LocalResources] 會被自己的視窗 context 遮蔽。
 */
val LocalAppResources = staticCompositionLocalOf<Resources?> { null }

/**
 * 把選定的介面語言套用到下方所有內容，與系統語系無關。
 * Compose 的 `stringResource` 讀取 [LocalResources]，所以在地化資源會同時提供到
 * 那裡與 [LocalAppResources]。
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

/** 三段選擇器內按鍵動作的精簡標籤。 */
@StringRes
internal fun KeyAction.labelRes(): Int = when (this) {
    KeyAction.XML -> R.string.action_xml
    KeyAction.SCREENSHOT -> R.string.action_screenshot
    KeyAction.NONE -> R.string.action_none
}
