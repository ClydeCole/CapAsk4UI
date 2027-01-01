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
 * `螢幕幀率` section popup: picks 自動 or one of the panel's refresh rates.
 *
 * Like [UiScaleSection], the choice is **deferred**: tapping a segment only moves the local
 * `pending` selection, and the value is applied when the popup closes. That keeps the phone's
 * display mode from switching under the user while they compare options inside the popup.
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
    // Re-seeded whenever the committed value changes, so a dismissed popup never leaves a
    // stale pending choice behind.
    var pending by remember(selected) { mutableStateOf(selected) }
    val autoLabel = stringResource(R.string.option_auto)

    SettingsSectionCard(
        open = open,
        title = stringResource(R.string.settings_refresh_rate),
        onDismiss = { onDismiss(pending) },
    ) {
        // Leading 「自動」 = null, which asks for the fastest mode available.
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
