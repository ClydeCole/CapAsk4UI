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
 * **沒有**指示效果的 `Modifier.clickable`。
 *
 * 本 App 的回饋以動效為主，但一般 `clickable` 仍會畫出 Material ripple，
 * 在淺色表面上像一道灰閃 — 深色 Pill 按鈕上看不出來，分段選擇器上卻非常明顯。
 * 所有不是 [PillSurface]（已有按壓動畫）的可點擊表面都應使用這個。
 */
@Composable
internal fun Modifier.noRippleClickable(
    enabled: Boolean = true,
    role: Role? = null,
    interactionSource: MutableInteractionSource? = null,
    onClick: () -> Unit,
): Modifier {
    // 無論呼叫端傳什麼，都要在同一個 slot 呼叫 `remember`。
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
 * 只有動效回饋的 Pill 按鈕：點一下會播 90ms 縮到 96% 再彈回。
 * 沒有變色、沒有 ripple — 那是刻意移除的。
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
    // 在縮放之上再套用壓扁：pill 會稍微變寬變扁，
    // 讀起來像真正的「按壓」而不是單純縮放。
    val squash = remember { Animatable(0f) }
    // 停用是唯一會動到透明度的狀態；用動畫呈現，讓啟用按鈕
    // （例如確認橫幅後的「開始使用」）是淡入而不是跳變。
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
 * 只有動效回饋的開關：只有滑塊會移動。Material 的 `Switch` 會替軌道染色、
 * 開啟時變偏綠，那正是使用者否決的顏色變化，所以這個開關在兩種狀態下
 * 都維持同一種軌道顏色與同一種滑塊顏色。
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
 * 回彈稍微偏快並過衝約 2%，讓點擊感覺有彈性而不是軟綿綿。
 * 阻尼保持低；太冷靜的彈簧在 pill 按鈕上會像死掉一樣。
 */
private val ReturnSpring = spring<Float>(
    dampingRatio = 0.36f,
    stiffness = 700f,
)

/** 快起慢收 — 手指已經離開了，所以下壓必須感覺即時。 */
private val DipEasing = FastOutLinearInEasing

/** 點擊動畫中控制項縮小的幅度。 */
private const val PressedScale = 0.95f

/** 按壓時額外的水平拉伸／垂直壓扁（佔尺寸比例）。 */
private const val SquashAmount = 0.035f

/** 縮小持續的時間；一次點擊一定會完整播完。 */
private const val DipMillis = 70

/** 無法點擊的控制項透明度。 */
private const val DisabledAlpha = 0.35f

/** 白底面板，1dp 邊框與 16dp 圓角 — 本 App 的基本「卡片」。 */
@Composable
internal fun SectionCard(
    title: String = "",
    modifier: Modifier = Modifier,
    /**
     * 當標題本身需要動畫時取代單純的 [title]（服務狀態卡片會換成「CapAsk 正在運行中」）。
     * 文字用 [SectionCardTitle] 繪製，讓兩條路徑外觀一致。
     */
    titleContent: (@Composable () -> Unit)? = null,
    /**
     * 內容下方選填的滿版區塊，例如用戶日誌卡片的「佔用空間」那行。
     * 底色與 20dp 左右內距在這裡套用，讓所有頁尾對齊；頁尾自行提供上下內距。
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
                // 沒有頁尾時卡片維持平常的 20dp 底部內距。有頁尾時
                // 區塊緊貼內容下方，若再加 20dp 底部會變成
                // 多出來的白色空隙（最後一列已自帶內距）。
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

/** `SectionCard` 的標題。設為 `internal` 讓有動畫的標題能重用完全相同的樣式。 */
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
 * 破壞性動作（「恢復預設值」）。
 *
 * 用柔和的 `dangerContainer` 底色配 `onDangerContainer` 文字，*不是*實心紅塊：
 * 放在近黑色的主按鈕旁邊，飽和紅顯得太刺眼。這個上色的 pill 在兩種主題下
 * 仍看得出是紅色（淺色 #FDECEC / #B42318，深色 #3A1D1F / #FCA5A5），又不會太搶眼。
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

/** 全寬卡片風格按鈕、紅字（設定頁的「恢復預設值」）。 */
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

/** 圓形圖示按鈕的直徑（設定頁的「返回」箭頭）。 */
internal val CircleButtonSize = 56.dp

/**
 * 圓形純圖示按鈕 — 設定頁的「返回」箭頭。
 *
 * 刻意做成圓形：寬 pill 裡只有一個箭頭會像少了標籤的按鈕。
 * 按壓回饋與 [PillSurface] 相同，只有壓扁 + 下壓的動效 — 沒有 ripple、沒有變色，
 * 圖示畫得夠大，不用文字也能看出是可點的目標。
 */
@Composable
internal fun CircleIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    diameter: Dp = CircleButtonSize,
    /** `null` = 中性的控制項灰色；傳 `colors.panel` 可與卡片一致。 */
    containerColor: Color? = null,
    /** `null` = `onControl`。 */
    contentColor: Color? = null,
    /** 像卡片一樣畫在邊緣內縮 1dp，讓白色圓形仍有外框。 */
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
            // 56dp 圓形內約 26dp 的箭頭：大到一眼能看清，又小到
            // 周圍保有實際的觸控邊距。
            modifier = Modifier.size(diameter * 0.46f),
            tint = tint,
        )
    }
}

/** 小型 pill 按鈕，用於「設定」、「返回」與行內動作。 */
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
 * 純文字動作（例如「恢復預設值」）。仍然經過 [PillSurface]，所以有相同的按壓動畫
 * 且**沒有** ripple — 絕不要改回 `TextButton`。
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

/** 實心深色 pill，用於行內「立即開啟」類動作。 */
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
 * 狀態卡片的一行：狀態圓點、標籤、狀態 pill，以及選填的行內動作
 * （它開啟的東西一開啟後就會消失）。
 */
/**
 * 狀態卡片的一行：狀態圓點、標籤、狀態 pill，以及選填的行內動作
 * （它開啟的東西一開啟後就會消失）。
 *
 * 狀態翻轉時所有東西都有動畫：圓點由紅交叉淡入到綠、pill 彈出（縮放 + 淡入），
 * 動作 pill 則是縮小消失而不是直接不見。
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

/** 狀態列狀態變化動畫的持續時間。 */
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

/** 帶箭頭的資訊列；點擊會開啟設定頁。 */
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

/** 可點的設定列：左邊標籤，右邊目前值與箭頭。 */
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
 * 測試通知控制項。一顆按鈕會展開成「正確通知 / 不正確通知」，
 * 之後再合併回單一按鈕。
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
