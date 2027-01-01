package com.clydecole.capask4ui.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.clydecole.capask4ui.R
import com.clydecole.capask4ui.config.KeyAction
import com.clydecole.capask4ui.config.KeyBinding
import com.clydecole.capask4ui.config.KeyBindings
import com.clydecole.capask4ui.feedback.Haptics
import com.clydecole.capask4ui.ui.CardDivider
import com.clydecole.capask4ui.ui.LocalCapAskColors
import com.clydecole.capask4ui.ui.MotionToggle
import com.clydecole.capask4ui.ui.MotionToggleWidth
import com.clydecole.capask4ui.ui.ScaledDensity
import com.clydecole.capask4ui.ui.labelRes

/**
 * `按鍵綁定` section popup: the six volume-key gestures, each with a switch and the action
 * selector that grows open when it is on, plus the 雙擊間隔 selector while a double press is
 * actually bound.
 */
@Composable
internal fun KeyBindingsSection(
    open: Boolean,
    bindings: KeyBindings,
    onChange: (KeyBindings) -> Unit,
    onDismiss: () -> Unit,
) {
    // Keyed on open: when the popup closes (and on the next open) the measured reveal height
    // must start fresh at 0, otherwise a previous expanded state leaves a stale value that
    // shifts the collapsed opening position.
    val revealHeight = remember(open) { RevealHeight() }
    SettingsSectionCard(
        open = open,
        title = stringResource(R.string.settings_key_bindings),
        onDismiss = onDismiss,
        // The 雙擊間隔 block grows out of the bottom: keep the card top and rows above it
        // still instead of recentering the whole popup.
        anchorTopOnResize = true,
        revealedHeightPx = { revealHeight.px },
    ) {
        Text(
            text = stringResource(R.string.key_bindings_description),
            style = MaterialTheme.typography.bodySmall,
            color = LocalCapAskColors.current.muted,
        )
        Spacer(modifier = Modifier.height(14.dp))

        KeyBindingGroup(
            title = stringResource(R.string.volume_up),
            short = bindings.shortUp,
            long = bindings.longUp,
            double = bindings.doubleUp,
            onShort = { onChange(bindings.copy(shortUp = it)) },
            onLong = { onChange(bindings.copy(longUp = it)) },
            onDouble = { onChange(bindings.copy(doubleUp = it)) },
        )

        Spacer(modifier = Modifier.height(6.dp))
        CardDivider()
        Spacer(modifier = Modifier.height(10.dp))

        KeyBindingGroup(
            title = stringResource(R.string.volume_down),
            short = bindings.shortDown,
            long = bindings.longDown,
            double = bindings.doubleDown,
            onShort = { onChange(bindings.copy(shortDown = it)) },
            onLong = { onChange(bindings.copy(longDown = it)) },
            onDouble = { onChange(bindings.copy(doubleDown = it)) },
        )

        Spacer(modifier = Modifier.height(12.dp))
        // 雙擊間隔 only exists while a 雙擊 gesture is actually bound: an interval for a
        // gesture that cannot fire is noise. Everything sits in one Column because
        // RevealBlock's AnimatedVisibility stacks loose siblings on top of each other.
        RevealBlock(
            visible = bindings.doubleUp.enabled || bindings.doubleDown.enabled,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints)
                        revealHeight.px = placeable.height
                        layout(placeable.width, placeable.height) {
                            placeable.place(0, 0)
                        }
                    },
            ) {
                CardDivider()
                Spacer(modifier = Modifier.height(16.dp))
                DoublePressIntervalControl(
                    value = bindings.doublePressMillis,
                    onSelect = { onChange(bindings.copy(doublePressMillis = it)) },
                )
            }
        }
    }
}

/**
 * One 音量+/音量− group inside the 按鍵綁定 card: three gestures, each a switch plus the action
 * selector that grows open when it is on.
 */
