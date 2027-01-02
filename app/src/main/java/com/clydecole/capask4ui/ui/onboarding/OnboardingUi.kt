package com.clydecole.capask4ui.ui.onboarding

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clydecole.capask4ui.ui.LocalCapAskColors

@Composable
internal fun OnboardingCard(
    iconContent: @Composable () -> Unit,
    title: String,
    body: String,
    content: @Composable () -> Unit,
) {
    val colors = LocalCapAskColors.current
    OnboardingCard(
        iconContent = iconContent,
        titleContent = {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        },
        bodyContent = {
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.muted,
            )
        },
        content = content,
    )
}

@Composable
internal fun OnboardingCard(
    iconContent: (@Composable () -> Unit)? = null,
    titleContent: @Composable () -> Unit,
    bodyContent: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    val colors = LocalCapAskColors.current

    // 每一頁都從標題底下展開內容、往下生長。展開在頁面的第一個 frame 就開始
    // （初始狀態已為 true），而不是晚一個 frame 才翻狀態，
    // 否則會先看到一張平面的卡片再開始動。
    val reveal = remember { MutableTransitionState(false) }
    reveal.targetState = true

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(colors.panel)
            .border(1.dp, colors.border, RoundedCornerShape(20.dp))
            .padding(20.dp),
    ) {
        if (iconContent != null) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.control),
                contentAlignment = Alignment.Center,
            ) {
                iconContent()
            }
            Spacer(modifier = Modifier.height(14.dp))
        }
        titleContent()
        // 標題與圖示不動；它們下方的一切從頂部裁切展開，讓卡片
        // 看起來像往下展開，而不是整張突然出現。
        AnimatedVisibility(
            visibleState = reveal,
            enter = expandVertically(
                animationSpec = tween(RevealMillis, easing = RevealEasing),
                expandFrom = Alignment.Top,
            ) + fadeIn(tween(RevealMillis, easing = RevealEasing)),
        ) {
            Column {
                Spacer(modifier = Modifier.height(8.dp))
                bodyContent()
                Spacer(modifier = Modifier.height(18.dp))
                content()
            }
        }
    }
}

/** [OnboardingCard] 44dp 方塊內的 22dp 字形。 */
@Composable
internal fun OnboardingTileIcon(icon: ImageVector) {
    Icon(
        imageVector = icon,
        contentDescription = null,
        modifier = Modifier.size(22.dp),
        tint = LocalCapAskColors.current.onControl,
    )
}

internal val LicenseTextStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontSize = 11.sp,
    lineHeight = 17.sp,
)

/**
 * 緩入緩出：由靜止開始、加速、中段最快，然後減速。
 * 刻意對稱（0.5, 0, 0.5, 1）— `FastOutSlowInEasing` 峰值太早，
 * 在短展開上會讀成「跳一下然後停」，而不是看得到的逐步展開。
 */
private val RevealEasing = CubicBezierEasing(0.5f, 0f, 0.5f, 1f)

/** 比 220ms 的步驟滑動稍長，否則曲線太快感受不到。 */
private const val RevealMillis = 260
