package com.clydecole.capask4ui.ui.settings

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.clydecole.capask4ui.R
import com.clydecole.capask4ui.config.SettingsStore
import com.clydecole.capask4ui.feedback.Haptics
import com.clydecole.capask4ui.ui.CardDivider
import com.clydecole.capask4ui.ui.CircleIconButton
import com.clydecole.capask4ui.ui.LocalCapAskColors
import com.clydecole.capask4ui.ui.MotionToggle
import com.clydecole.capask4ui.ui.PillButton
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * `震動` 區塊彈出視窗：分段／按鈕／返回圓鈕觸覺的開關，加上音量鍵按壓的一組開關與
 * 時長滑桿，以及通知的相同一組。
 */
@Composable
internal fun VibrationSection(
    open: Boolean,
    vibration: SettingsStore.VibrationSettings,
    onChange: (SettingsStore.VibrationSettings) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalCapAskColors.current
    val previewOptions = listOf(
        stringResource(R.string.vibration_preview_option_1),
        stringResource(R.string.vibration_preview_option_2),
        stringResource(R.string.vibration_preview_option_3),
    )
    var previewIndex by remember { mutableStateOf(0) }

    SettingsSectionCard(
        open = open,
        title = stringResource(R.string.settings_vibration),
        onDismiss = onDismiss,
    ) {
        HapticToggleRow(
            label = stringResource(R.string.vibration_segment),
            checked = vibration.onSegment,
            onCheckedChange = { onChange(vibration.copy(onSegment = it)) },
        ) {
            SegmentSelector(
                options = previewOptions,
                selectedIndex = previewIndex,
                label = { it },
                onSelect = { previewIndex = previewOptions.indexOf(it) },
                modifier = Modifier.fillMaxWidth(),
                // 32dp 分段 + 上下各 4dp 內距 = 40dp，與其他預覽一致。
                segmentHeight = 32.dp,
            )
        }
        HapticToggleRow(
            label = stringResource(R.string.vibration_button),
            checked = vibration.onButton,
            onCheckedChange = { onChange(vibration.copy(onButton = it)) },
        ) {
            PillButton(text = stringResource(R.string.vibration_preview_button), onClick = {})
        }
        HapticToggleRow(
            label = stringResource(R.string.vibration_back),
            checked = vibration.onBack,
            onCheckedChange = { onChange(vibration.copy(onBack = it)) },
        ) {
            CircleIconButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.action_back),
                onClick = {},
                diameter = 40.dp,
                containerColor = colors.panel,
                contentColor = colors.onControl,
                borderColor = colors.border,
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        CardDivider()
        Spacer(modifier = Modifier.height(8.dp))
        ToggleRow(
            label = stringResource(R.string.vibration_trigger),
            checked = vibration.onTrigger,
            onCheckedChange = { onChange(vibration.copy(onTrigger = it)) },
        )
        RevealBlock(visible = vibration.onTrigger) {
            DurationControl(
                value = vibration.triggerMillis,
                range = VibrationMillisRange,
                step = VibrationMillisStep,
                onChange = { onChange(vibration.copy(triggerMillis = it)) },
            )
        }
        ToggleRow(
            label = stringResource(R.string.vibration_notification),
            checked = vibration.onNotification,
            onCheckedChange = { onChange(vibration.copy(onNotification = it)) },
        )
        RevealBlock(visible = vibration.onNotification) {
            DurationControl(
                value = vibration.notificationMillis,
                range = VibrationMillisRange,
                step = VibrationMillisStep,
                onChange = { onChange(vibration.copy(notificationMillis = it)) },
            )
        }
    }
}

/** 中間預覽控制項兩側的邊距。 */
private val PreviewSideGap = 12.dp

/** 左邊標籤，右邊 [MotionToggle]。 */
@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        MotionToggle(checked = checked, onCheckedChange = onCheckedChange)
    }
}