@Composable
private fun KeyBindingGroup(
    title: String,
    short: KeyBinding,
    long: KeyBinding,
    double: KeyBinding,
    onShort: (KeyBinding) -> Unit,
    onLong: (KeyBinding) -> Unit,
    onDouble: (KeyBinding) -> Unit,
) {
    Text(
        text = title,
        style = MaterialTheme.typography.bodySmall,
        fontWeight = FontWeight.SemiBold,
        color = LocalCapAskColors.current.muted,
        modifier = Modifier.padding(bottom = 2.dp),
    )
    GestureRow(
        label = stringResource(R.string.gesture_short_press),
        binding = short,
        onChange = onShort,
    )
    GestureRow(
        label = stringResource(R.string.gesture_long_press),
        binding = long,
        onChange = onLong,
    )
    GestureRow(
        label = stringResource(R.string.gesture_double_press),
        binding = double,
        onChange = onDouble,
    )
}

/** Buzz for "your 500ms hold landed" — deliberately tiny, it is a hint, not an alarm. */
private const val HintVibrationMillis = 25L

/** Measured height of the bottom 雙擊間隔 reveal, written during its layout pass. */
private class RevealHeight {
    var px: Int = 0
}

/**
 * Width of the three-segment mode selector that sits between the label and the switch.
 * 144dp keeps ~40dp per segment (「XML」 and 「截圖」 fit); it grows by one switch width,
 * capped at the space left between the label text and the switch on narrow screens.
 */
private val InlineSelectorWidth = 144.dp

/** Gap between the selector and the switch. */
private val SelectorSwitchGap = 10.dp

/** Visual gap so the selector stops just before the label text. */
private val SelectorLabelClearance = 8.dp

/** The explanation bubble is a floating window, so it needs its own width. */
private val HintBubbleWidth = 300.dp

/** A row is 52dp; the selector is shorter, so the row height never changes with the switch. */
private val GestureRowHeight = 52.dp

/**
 * One gesture: `短按  [XML|截圖|空]  (switch)`.
 *
 * The selector sits **between** the label and the switch so switching a gesture on cannot
 * change the row's height — the keys popup keeps its shape, and the 雙擊間隔 block below never
 * jumps under the finger.
 */
@Composable
private fun GestureRow(
    label: String,
    binding: KeyBinding,
    onChange: (KeyBinding) -> Unit,
) {
    val context = LocalContext.current
    // The mode whose explanation bubble is up. Held, not toggled: it appears while the finger
    // is down and goes away as soon as it lifts.
    var hintAction by remember { mutableStateOf(KeyAction.XML) }
    var hintVisible by remember { mutableStateOf(false) }

    val density = LocalDensity.current
    val labelStyle = MaterialTheme.typography.bodyLarge
    val textMeasurer = rememberTextMeasurer()
    // Measured synchronously so the selector can stop at the label's exact edge without a
    // one-frame squeeze of the text.
    val labelWidth = remember(label, labelStyle, density, textMeasurer) {
        with(density) {
            textMeasurer.measure(text = label, style = labelStyle).size.width.toDp()
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val desiredSelectorWidth = InlineSelectorWidth + MotionToggleWidth
        val maxSelectorWidth = maxWidth - labelWidth - SelectorLabelClearance -
            SelectorSwitchGap - MotionToggleWidth
        val selectorWidth = desiredSelectorWidth
            .coerceAtMost(maxSelectorWidth)
            .coerceAtLeast(0.dp)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(GestureRowHeight),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                modifier = Modifier.weight(1f),
                style = labelStyle,
                color = MaterialTheme.colorScheme.onSurface,
            )
            AnimatedVisibility(
                visible = binding.enabled,
                enter = expandHorizontally(expandFrom = Alignment.Start) + fadeIn(),
                exit = shrinkHorizontally(shrinkTowards = Alignment.Start) + fadeOut(),
            ) {
                KeyActionSelector(
                    selected = binding.action,
                    onSelect = {
                        hintVisible = false
                        onChange(binding.copy(action = it))
                    },
                    onLongPress = { action ->
                        // Only the mode that is actually selected can explain itself; the
                        // others are one tap away and need no legend.
                        if (action == binding.action) {
                            if (Haptics.isEnabled(Haptics.ClickKind.Segment)) {
                                Haptics.tick(context, HintVibrationMillis)
                            }
                            hintAction = action
                            hintVisible = true
                        }
                    },
                    onPressEnd = { hintVisible = false },
                    modifier = Modifier.width(selectorWidth),
                )
            }
            Spacer(modifier = Modifier.width(SelectorSwitchGap))
            MotionToggle(
                checked = binding.enabled,
                onCheckedChange = {
                    hintVisible = false
                    onChange(binding.copy(enabled = it))
                },
            )
        }

        // A bubble, not a block: it floats over the rows above and disappears on release, so
        // asking "what does this mode do?" never moves the popup's content.
        if (hintVisible) {
            HintBubble { ActionHint(hintAction) }
        }
    }
}

