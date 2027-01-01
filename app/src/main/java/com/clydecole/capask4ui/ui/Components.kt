package com.clydecole.capask4ui.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clydecole.capask4ui.R
import com.clydecole.capask4ui.feedback.Haptics
import kotlinx.coroutines.launch
import kotlinx.coroutines.coroutineScope

/**
 * `Modifier.clickable` **without** an indication.
 *
 * This app's feedback is motion only, but plain `clickable` still draws the Material ripple,
 * which reads as a grey flash on light surfaces — invisible on the dark pill buttons, very
 * visible on the segmented selector. Use this for every tappable surface that is not a
 * [PillSurface] (which already has the press animation).
 */
@Composable
internal fun Modifier.noRippleClickable(
    enabled: Boolean = true,
    role: Role? = null,
    interactionSource: MutableInteractionSource? = null,
    onClick: () -> Unit,
): Modifier {
    // Always call `remember` in the same slot, whatever the caller passes.
    val fallback = remember { MutableInteractionSource() }
    val source = interactionSource ?: fallback
    return clickable(
        interactionSource = source,
        indication = null,
        enabled = enabled,
        role = role,
        onClick = onClick,
    )
}

/**
 * Pill button with motion-only feedback: one click plays a 90ms dip to 96% and springs
 * back. No tint, no ripple — that was removed on purpose.
 */
