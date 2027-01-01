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
 * Four-page first-run guide: interface language, Apache 2.0 licence, notification permission,
 * heads-up banner.
 *
 * Page 1 picks the UI language and applies it immediately. Page 2 is the Apache 2.0 notice: its
 * checkbox is the only way forward, so the licence text ships with the APK exactly as Apache 2.0
 * asks (notice + terms travel with every copy).
 *
 * Page 3 asks for the runtime notification permission; page 4 explains the heads-up banner
 * and links to the system page that holds it. Navigation lives in a fixed bar at the bottom
 * (「上一頁」 / 「下一頁」), so the pages share one place to move around.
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

        // Auto-advance exactly once. Without the flag, coming back to the permission page would
        // bounce straight forward again because the permission is already granted.
        var autoAdvanced by rememberSaveable { mutableStateOf(false) }
        LaunchedEffect(step, notificationsGranted) {
            if (step == StepPermission && notificationsGranted && !autoAdvanced) {
                autoAdvanced = true
                onAdvance()
            }
        }

        // System back on any later page returns to the previous one instead of leaving the app.
        BackHandler(enabled = step > 0) { onBack() }

        /** Whether the current page is allowed to move forward. */
        val canAdvance = when (step) {
            StepLicense -> licenseAccepted
            StepBanner -> bannerOn
            else -> true
        }

        /** Same behaviour as the bottom bar, so a swipe and a tap do the same thing. */
        val next: () -> Unit = {
            when (step) {
                StepLanguage -> onAdvance()
                // Page 2 is gated on the checkbox; the disabled button already stops taps, this
                // also keeps the swipe from skipping the licence.
                StepLicense -> if (licenseAccepted) onAdvance()
                // Not granted yet: the first attempt asks for it, the next one moves on.
                StepPermission -> if (notificationsGranted) onAdvance() else onRequestPermission()
                else -> onFinish()
            }
        }

        // Swiping counts anywhere on the screen, background included — not just on the card.
        // Right goes back, left goes forward, and neither crosses the licence gate.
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
                        // Background and glow stay full-bleed; only content is inset.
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
                            // Explicit ContentTransform with no size animation: every page
                            // unfolds its own body under the title, so a size transform would
                            // clip that reveal to the height measured before it started.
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
 * Fixed bottom bar: 上一頁 on the left (from page 2 on) and 下一頁 / 開始使用 on the right.
 *
 * 「上一頁」 does not pop in — its weight and opacity both animate, so the single wide button
 * visibly splits into two and merges back when the page changes.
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
        // The last page cannot be finished until the user confirmed the banner, otherwise the
        // app would silently never pop an answer. The licence page is gated the same way.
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

/** Dot indicator on the right, plus the "1/4" counter. */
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

/** Bottom-bar split / merge animation. */
private const val BarMillis = 170

/** How far a horizontal swipe must travel before it flips the page. */
private const val SwipeBackPx = 140f
