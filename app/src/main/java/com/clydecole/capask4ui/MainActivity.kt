package com.clydecole.capask4ui

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.clydecole.capask4ui.config.AppConfig
import com.clydecole.capask4ui.config.DefaultSettings
import com.clydecole.capask4ui.config.SettingsStore
import com.clydecole.capask4ui.display.RefreshRate
import com.clydecole.capask4ui.history.AskHistoryStore
import com.clydecole.capask4ui.logging.Diagnostics
import com.clydecole.capask4ui.notify.Notifier
import com.clydecole.capask4ui.ui.CapAskScreen
import com.clydecole.capask4ui.ui.CapAskTheme
import com.clydecole.capask4ui.ui.CircleIconButton
import com.clydecole.capask4ui.ui.LocalCapAskColors
import com.clydecole.capask4ui.ui.LocalScaledDensity
import com.clydecole.capask4ui.ui.LocalThemeColor
import com.clydecole.capask4ui.ui.ProvideAppLocale
import com.clydecole.capask4ui.ui.SplashScreen
import com.clydecole.capask4ui.ui.UpdateDialog
import com.clydecole.capask4ui.ui.isUpdateDismissible
import com.clydecole.capask4ui.ui.logs.LogsPage
import com.clydecole.capask4ui.ui.logs.LogsScreen
import com.clydecole.capask4ui.ui.onboarding.OnboardingScreen
import com.clydecole.capask4ui.ui.settings.SettingsScreen
import com.clydecole.capask4ui.ui.update.UpdateCheckStatus
import com.clydecole.capask4ui.ui.update.UpdateScreen
import com.clydecole.capask4ui.update.UpdateLevel
import com.clydecole.capask4ui.update.UpdateManager
import com.clydecole.capask4ui.update.UpdateManifest
import com.clydecole.capask4ui.update.UpdateStore
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** How long the open/close panel slide lasts. The floating 返回 circle uses the same value. */
internal const val PanelSlideMillis = 380

/** How much the 返回 circle grows while it dissolves. */
private const val BackCircleGrow = 0.3f

class MainActivity : ComponentActivity() {

    private var accessibilityEnabled by mutableStateOf(false)
    private var notificationsEnabled by mutableStateOf(false)
    private var showSettings by mutableStateOf(false)

    /** The 日誌 panel is a child of 設定; `showSettings` stays true underneath it. */
    private var showLogs by mutableStateOf(false)
    private var logsPage by mutableStateOf(LogsPage.Home)

    /** The 更新 panel is a child of 設定; `showSettings` stays true underneath it. */
    private var showUpdate by mutableStateOf(false)

    /** Bumped on every resume so the screen can reset its own transient UI state. */
    private var resumeSignal by mutableStateOf(0)

    /** 0 = language, 1 = Apache 2.0 licence, 2 = notification permission, 3 = heads-up banner. */
    private var onboardingStep by mutableStateOf(0)
    private var onboardingDone by mutableStateOf(false)
    private var licenseAccepted by mutableStateOf(false)

    /** Whether a heads-up banner is (believed to be) available. See [isBannerOn]. */
    private var bannerOn by mutableStateOf(false)

    /** Current update prompt/download state; null when no update UI should be shown. */
    private var updateState by mutableStateOf<UpdateManager.UpdateState?>(null)

    /** True while the cold-start splash overlay is on screen; also gates the update prompt. */
    private var splashVisible by mutableStateOf(false)

    /** 0→1 during the splash exit; settles the app content revealed underneath the circle. */
    private var splashExitProgress by mutableStateOf(1f)

    /** Set once the parallel startup update check returns; the splash waits for this. */
    private var startupCheckDone by mutableStateOf(false)

    /** Set when the splash's one-second grace period ends without the update result. */
    private var splashWaitExpired = false

    /** Polling job for a foreground APK download; cancelled by 取消 or a new attempt. */
    private var updateDownloadJob: Job? = null

    /**
     * Saved refresh-rate choice, kept as Compose state. `SettingsStore` is plain
     * SharedPreferences and not observable, so reading it inside composition would leave the
     * settings screen stale — the rate thumb would only move after a save + reopen.
     */
    private var selectedRate by mutableStateOf<Int?>(null)