/**
 * 左邊標籤，中間可實際試按的控制項，右邊 [MotionToggle]。
 * 預覽使用真正的元件，所以它與正常使用走同一套觸覺設定。
 */
@Composable
private fun HapticToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    preview: @Composable () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.width(PreviewSideGap))
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.Center,
        ) {
            preview()
        }
        Spacer(modifier = Modifier.width(PreviewSideGap))
        MotionToggle(checked = checked, onCheckedChange = onCheckedChange)
    }
}

/**
 * 震動時長（毫秒）。
 *
 * 手繪，直接放在卡片上（後面沒有灰色面板）：1dp 邊框的細線膠囊，
 * 滑塊前方淡灰、後方白色，加上按住時會變大的圓形滑塊。
 * 點線上的位置會讓滑塊**滑**過去；拖曳會跟著手指；放開會滑行並彈回，
 * 同時以剛選定的時長震動。
 */
@Composable
private fun DurationControl(
    value: Int,
    range: IntRange,
    step: Int,
    onChange: (Int) -> Unit,
) {
    val colors = LocalCapAskColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // 1f = 靜止大小。手指按下時變大，放開時彈回 1f。
    val press = remember { Animatable(1f) }
    // 滑塊畫在靜止位置之外多遠（像素）。永遠會回到 0。
    val coast = remember { Animatable(0f) }
    // 滑塊實際繪製的位置 0..1。拖曳時跟著手指，點擊時會落後一點，
    // 所以點線上時是滑過去而不是瞬移。
    val span = (range.last - range.first).toFloat()
    val fraction = ((value - range.first) / span).coerceIn(0f, 1f)
    val display = remember { Animatable(fraction) }
    var dragging by remember { mutableStateOf(false) }
    var trackWidth by remember { mutableStateOf(0f) }

    // 外部變更（恢復預設值、另一條滑桿）仍會移動滑塊。
    LaunchedEffect(fraction) {
        if (!dragging && display.value != fraction) {
            display.animateTo(fraction, tween(SliderSlideMillis, easing = FastOutSlowInEasing))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.vibration_duration),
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

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(SliderTouchHeight)
                .onSizeChanged { trackWidth = it.width.toFloat() }
                .pointerInput(range, step) {
                    awaitEachGesture {
                        val radius = SliderRadius.toPx()
                        val usable = (trackWidth - 2 * radius).coerceAtLeast(1f)
                        fun fractionAt(x: Float): Float = ((x - radius) / usable).coerceIn(0f, 1f)
                        fun valueAt(x: Float): Int =
                            snapToStep(range.first + fractionAt(x) * span, range, step)

                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        dragging = true
                        // 不能直接呼叫：指標作用域只允許指標相關的 suspend。
                        scope.launch { coast.snapTo(0f) }
                        scope.launch {
                            press.animateTo(
                                targetValue = SliderPressedScale,
                                animationSpec = tween(SliderPressMillis),
                            )
                        }

                        // 存在本地：composition 的 `value` 在這個指標作用域內是凍結的，
                        // 下方的震動必須使用剛放開的值。
                        var released = valueAt(down.position.x)
                        onChange(released)
                        // 點線上的位置：滑過去，不要跳。
                        scope.launch {
                            display.animateTo(
                                targetValue = fractionAt(down.position.x),
                                animationSpec = tween(
                                    SliderSlideMillis,
                                    easing = FastOutSlowInEasing,
                                ),
                            )
                        }

                        val velocity = VelocityTracker()
                        velocity.addPosition(down.uptimeMillis, down.position)
                        drag(down.id) { change ->
                            velocity.addPosition(change.uptimeMillis, change.position)
                            released = valueAt(change.position.x)
                            onChange(released)
                            // 真正的拖曳必須跟著手指，不能滑在它後面。
                            scope.launch { display.snapTo(fractionAt(change.position.x)) }
                            change.consume()
                        }

                        dragging = false
                        // 感受剛選的值：就以該毫秒數震動。
                        Haptics.tick(context, released.toLong())

                        scope.launch {
                            press.animateTo(
                                targetValue = 1f,
                                // 平靜的彈簧，不是彈跳：滑塊只是穩穩回位。
                                animationSpec = spring(dampingRatio = 0.6f, stiffness = 420f),
                            )
                        }
                        // 停在手指放開時的步進值，絕不停在兩步之間。
                        scope.launch {
                            display.animateTo(
                                targetValue = ((released - range.first) / span)
                                    .coerceIn(0f, 1f),
                                animationSpec = tween(SliderSlideMillis),
                            )
                        }

                        // 甩得越用力 -> 滑塊跑得越遠，再回來。
                        val limit = trackWidth * SliderCoastMaxFraction
                        val run = (velocity.calculateVelocity().x * SliderCoastSeconds)
                            .coerceIn(-limit, limit)
                        if (abs(run) > 1f) {
                            scope.launch {
                                coast.animateTo(
                                    targetValue = run,
                                    animationSpec = tween(
                                        SliderCoastMillis,
                                        easing = FastOutSlowInEasing,
                                    ),
                                )
                                coast.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(
                                        dampingRatio = SliderCoastDamping,
                                        stiffness = SliderCoastStiffness,
                                    ),
                                )
                            }
                        }
                    }
                },
        ) {
            val radius = SliderRadius.toPx()
            // 滑塊會變大，線不會：軌道兩端維持靜止半徑，
            // 讓細線在按住滑塊時保持不動。
            val ballRadius = radius * press.value
            val usable = (size.width - 2 * radius).coerceAtLeast(1f)
            val base = radius + usable * display.value
            val ballX = (base + coast.value).coerceIn(ballRadius, size.width - ballRadius)
            val centerY = size.height / 2f
            val track = SliderTrackHeight.toPx()
            val border = SliderTrackBorder.toPx()
            val start = Offset(radius, centerY)
            val end = Offset(size.width - radius, centerY)

            // 一個外框膠囊（先畫邊框，再畫內部填色），讓淡灰前段與白色後段
            // 共用同一條邊，不會出現接縫。白色半邊先填，再在上面畫灰色半邊，
            // 所以接縫只會落在滑塊底下。
            drawLine(
                color = colors.border,
                start = start,
                end = end,
                strokeWidth = track + border * 2,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = colors.trackBack,
                start = start,
                end = end,
                strokeWidth = track,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = colors.trackFront,
                start = start,
                end = Offset(ballX, centerY),
                strokeWidth = track,
                cap = StrokeCap.Round,
            )
            drawCircle(
                color = colors.primary,
                radius = ballRadius,
                center = Offset(ballX, centerY),
            )
        }
    }
}

