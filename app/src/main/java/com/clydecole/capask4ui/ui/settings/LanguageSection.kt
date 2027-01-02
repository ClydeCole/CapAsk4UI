package com.clydecole.capask4ui.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.clydecole.capask4ui.R
import com.clydecole.capask4ui.config.UiLanguage

/**
 * `語言` 區塊彈出視窗：選擇介面語言。與 [UiScaleSection]、[RefreshRateSection] 一樣，
 * 選擇會延到彈出視窗關閉才套用，讓後方的頁面不會在使用者還在考慮時就切換語言。
 */
@Composable
internal fun LanguageSection(
    open: Boolean,
    selected: UiLanguage,
    onDismiss: (UiLanguage) -> Unit,
) {
    var pending by remember(selected) { mutableStateOf(selected) }
    val options = UiLanguage.entries
    val labels = options.map { it.label }

    SettingsSectionCard(
        open = open,
        title = stringResource(R.string.settings_language),
        onDismiss = { onDismiss(pending) },
    ) {
        SegmentSelector(
            options = options,
            selectedIndex = options.indexOf(pending).coerceAtLeast(0),
            label = { labels[options.indexOf(it)] },
            onSelect = { pending = it },
        )
    }
}