    /**
     * Whole-app UI scale in percent, set on the 縮放 card. Applied by overriding
     * [LocalDensity] at the root: both dp and sp (density × fontScale) scale together, while
     * the system font scale and physical window insets stay intact.
     */
    private var uiScalePercent by mutableStateOf(DefaultSettings.uiScalePercent)

    /**
     * UI language, set on the 語言 card. Provided at the root through [ProvideAppLocale] so
     * Compose resources, dialogs and popups all switch together without recreating the activity.
     */
    private var uiLanguage by mutableStateOf(DefaultSettings.uiLanguage)

    /** Button accent color, set on 設定 → 外觀 → 主題色. */
    private var themeColor by mutableStateOf(DefaultSettings.themeColor)

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            notificationsEnabled = areNotificationsEnabled()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val coldStart = !splashConsumed
        if (coldStart) {
            splashConsumed = true
            splashVisible = true
            splashExitProgress = 0f
        }
        SettingsStore.init(this)
        Diagnostics.init(this)
        AskHistoryStore.init(this)
        Diagnostics.event("app_start")
        Notifier.ensureChannel(this)
        applySystemBars(forceLight = coldStart)

        RefreshRate.logModes(this)
        applyRefreshRate()

        onboardingDone = SettingsStore.onboardingDone
        licenseAccepted = SettingsStore.licenseAccepted
        bannerOn = isBannerOn()
        selectedRate = SettingsStore.refreshRate
        uiScalePercent = SettingsStore.uiScalePercent
        uiLanguage = SettingsStore.uiLanguage
        themeColor = SettingsStore.themeColor

        // No permission prompt on launch: the system dialog is fired only by 「允許通知」 on the
        // notification page of the guide, so the licence page is not covered by a dialog nobody asked
        // to see. On API < 33 there is no runtime permission and this never runs.

