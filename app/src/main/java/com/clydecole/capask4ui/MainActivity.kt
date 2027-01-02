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

/** 面板開關滑動的持續時間。浮動返回圓鈕使用相同的值。 */
internal const val PanelSlideMillis = 380

/** 返回圓鈕消散時放大的倍率。 */
private const val BackCircleGrow = 0.3f

class MainActivity : ComponentActivity() {

    private var accessibilityEnabled by mutableStateOf(false)
    private var notificationsEnabled by mutableStateOf(false)
    private var showSettings by mutableStateOf(false)

    /** 日誌面板是設定的子頁；在它底下 `showSettings` 維持 true。 */
    private var showLogs by mutableStateOf(false)
    private var logsPage by mutableStateOf(LogsPage.Home)

    /** 更新面板是設定的子頁；在它底下 `showSettings` 維持 true。 */
    private var showUpdate by mutableStateOf(false)

    /** 每次 onResume 都遞增，讓畫面可以重置自己的暫時性 UI 狀態。 */
    private var resumeSignal by mutableStateOf(0)

    /** 0 = 語言，1 = Apache 2.0 授權，2 = 通知權限，3 = 橫幅通知。 */
    private var onboardingStep by mutableStateOf(0)
    private var onboardingDone by mutableStateOf(false)
    private var licenseAccepted by mutableStateOf(false)

    /** 橫幅通知是否（據信）可用。見 [isBannerOn]。 */
    private var bannerOn by mutableStateOf(false)

    /** 目前的更新提示／下載狀態；不該顯示更新 UI 時為 null。 */
    private var updateState by mutableStateOf<UpdateManager.UpdateState?>(null)

    /** 冷啟動閃屏覆蓋層顯示中時為 true；同時也用來控制是否顯示更新提示。 */
    private var splashVisible by mutableStateOf(false)

    /** 閃屏退場時由 0→1；決定圓形底下露出的 App 內容。 */
    private var splashExitProgress by mutableStateOf(1f)

    /** 平行啟動的更新檢查回傳後設定；閃屏會等這個值。 */
    private var startupCheckDone by mutableStateOf(false)

    /** 閃屏的一秒寬限期結束仍未取得更新結果時設定。 */
    private var splashWaitExpired = false

    /** 前景 APK 下載的輪詢工作；按取消或重新嘗試時取消。 */
    private var updateDownloadJob: Job? = null

    /**
     * 已儲存的刷新率選擇，存成 Compose 狀態。`SettingsStore` 只是普通的 SharedPreferences、
     * 不可觀察，所以在 composition 內讀取會讓設定頁保持舊值 — 刷新率滑塊要等儲存並重新開啟
     * 後才會移動。
     */
    private var selectedRate by mutableStateOf<Int?>(null)

    /**
     * 全 App 介面縮放百分比，在縮放卡片設定。透過在根層覆寫 [LocalDensity] 套用：
     * dp 與 sp（density × fontScale）一起縮放，而系統字型縮放與實際視窗 insets 維持不變。
     */
    private var uiScalePercent by mutableStateOf(DefaultSettings.uiScalePercent)

    /**
     * 介面語言，在語言卡片設定。透過 [ProvideAppLocale] 在根層提供，讓 Compose 資源、
     * 對話框與彈出視窗一起切換，不必重建 Activity。
     */
    private var uiLanguage by mutableStateOf(DefaultSettings.uiLanguage)

    /** 按鈕強調色，在設定 → 外觀 → 主題色設定。 */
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

        // 啟動時不彈權限請求：系統對話框只由引導頁的「允許通知」觸發，
        // 這樣授權頁不會被沒人要求的對話框蓋住。
        // API < 33 沒有執行期權限，這段永遠不會執行。

