package com.clydecole.capask4ui.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.clydecole.capask4ui.R
import com.clydecole.capask4ui.feedback.Haptics
import com.clydecole.capask4ui.ui.LocalCapAskColors
import com.clydecole.capask4ui.ui.PillButton
import com.clydecole.capask4ui.ui.ScaledDensity
import com.clydecole.capask4ui.ui.noRippleClickable
import kotlin.math.abs

/**
 * The extra setting that belongs to a switch: it grows open when the switch is on and shrinks
 * away when it is off, so turning the switch on visibly earns the user something.
 *
 * **Pass exactly one child.** `AnimatedVisibility` measures every child with the same
 * constraints and places them all at (0,0), so two loose siblings would render on top of each
 * other (the 雙擊間隔 label ended up under its own selector). Wrap the content in a `Column`.
 */
@Composable
internal fun RevealBlock(visible: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(
            animationSpec = tween(RevealMillis),
            expandFrom = Alignment.Top,
        ) + fadeIn(tween(RevealMillis)),
        exit = shrinkVertically(
            animationSpec = tween(RevealMillis),
            shrinkTowards = Alignment.Top,
        ) + fadeOut(tween(RevealExitMillis)),
    ) {
        content()
    }
}

/**
 * A section's popup: the same card language as the rest of the app, floating over the settings
 * page. It closes on scrim tap, back gesture or the 完成 pill, and its body scrolls — the
 * 按鍵綁定 popup alone is taller than any phone screen.
 *
 * Rendering nothing while [open] is false lets the caller keep the popup next to the entry it
 * belongs to instead of hoisting every section's body up to the top of the screen.
 *
 * When [anchorTopOnResize] is true the card's top edge stays where it opened while its content
 * height changes, so a section revealed at the bottom grows downward instead of recentering
 * the whole card and moving the content above it. [revealedHeightPx] is the height of that
 * bottom reveal when it is currently composed; it lets an already-expanded popup open at the
 * same top position it would have had while collapsed.
 */