        setContent {
            // The splash is fixed light even in system dark mode: keep dark bar icons while it
            // shows, then restore the normal appearance once the overlay is gone.
            DisposableEffect(splashVisible) {
                applySystemBars(forceLight = splashVisible)
                onDispose { }
            }
            ProvideAppLocale(uiLanguage) {
                val updateScope = rememberCoroutineScope()
                val startForegroundUpdate: (UpdateManifest) -> Unit = { manifest ->
                    updateDownloadJob?.cancel()
                    updateState = UpdateManager.UpdateState.Downloading(
                        manifest,
                        0L,
                        manifest.sizeBytes,
                    )
                    updateDownloadJob = updateScope.launch {
                        val started = UpdateManager.startDownload(
                            applicationContext,
                            manifest,
                            background = false,
                        )
                        if (!started) {
                            updateState = UpdateManager.UpdateState.Failed(
                                manifest,
                                UpdateManager.FailureReason.START,
                            )
                            return@launch
                        }
                        UpdateManager.watchForegroundDownload(
                            applicationContext,
                            manifest,
                        ) { next ->
                            updateState = next
                        }
                    }
                }
                val baseDensity = LocalDensity.current
                val scaledDensity = Density(
                    density = baseDensity.density * (uiScalePercent / 100f),
                    // Keep fontScale as-is: sp already multiplies by density, so the whole UI
                    // (text, spacing, icons, touch targets) scales by exactly one factor.
                    fontScale = baseDensity.fontScale,
                )
                CompositionLocalProvider(
                    LocalDensity provides scaledDensity,
                    LocalScaledDensity provides scaledDensity,
                    LocalThemeColor provides themeColor,
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                    LaunchedEffect(Unit) {
                        val appContext = applicationContext
                        val prefs = SettingsStore.updatePreferences
                        val pending = UpdateManager.reconcile(appContext)
                        // Already-verified or previously-deferred prompts can be ready before
                        // the network returns; keep them composed beneath the splash so its
                        // exit reveals the update UI directly instead of flashing main first.
                        val cached = UpdateManager.cachedStartupState(appContext, pending)
                        if (cached != null &&
                            cached.acceptedBy(prefs) &&
                            !cached.shouldAutoBackground(prefs)
                        ) {
                            updateState = cached
                        }

                        val result = UpdateManager.checkForUpdate(appContext, pending)
                            ?.takeIf { it.acceptedBy(prefs) }
                        if (result != null && result.shouldAutoBackground(prefs)) {
                            // 自動背景更新: download silently instead of prompting; force updates
                            // must always prompt so the user chooses 立即更新 or 退出程式.
                            val started = UpdateManager.startDownload(
                                appContext,
                                result.manifest,
                                background = true,
                            )
                            if (started) {
                                updateState = null
                            } else if (splashWaitExpired) {
                                UpdateManager.deferLateResult(appContext, result)
                                updateState = null
                            } else {
                                updateState = result
                            }
                        } else if (splashWaitExpired) {
                            // The splash already stopped waiting. Keep this result for the next
                            // launch instead of popping up mid-use; an authoritative "no update"
                            // still clears the cached prompt.
                            UpdateManager.deferLateResult(appContext, result)
                            if (result == null) updateState = null
                        } else {
                            updateState = result
                        }
                        startupCheckDone = true
                    }
                    AnimatedContent(
                        targetState = screenTarget(),
                        modifier = Modifier.graphicsLayer {
                            val p = splashExitProgress.coerceIn(0f, 1f)
                            val scale = 1.04f - 0.04f * p
                            scaleX = scale
                            scaleY = scale
                        },
                        transitionSpec = { screenTransition(initialState, targetState) },
                        label = "ScreenTransition",
                    ) { target ->
                        when (target) {
                            Screen.Onboarding -> OnboardingScreen(
                                step = onboardingStep,
                                uiLanguage = uiLanguage,
                                licenseAccepted = licenseAccepted,
                                notificationsGranted = notificationsEnabled,
                                bannerOn = bannerOn,
                                onLanguageChange = { language ->
                                    if (language != uiLanguage) {
                                        uiLanguage = language
                                        SettingsStore.saveUiLanguage(language)
                                    }
                                },
                                onLicenseChange = { accepted ->
                                    SettingsStore.licenseAccepted = accepted
                                    licenseAccepted = accepted
                                },
                                onRequestPermission = { requestNotificationPermissionIfNeeded() },
                                onOpenNotificationSettings = {
                                    Notifier.openAppNotificationSettings(this@MainActivity)
                                },
                                onConfirmBanner = {
                                    SettingsStore.bannerConfirmed = true
                                    bannerOn = true
                                },
                                onAdvance = { onboardingStep = (onboardingStep + 1).coerceAtMost(3) },
                                onBack = { onboardingStep = (onboardingStep - 1).coerceAtLeast(0) },
                                onFinish = {
                                    SettingsStore.onboardingDone = true
                                    onboardingDone = true
                                },
                            )

                            Screen.Settings -> SettingsScreen(
                                aiLocked = AppConfig.aiLocked,
                                initialApiKey = AppConfig.apiKey,
                                initialBaseUrl = AppConfig.baseUrl,
                                initialModel = AppConfig.model,
                                initialVibration = SettingsStore.vibration,
                                initialKeyBindings = SettingsStore.keyBindings,
                                initialUiScalePercent = uiScalePercent,
                                initialUiLanguage = uiLanguage,
                                initialThemeColor = themeColor,
                                refreshRateOptions = RefreshRate.availableRates(this@MainActivity),
                                savedRefreshRate = selectedRate,
                                currentRefreshRate = RefreshRate.currentRate(this@MainActivity),
                                onBack = { showSettings = false },
                                onOpenLogs = {
                                    logsPage = LogsPage.Home
                                    showLogs = true
                                },
                                onOpenUpdate = { showUpdate = true },
                                // Auto-save: every keystroke and every tap lands here. The API key is
                                // encrypted before it is written; the rest is cheap SharedPreferences.
                                onDraftChange = { draft ->
                                    SettingsStore.save(draft.apiKey, draft.baseUrl, draft.model)
                                    SettingsStore.saveVibration(draft.vibration)
                                    SettingsStore.saveKeyBindings(draft.keyBindings)
                                    if (draft.uiScalePercent != uiScalePercent) {
                                        uiScalePercent = draft.uiScalePercent
                                        SettingsStore.saveUiScalePercent(draft.uiScalePercent)
                                    }
                                    if (draft.refreshRate != selectedRate) {
                                        selectedRate = draft.refreshRate
                                        SettingsStore.saveRefreshRate(draft.refreshRate)
                                        applyRefreshRate()
                                    }
                                    if (draft.uiLanguage != uiLanguage) {
                                        uiLanguage = draft.uiLanguage
                                        SettingsStore.saveUiLanguage(draft.uiLanguage)
                                    }
                                    if (draft.themeColor != themeColor) {
                                        themeColor = draft.themeColor
                                        SettingsStore.saveThemeColor(draft.themeColor)
                                    }
                                },
                                onReset = {
                                    SettingsStore.reset()
                                    // 恢復預設值 clears the stored rate too, so fall back to the
                                    // fastest mode right away instead of keeping the old one.
                                    selectedRate = SettingsStore.refreshRate
                                    uiScalePercent = SettingsStore.uiScalePercent
                                    uiLanguage = SettingsStore.uiLanguage
                                    themeColor = SettingsStore.themeColor
                                    applyRefreshRate()
                                    showSettings = false
                                },
                            )

                            Screen.Logs -> LogsScreen(
                                page = logsPage,
                                onOpenList = { logsPage = LogsPage.List },
                                onBack = { backFromPanel() },
                            )

                            Screen.Update -> {
                                val state = updateState
                                // updateState is cleared once a prompt is dismissed, so fall back
                                // to the last fetched remote manifest to tell whether a newer
                                // version is still available.
                                val lastManifest = UpdateStore.lastManifest(applicationContext)
                                UpdateScreen(
                                    autoCheckStatus = when {
                                        state != null -> UpdateCheckStatus.Available(
                                            state.manifest,
                                        )
                                        lastManifest != null &&
                                            lastManifest.versionCode > BuildConfig.VERSION_CODE ->
                                            UpdateCheckStatus.Available(lastManifest)
                                        !startupCheckDone -> UpdateCheckStatus.Checking
                                        else -> UpdateCheckStatus.UpToDate
                                    },
                                    onOpenUpdatePrompt = { manifest ->
                                        if (updateState == null) {
                                            updateScope.launch {
                                                val pending = UpdateManager.reconcile(
                                                    applicationContext,
                                                )
                                                if (updateState != null) return@launch
                                                updateState = if (
                                                    pending != null &&
                                                    pending.matches(manifest)
                                                ) {
                                                    UpdateManager.UpdateState.Ready(pending)
                                                } else {
                                                    UpdateManager.UpdateState.Idle(manifest)
                                                }
                                            }
                                        }
                                    },
                                    onBack = { backFromPanel() },
                                )
                            }

                            Screen.Main -> {
                                val testNotificationMessage =
                                    stringResource(R.string.test_notification_message)
                                CapAskScreen(
                                    accessibilityEnabled = accessibilityEnabled,
                                    notificationsEnabled = notificationsEnabled,
                                    resumeSignal = resumeSignal,
                                    onOpenAccessibility = { openAccessibilitySettings() },
                                    onNotificationClick = { handleNotificationClick() },
                                    onTestNotification = {
                                        Notifier.notify(
                                            this@MainActivity,
                                            "CapAsk",
                                            testNotificationMessage,
                                        )
                                    },
                                    onOpenSettings = { showSettings = true },
                                )
                            }
                        }
                    }

                    // The 返回 circle is drawn *outside* the animated content on purpose. Inside it,
                    // the panel's exit slide dragged it towards the edge and clipped it away, so it
                    // looked like it vanished instantly. Out here nothing can move it: it stays in
                    // the top-left corner, grows to 1.3× and dissolves while the panel slides off.
                    // The update prompt is composed first so the circle stays above an important
                    // full-screen update; force updates never show the circle.
                    CapAskTheme {
                        val state = updateState
                        if (state != null) {
                            UpdateDialog(
                                state = state,
                                onDownload = { background ->
                                    val current = state
                                    if (updateState !== current) return@UpdateDialog
                                    val fetching = UpdateManager.UpdateState.Fetching(
                                        current.manifest,
                                    )
                                    updateState = fetching
                                    updateScope.launch {
                                        val decision = UpdateManager.resolveBeforeDownload(
                                            applicationContext,
                                            current.manifest,
                                        )
                                        if (updateState !== fetching) return@launch
                                        when (decision) {
                                            is UpdateManager.PreDownloadDecision.Replace -> {
                                                updateState = UpdateManager.UpdateState.Idle(
                                                    decision.manifest,
                                                )
                                            }

                                            UpdateManager.PreDownloadDecision.UpToDate -> {
                                                updateState = null
                                            }

                                            UpdateManager.PreDownloadDecision.Failed -> {
                                                updateState = UpdateManager.UpdateState.Failed(
                                                    current.manifest,
                                                    UpdateManager.FailureReason.FETCH,
                                                )
                                            }

                                            is UpdateManager.PreDownloadDecision.Download -> {
                                                val manifest = decision.manifest
                                                if (background) {
                                                    val started = UpdateManager.startDownload(
                                                        applicationContext,
                                                        manifest,
                                                        background = true,
                                                    )
                                                    if (updateState !== fetching) return@launch
                                                    updateState = if (started) {
                                                        null
                                                    } else {
                                                        UpdateManager.UpdateState.Failed(
                                                            manifest,
                                                            UpdateManager.FailureReason.START,
                                                        )
                                                    }
                                                } else {
                                                    startForegroundUpdate(manifest)
                                                }
                                            }
                                        }
                                    }
                                },
                                onPause = {
                                    updateScope.launch {
                                        UpdateManager.pauseDownload(applicationContext)
                                    }
                                },
                                onResume = {
                                    updateScope.launch {
                                        UpdateManager.resumeDownload(applicationContext)
                                    }
                                },
                                onCancel = {
                                    val manifest = state.manifest
                                    updateDownloadJob?.cancel()
                                    updateDownloadJob = null
                                    updateState = UpdateManager.UpdateState.Idle(manifest)
                                    updateScope.launch {
                                        UpdateManager.cancelDownload(applicationContext, manifest)
                                    }
                                },
                                onRetry = {
                                    val failed = state as? UpdateManager.UpdateState.Failed
                                    if (failed != null) {
                                        updateScope.launch {
                                            val decision = UpdateManager.resolveRetry(
                                                applicationContext,
                                            )
                                            if (updateState !== failed) return@launch
                                            when (decision) {
                                                is UpdateManager.RetryDecision.Download ->
                                                    startForegroundUpdate(decision.manifest)
                                                UpdateManager.RetryDecision.UpToDate ->
                                                    updateState = null
                                                UpdateManager.RetryDecision.Failed ->
                                                    updateState = UpdateManager.UpdateState.Failed(
                                                        failed.manifest,
                                                        UpdateManager.FailureReason.FETCH,
                                                    )
                                            }
                                        }
                                    }
                                },
                                onLater = { updateState = null },
                                onExit = { finishAffinity() },
                            )
                        }
                        val importantDismissible = state != null &&
                            state.manifest.updateLevel == UpdateLevel.IMPORTANT &&
                            isUpdateDismissible(state)
                        PanelBackCircle(
                            visible = importantDismissible ||
                                (!splashVisible && state == null && (
                                    screenTarget() == Screen.Settings ||
                                        screenTarget() == Screen.Logs ||
                                        screenTarget() == Screen.Update
                                    )),
                            onClick = {
                                if (importantDismissible) {
                                    updateState = null
                                } else {
                                    backFromPanel()
                                }
                            },
                        )
                    }

                    if (splashVisible) {
                        SplashScreen(
                            updateCheckDone = startupCheckDone,
                            onWaitClosed = { splashWaitExpired = true },
                            onExitProgress = { splashExitProgress = it },
                            onFinished = {
                                splashExitProgress = 1f
                                splashVisible = false
                            },
                        )
                    }
                }
                }
            }
        }
    }

    /**
     * Android has no readable "banner" switch (see AGENTS.md), so the only trustworthy signal
     * is the user's own confirmation on the last onboarding page — and only while notifications
     * are allowed.
     * Do not add heuristics: importance + DND do NOT reflect the ColorOS 橫幅 checkbox.
     */
    private fun isBannerOn(): Boolean =
        SettingsStore.bannerConfirmed && areNotificationsEnabled()

    /**
     * Whether a found update should be surfaced at all, per the 更新偏好 toggles.
     * 一般 (optional) and 重要 (important) each have their own switch; force updates always
     * pass, and an already-verified Ready APK is always offered for installation.
     */
    private fun UpdateManager.UpdateState.acceptedBy(
        prefs: SettingsStore.UpdatePreferences,
    ): Boolean {
        if (this is UpdateManager.UpdateState.Ready) return true
        return when (manifest.updateLevel) {
            UpdateLevel.FORCE -> true
            UpdateLevel.IMPORTANT -> prefs.acceptImportant
            UpdateLevel.OPTIONAL -> prefs.acceptNormal
        }
    }

    /**
     * Whether a newly found update should download silently instead of prompting. Only
     * non-force Idle prompts qualify; Ready APKs still need the user's install confirmation.
     */
    private fun UpdateManager.UpdateState.shouldAutoBackground(
        prefs: SettingsStore.UpdatePreferences,
    ): Boolean = this is UpdateManager.UpdateState.Idle &&
        prefs.autoBackground &&
        manifest.updateLevel != UpdateLevel.FORCE

    /** 已驗證的待安裝 APK 是否與 [manifest] 是同一個版本。 */
    private fun UpdateManager.PendingUpdate.matches(manifest: UpdateManifest): Boolean =
        this.manifest.versionCode == manifest.versionCode &&
            this.manifest.sha256 == manifest.sha256 &&
            this.manifest.sizeBytes == manifest.sizeBytes

    private fun screenTarget(): Screen = when {
        !onboardingDone -> Screen.Onboarding
        showLogs -> Screen.Logs
        showUpdate -> Screen.Update
        showSettings -> Screen.Settings
        else -> Screen.Main
    }

    /** One back handler for both panels; subpages of 日誌 step back before leaving it. */
    private fun backFromPanel() {
        when (screenTarget()) {
            Screen.Logs -> when (logsPage) {
                LogsPage.Home -> showLogs = false
                LogsPage.List -> logsPage = LogsPage.Home
            }
            Screen.Update -> showUpdate = false
            Screen.Settings -> showSettings = false
            else -> Unit
        }
    }

    /**
     * One transition for all screens: panels slide in from the right, the main screen
     * fades back in underneath.
     *
     * Leaving a panel is a **full-width** slide with no fade: the page has to stay opaque until
     * it is completely off the right edge, so the screen underneath is uncovered progressively
     * (the reference video the user asked to copy does exactly that). Fading it out at the same
     * time would let the page below show through the still-moving panel.
     */
    private fun screenTransition(initial: Screen, target: Screen): ContentTransform {
        val enter = slideInHorizontally(
            animationSpec = tween(PanelSlideMillis, easing = FastOutSlowInEasing),
        ) { fullWidth -> fullWidth / 4 } +
            fadeIn(tween(FadeMillis)) +
            scaleIn(
                initialScale = 0.94f,
                animationSpec = tween(TransitionMillis, easing = FastOutSlowInEasing),
            )
        val exit = slideOutHorizontally(
            animationSpec = tween(PanelSlideMillis, easing = FastOutSlowInEasing),
        ) { fullWidth -> fullWidth }

        return when {
            // Onboarding never slides: it is the first thing on screen.
            target == Screen.Onboarding ->
                fadeIn(tween(FadeMillis)) togetherWith fadeOut(tween(ExitMillis))
            // Returning from 日誌 to 設定: 設定 was underneath all along, so do not slide it in.
            target == Screen.Settings && (initial == Screen.Logs || initial == Screen.Update) ->
                EnterTransition.None togetherWith exit
            // Returning to the main screen: it must already be fully opaque, otherwise the
            // sliding panel would uncover a half-transparent page (a grey flash) instead of it.
            target == Screen.Main -> EnterTransition.None togetherWith exit
            // Opening a panel over the page underneath.
            else -> enter togetherWith fadeOut(tween(ExitMillis))
        }
    }

    /**
     * The floating 返回 circle. Lives over the whole app, not inside the panels, so the
     * transition can neither translate nor clip it: on the way out it simply grows and fades
     * where it stands, at the same time as the panel slides away.
     */
    @Composable
    private fun BoxScope.PanelBackCircle(visible: Boolean, onClick: () -> Unit) {
        val colors = LocalCapAskColors.current
        val alpha by animateFloatAsState(
            targetValue = if (visible) 1f else 0f,
            animationSpec = tween(PanelSlideMillis),
            label = "BackCircleAlpha",
        )
        val grow by animateFloatAsState(
            targetValue = if (visible) 1f else 1f + BackCircleGrow,
            animationSpec = tween(PanelSlideMillis),
            label = "BackCircleGrow",
        )
        // Not composed at all while hidden: an invisible circle must not stay tappable.
        if (alpha > 0.01f) {
            CircleIconButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.action_back),
                onClick = onClick,
                // Same fill and 1dp ring as the 設定 cards.
                containerColor = colors.panel,
                contentColor = colors.onControl,
                borderColor = colors.border,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .statusBarsPadding()
                    .padding(start = 20.dp, top = 16.dp)
                    .graphicsLayer {
                        scaleX = grow
                        scaleY = grow
                        this.alpha = alpha
                    },
            )
        }
    }

    private enum class Screen { Onboarding, Settings, Logs, Update, Main }

    /**
     * Full-bleed window: transparent system bars, and status/navigation icons switched to the
     * dark variant when the app is light. Skipping the icon flag is what makes the ROM paint
     * a dark contrast scrim — the "shadow" that used to sit over the header gradient.
     */
    private fun applySystemBars(forceLight: Boolean = false) {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val dark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val lightIcons = forceLight || !dark
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = lightIcons
            isAppearanceLightNavigationBars = lightIcons
        }
        @Suppress("DEPRECATION")
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        @Suppress("DEPRECATION")
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
    }

    private fun applyRefreshRate() {
        val saved = selectedRate
        if (saved == null) {
            RefreshRate.requestHighest(this)
        } else {
            RefreshRate.requestRate(this, saved)
        }
    }

    companion object {
        private const val TransitionMillis = 320
        private const val FadeMillis = 220
        private const val ExitMillis = 220

        /** Process-wide: the cold-start splash played once for this process. */
        private var splashConsumed = false
    }

    override fun onResume() {
        super.onResume()
        accessibilityEnabled = isAccessibilityServiceEnabled()
        notificationsEnabled = areNotificationsEnabled()
        bannerOn = isBannerOn()
        resumeSignal++
        RefreshRate.logCurrent(this)
    }

    override fun onDestroy() {
        updateDownloadJob?.cancel()
        // Rotation / configuration changes keep the process-wide flag so the splash does not
        // replay, but actually leaving the app (e.g. 強制更新 → 退出) must let the next launch
        // play the cold-start splash again even when the process is still cached.
        if (isFinishing) splashConsumed = false
        super.onDestroy()
    }

    private fun isAccessibilityServiceEnabled(): Boolean {
        val manager = getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
        return manager
            .getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .any { it.resolveInfo.serviceInfo.packageName == packageName }
    }

    private fun areNotificationsEnabled(): Boolean =
        NotificationManagerCompat.from(this).areNotificationsEnabled()

    private fun hasNotificationPermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED

    private fun requestNotificationPermissionIfNeeded() {
        if (!hasNotificationPermission()) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun handleNotificationClick() {
        if (hasNotificationPermission()) {
            openNotificationSettings()
        } else {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun openAccessibilitySettings() {
        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    private fun openNotificationSettings() {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        startActivity(intent)
    }
}
