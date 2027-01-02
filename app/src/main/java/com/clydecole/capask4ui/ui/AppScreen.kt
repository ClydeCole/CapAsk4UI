package com.clydecole.capask4ui.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.clydecole.capask4ui.R
import com.clydecole.capask4ui.config.AppConfig
import com.clydecole.capask4ui.config.SettingsStore

/** 服務狀態 -> 「CapAsk 正在運行中」 cross-fade. */
private const val RunningTitleMillis = 240

/**
 * 主畫面。
 *
 * @param resumeSignal 每次 Activity onResume 都會變，讓使用者從系統設定回來後，
 *   測試通知按鈕會收合回一顆。
 */
@Composable
fun CapAskScreen(
    accessibilityEnabled: Boolean,
    notificationsEnabled: Boolean,
    resumeSignal: Int,
    onOpenAccessibility: () -> Unit,
    onNotificationClick: () -> Unit,
    onTestNotification: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    CapAskTheme {
        val colors = LocalCapAskColors.current
        var testExpanded by remember { mutableStateOf(false) }

        // 從系統設定回來時，兩顆按鈕一律再次合併。
        LaunchedEffect(resumeSignal) { testExpanded = false }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background),
        ) {
            // 標題後方的柔和光暈，與參考設計一致。
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(300.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(colors.glow, colors.background),
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    // 背景與光暈維持滿版；只有內容被推到
                    // 狀態列下方，避免可讀內容落在圖示底下。
                    .statusBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = stringResource(R.string.main_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.muted,
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    PillButton(
                        text = stringResource(R.string.action_settings),
                        onClick = onOpenSettings,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = colors.onControl,
                            )
                        },
                    )
                }

                // 兩個開關都開 = 服務真的在運作，所以卡片不再顯示
                // 「服務狀態」而是直接說明了。用交叉淡入 + 輕微縮放讓換字不是
                // 無聲替換；不論如何，下方列的位置不變。
                val running = accessibilityEnabled && notificationsEnabled
                SectionCard(
                    title = stringResource(R.string.main_service_status),
                    titleContent = {
                        AnimatedContent(
                            targetState = running,
                            transitionSpec = {
                                (fadeIn(tween(RunningTitleMillis)) +
                                    scaleIn(
                                        initialScale = 0.9f,
                                        animationSpec = tween(RunningTitleMillis),
                                    )) togetherWith
                                    fadeOut(tween(RunningTitleMillis / 2))
                            },
                            label = "RunningTitle",
                        ) { isRunning ->
                            SectionCardTitle(
                                text = if (isRunning) {
                                    stringResource(R.string.main_service_running)
                                } else {
                                    stringResource(R.string.main_service_status)
                                },
                            )
                        }
                    },
                ) {
                    StatusRow(
                        label = stringResource(R.string.main_accessibility_service),
                        enabled = accessibilityEnabled,
                        actionLabel = if (accessibilityEnabled) {
                            null
                        } else {
                            stringResource(R.string.main_enable_now)
                        },
                        onAction = onOpenAccessibility,
                    )
                    CardDivider()
                    StatusRow(
                        label = stringResource(R.string.main_notification_permission),
                        enabled = notificationsEnabled,
                    )
                }

                SectionCard(title = stringResource(R.string.main_how_to_use)) {
                    StepStrip(
                        steps = listOf(
                            stringResource(R.string.main_step_enable_accessibility),
                            stringResource(R.string.main_step_allow_notifications),
                            stringResource(R.string.main_step_press_volume_keys),
                        ),
                    )
                }

                TestNotificationSwitch(
                    expanded = testExpanded,
                    // 先送出再分岔：兩顆按鈕問的是
                    // 「橫幅有沒有出現？」，所以通知必須已經存在。
                    onExpand = {
                        testExpanded = true
                        onTestNotification()
                    },
                    onCorrect = {
                        // 只會合併回來；展開時通知已經送出了。
                        testExpanded = false
                    },
                    onIncorrect = {
                        // 開啟系統通知設定；onResume 後再次合併。
                        onNotificationClick()
                    },
                )

                // 受管版本把端點／模型／key 放在 APK 內（見
                // AppConfig.aiLocked），顯示整張卡片只會把它們洩漏出去。
                if (!AppConfig.aiLocked) {
                    // 卡片就地編輯 AI 設定：點它會彈出與設定頁相同的欄位，
                    // 不必把使用者帶到另一個畫面。
                    // 狀態只讀一次：設定頁關閉時這個畫面會重建，
                    // 所以儲存的值已經是最新的。
                    val ai = remember {
                        AiSettingsState(AppConfig.apiKey, AppConfig.baseUrl, AppConfig.model)
                    }
                    var aiOpen by remember { mutableStateOf(false) }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .noRippleClickable { aiOpen = true },
                    ) {
                        SectionCard(title = stringResource(R.string.settings_ai)) {
                            val notSet = stringResource(R.string.status_not_set)
                            ChevronRow(
                                label = stringResource(R.string.label_model),
                                value = ai.model.trim().ifEmpty { notSet },
                            ) { aiOpen = true }
                            CardDivider()
                            ChevronRow(
                                label = stringResource(R.string.label_endpoint),
                                value = ai.baseUrl,
                            ) { aiOpen = true }
                            CardDivider()
                            ChevronRow(
                                label = stringResource(R.string.label_key),
                                value = if (ai.apiKey.isNotBlank()) {
                                    stringResource(R.string.status_set)
                                } else {
                                    notSet
                                },
                            ) { aiOpen = true }
                        }
                    }

                    if (aiOpen) {
                        AiSettingsDialog(
                            state = ai,
                            onDismiss = { aiOpen = false },
                            onSave = { key, url, model -> SettingsStore.save(key, url, model) },
                        )
                    }
                }
            }
        }
    }
}
