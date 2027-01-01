package com.clydecole.capask4ui.ui.settings

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.clydecole.capask4ui.R
import com.clydecole.capask4ui.config.ThemeColor

@StringRes
internal fun themeColorLabelRes(color: ThemeColor): Int = when (color) {
    ThemeColor.Default -> R.string.theme_color_default
    ThemeColor.Blue -> R.string.theme_color_blue
}

/**
 * `主題色` section popup: picks the button accent color. Like [LanguageSection] and
 * [UiScaleSection], the choice is committed when the popup closes, then applied immediately
 * by the root theme.
 */
@Composable
internal fun ThemeColorSection(
    open: Boolean,
    selected: ThemeColor,
    onDismiss: (ThemeColor) -> Unit,
) {
    var pending by remember(selected) { mutableStateOf(selected) }
    val options = ThemeColor.entries
    val labels = options.associateWith { stringResource(themeColorLabelRes(it)) }

    SettingsSectionCard(
        open = open,
        title = stringResource(R.string.settings_theme_color),
        onDismiss = { onDismiss(pending) },
    ) {
        SegmentSelector(
            options = options,
            selectedIndex = options.indexOf(pending).coerceAtLeast(0),
            label = { labels.getValue(it) },
            onSelect = { pending = it },
        )
    }
}
