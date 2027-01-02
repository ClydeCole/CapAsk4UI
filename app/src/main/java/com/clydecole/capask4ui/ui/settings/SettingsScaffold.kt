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
 * 附屬於某個開關的額外設定：開關開啟時展開、關閉時收合，
 * 讓開啟開關確實能讓使用者看到多出東西。
 *
 * **只能傳一個子節點。** `AnimatedVisibility` 會用相同限制量測每個子節點，
 * 並全部放在 (0,0)，所以兩個分散的兄弟節點會疊在一起
 * （雙擊間隔標籤就曾跑到自己的選擇器底下）。請把內容包在 `Column` 裡。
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
 * 區塊的彈出視窗：與 App 其餘部分相同的卡片語言，浮在設定頁上方。
 * 點遮罩、返回手勢或按完成 pill 都會關閉，內容可捲動 — 光是按鍵綁定彈出視窗
 * 就比任何手機螢幕都高。
 *
 * [open] 為 false 時什麼都不畫，讓呼叫端可以把彈出視窗留在對應入口旁邊，
 * 不必把每個區塊的內容都提到畫面頂端。
 *
 * [anchorTopOnResize] 為 true 時，卡片頂緣會在內容高度改變時停在開啟的位置，
 * 讓底部展開的區塊往下長，而不是把整張卡片重新置中、連帶移動上方內容。
 * [revealedHeightPx] 是目前已 compose 的底部展開區高度；它讓已展開的彈出視窗
 * 能以收合時相同的頂端位置開啟。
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
            // 自己處理 IME inset（下方用 imePadding），與頁面的做法完全相同。
            decorFitsSystemWindows = false,
        ),
    ) {
        ScaledDensity {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding(),
            ) {
                // 點變暗區域會關閉彈出視窗。Compose 對話框只會取消
                // *視窗外面*的觸控，而這個視窗是全螢幕，所以遮罩需要自己的點擊處理。
                // 下方卡片會消耗自己的點擊，因此點卡片內的空白處
                // （例如最後一列下方）會保持開啟。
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
 * 開啟時把區塊卡片置中。啟用 [anchorTopOnResize] 時，卡片放大／縮小時
 * 會保留開啟時的頂緣；只有在成長會把卡片推超過對話框底部時才往上讓位。
 */
@Composable
private fun SectionCardPlacement(
    anchorTopOnResize: Boolean,
    revealedHeightPx: () -> Int,
    content: @Composable () -> Unit,
) {
    // 普通持有者（不是 state）：在量測階段寫入一次，之後的階段讀取，
    // 讓高度動畫不會觸發多餘的 recomposition。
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
                // 若彈出視窗開啟時底部展開區已經顯示，就以沒有該展開區的方式置中卡片，
                // 讓它的頂端與收合時的位置一致。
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
 * 水平分段選擇器：一個中性滑塊滑到選中的分段。
 *
 * 選擇只以**移動**表示 — 兩種狀態用同一種文字顏色，因為使用者明確否決了
 * 點擊時的顏色變化。這也是滑塊用 `control` 而非 `primary` 的原因：
 * 深色滑塊會逼得文字變白，也就是顏色變化。
 *
 * [onLongPress] 是選填的，只有按鍵綁定的動作選擇器會傳：按住某段會顯示它做什麼，
 * 放開時由 [onPressEnd] 收回。`combinedClickable` 搭配 null `indication` 維持無 ripple 規則。
 *
 * 滑過各分段時，每個新到達的選項會震動一次，讓手指在每一站都有確認，
 * 停在同一個分段內則不會震。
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
        /** 一個分段左緣到下一個分段左緣的距離，以 dp 與像素表示。 */
        val stepWidth = itemWidth + RateGap
        val stepPx = with(LocalDensity.current) { stepWidth.toPx() }
        val thumbOffset by animateDpAsState(
            targetValue = stepWidth * selectedIndex,
            // 抵達時帶一點彈性：快到感覺即時，柔到讀起來像
            // 一次連續滑動而不是跳躍。
            animationSpec = spring(
                dampingRatio = RateThumbDamping,
                stiffness = RateThumbStiffness,
            ),
            label = "SegmentThumbOffset",
        )
        // 下方的拖曳處理器是長命的指標協程：絕不能持有
        // 過期的 `onSelect`（呼叫端 closure 綁著目前的綁定）或過期的選項清單。
        val currentOnSelect by rememberUpdatedState(onSelect)
        val currentOptions by rememberUpdatedState(options)
        val currentSelectedIndex by rememberUpdatedState(selectedIndex)
        val currentOnPressEnd by rememberUpdatedState(onPressEnd)
        // 手指滑動時設定。每個分段的 click 會讀取它，讓快速滑動不會在放開時
        // 反而點到*舊的*分段（子節點比這個父節點先處理 up 事件，
        // 所以只靠消耗事件不夠）。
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
                // 按住並滑動：選擇跟著手指在分段間移動，所以從五個選項裡挑 120 Hz
                // 是一個手勢，而不是每試一次點一下。每個分段的 clickable 仍負責點擊與
                // 500ms 長按；這裡只在
                // 手指水平移動超過 touch slop 後才接手。
                .pointerInput(count, stepPx) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        // 從已提交的選項開始：在它裡面滑動不能震，第一次震動
                        // 是到達不同選項時。
                        var index = currentSelectedIndex
                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change =
                                    event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    // 放開（或取消）：這是手勢的結束。
                                    // 若剛才在滑動，就吃掉 up，讓分段自己的 click
                                    // 不能在我們剛做的選擇之上又觸發。
                                    if (dragging) change.consume()
                                    break
                                }
                                // 別人拿走了手勢 — 分段的 500ms 長按，或彈出視窗的捲動。
                                // 繼續等放開（提示氣泡會在
                                // `finally` 關掉），但絕不滑動。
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
                            // 被取消的指標協程不能讓旗標卡住，
                            // 否則之後每次點擊都會被吃掉。
                            dragging = false
                            // 放開 = 說明氣泡消失。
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
                        // 沒有 ripple：點分段不能閃灰。長按是
                        // 按鍵綁定詢問「這個模式做什麼？」的方式。
                        .combinedClickable(
                            interactionSource = interaction,
                            indication = null,
                            role = Role.Button,
                            // 下方我們自己的 25ms 震動就是確認；Compose 內建的
                            // 長按觸覺會讓它變兩次。
                            hapticFeedbackEnabled = false,
                            onLongClick = onLongPress?.let { press ->
                                { if (!dragging) press(option) }
                            },
                            // 從這裡開始但在別處結束的滑動，放開時不能把選擇
                            // 拉回這個分段。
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
                        // 每個分段都用同一種顏色，無論是否選中。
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