/**
 * What one [KeyAction] does, in the words of the people who use it. Shown only while the
 * selected mode is held, so the 按鍵綁定 popup does not carry six legends nobody reads.
 */
@Composable
private fun ActionHint(action: KeyAction) {
    val colors = LocalCapAskColors.current
    val hintRes = when (action) {
        KeyAction.XML -> R.string.key_action_xml_hint
        KeyAction.SCREENSHOT -> R.string.key_action_screenshot_hint
        KeyAction.NONE -> R.string.key_action_none_hint
    }
    val hint = stringResource(hintRes)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.control)
            .border(1.dp, colors.border, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(
            text = hint,
            style = MaterialTheme.typography.bodySmall,
            color = colors.onControl,
        )
    }
}

/**
 * Floating bubble for [ActionHint]. A `Popup` (not a child of the row) on purpose: it must
 * cover the rows above without being clipped by the popup's scroll container, and it must not
 * take part in layout at all.
 */
@Composable
private fun HintBubble(content: @Composable () -> Unit) {
    val gapPx = with(LocalDensity.current) { 8.dp.roundToPx() }
    val provider = remember(gapPx) {
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize,
            ): IntOffset {
                // Centred on the row, sitting just above it, then kept inside the window.
                val x = (anchorBounds.center.x - popupContentSize.width / 2)
                    .coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0))
                val y = (anchorBounds.top - popupContentSize.height - gapPx).coerceAtLeast(0)
                return IntOffset(x, y)
            }
        }
    }
    Popup(
        popupPositionProvider = provider,
        // Never focusable: the finger is still holding a segment in the dialog below.
        properties = PopupProperties(focusable = false),
    ) {
        ScaledDensity {
            Box(modifier = Modifier.width(HintBubbleWidth)) {
                content()
            }
        }
    }
}

@Composable
private fun KeyActionSelector(
    selected: KeyAction,
    onSelect: (KeyAction) -> Unit,
    onLongPress: ((KeyAction) -> Unit)? = null,
    onPressEnd: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val options = KeyAction.entries
    val labels = options.map { stringResource(it.labelRes()) }
    SegmentSelector(
        options = options,
        selectedIndex = options.indexOf(selected).coerceAtLeast(0),
        label = { labels[options.indexOf(it)] },
        onSelect = onSelect,
        onLongPress = onLongPress,
        onPressEnd = onPressEnd,
        modifier = modifier,
    )
}

@Composable
private fun DoublePressIntervalControl(value: Int, onSelect: (Int) -> Unit) {
    val colors = LocalCapAskColors.current
    // Everything sits in one Column: `AnimatedVisibility` (RevealBlock) stacks overlapping at
    // the same origin, so loose siblings would put the selector on top of the label row.
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.double_press_interval),
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
            )
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = "$value ms",
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
            )
        }
        // 12dp, not 8: at 8 the label row and the selector read as one block and the thumb
        // looked glued to the text above it.
        Spacer(modifier = Modifier.height(12.dp))

        val options = KeyBindings.DOUBLE_PRESS_OPTIONS
        SegmentSelector(
            options = options,
            selectedIndex = options.indexOf(value).coerceAtLeast(0),
            label = { "$it" },
            onSelect = onSelect,
        )
    }
}
