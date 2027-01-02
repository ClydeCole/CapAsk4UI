package com.clydecole.capask4ui.ui.settings

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clydecole.capask4ui.R
import com.clydecole.capask4ui.config.KeyBindings
import com.clydecole.capask4ui.config.SettingsStore
import com.clydecole.capask4ui.config.ThemeColor
import com.clydecole.capask4ui.config.UiLanguage
import com.clydecole.capask4ui.ui.AiSettingsState
import com.clydecole.capask4ui.ui.CapAskTheme
import com.clydecole.capask4ui.ui.CardDivider
import com.clydecole.capask4ui.ui.CircleButtonSize
import com.clydecole.capask4ui.ui.DangerButton
import com.clydecole.capask4ui.ui.LocalCapAskColors
import com.clydecole.capask4ui.ui.PanelDangerButton
import com.clydecole.capask4ui.ui.SecondaryButton
import com.clydecole.capask4ui.ui.SettingsDialog
import com.clydecole.capask4ui.ui.noRippleClickable

/**
 * 設定頁能改的所有東西，集中在一個物件。每次編輯都會發出並由 `MainActivity` 持久化；
 * 已經沒有儲存設定按鈕了。
 */
data class SettingsDraft(
    val apiKey: String,
    val baseUrl: String,
    val model: String,
    val refreshRate: Int?,
    val uiScalePercent: Int,
    val uiLanguage: UiLanguage,
    val themeColor: ThemeColor,
    val vibration: SettingsStore.VibrationSettings,
    val keyBindings: KeyBindings,
)

/**
 * 設定頁：讓使用者覆寫從 `local.properties` 內嵌到 APK 的 AI 端點、模型與 API key。
 * 值由 [com.clydecole.capask4ui.config.SettingsStore] 存在裝置上。
 *
 * 這個頁面本身**是入口清單，不是表單**：AI 設定／按鍵綁定／震動／縮放／螢幕幀率
 * 在彈出視窗中開啟各自的控制項（[SettingsSectionCard]），日誌記錄則開啟自己的
 * 全螢幕面板（浮動返回圓鈕會回到這裡）。
 *
 * 在受管版本（`aiLocked = true`）中，AI 入口及其彈出視窗完全不存在：
 * 那些值留在 APK 裡，只有按鍵綁定／幀率／震動／縮放／日誌記錄可以修改。
 *
 * **每次編輯都會自動儲存。** 一有變更，畫面就會透過 `onDraftChange` 發出
 * [SettingsDraft]，所以返回不會遺失修改，也沒有儲存／取消的成對按鈕。
 * AI 彈出視窗內刻意把 `API Key` 放在 `AI 服務` 上方 — 有 key 端點才能用，
 * 而且「獲取模型」也需要它。
 */