        setContent {
            // 閃屏即使是系統深色模式也固定為淺色：顯示期間保持深色狀態列圖示，
            // 覆蓋層消失後再恢復正常外觀。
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
                    // fontScale 保持原樣：sp 已經乘上 density，所以整個 UI
                    // （文字、間距、圖示、觸控區域）只會乘上同一個倍率。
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
                        // 已驗證過或先前延後的提示可能在網路回傳前就準備好；
                        // 把它們留在閃屏底下 compose，讓閃屏退場時
                        // 直接露出更新 UI，而不是先閃一下主畫面。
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
                            // 自動背景更新：默默下載而不提示；強制更新
                            // 一律要提示，讓使用者選擇立即更新或退出程式。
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
                            // 閃屏已經停止等待。把這個結果留到下次啟動再用，不要在
                            // 使用中途彈出；權威性的「沒有更新」
                            // 仍會清除快取的提示。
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
                                // 自動儲存：每次按鍵輸入與點擊都會落到這裡。API key
                                // 寫入前會先加密；其餘只是便宜的 SharedPreferences。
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
                                    // 恢復預設值也會清除已存的刷新率，所以直接退回
                                    // 最快模式，不要沿用舊的。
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
                                // 提示被關閉後 updateState 會清空，所以退回最近抓到的遠端 manifest
                                // 來判斷是否仍有
                                // 較新版本可用。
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

                    // 返回圓鈕刻意畫在動畫內容*外面*。放在裡面時，
                    // 面板退場滑動會把它拖向邊緣並裁切掉，看起來就像
                    // 瞬間消失。放在外面沒有任何東西能移動它：它會留在
                    // 左上角，放大到 1.3× 並溶解，同時面板滑出。
                    // 更新提示先 compose，讓圓鈕保持在重要更新
                    // 全屏之上；強制更新永遠不顯示圓鈕。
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
     * Android 沒有可讀取的「橫幅」開關（見 AGENTS.md），所以唯一可信的依據是
     * 使用者在引導最後一頁的親自確認 — 而且只在通知被允許時才算數。
     * 不要加啟發式判斷：importance + DND 並不反映 ColorOS 的橫幅核取方塊。
     */
    private fun isBannerOn(): Boolean =
        SettingsStore.bannerConfirmed && areNotificationsEnabled()

    /**
     * 依更新偏好開關判斷找到的更新是否要顯示。
     * 一般（optional）與重要（important）各有自己的開關；強制更新一律通過，
     * 已驗證的 Ready APK 也一律提供安裝。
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
     * 新找到的更新是否應默默下載而不提示。只有非強制的 Idle 提示符合條件；
     * Ready APK 仍需要使用者確認安裝。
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

    /** 兩個面板共用一個返回處理；日誌的子頁會先退回上一層再離開。 */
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
     * 所有畫面共用一組轉場：面板從右側滑入，主畫面在底下淡入。
     *
     * 離開面板是**全寬**滑動、沒有淡出：頁面必須保持不透明直到完全離開右緣，
     * 底下的畫面才會逐步露出（使用者要求仿效的參考影片就是這樣）。
     * 若同時淡出，底下頁面會透過還在移動的面板透出來。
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
            // 引導頁永遠不滑動：它是畫面上第一個出現的東西。
            target == Screen.Onboarding ->
                fadeIn(tween(FadeMillis)) togetherWith fadeOut(tween(ExitMillis))
            // 從日誌返回設定：設定一直都在底下，所以不要再讓它滑入。
            target == Screen.Settings && (initial == Screen.Logs || initial == Screen.Update) ->
                EnterTransition.None togetherWith exit
            // 返回主畫面：它必須已經是完整不透明，否則
            // 滑動的面板露出的會是半透明的頁面（灰閃），而不是主畫面。
            target == Screen.Main -> EnterTransition.None togetherWith exit
            // 在底下頁面之上開啟面板。
            else -> enter togetherWith fadeOut(tween(ExitMillis))
        }
    }

    /**
     * 浮動返回圓鈕。它覆蓋在整個 App 之上，不在面板裡面，所以轉場既不能平移
     * 也不能裁切它：退場時它只在原地放大並淡出，同時面板滑走。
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
        // 隱藏時完全不 compose：看不見的圓鈕不能還能被點。
        if (alpha > 0.01f) {
            CircleIconButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.action_back),
                onClick = onClick,
                // 與設定卡片相同的填色與 1dp 外框。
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
     * 滿版視窗：透明系統列，App 為淺色時把狀態／導覽列圖示切換成深色變體。
     * 若不設這個圖示旗標，ROM 就會畫出深色對比遮罩 — 也就是以前蓋在標題漸層上的
     * 那層「陰影」。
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

        /** 行程層級：冷啟動閃屏在每個行程只播放一次。 */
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
        // 旋轉／設定變更會保留行程層級的旗標，所以閃屏不會重播；
        // 但真正離開 App（例如強制更新 → 退出）時，下次啟動必須能再次播放冷啟動閃屏，
        // 即使行程還在快取中。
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
