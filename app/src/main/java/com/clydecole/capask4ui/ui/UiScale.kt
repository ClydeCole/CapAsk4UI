package com.clydecole.capask4ui.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.Density

/**
 * The density after applying the 縮放 setting, computed once at the App root.
 *
 * `Dialog` and `Popup` windows create their own AndroidComposeView, whose built-in
 * `LocalDensity` shadows the activity root's override — so their content would stay at 100%.
 * Carrying the already-scaled density through this custom local survives into those windows;
 * [ScaledDensity] re-provides it as [LocalDensity] inside each dialog/popup wrapper.
 */
internal val LocalScaledDensity = staticCompositionLocalOf<Density?> { null }

/**
 * Re-applies the root's scaled density and chosen-language resources inside a dialog or popup
 * window. Those windows shadow both `LocalDensity` and `LocalResources`/`LocalConfiguration`
 * with their own context, so the custom locals carried from the root are re-provided here.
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
