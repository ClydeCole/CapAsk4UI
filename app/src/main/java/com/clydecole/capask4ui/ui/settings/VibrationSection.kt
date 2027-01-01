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
 * `震動` section popup: switches for segment / button / back-circle haptics, plus one switch
 * and duration slider for presses on the volume keys and the same pair for notifications.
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
                // 32dp segments + 4dp padding top/bottom = 40dp, matching the other previews.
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

/** Margin on both sides of the middle preview control. */
private val PreviewSideGap = 12.dp

/** Label on the left, [MotionToggle] on the right. */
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
 * Label on the left, a live try-it control in the middle, [MotionToggle] on the right. The
 * preview uses the real component, so it goes through the same haptics setting as normal use.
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
 * 震動時長 in milliseconds.
 *
 * Hand drawn, sitting straight on the card (no grey panel behind it): a hairline capsule with a
 * 1dp border, pale grey in front of the ball and white behind it, plus a round ball that grows
 * while held. Tapping a spot on the line **slides** the ball there; dragging tracks the finger;
 * letting go coasts and springs back, and buzzes for the duration that was just picked.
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
    // 1f = resting size. Grows while a finger is down, springs back to 1f on release.
    val press = remember { Animatable(1f) }
    // How far past the settled position the ball is drawn, in pixels. Always returns to 0.
    val coast = remember { Animatable(0f) }
    // Ball position 0..1 as drawn. Follows the finger while dragging and lags a tap, so a tap
    // on the line glides over instead of teleporting.
    val span = (range.last - range.first).toFloat()
    val fraction = ((value - range.first) / span).coerceIn(0f, 1f)
    val display = remember { Animatable(fraction) }
    var dragging by remember { mutableStateOf(false) }
    var trackWidth by remember { mutableStateOf(0f) }

    // External changes (恢復預設值, the other slider) still move the ball.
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
                        // Not direct calls: the pointer scope only allows pointer suspends.
                        scope.launch { coast.snapTo(0f) }
                        scope.launch {
                            press.animateTo(
                                targetValue = SliderPressedScale,
                                animationSpec = tween(SliderPressMillis),
                            )
                        }

                        // Kept locally: `value` from the composition is frozen inside this
                        // pointer scope, and the buzz below must use what was just released.
                        var released = valueAt(down.position.x)
                        onChange(released)
                        // Tap on the line: glide over, do not jump.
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
                            // A real drag must follow the finger, not glide after it.
                            scope.launch { display.snapTo(fractionAt(change.position.x)) }
                            change.consume()
                        }

                        dragging = false
                        // Feel what was just picked: buzz for exactly that many milliseconds.
                        Haptics.tick(context, released.toLong())

                        scope.launch {
                            press.animateTo(
                                targetValue = 1f,
                                // A calm spring, not a bounce: the ball just settles back.
                                animationSpec = spring(dampingRatio = 0.6f, stiffness = 420f),
                            )
                        }
                        // Finish on the step the finger let go of, never between two steps.
                        scope.launch {
                            display.animateTo(
                                targetValue = ((released - range.first) / span)
                                    .coerceIn(0f, 1f),
                                animationSpec = tween(SliderSlideMillis),
                            )
                        }

                        // Flick harder -> the ball runs further, then comes back.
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
            // The ball grows, the line does not: keep the track ends on the resting radius so
            // the hairline stays put while the ball is held.
            val ballRadius = radius * press.value
            val usable = (size.width - 2 * radius).coerceAtLeast(1f)
            val base = radius + usable * display.value
            val ballX = (base + coast.value).coerceIn(ballRadius, size.width - ballRadius)
            val centerY = size.height / 2f
            val track = SliderTrackHeight.toPx()
            val border = SliderTrackBorder.toPx()
            val start = Offset(radius, centerY)
            val end = Offset(size.width - radius, centerY)

            // One outlined capsule (border first, fills inside it) so the pale grey front and the
            // white back share a single edge instead of showing a seam. The white half is filled
            // first and the grey half painted over it, so the seam only ever sits under the ball.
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
 * 震動時長 slider geometry and feel. The ball's coast distance is
 * `release velocity * SliderCoastSeconds`, capped at [SliderCoastMaxFraction] of the track.
 */
private val SliderTouchHeight = 44.dp
private val SliderRadius = 9.dp
private val SliderTrackHeight = 3.dp
/** ~3px on this screen: the hairline is white, so it needs an edge to be visible. */
private val SliderTrackBorder = 1.dp
/** How long the ball takes to glide to a tapped spot (and to settle on a step). */
private const val SliderSlideMillis = 220
private const val SliderPressedScale = 1.35f
private const val SliderPressMillis = 90
private const val SliderCoastSeconds = 0.03f
private const val SliderCoastMaxFraction = 0.1f
private const val SliderCoastMillis = 120
private const val SliderCoastDamping = 0.65f
private const val SliderCoastStiffness = 180f

/** Both 震動時長 sliders share the range: 10–300ms in 5ms steps. */
private val VibrationMillisRange = 10..300
private const val VibrationMillisStep = 5
