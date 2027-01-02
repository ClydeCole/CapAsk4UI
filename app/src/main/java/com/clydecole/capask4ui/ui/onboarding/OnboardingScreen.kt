package com.clydecole.capask4ui.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clydecole.capask4ui.R
import com.clydecole.capask4ui.config.UiLanguage
import com.clydecole.capask4ui.ui.CapAskTheme
import com.clydecole.capask4ui.ui.LocalCapAskColors
import com.clydecole.capask4ui.ui.PrimaryButton
import com.clydecole.capask4ui.ui.SecondaryButton

/**
 * 四頁首次引導：介面語言、Apache 2.0 授權、通知權限、橫幅通知。
 *
 * 第 1 頁選擇介面語言並立即套用。第 2 頁是 Apache 2.0 聲明：其核取方塊是唯一的前進方式，
 * 所以授權文字隨 APK 一同散布，完全符合 Apache 2.0 的要求（聲明 + 條文隨每份副本散布）。
 *
 * 第 3 頁要求執行期通知權限；第 4 頁說明橫幅通知並連到控制它的系統頁面。
 * 導覽位於底部固定列（「上一頁」／「下一頁」），讓各頁共用同一個移動方式。
 */
@Composable
fun OnboardingScreen(
    step: Int,
    uiLanguage: UiLanguage,
    licenseAccepted: Boolean,
    notificationsGranted: Boolean,
    bannerOn: Boolean,
    onLanguageChange: (UiLanguage) -> Unit,
    onLicenseChange: (Boolean) -> Unit,
    onRequestPermission: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onConfirmBanner: () -> Unit,
    onAdvance: () -> Unit,
    onBack: () -> Unit,
    onFinish: () -> Unit,
) {
    CapAskTheme {
        val colors = LocalCapAskColors.current

        // 自動前進只發生一次。沒有這個旗標，回到權限頁時會因為權限已授予
        // 而立刻又往前跳。
        var autoAdvanced by rememberSaveable { mutableStateOf(false) }
        LaunchedEffect(step, notificationsGranted) {
            if (step == StepPermission && notificationsGranted && !autoAdvanced) {
                autoAdvanced = true
                onAdvance()
            }
        }

        // 在後續任何一頁按系統返回都會回到上一頁，而不是離開 App。
        BackHandler(enabled = step > 0) { onBack() }

        /** 目前頁面是否允許前進。 */
        val canAdvance = when (step) {
            StepLicense -> licenseAccepted
            StepBanner -> bannerOn
            else -> true
        }

        /** 與底部列相同的行為，讓滑動與點擊效果一致。 */
        val next: () -> Unit = {
            when (step) {
                StepLanguage -> onAdvance()
                // 第 2 頁受核取方塊限制；停用的按鈕已經擋住點擊，這裡
                // 也讓滑動不能跳過授權頁。
                StepLicense -> if (licenseAccepted) onAdvance()
                // 尚未授予：第一次嘗試會請求權限，下一次就繼續前進。
                StepPermission -> if (notificationsGranted) onAdvance() else onRequestPermission()
                else -> onFinish()
            }
        }

        // 滑動在畫面上任何位置都有效，包含背景 — 不只限於卡片。
        // 右滑返回、左滑前進，兩者都不能越過授權門檻。
        val swipe = Modifier.pointerInput(step, notificationsGranted, licenseAccepted) {
            var dragged = 0f
            detectHorizontalDragGestures(
                onDragStart = { dragged = 0f },
                onDragEnd = {
                    if (dragged > SwipeBackPx && step > 0) onBack()
                    if (dragged < -SwipeBackPx && step < StepBanner) next()
                    dragged = 0f
                },
            ) { _, delta ->
                dragged += delta
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background)
                .then(swipe),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(colors.glow, colors.background),
                        )
                    )
            )

            Column(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        // 背景與光暈維持滿版；只有內容有內距。
                        .statusBarsPadding()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.weight(1f),
                        )
                        StepDots(current = step, total = TotalSteps)
                    }

                    AnimatedContent(
                        targetState = step,
                        transitionSpec = {
                            val spec = tween<IntOffset>(
                                StepMillis,
                                easing = FastOutSlowInEasing,
                            )
                            val sign = if (targetState > initialState) 1 else -1
                            // 明確指定沒有尺寸動畫的 ContentTransform：每一頁都在標題下
                            // 自己展開內容，若有尺寸轉場會把展開裁切在
                            // 開始前量到的高度。
                            ContentTransform(
                                targetContentEnter = slideInHorizontally(spec) { sign * it / 5 } +
                                    fadeIn(tween(StepMillis)),
                                initialContentExit = fadeOut(tween(StepMillis / 2)) +
                                    slideOutHorizontally(spec) { -sign * it / 5 },
                                sizeTransform = null,
                            )
                        },
                        label = "OnboardingStep",
                    ) { current ->
                        when (current) {
                            StepLanguage -> LanguageStep(
                                selected = uiLanguage,
                                onSelect = onLanguageChange,
                            )

                            StepLicense -> LicenseStep(
                                accepted = licenseAccepted,
                                onAcceptedChange = onLicenseChange,
                            )

                            StepPermission -> PermissionStep(
                                granted = notificationsGranted,
                                onRequest = onRequestPermission,
                            )

                            else -> BannerStep(
                                bannerOn = bannerOn,
                                onOpenNotificationSettings = onOpenNotificationSettings,
                                onConfirmBanner = onConfirmBanner,
                            )
                        }
                    }
                }

                NavigationBar(
                    step = step,
                    nextEnabled = canAdvance,
                    onPrevious = onBack,
                    onNext = next,
                )
            }
        }
    }
}

