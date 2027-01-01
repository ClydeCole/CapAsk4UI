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
 * `語言` section popup: picks the UI language. Like [UiScaleSection] and [RefreshRateSection],
 * the choice is deferred until the popup closes so the page behind it does not change language
 * while the user is still deciding.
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
