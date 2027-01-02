package com.clydecole.capask4ui.ui.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.clydecole.capask4ui.R
import com.clydecole.capask4ui.ui.LocalCapAskColors

/**
 * `螢幕幀率` 區塊彈出視窗：選擇自動或面板支援的刷新率之一。
 *
 * 與 [UiScaleSection] 相同，選擇是**延後**的：點一段只會移動本地的 `pending` 選擇，
 * 值在彈出視窗關閉時才套用。這樣使用者還在彈出視窗內比較選項時，
 * 手機的顯示模式不會在底下切來切去。
 */
@Composable
internal fun RefreshRateSection(
    open: Boolean,
    options: List<Int>,
    selected: Int?,
    currentRefreshRate: Int?,
    onDismiss: (Int?) -> Unit,
) {
    val colors = LocalCapAskColors.current
    // 已提交的值改變時就重新填入，讓關閉的彈出視窗不會留下
    // 過期的待決選擇。
    var pending by remember(selected) { mutableStateOf(selected) }
    val autoLabel = stringResource(R.string.option_auto)

    SettingsSectionCard(
        open = open,
        title = stringResource(R.string.settings_refresh_rate),
        onDismiss = { onDismiss(pending) },
    ) {
        // 開頭的「自動」= null，代表要求最快的可用模式。
        val labels: List<Int?> = listOf<Int?>(null) + options
        SegmentSelector(
            options = labels,
            selectedIndex = labels.indexOf(pending).coerceAtLeast(0),
            label = { it?.toString() ?: autoLabel },
            onSelect = { pending = it },
        )
        Text(
            text = stringResource(
                R.string.refresh_rate_info,
                currentRefreshRate?.toString() ?: "-",
                options.joinToString(" / "),
            ),
            style = MaterialTheme.typography.bodySmall,
            color = colors.muted,
            modifier = Modifier.padding(top = 10.dp),
        )
    }
}