@Composable
internal fun SettingsSectionCard(
    open: Boolean,
    title: String,
    onDismiss: () -> Unit,
    anchorTopOnResize: Boolean = false,
    revealedHeightPx: () -> Int = { 0 },
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!open) return

    val colors = LocalCapAskColors.current
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val scale by animateFloatAsState(
        targetValue = if (shown) 1f else 0.92f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 380f),
        label = "SectionScale",
    )
    val alpha by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(HintFadeMillis),
        label = "SectionAlpha",
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            // Handle the IME inset ourselves (imePadding below), exactly like the page does.
            decorFitsSystemWindows = false,
        ),
    ) {
        ScaledDensity {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding(),
            ) {
                // A tap on the dim area closes the popup. A Compose dialog only cancels touches
                // *outside its window*, and this window is full screen, so the scrim needs its own
                // click handler. The card below consumes its own taps, so tapping empty space
                // inside it (e.g. under the last row) keeps it open.
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .noRippleClickable(onClick = onDismiss),
                )
                SectionCardPlacement(
                    anchorTopOnResize = anchorTopOnResize,
                    revealedHeightPx = revealedHeightPx,
                ) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .heightIn(max = maxHeight * 0.86f)
                            .pointerInput(Unit) { detectTapGestures(onTap = {}) }
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                this.alpha = alpha
                            },
                        shape = RoundedCornerShape(20.dp),
                        color = colors.panel,
                        border = BorderStroke(1.dp, colors.border),
                    ) {
                        Column(modifier = Modifier.padding(vertical = 18.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = title,
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                PillButton(
                                    text = stringResource(R.string.action_done),
                                    onClick = onDismiss,
                                )
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                            Column(
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .verticalScroll(rememberScrollState())
                                    .padding(horizontal = 20.dp),
                                content = content,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Places the section card centered when it opens. With [anchorTopOnResize] the opening top
 * edge is kept as the card grows/shrinks; it only gives way upward if growth would otherwise
 * push the card past the bottom edge of the dialog.
 */
@Composable
private fun SectionCardPlacement(
    anchorTopOnResize: Boolean,
    revealedHeightPx: () -> Int,
    content: @Composable () -> Unit,
) {
    // Plain holder (not state): written once from the measure pass and read on later passes,
    // so a height animation does not trigger extra recompositions.
    val anchor = remember(anchorTopOnResize) { TopAnchor() }
    Layout(
        modifier = Modifier.fillMaxSize(),
        content = { content() },
    ) { measurables, constraints ->
        val placeable = measurables.first().measure(
            constraints.copy(minWidth = 0, minHeight = 0)
        )
        val centeredTop = ((constraints.maxHeight - placeable.height) / 2).coerceAtLeast(0)
        val top = if (!anchorTopOnResize) {
            centeredTop
        } else {
            val openedTop = anchor.topPx ?: run {
                // If the popup opens with the bottom reveal already shown, center the card as
                // if that reveal were not there so its top matches the collapsed position.
                val collapsedHeight =
                    (placeable.height - revealedHeightPx()).coerceAtLeast(0)
                ((constraints.maxHeight - collapsedHeight) / 2)
                    .coerceAtLeast(0)
                    .also { anchor.topPx = it }
            }
            openedTop.coerceAtMost((constraints.maxHeight - placeable.height).coerceAtLeast(0))
        }
        layout(constraints.maxWidth, constraints.maxHeight) {
            placeable.place(
                x = ((constraints.maxWidth - placeable.width) / 2).coerceAtLeast(0),
                y = top,
            )
        }
    }
}

private class TopAnchor {
    var topPx: Int? = null
}

/**
 * Horizontal segmented selector: one neutral thumb slides to the chosen segment.
 *
 * The selection is shown by **movement only** — one text colour in both states, because the
 * user explicitly rejected colour changes on tap. That is also why the thumb is `control` and
 * not `primary`: a dark thumb would force white text, i.e. a colour change.
 *
 * [onLongPress] is optional and only the 按鍵綁定 action selector passes it: holding a segment
 * reveals what it does, and [onPressEnd] takes it away again on release. `combinedClickable`
 * with a null `indication` keeps the no-ripple rule.
 *
 * Sliding across segments ticks the vibrator once for every newly reached option, so the
 * finger gets a confirmation at each stop without a buzz for staying inside the same segment.
 */
@Composable
internal fun <T> SegmentSelector(
    options: List<T>,
    selectedIndex: Int,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    onLongPress: ((T) -> Unit)? = null,
    onPressEnd: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    segmentHeight: Dp = RateSegmentHeight,
) {
    val colors = LocalCapAskColors.current
    val context = LocalContext.current

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(100.dp))
            .border(1.dp, colors.border, RoundedCornerShape(100.dp))
            .padding(RateSelectorPadding),
    ) {
        val count = options.size
        val itemWidth = (maxWidth - RateGap * (count - 1)) / count
        /** Distance from one segment's left edge to the next one's, in dp and in pixels. */
        val stepWidth = itemWidth + RateGap
        val stepPx = with(LocalDensity.current) { stepWidth.toPx() }
        val thumbOffset by animateDpAsState(
            targetValue = stepWidth * selectedIndex,
            // Slight bounce on arrival: fast enough to feel instant, soft enough to read
            // as one continuous slide rather than a jump.
            animationSpec = spring(
                dampingRatio = RateThumbDamping,
                stiffness = RateThumbStiffness,
            ),
            label = "SegmentThumbOffset",
        )
        // The drag handler below is a long-lived pointer coroutine: it must never hold a
        // stale `onSelect` (the caller closes over the current binding) or a stale option list.
        val currentOnSelect by rememberUpdatedState(onSelect)
        val currentOptions by rememberUpdatedState(options)
        val currentSelectedIndex by rememberUpdatedState(selectedIndex)
        val currentOnPressEnd by rememberUpdatedState(onPressEnd)
        // Set while the finger is sliding. The per-segment click reads it so a fast flick
        // cannot end with the *old* segment being clicked on release (the child handles the
        // up event before this parent does, so consumption alone is not enough).
        var dragging by remember { mutableStateOf(false) }

        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .width(itemWidth)
                .height(segmentHeight)
                .clip(RoundedCornerShape(100.dp))
                .background(colors.control),
        )

        Row(
            modifier = Modifier
                // Press and slide: the selection follows the finger across the segments, so
                // picking 120 Hz out of five is one gesture instead of a tap per try. The
                // per-segment clickable still owns taps and the 500ms hold; this only takes
                // over once the finger has moved past touch slop horizontally.
                .pointerInput(count, stepPx) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        // Start at the committed option: sliding inside it must not tick, and
                        // the first tick is for reaching a different one.
                        var index = currentSelectedIndex
                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change =
                                    event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    // Released (or cancelled): this is the end of the gesture.
                                    // If we were sliding, eat the up so the segment's own click
                                    // cannot fire on top of the selection we just made.
                                    if (dragging) change.consume()
                                    break
                                }
                                // Someone else took the gesture — the segment's 500ms hold, or
                                // the popup's scroll. Keep waiting for the release (the hint
                                // bubble is dismissed from the `finally`), but never slide.
                                if (change.isConsumed) continue
                                val dx = change.position.x - down.position.x
                                val dy = change.position.y - down.position.y
                                if (!dragging &&
                                    abs(dx) > viewConfiguration.touchSlop &&
                                    abs(dx) > abs(dy)
                                ) {
                                    dragging = true
                                }
                                if (!dragging) continue
                                val next = (change.position.x / stepPx)
                                    .toInt()
                                    .coerceIn(0, count - 1)
                                if (next != index) {
                                    index = next
                                    currentOnSelect(currentOptions[next])
                                    Haptics.click(context, Haptics.ClickKind.Segment)
                                }
                                change.consume()
                            }
                        } finally {
                            // A pointer coroutine that is cancelled must not leave the flag
                            // stuck, or every later tap would be swallowed.
                            dragging = false
                            // Release = the explanation bubble goes away.
                            currentOnPressEnd?.invoke()
                        }
                    }
                },
            horizontalArrangement = Arrangement.spacedBy(RateGap),
        ) {
            options.forEachIndexed { index, option ->
                val interaction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(segmentHeight)
                        .clip(RoundedCornerShape(100.dp))
                        // No ripple: tapping a segment must not flash grey. A long press is
                        // how 按鍵綁定 asks "what does this mode do?".
                        .combinedClickable(
                            interactionSource = interaction,
                            indication = null,
                            role = Role.Button,
                            // Our own 25ms buzz below is the confirmation; Compose's built-in
                            // long-press haptic would double it.
                            hapticFeedbackEnabled = false,
                            onLongClick = onLongPress?.let { press ->
                                { if (!dragging) press(option) }
                            },
                            // A slide that started here but ended elsewhere must not snap the
                            // selection back to this segment on release.
                            onClick = {
                                if (!dragging) {
                                    Haptics.click(context, Haptics.ClickKind.Segment)
                                    onSelect(option)
                                }
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label(option),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (index == selectedIndex) {
                            FontWeight.SemiBold
                        } else {
                            FontWeight.Normal
                        },
                        // One colour for every segment, selected or not.
                        color = colors.onControl,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

internal const val HintFadeMillis = 160
private const val RevealMillis = 220
private const val RevealExitMillis = 140

private val RateSelectorPadding = 4.dp
private val RateGap = 4.dp
private val RateSegmentHeight = 38.dp
private const val RateThumbDamping = 0.75f
private const val RateThumbStiffness = 380f