@Composable
private fun PillSurface(
    text: String,
    onClick: () -> Unit,
    containerColor: Color,
    contentColor: Color,
    borderColor: Color? = null,
    modifier: Modifier = Modifier,
    height: Dp = 48.dp,
    horizontalPadding: Dp = 20.dp,
    shape: Shape = RoundedCornerShape(100.dp),
    textStyle: TextStyle = MaterialTheme.typography.labelLarge,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingText: String? = null,
    enabled: Boolean = true,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scale = remember { Animatable(1f) }
    // Squash is applied on top of scale: the pill gets a touch wider and flatter, which
    // reads as a real "press" instead of a plain zoom.
    val squash = remember { Animatable(0f) }
    // Disabled is the only state that touches opacity; animate it so enabling a button
    // (e.g. 開始使用 after 橫幅 is confirmed) reads as a fade-in, not a jump.
    val surfaceAlpha by animateFloatAsState(
        targetValue = if (enabled) 1f else DisabledAlpha,
        animationSpec = tween(StatusMillis),
        label = "PillAlpha",
    )

    Box(
        modifier = modifier
            .height(height)
            .graphicsLayer {
                scaleX = scale.value * (1f + squash.value)
                scaleY = scale.value * (1f - squash.value)
                alpha = surfaceAlpha
            }
            .clip(shape)
            .background(containerColor, shape)
            .then(
                if (borderColor != null) Modifier.border(1.dp, borderColor, shape) else Modifier
            )
            .noRippleClickable(enabled = enabled, role = Role.Button) {
                Haptics.click(context, Haptics.ClickKind.Button)
                scope.launch {
                    coroutineScope {
                        launch {
                            scale.animateTo(
                                targetValue = PressedScale,
                                animationSpec = tween(DipMillis, easing = DipEasing),
                            )
                            scale.animateTo(targetValue = 1f, animationSpec = ReturnSpring)
                        }
                        launch {
                            squash.animateTo(
                                targetValue = SquashAmount,
                                animationSpec = tween(DipMillis, easing = DipEasing),
                            )
                            squash.animateTo(targetValue = 0f, animationSpec = ReturnSpring)
                        }
                    }
                }
                onClick()
            }
            .padding(horizontal = horizontalPadding),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            leadingIcon?.invoke()
            Text(text = text, style = textStyle, color = contentColor, maxLines = 1)
            if (trailingText != null) {
                Text(
                    text = trailingText,
                    style = textStyle,
                    color = contentColor,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * Switch with motion-only feedback: only the thumb slides. Material's `Switch` tints its
 * track and turns it green-ish when on, which is exactly the colour change the user rejected,
 * so this keeps one track colour and one thumb colour in both states.
 */
@Composable
internal fun MotionToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapAskColors.current
    val context = LocalContext.current
    val offset by animateDpAsState(
        targetValue = if (checked) ToggleTravel else 0.dp,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 550f),
        label = "ToggleThumb",
    )

    Box(
        modifier = modifier
            .size(width = MotionToggleWidth, height = ToggleHeight)
            .clip(RoundedCornerShape(100.dp))
            .background(colors.control)
            .border(1.dp, colors.border, RoundedCornerShape(100.dp))
            .noRippleClickable(role = Role.Switch) {
                Haptics.click(context, Haptics.ClickKind.Button)
                onCheckedChange(!checked)
            }
            .padding(TogglePadding),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .offset(x = offset)
                .size(ToggleThumb)
                .clip(CircleShape)
                .background(colors.primary),
        )
    }
}

internal val MotionToggleWidth = 52.dp
private val ToggleHeight = 30.dp
private val ToggleThumb = 22.dp
private val TogglePadding = 3.dp
private val ToggleTravel = MotionToggleWidth - TogglePadding * 2 - ToggleThumb

/**
 * Comes back a little too fast and overshoots ~2%, which is what makes the tap feel springy
 * rather than rubbery. Keep the damping low; a calm spring looks dead on a pill button.
 */
private val ReturnSpring = spring<Float>(
    dampingRatio = 0.36f,
    stiffness = 700f,
)

/** Fast start, slow finish — the finger is already gone, so the dip must feel immediate. */
private val DipEasing = FastOutLinearInEasing

/** How far the control shrinks during the click animation. */
private const val PressedScale = 0.95f

/** Extra horizontal stretch / vertical squash while pressed (fraction of size). */
private const val SquashAmount = 0.035f

/** How long the shrink takes; a click always plays this in full. */
private const val DipMillis = 70

/** Opacity of a control that cannot be tapped. */
private const val DisabledAlpha = 0.35f

/** White panel with a 1dp border and 16dp corners — the basic "card" of this app. */
@Composable
internal fun SectionCard(
    title: String = "",
    modifier: Modifier = Modifier,
    /**
     * Replaces the plain [title] when the heading itself has to animate (the 服務狀態 card
     * swaps to 「CapAsk 正在運行中」). Render the text with [SectionCardTitle] so both paths look
     * identical.
     */
    titleContent: (@Composable () -> Unit)? = null,
    /**
     * Optional edge-to-edge strip under the content, e.g. the 佔用空間 line of the 用戶日誌 card.
     * The tint and the 20dp side padding are applied here so all footers line up; the footer
     * supplies its own vertical padding.
     */
    footer: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LocalCapAskColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.panel)
            .border(1.dp, colors.border, RoundedCornerShape(16.dp)),
    ) {
        Column(
            modifier = Modifier.padding(
                start = 20.dp,
                end = 20.dp,
                top = 20.dp,
                // Without a footer the card keeps its usual 20dp bottom inset. With a footer
                // the strip sits right under the content, so the 20dp bottom would read as a
                // stray white gap (the last row already carries its own padding).
                bottom = if (footer == null) 20.dp else 0.dp,
            ),
        ) {
            if (titleContent != null || title.isNotEmpty()) {
                if (titleContent != null) {
                    titleContent()
                } else {
                    SectionCardTitle(title)
                }
                Spacer(modifier = Modifier.height(14.dp))
            }
            content()
        }
        if (footer != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.control.copy(alpha = 0.5f))
                    .padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 20.dp),
            ) {
                footer()
            }
        }
    }
}

/** A `SectionCard` heading. `internal` so an animating title can reuse the exact same style. */
@Composable
internal fun SectionCardTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
    )
}

@Composable
internal fun CardDivider() {
    val colors = LocalCapAskColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(colors.border),
    )
}

