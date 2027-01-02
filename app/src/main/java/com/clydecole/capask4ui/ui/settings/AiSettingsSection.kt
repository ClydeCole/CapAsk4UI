package com.clydecole.capask4ui.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.clydecole.capask4ui.R
import com.clydecole.capask4ui.ui.AiSettingsBody
import com.clydecole.capask4ui.ui.AiSettingsState

/**
 * 設定頁上的 `AI 設定`。
 *
 * 卡片本身放在 `ui/AiSettings.kt`，因為主畫面也在自己的彈出視窗顯示完全相同的欄位；
 * 這個檔案只把該內容包進設定頁的區塊彈出視窗，讓每個區塊在這個畫面上都有明確的位置。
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
