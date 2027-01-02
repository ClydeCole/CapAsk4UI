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
 * `按鍵綁定` 區塊彈出視窗：六個音量鍵手勢，每個都有開關與開啟時展開的動作選擇器，
 * 另外在真的有綁定雙擊時顯示雙擊間隔選擇器。
 */
@Composable
internal fun KeyBindingsSection(
    open: Boolean,
    bindings: KeyBindings,
    onChange: (KeyBindings) -> Unit,
    onDismiss: () -> Unit,
) {
    // 以開啟狀態為 key：彈出視窗關閉時（以及下次開啟時）量到的展開高度必須歸零，
    // 否則上一次展開的狀態會留下舊值，
    // 讓收合時的開啟位置偏移。
    val revealHeight = remember(open) { RevealHeight() }
    SettingsSectionCard(
        open = open,
        title = stringResource(R.string.settings_key_bindings),
        onDismiss = onDismiss,
        // 雙擊間隔區塊從底部長出：保持卡片頂端與上方各列不動，
        // 不要讓整個彈出視窗重新置中。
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
        // 雙擊間隔只在真的有綁定雙擊手勢時存在：對一個無法觸發的手勢設定間隔只是雜訊。
        // 全部放在同一個 Column，因為 RevealBlock 的 AnimatedVisibility
        // 會把分散的兄弟節點疊在一起。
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
 * 按鍵綁定卡片內的一個音量+／音量−群組：三個手勢，每個都有開關與開啟時展開的動作選擇器。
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

/** 為「你的 500ms 長按已成立」震動 — 刻意很小，只是提示，不是警報。 */
private const val HintVibrationMillis = 25L

/** 底部雙擊間隔展開區的量測高度，在其 layout 階段寫入。 */
private class RevealHeight {
    var px: Int = 0
}

/**
 * 位於標籤與開關之間的三段模式選擇器寬度。144dp 讓每段約 40dp
 * （「XML」與「截圖」放得下）；它會再加一個開關寬度，在窄螢幕上
 * 以標籤文字與開關之間剩餘的空間為上限。
 */
private val InlineSelectorWidth = 144.dp

/** 選擇器與開關之間的間距。 */
private val SelectorSwitchGap = 10.dp

/** 視覺間距，讓選擇器剛好停在標籤文字之前。 */
private val SelectorLabelClearance = 8.dp

/** 說明氣泡是浮動視窗，所以需要自己的寬度。 */
private val HintBubbleWidth = 300.dp

/** 一列高 52dp；選擇器較矮，所以列高不會隨開關改變。 */
private val GestureRowHeight = 52.dp

/**
 * 一個手勢：`短按  [XML|截圖|空]  (開關)`。
 *
 * 選擇器位於標籤與開關**之間**，所以開啟手勢不會改變列高 —
 * 按鍵彈出視窗維持形狀，下方的雙擊間隔區塊也不會在手指底下跳動。
 */
@Composable
private fun GestureRow(
    label: String,
    binding: KeyBinding,
    onChange: (KeyBinding) -> Unit,
) {
    val context = LocalContext.current
    // 目前顯示說明氣泡的模式。按住而非切換：手指按下時出現，
    // 一放開就消失。
    var hintAction by remember { mutableStateOf(KeyAction.XML) }
    var hintVisible by remember { mutableStateOf(false) }

    val density = LocalDensity.current
    val labelStyle = MaterialTheme.typography.bodyLarge
    val textMeasurer = rememberTextMeasurer()
    // 同步量測，讓選擇器能停在標籤的精確邊緣，不會有
    // 一格擠壓文字的情況。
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
                        // 只有實際選中的模式能解釋自己；其他模式點一下就到，
                        // 不需要圖例。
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

        // 是氣泡，不是區塊：它浮在上方各列之上、放開就消失，
        // 所以問「這個模式做什麼？」永遠不會移動彈出視窗的內容。
        if (hintVisible) {
            HintBubble { ActionHint(hintAction) }
        }
    }
}

/**
 * 一個 [KeyAction] 做什麼，用使用者看得懂的話說。只在按住選中模式時顯示，
 * 讓按鍵綁定彈出視窗不必帶著六段沒人看的圖例。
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
 * [ActionHint] 的浮動氣泡。刻意使用 `Popup`（不是列的子公司）：它必須蓋住上方各列
 * 又不被彈出視窗的捲動容器裁切，而且完全不能參與 layout。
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
                // 以列為中心、停在列正上方，再限制在視窗內。
                val x = (anchorBounds.center.x - popupContentSize.width / 2)
                    .coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0))
                val y = (anchorBounds.top - popupContentSize.height - gapPx).coerceAtLeast(0)
                return IntOffset(x, y)
            }
        }
    }
    Popup(
        popupPositionProvider = provider,
        // 永不取得焦點：手指還按著下方對話框裡的一段。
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
    // 全部放在同一個 Column：`AnimatedVisibility`（RevealBlock）會從同一原點疊放，
    // 分散的兄弟節點會讓選擇器蓋在標籤列上。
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
        // 用 12dp 而非 8：8 時標籤列與選擇器看起來像同一塊，滑塊
        // 像黏在上方文字上。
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
