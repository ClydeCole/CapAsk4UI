package com.clydecole.capask4ui.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.clydecole.capask4ui.R

/**
 * `縮放` 區塊彈出視窗：選擇整個 App UI 的繪製大小（75%–125%）。
 *
 * 與其他區塊不同，這裡是**延後**的：點一段只會移動本地的 `pending` 選擇，
 * 值在彈出視窗關閉時交給 [onDismiss]。這樣使用者還在比較百分比時，
 * 後方頁面不會跟著縮放。
 */
@Composable
internal fun UiScaleSection(
    open: Boolean,
    selected: Int,
    options: List<Int>,
    onDismiss: (Int) -> Unit,
) {
    // 已提交的值改變時（或重新開啟後）就重新填入，讓關閉的
    // 彈出視窗不會留下過期的待決選擇。
    var pending by remember(selected) { mutableStateOf(selected) }

    SettingsSectionCard(
        open = open,
        title = stringResource(R.string.settings_scale),
        onDismiss = { onDismiss(pending) },
    ) {
        SegmentSelector(
            options = options,
            selectedIndex = options.indexOf(pending).coerceAtLeast(0),
            label = { "$it%" },
            onSelect = { pending = it },
        )
    }
}