private fun snapToStep(raw: Float, range: IntRange, step: Int): Int {
    val snapped = ((raw - range.first) / step).roundToInt() * step + range.first
    return snapped.coerceIn(range.first, range.last)
}

/**
 * 震動時長滑桿的幾何與手感。滑塊的滑行距離是
 * `release velocity * SliderCoastSeconds`，上限為軌道的 [SliderCoastMaxFraction]。
 */
private val SliderTouchHeight = 44.dp
private val SliderRadius = 9.dp
private val SliderTrackHeight = 3.dp
/** 在這個螢幕上約 3px：細線是白色的，需要邊緣才看得見。 */
private val SliderTrackBorder = 1.dp
/** 滑塊滑到點擊位置（以及落定到某個步進）所需的時間。 */
private const val SliderSlideMillis = 220
private const val SliderPressedScale = 1.35f
private const val SliderPressMillis = 90
private const val SliderCoastSeconds = 0.03f
private const val SliderCoastMaxFraction = 0.1f
private const val SliderCoastMillis = 120
private const val SliderCoastDamping = 0.65f
private const val SliderCoastStiffness = 180f

/** 兩條震動時長滑桿共用範圍：10–300ms，每 5ms 一步。 */
private val VibrationMillisRange = 10..300
private const val VibrationMillisStep = 5
