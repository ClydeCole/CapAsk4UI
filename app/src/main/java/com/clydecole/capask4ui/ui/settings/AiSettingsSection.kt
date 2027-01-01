package com.clydecole.capask4ui.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.clydecole.capask4ui.R
import com.clydecole.capask4ui.ui.AiSettingsBody
import com.clydecole.capask4ui.ui.AiSettingsState

/**
 * `AI 設定` on the settings page.
 *
 * The card itself lives in `ui/AiSettings.kt` because the main screen shows the exact same
 * fields in its own popup; this file only wraps that body in the settings page's section
 * popup so every section has one obvious place on this screen.
 */
@Composable
internal fun AiSettingsSection(
    state: AiSettingsState,
    open: Boolean,
    onDismiss: () -> Unit,
) {
    SettingsSectionCard(
        open = open,
        title = stringResource(R.string.settings_ai),
        onDismiss = onDismiss,
    ) {
        AiSettingsBody(state)
    }
}