@Composable
internal fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier.fillMaxWidth(),
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingText: String? = null,
    enabled: Boolean = true,
) {
    val colors = LocalCapAskColors.current
    PillSurface(
        text = text,
        onClick = onClick,
        containerColor = colors.primary,
        contentColor = colors.onPrimary,
        modifier = modifier,
        leadingIcon = leadingIcon,
        trailingText = trailingText,
        enabled = enabled,
    )
}

@Composable
internal fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier.fillMaxWidth(),
    leadingIcon: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
) {
    val colors = LocalCapAskColors.current
    PillSurface(
        text = text,
        onClick = onClick,
        containerColor = colors.panel,
        contentColor = colors.onControl,
        borderColor = colors.border,
        modifier = modifier,
        leadingIcon = leadingIcon,
        enabled = enabled,
    )
}

/**
 * Destructive action (「恢復預設值」).
 *
 * Soft `dangerContainer` fill with `onDangerContainer` text, *not* a solid red block: next to
 * the near-black primary button a saturated red looked garish. The tinted pill still reads as
 * red in both themes (light #FDECEC / #B42318, dark #3A1D1F / #FCA5A5) without shouting.
 */
@Composable
internal fun DangerButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier.fillMaxWidth(),
    enabled: Boolean = true,
) {
    val colors = LocalCapAskColors.current
    PillSurface(
        text = text,
        onClick = onClick,
        containerColor = colors.dangerContainer,
        contentColor = colors.onDangerContainer,
        modifier = modifier,
        enabled = enabled,
    )
}

/** Full-width card-style button with red text (「恢復預設值」 on the settings page). */
@Composable
internal fun PanelDangerButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier.fillMaxWidth(),
) {
    val colors = LocalCapAskColors.current
    PillSurface(
        text = text,
        onClick = onClick,
        containerColor = colors.panel,
        contentColor = colors.onDangerContainer,
        borderColor = colors.border,
        modifier = modifier,
        height = 56.dp,
        shape = RoundedCornerShape(16.dp),
        textStyle = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
    )
}

/** Diameter of the round icon buttons (the settings 「返回」 arrow). */
internal val CircleButtonSize = 56.dp

/**
 * Round, icon-only button — the settings 「返回」 arrow.
 *
 * A circle on purpose: a lone arrow inside a wide pill reads as a button that lost its label.
 * Press feedback is the same motion-only squash + dip as [PillSurface] — no ripple, no colour
 * change, and the icon is drawn large so the target is obvious without text.
 */
@Composable
internal fun CircleIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    diameter: Dp = CircleButtonSize,
    /** `null` = the neutral control grey; pass `colors.panel` to match the cards. */
    containerColor: Color? = null,
    /** `null` = `onControl`. */
    contentColor: Color? = null,
    /** Drawn 1dp inside the edge, like the cards, so a white circle still has an outline. */
    borderColor: Color? = null,
    enabled: Boolean = true,
) {
    val colors = LocalCapAskColors.current
    val context = LocalContext.current
    val fill = containerColor ?: colors.control
    val tint = contentColor ?: colors.onControl
    val scope = rememberCoroutineScope()
    val scale = remember { Animatable(1f) }
    val squash = remember { Animatable(0f) }
    val surfaceAlpha by animateFloatAsState(
        targetValue = if (enabled) 1f else DisabledAlpha,
        animationSpec = tween(StatusMillis),
        label = "CircleButtonAlpha",
    )

    Box(
        modifier = modifier
            .size(diameter)
            .graphicsLayer {
                scaleX = scale.value * (1f + squash.value)
                scaleY = scale.value * (1f - squash.value)
                alpha = surfaceAlpha
            }
            .clip(CircleShape)
            .background(fill, CircleShape)
            .then(
                if (borderColor != null) Modifier.border(1.dp, borderColor, CircleShape) else Modifier
            )
            .noRippleClickable(enabled = enabled, role = Role.Button) {
                Haptics.click(context, Haptics.ClickKind.Back)
                scope.launch {
                    coroutineScope {
                        launch {
                            scale.animateTo(
                                targetValue = PressedScale,
                                animationSpec = tween(DipMillis, easing = DipEasing),
                            )
                            scale.animateTo(targetValue = 1f, animationSpec = ReturnSpring)
                        }
                        launch {
                            squash.animateTo(
                                targetValue = SquashAmount,
                                animationSpec = tween(DipMillis, easing = DipEasing),
                            )
                            squash.animateTo(targetValue = 0f, animationSpec = ReturnSpring)
                        }
                    }
                }
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            // ~26dp arrow in a 56dp circle: big enough to read at a glance, small enough to
            // keep a real touch margin around it.
            modifier = Modifier.size(diameter * 0.46f),
            tint = tint,
        )
    }
}