/**
 * 底部固定列：左邊是上一頁（從第 2 頁起），右邊是下一頁／開始使用。
 *
 * 「上一頁」不會突然出現 — 它的 weight 與透明度都有動畫，所以單一寬按鈕
 * 會明顯分裂成兩顆，換頁時再合併回來。
 */
@Composable
private fun NavigationBar(
    step: Int,
    nextEnabled: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
) {
    val backFraction by animateFloatAsState(
        targetValue = if (step > 0) 1f else 0f,
        animationSpec = tween(BarMillis, easing = FastOutSlowInEasing),
        label = "BackButtonFraction",
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp * backFraction),
    ) {
        if (backFraction > 0.01f) {
            SecondaryButton(
                text = stringResource(R.string.onboarding_previous),
                onClick = onPrevious,
                modifier = Modifier
                    .weight(backFraction)
                    .graphicsLayer { alpha = backFraction },
            )
        }
        // 使用者確認橫幅之前最後一頁不能完成，否則
        // App 會默默永遠不彈出答案。授權頁也以同樣方式設門檻。
        PrimaryButton(
            text = if (step == StepBanner) {
                stringResource(R.string.onboarding_start)
            } else {
                stringResource(R.string.onboarding_next)
            },
            onClick = onNext,
            modifier = Modifier.weight(1f),
            enabled = nextEnabled,
        )
    }
}

/** 右側的圓點指示器，加上「1/4」計數。 */
@Composable
private fun StepDots(current: Int, total: Int) {
    val colors = LocalCapAskColors.current
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(total) { index ->
            val active = index <= current
            Box(
                modifier = Modifier
                    .size(if (index == current) 9.dp else 7.dp)
                    .clip(CircleShape)
                    .background(if (active) colors.primary else colors.border),
            )
        }
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = "${current + 1}/$total",
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
            color = colors.muted,
        )
    }
}

private const val StepLanguage = 0
private const val StepLicense = 1
private const val StepPermission = 2
private const val StepBanner = 3
private const val TotalSteps = 4

private const val StepMillis = 220

/** 底部列分裂／合併動畫。 */
private const val BarMillis = 170

/** 水平滑動要移動多遠才會翻頁。 */
private const val SwipeBackPx = 140f
