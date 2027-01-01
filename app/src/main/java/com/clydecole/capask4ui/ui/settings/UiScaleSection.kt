package com.clydecole.capask4ui.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.clydecole.capask4ui.R

/**
 * `縮放` section popup: picks how large the whole app UI is drawn (75%–125%).
 *
 * Unlike the other sections this one is **deferred**: tapping a segment only moves the local
 * `pending` selection, and the value is handed to [onDismiss] when the popup closes. That way
 * the page behind the popup does not resize while the user is still comparing percentages.
 */
@Composable
internal fun UiScaleSection(
    open: Boolean,
    selected: Int,
    options: List<Int>,
    onDismiss: (Int) -> Unit,
) {
    // Re-seeded whenever the committed value changes (or after reopening), so a dismissed
    // popup never leaves a stale pending choice behind.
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