/** Small pill button, used for "設定", "返回" and inline actions. */
@Composable
internal fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null,
) {
    val colors = LocalCapAskColors.current
    PillSurface(
        text = text,
        onClick = onClick,
        containerColor = colors.panel,
        contentColor = colors.onControl,
        borderColor = colors.border,
        modifier = modifier,
        height = 40.dp,
        horizontalPadding = 16.dp,
        textStyle = MaterialTheme.typography.bodyMedium,
        leadingIcon = leadingIcon,
    )
}

/**
 * Text-only action (e.g. 「恢復預設值」). Still goes through [PillSurface] so it gets the same
 * press animation and **no** ripple — never revert it to `TextButton`.
 */
@Composable
internal fun PlainTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapAskColors.current
    PillSurface(
        text = text,
        onClick = onClick,
        containerColor = Color.Transparent,
        contentColor = colors.muted,
        modifier = modifier,
        height = 44.dp,
        horizontalPadding = 10.dp,
        textStyle = MaterialTheme.typography.bodySmall,
    )
}

/** Solid dark pill used for inline "立即開啟"-style actions. */
@Composable
internal fun ActionPill(text: String, onClick: () -> Unit) {
    val colors = LocalCapAskColors.current
    PillSurface(
        text = text,
        onClick = onClick,
        containerColor = colors.primary,
        contentColor = colors.onPrimary,
        modifier = Modifier,
        height = 36.dp,
        horizontalPadding = 14.dp,
        textStyle = MaterialTheme.typography.bodySmall.copy(
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
        ),
    )
}

@Composable
internal fun StatusPill(
    text: String,
    container: Color,
    content: Color,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(100.dp))
            .background(container)
            .padding(horizontal = 12.dp, vertical = 5.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = content,
        )
    }
}

/**
 * One line of the status card: state dot, label, state pill and an optional inline action
 * that disappears once the thing it opens is switched on.
 */
/**
 * One line of the status card: state dot, label, state pill and an optional inline action
 * that disappears once the thing it opens is switched on.
 *
 * Everything animates when the state flips: the dot cross-fades red → green, the pill pops
 * (scale + fade), and the action pill shrinks away instead of vanishing.
 */
