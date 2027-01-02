package com.clydecole.capask4ui.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.Density

/**
 * 套用縮放設定後的 density，在 App 根層計算一次。
 *
 * `Dialog` 與 `Popup` 視窗會建立自己的 AndroidComposeView，其內建的
 * `LocalDensity` 會遮蔽 Activity 根層的覆寫 — 所以它們的內容會停在 100%。
 * 透過這個自訂 local 帶入已縮放的 density，就能延續到那些視窗；
 * [ScaledDensity] 會在每個對話框／彈出視窗包裝內重新提供為 [LocalDensity]。
 */
internal val LocalScaledDensity = staticCompositionLocalOf<Density?> { null }

/**
 * 在對話框或彈出視窗內重新套用根層的縮放 density 與選定語言的資源。
 * 那些視窗會用自己的 context 遮蔽 `LocalDensity` 與 `LocalResources`/`LocalConfiguration`，
 * 所以從根層帶來的自訂 local 會在這裡重新提供。
 */
@Composable
internal fun ScaledDensity(content: @Composable () -> Unit) {
    val scaled = LocalScaledDensity.current
    val appResources = LocalAppResources.current
    if (scaled == null && appResources == null) {
        content()
    } else {
        val density = scaled ?: LocalDensity.current
        val resources = appResources ?: LocalResources.current
        val configuration = appResources?.configuration ?: LocalConfiguration.current
        CompositionLocalProvider(
            LocalDensity provides density,
            LocalResources provides resources,
            LocalConfiguration provides configuration,
            content = content,
        )
    }
}