@Composable
fun SettingsScreen(
    aiLocked: Boolean,
    initialApiKey: String,
    initialBaseUrl: String,
    initialModel: String,
    initialVibration: SettingsStore.VibrationSettings,
    initialKeyBindings: KeyBindings,
    initialUiScalePercent: Int,
    initialUiLanguage: UiLanguage,
    initialThemeColor: ThemeColor,
    refreshRateOptions: List<Int>,
    savedRefreshRate: Int?,
    currentRefreshRate: Int?,
    onBack: () -> Unit,
    /** 開啟全螢幕日誌面板；那裡的返回圓鈕會回到這一頁。 */
    onOpenLogs: () -> Unit,
    /** 開啟全螢幕更新面板；那裡的返回圓鈕會回到這一頁。 */
    onOpenUpdate: () -> Unit,
    /** 唯一的提交路徑：每次編輯都會以整個畫面狀態呼叫。 */
    onDraftChange: (SettingsDraft) -> Unit,
    onReset: () -> Unit,
) {
    CapAskTheme {
        val colors = LocalCapAskColors.current
        val focusManager = LocalFocusManager.current

        // 受管版本在這個畫面沒有 AI 欄位，所以 key 連進入 UI 狀態都不行。
        // 下方其餘部分都使用這些受閘控的值，絕不用原始參數。
        val openedApiKey = if (aiLocked) "" else initialApiKey
        val openedBaseUrl = if (aiLocked) "" else initialBaseUrl
        val openedModel = if (aiLocked) "" else initialModel

        // 與主畫面的 AI 彈出視窗共用：一個物件持有 key／端點／模型。
        // 刻意不以開啟時的值為 key — 自動儲存會直接寫回，
        // 父層 recomposition 會重建欄位並在打字中途掉游標。
        val ai = remember { AiSettingsState(openedApiKey, openedBaseUrl, openedModel) }
        // 與下方 uiScalePercent 相同理由，不以 savedRefreshRate 為 key：套用刷新率
        // 會更新父層並 recompose 這個畫面，替換狀態物件
        // 會讓長命的自動儲存 snapshotFlow 留在舊物件上。
        var pickedRate by remember { mutableStateOf(savedRefreshRate) }
        // 不以 initialUiScalePercent 為 key：套用新縮放會 recompose 這個畫面，
        // 替換狀態物件會讓長命的自動儲存 snapshotFlow 讀著舊物件，
        // 下一次變更在重開畫面前永遠不會發出。
        var uiScalePercent by remember { mutableStateOf(initialUiScalePercent) }
        // 與縮放相同的不帶 key 持有者：切換語言會 recompose 這個畫面，
        // 帶 key 的狀態會讓自動儲存收集器留在舊物件上。
        var uiLanguage by remember { mutableStateOf(initialUiLanguage) }
        var themeColor by remember { mutableStateOf(initialThemeColor) }
        var vibration by remember(initialVibration) { mutableStateOf(initialVibration) }
        var keyBindings by remember(initialKeyBindings) { mutableStateOf(initialKeyBindings) }
        var showResetDialog by remember { mutableStateOf(false) }
        // 目前開啟哪個區塊彈出視窗。頁面本身只列出各區塊。
        var openSection by remember { mutableStateOf<SettingsSection?>(null) }
        // 在恢復預設值之前設定：清除 store 會改變 `initial*` 值，
        // 若沒有這個旗標，自動儲存收集器會立刻把建置時預設值
        // 寫回 SharedPreferences。
        var autoSavePaused by remember { mutableStateOf(false) }

        /**
         * App 唯一持久化的快照。
         *
         * 所有值都刻意在函式*內部*讀取：在 composition 旁邊算出的值是普通區域變數，
         * 會凍結在自動儲存 effect 啟動時的值。改讀 [AiSettingsState]／狀態委派
         * 則永遠取得目前的文字，而輸入到一半的端點會由 [AiSettingsState.safeBaseUrl]
         * 換成開啟畫面時的端點。
         */
        fun draft(): SettingsDraft = SettingsDraft(
            apiKey = ai.apiKey,
            baseUrl = ai.safeBaseUrl,
            model = ai.model.trim(),
            refreshRate = pickedRate,
            uiScalePercent = uiScalePercent,
            uiLanguage = uiLanguage,
            themeColor = themeColor,
            vibration = vibration,
            keyBindings = keyBindings,
        )

        // 每個入口一行摘要，讓頁面一眼可讀，實際控制項可以放在彈出視窗裡，
        // 不必讓頁面變成一大串捲動。
        // 按鍵綁定刻意沒有摘要：六個手勢擠在一行一定會被省略。
        val notSet = stringResource(R.string.status_not_set)
        val autoLabel = stringResource(R.string.option_auto)
        val aiSummary = ai.model.trim().ifEmpty { notSet }
        val vibrationSummary = when {
            !vibration.onSegment && !vibration.onButton && !vibration.onBack &&
                !vibration.onTrigger && !vibration.onNotification ->
                stringResource(R.string.status_off)
            vibration.onTrigger && vibration.onNotification ->
                "${vibration.triggerMillis} / ${vibration.notificationMillis} ms"
            vibration.onTrigger ->
                stringResource(R.string.vibration_summary_trigger, vibration.triggerMillis)
            vibration.onNotification ->
                stringResource(
                    R.string.vibration_summary_notification,
                    vibration.notificationMillis,
                )
            else -> stringResource(R.string.status_on)
        }

        // 開啟畫面時的值。只用來判斷離開時是否還有編輯要 flush —
        // 絕不能寫回，否則只是進入這個畫面就會
        // 把建置時預設值複製進 SharedPreferences。
        val openedDraft = SettingsDraft(
            apiKey = openedApiKey,
            baseUrl = openedBaseUrl.trim(),
            model = openedModel.trim(),
            refreshRate = savedRefreshRate,
            uiScalePercent = initialUiScalePercent,
            uiLanguage = initialUiLanguage,
            themeColor = initialThemeColor,
            vibration = initialVibration,
            keyBindings = initialKeyBindings,
        )

        // 自動儲存。snapshotFlow 只在 draft 真的不同時才重新發出，
        // 所以按住按鍵或連續切同一個開關不會灌爆 SharedPreferences。
        val persist by rememberUpdatedState(onDraftChange)
        LaunchedEffect(Unit) {
            var firstEmission = true
            snapshotFlow { draft() }.collect { current ->
                if (firstEmission) {
                    firstEmission = false
                } else if (!autoSavePaused) {
                    persist(current)
                }
            }
        }

        // 浮動返回圓鈕由 MainActivity 畫在動畫面板之外，所以面板的退場滑動
        // 既不能拖動也不能裁切它。這也代表它關閉這個畫面時不會經過
        // 下方的 `exit`，因此還在進行中的東西會在
        // composition 結束時 flush。
        DisposableEffect(Unit) {
            onDispose {
                val current = draft()
                if (!autoSavePaused && current != openedDraft) persist(current)
            }
        }

        val exit: () -> Unit = {
            val current = draft()
            if (!autoSavePaused && current != openedDraft) persist(current)
            onBack()
        }

        BackHandler(onBack = exit)

        Surface(modifier = Modifier.fillMaxSize(), color = colors.background) {
            // 返回圓鈕由 MainActivity 畫在這個面板之外。這個 Box 只負責
            // 預留空間：捲動內容從 FloatingBackInset 下方開始。
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    // 滿版視窗代表視窗不會因鍵盤而縮放，所以要自己加上
                    // IME inset；否則正在輸入的欄位會被鍵盤蓋住，
                    // 看起來就像停止接受輸入。
                    .imePadding(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        // 點任何不是文字欄位的地方 -> 停止編輯、隱藏鍵盤。
                        // 處理點擊的子節點會消耗事件，所以欄位與按鈕不受影響。
                        // 必須放在內容旁邊、捲動之後，讓
                        // 卡片空白處的點擊也能收到。
                        .pointerInput(Unit) {
                            detectTapGestures(onTap = { focusManager.clearFocus() })
                        }
                        .padding(
                            start = 20.dp,
                            end = 20.dp,
                            top = FloatingBackInset,
                            bottom = 16.dp,
                        ),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text(
                        text = stringResource(R.string.settings_title),
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontSize = 34.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = MaterialTheme.colorScheme.onBackground,
                    )

                    // 頁面只是入口清單。每個控制項都住在對應入口的彈出視窗裡，
                    // 讓各組設定不會變成一大串捲動。
                    SettingsGroup(title = stringResource(R.string.settings_group_ai)) {
                        if (!aiLocked) {
                            SettingsEntryRow(
                                iconRes = R.drawable.ic_ai,
                                label = stringResource(R.string.settings_ai),
                                value = aiSummary,
                                onClick = { openSection = SettingsSection.Ai },
                            )
                            CardDivider()
                        }
                        SettingsEntryRow(
                            iconRes = R.drawable.ic_key_bindings,
                            label = stringResource(R.string.settings_key_bindings),
                            onClick = { openSection = SettingsSection.Keys },
                        )
                        CardDivider()
                        SettingsEntryRow(
                            iconRes = R.drawable.ic_vibration,
                            label = stringResource(R.string.settings_vibration),
                            value = vibrationSummary,
                            onClick = { openSection = SettingsSection.Vibration },
                        )
                    }

                    SettingsGroup(title = stringResource(R.string.settings_group_display)) {
                        SettingsEntryRow(
                            // Material core 圖示；目前還沒有自訂配色的 vector。
                            imageVector = Icons.Filled.Star,
                            label = stringResource(R.string.settings_theme_color),
                            value = stringResource(themeColorLabelRes(themeColor)),
                            onClick = { openSection = SettingsSection.ThemeColor },
                        )
                        CardDivider()
                        SettingsEntryRow(
                            iconRes = R.drawable.ic_display_scale,
                            label = stringResource(R.string.settings_scale),
                            value = "$uiScalePercent%",
                            onClick = { openSection = SettingsSection.Scale },
                        )
                        CardDivider()
                        SettingsEntryRow(
                            // Material core 圖示；沒有為這個畫自訂 vector。
                            imageVector = Icons.Filled.Refresh,
                            label = stringResource(R.string.settings_refresh_rate),
                            value = pickedRate?.let { "$it Hz" } ?: autoLabel,
                            onClick = { openSection = SettingsSection.RefreshRate },
                        )
                        CardDivider()
                        SettingsEntryRow(
                            iconRes = R.drawable.ic_language,
                            label = stringResource(R.string.settings_language),
                            value = uiLanguage.label,
                            onClick = { openSection = SettingsSection.Language },
                        )
                    }

                    SettingsGroup(title = stringResource(R.string.settings_group_system)) {
                        SettingsEntryRow(
                            iconRes = R.drawable.ic_download,
                            label = stringResource(R.string.settings_update),
                            onClick = onOpenUpdate,
                        )
                        CardDivider()
                        SettingsEntryRow(
                            iconRes = R.drawable.ic_document,
                            label = stringResource(R.string.settings_logs),
                            onClick = onOpenLogs,
                        )
                    }

                    // 受管版本完全沒有 AI 欄位，所以這個彈出視窗永遠不會被 compose。
                    AiSettingsSection(
                        state = ai,
                        open = !aiLocked && openSection == SettingsSection.Ai,
                        onDismiss = { openSection = null },
                    )

                    KeyBindingsSection(
                        open = openSection == SettingsSection.Keys,
                        bindings = keyBindings,
                        onChange = { keyBindings = it },
                        onDismiss = { openSection = null },
                    )

                    VibrationSection(
                        open = openSection == SettingsSection.Vibration,
                        vibration = vibration,
                        onChange = { vibration = it },
                        onDismiss = { openSection = null },
                    )

                    // 縮放只在彈出視窗關閉時提交，所以選擇
                    // 百分比不會讓後方頁面跟著縮放。
                    UiScaleSection(
                        open = openSection == SettingsSection.Scale,
                        selected = uiScalePercent,
                        options = SettingsStore.uiScaleOptions,
                        onDismiss = { picked ->
                            uiScalePercent = picked
                            openSection = null
                        },
                    )

                    // 與縮放相同的延後提交：顯示模式只在關閉時改變。
                    RefreshRateSection(
                        open = openSection == SettingsSection.RefreshRate,
                        options = refreshRateOptions,
                        selected = pickedRate,
                        currentRefreshRate = currentRefreshRate,
                        onDismiss = { picked ->
                            pickedRate = picked
                            openSection = null
                        },
                    )

                    // 語言也在關閉時提交：彈出視窗以舊語言結束，
                    // 接著整個頁面（與 App）一起切換。
                    LanguageSection(
                        open = openSection == SettingsSection.Language,
                        selected = uiLanguage,
                        onDismiss = { picked ->
                            uiLanguage = picked
                            openSection = null
                        },
                    )

                    ThemeColorSection(
                        open = openSection == SettingsSection.ThemeColor,
                        selected = themeColor,
                        onDismiss = { picked ->
                            themeColor = picked
                            openSection = null
                        },
                    )

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        PanelDangerButton(
                            text = stringResource(R.string.settings_reset_button),
                            onClick = { showResetDialog = true },
                        )
                        Text(
                            text = stringResource(R.string.settings_reset_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.muted,
                            textAlign = TextAlign.Center,
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
        }

        if (showResetDialog) {
            ResetDefaultsDialog(
                onDismiss = { showResetDialog = false },
                onConfirm = {
                    showResetDialog = false
                    autoSavePaused = true
                    onReset()
                },
            )
        }
    }
}

/**
 * 恢復預設值會清掉使用者手動輸入的 key／端點／模型，而自動儲存代表沒有東西可以復原 —
 * 所以會先詢問。取消在左邊，破壞性動作在右邊。
 */
@Composable
private fun ResetDefaultsDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    SettingsDialog(
        title = stringResource(R.string.reset_dialog_title),
        subtitle = stringResource(R.string.reset_dialog_message),
        onDismissRequest = onDismiss,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SecondaryButton(
                text = stringResource(R.string.action_cancel),
                onClick = onDismiss,
                modifier = Modifier.weight(1f),
            )
            DangerButton(
                text = stringResource(R.string.reset_dialog_confirm),
                onClick = onConfirm,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** 設定頁的彈出視窗。 */
private enum class SettingsSection { Ai, Keys, Vibration, Scale, RefreshRate, Language, ThemeColor }

/**
 * 有標題的群組：白色面板上方的小型低調標題，面板內是各區塊入口。
 * 設定頁就是這些群組加上恢復預設值頁尾；每個控制項都在對應入口的彈出視窗裡。
 */
@Composable
private fun SettingsGroup(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LocalCapAskColors.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = colors.muted,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(colors.panel)
                .border(1.dp, colors.border, RoundedCornerShape(16.dp))
                .padding(horizontal = 20.dp, vertical = 6.dp),
            content = content,
        )
    }
}

/**
 * 一行可點擊的項目：圖示、名稱，以及選填的目前狀態。點擊會開啟該區塊的彈出視窗，
 * 那是它的控制項唯一存在的地方。
 *
 * [value] 是右側的一行狀態。無法用幾個字說清的區塊（按鍵綁定：六個手勢）
 * 會傳 `null`，只顯示名稱。
 *
 * 大多數圖示來自 `res/drawable`（fonts.google.com 的 Material Symbols）；
 * 刷新率那列使用 Material core。`material-icons-extended` 太大，不值得為幾個字形引入。
 */
@Composable
private fun SettingsEntryRow(
    @DrawableRes iconRes: Int? = null,
    imageVector: ImageVector? = null,
    label: String,
    onClick: () -> Unit,
    value: String? = null,
) {
    val colors = LocalCapAskColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .noRippleClickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (imageVector != null) {
            Icon(
                imageVector = imageVector,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.onSurface,
            )
        } else if (iconRes != null) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = label,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (value != null) {
            Text(
                text = value,
                modifier = Modifier.widthIn(max = 180.dp),
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
            )
        }
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = "›",
            style = MaterialTheme.typography.bodyLarge,
            color = colors.muted,
        )
    }
}

/**
 * 捲動內容的上方內距：浮動返回圓鈕位於左上角（由 `MainActivity` 繪製），
 * 所以標題從它下方開始，而不是被它蓋住。
 */
private val FloatingBackInset = 16.dp + CircleButtonSize + 16.dp