@Composable
internal fun StatusRow(
    label: String,
    enabled: Boolean,
    enabledText: String? = null,
    disabledText: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val colors = LocalCapAskColors.current
    val onText = enabledText ?: stringResource(R.string.status_enabled)
    val offText = disabledText ?: stringResource(R.string.status_disabled)
    val dotColor by animateColorAsState(
        targetValue = if (enabled) colors.success else colors.danger,
        animationSpec = tween(StatusMillis),
        label = "StatusDotColor",
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(dotColor),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.weight(1f))
        AnimatedContent(
            targetState = enabled,
            transitionSpec = {
                (
                    fadeIn(tween(StatusMillis)) +
                        scaleIn(tween(StatusMillis), initialScale = 0.82f)
                    ).togetherWith(
                    fadeOut(tween(StatusMillis / 2)) +
                        scaleOut(tween(StatusMillis / 2), targetScale = 0.82f)
                )
            },
            label = "StatusPill",
        ) { isOn ->
            StatusPill(
                text = if (isOn) onText else offText,
                container = if (isOn) colors.successContainer else colors.dangerContainer,
                content = if (isOn) colors.onSuccessContainer else colors.onDangerContainer,
            )
        }
        AnimatedVisibility(
            visible = !enabled && actionLabel != null && onAction != null,
            enter = fadeIn(tween(StatusMillis)) +
                expandHorizontally(tween(StatusMillis), expandFrom = Alignment.End),
            exit = fadeOut(tween(StatusMillis / 2)) +
                shrinkHorizontally(tween(StatusMillis), shrinkTowards = Alignment.End),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(modifier = Modifier.width(8.dp))
                if (actionLabel != null && onAction != null) {
                    ActionPill(text = actionLabel, onClick = onAction)
                }
            }
        }
    }
}

/** Duration of the status row's state-change animation. */
private const val StatusMillis = 200

/** "1 開啟無障礙 → 2 允許通知 → 3 按音量鍵" strip. */
@Composable
internal fun StepStrip(steps: List<String>) {
    val colors = LocalCapAskColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        steps.forEachIndexed { index, step ->
            if (index > 0) {
                Text(
                    text = "→",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.muted,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
            StepChip(
                index = index + 1,
                label = step,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun StepChip(index: Int, label: String, modifier: Modifier = Modifier) {
    val colors = LocalCapAskColors.current
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(colors.control),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = index.toString(),
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                fontWeight = FontWeight.SemiBold,
                color = colors.onControl,
            )
        }
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Info row with a chevron; tapping it opens the settings screen. */
@Composable
internal fun ChevronRow(
    label: String,
    value: String,
    onClick: () -> Unit,
) {
    val colors = LocalCapAskColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .noRippleClickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            modifier = Modifier.widthIn(min = 52.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.muted,
        )
        Text(
            text = value,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = "›",
            style = MaterialTheme.typography.bodyLarge,
            color = colors.muted,
        )
    }
}

/** Tappable settings row: label on the left, current value and a chevron on the right. */
@Composable
internal fun SettingRow(
    label: String,
    value: String,
    onClick: () -> Unit,
) {
    val colors = LocalCapAskColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .noRippleClickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.weight(1f))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.muted,
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = "›",
            style = MaterialTheme.typography.bodyLarge,
            color = colors.muted,
        )
    }
}

/**
 * The test-notification control. One button expands into "正確通知 / 不正確通知" and
 * merges back into a single button afterwards.
 */
@Composable
internal fun TestNotificationSwitch(
    expanded: Boolean,
    onExpand: () -> Unit,
    onCorrect: () -> Unit,
    onIncorrect: () -> Unit,
) {
    AnimatedContent(
        targetState = expanded,
        transitionSpec = {
            (
                fadeIn(tween(200)) +
                    expandHorizontally(tween(240), expandFrom = Alignment.Start)
                ).togetherWith(
                fadeOut(tween(140)) +
                    shrinkHorizontally(tween(200), shrinkTowards = Alignment.Start)
            )
        },
        label = "TestNotificationSwitch",
    ) { isExpanded ->
        if (isExpanded) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SecondaryButton(
                    text = stringResource(R.string.test_correct_notification),
                    onClick = onCorrect,
                    modifier = Modifier.weight(1f),
                )
                SecondaryButton(
                    text = stringResource(R.string.test_incorrect_notification),
                    onClick = onIncorrect,
                    modifier = Modifier.weight(1f),
                )
            }
        } else {
            SecondaryButton(
                text = stringResource(R.string.test_send_notification),
                onClick = onExpand,
                modifier = Modifier.fillMaxWidth(),
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Notifications,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = LocalCapAskColors.current.onControl,
                    )
                },
            )
        }
    }
}
